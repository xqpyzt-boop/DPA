package iq.pharmacy.app.ui.shared

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.location.Location
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import iq.pharmacy.app.core.AppState
import iq.pharmacy.app.core.Fmt
import iq.pharmacy.app.data.LocationReader
import iq.pharmacy.app.data.Notifications
import iq.pharmacy.app.ui.components.AppCard
import iq.pharmacy.app.ui.components.AppScreen
import iq.pharmacy.app.ui.components.LocalMessage
import iq.pharmacy.app.ui.components.NoteBox
import iq.pharmacy.app.ui.components.PrimaryButton
import iq.pharmacy.app.ui.components.SecondaryButton
import iq.pharmacy.app.ui.components.Tone
import iq.pharmacy.app.ui.components.TwoLines
import iq.pharmacy.app.ui.icons.AppIcons
import iq.pharmacy.app.ui.navigation.LocalApp
import iq.pharmacy.app.ui.navigation.LocalRouter
import iq.pharmacy.app.ui.theme.AppType
import iq.pharmacy.app.ui.theme.colors
import java.util.Locale

private const val EMERGENCY = "911"
private const val CIVIL_DEFENCE = "115"

@Composable
fun EmergencyScreen(state: AppState) {
    val context = LocalContext.current
    val router = LocalRouter.current
    val message = LocalMessage.current
    val reader = LocalApp.current.location
    val lifecycle = LocalLifecycleOwner.current
    var allowed by remember { mutableStateOf(reader.allowed()) }
    var location by remember { mutableStateOf<Location?>(null) }
    var address by remember { mutableStateOf<String?>(null) }
    val askPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        allowed = reader.allowed()
    }

    LaunchedEffect(allowed, lifecycle) {
        // يتوقف تلقائياً عند الخروج من التطبيق، ويعود عند الرجوع إليه
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            allowed = reader.allowed()
            reader.updates().collect { fresh ->
                val current = location
                // القراءة الأدق تبقى، إلا إذا مضى عليها وقت وتحرك المستخدم
                if (current == null || fresh.accuracy <= current.accuracy || fresh.time - current.time > 15_000) location = fresh
            }
        }
    }
    LaunchedEffect(location) {
        location?.let { found -> reader.addressOf(found)?.let { address = it } }
    }
    DisposableEffect(Unit) { onDispose { Notifications.hideEmergencyLocation(context) } }

    val spoken = location?.let { listOfNotNull(address, "الإحداثيات ${it.coordinates()}").joinToString("، ") }
    val shared = location?.let { "أحتاج مساعدة. موقعي الآن:\nhttps://maps.google.com/?q=${it.coordinates()}" }

    AppScreen(title = "طوارئ", onBack = router::back) {
        item {
            PrimaryButton(
                "اتصل بالطوارئ $EMERGENCY",
                {
                    if (spoken != null) Notifications.showEmergencyLocation(context, spoken)
                    if (!context.dial(EMERGENCY)) message("لا يوجد تطبيق اتصال في هذا الجهاز")
                },
                Modifier.fillMaxWidth(),
                icon = AppIcons.Phone,
                large = true,
                danger = true,
            )
        }
        item {
            Text(
                "رقم موحّد ومجاني للإسعاف والشرطة والحريق وحوادث السير. يفتح التطبيق لوحة الاتصال، وأنت تضغط زر الاتصال.",
                style = AppType.note,
                color = colors.muted,
            )
        }
        item { LocationCard(reader, allowed, location, address) { askPermission.launch(LocationReader.PERMISSIONS) } }
        if (shared != null) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SecondaryButton("شارك موقعي", { context.share(shared) }, Modifier.weight(1f), icon = AppIcons.Share)
                    val phones = state.profile?.family.orEmpty().map { it.phone }.filter { it.isNotBlank() }
                    if (phones.isNotEmpty()) {
                        SecondaryButton(
                            "رسالة للعائلة",
                            { if (!context.sendSms(phones, shared)) message("لا يوجد تطبيق رسائل في هذا الجهاز") },
                            Modifier.weight(1f),
                            icon = AppIcons.Message,
                        )
                    }
                }
            }
        }
        item {
            SecondaryButton(
                "الدفاع المدني $CIVIL_DEFENCE",
                { if (!context.dial(CIVIL_DEFENCE)) message("لا يوجد تطبيق اتصال في هذا الجهاز") },
                Modifier.fillMaxWidth(),
                icon = AppIcons.Phone,
            )
        }
        item {
            NoteBox(
                "التطبيق لا يرسل بلاغاً إلى الطوارئ بدلاً عنك. الاتصال هو الطريقة الوحيدة لطلب المساعدة.",
                icon = AppIcons.Alert,
                tone = Tone.WARN,
            )
        }
    }
}

@Composable
private fun LocationCard(
    reader: LocationReader,
    allowed: Boolean,
    location: Location?,
    address: String?,
    onAllow: () -> Unit,
) {
    AppCard {
        when {
            !allowed -> {
                TwoLines("موقعك الآن", "اسمح بالموقع لتقرأه للموظف أو ترسله لعائلتك.")
                PrimaryButton("اسمح بالموقع", onAllow, Modifier.fillMaxWidth(), icon = AppIcons.Pin)
            }
            location != null -> {
                TwoLines("موقعك الآن، اقرأه للموظف", address.orEmpty())
                Text(
                    location.coordinates(),
                    style = AppType.title.copy(textDirection = TextDirection.Ltr),
                    color = colors.primaryText,
                )
                val metres = Fmt.count(location.accuracy.toInt().coerceAtLeast(1), "متر واحد", "مترين", "أمتار", "متراً")
                Text("الدقة نحو $metres", style = AppType.small, color = colors.muted)
            }
            !reader.turnedOn() -> TwoLines("خدمة الموقع مغلقة", "شغّل الموقع من إعدادات الهاتف السريعة ثم ارجع إلى هنا.")
            else -> TwoLines("نبحث عن موقعك…", "اتصل الآن ولا تنتظر. يظهر الموقع هنا حالما يجده الهاتف.")
        }
    }
}

private fun Location.coordinates(): String = String.format(Locale.US, "%.5f,%.5f", latitude, longitude)

/** يفتح لوحة الاتصال جاهزة بالرقم. أندرويد لا يسمح للتطبيقات بالاتصال بالطوارئ مباشرة. */
private fun Context.dial(number: String): Boolean = open(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number, null)))

private fun Context.sendSms(phones: List<String>, text: String): Boolean =
    open(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${phones.joinToString(";")}")).putExtra("sms_body", text))

private fun Context.share(text: String): Boolean =
    open(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), "شارك موقعي"))

private fun Context.open(intent: Intent): Boolean = try {
    startActivity(intent)
    true
} catch (_: ActivityNotFoundException) {
    false
}
