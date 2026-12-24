package iq.pharmacy.app.ui.patient

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import iq.pharmacy.app.data.Notifications
import iq.pharmacy.app.ui.components.AppSwitch
import iq.pharmacy.app.ui.components.IconTile
import iq.pharmacy.app.ui.components.LinkButton
import iq.pharmacy.app.ui.components.LocalMessage
import iq.pharmacy.app.ui.components.NoteBox
import iq.pharmacy.app.ui.icons.AppIcons
import iq.pharmacy.app.ui.navigation.LocalApp
import iq.pharmacy.app.ui.theme.AppType
import iq.pharmacy.app.ui.theme.colors

/** يشغّل التذكير بعد التأكد من إذن الإشعارات، ويطلبه إن لزم. */
@Composable
private fun rememberReminderSwitch(): (Boolean) -> Unit {
    val store = LocalApp.current.store
    val context = LocalContext.current
    val message = LocalMessage.current
    fun turnOn() {
        store.setReminders(true)
        message("شغّلنا تذكير المواعيد والعلاج")
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) turnOn() else message("اسمح بالإشعارات من إعدادات الهاتف أولاً")
    }
    return { wanted ->
        when {
            !wanted -> store.setReminders(false)
            Notifications.allowed(context) -> turnOn()
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> ask.launch(Manifest.permission.POST_NOTIFICATIONS)
            else -> message("اسمح بالإشعارات من إعدادات الهاتف أولاً")
        }
    }
}

/** يظهر فوق الجرعات إذا كان عند المراجع علاج والتذكير متوقف. */
@Composable
fun ReminderOffer() {
    val switch = rememberReminderSwitch()
    NoteBox("نذكّرك بكل جرعة في وقتها، حتى لو كان التطبيق مغلقاً.", icon = AppIcons.Bell, action = "شغّل التذكير", onAction = { switch(true) })
}

@Composable
fun RemindersRow(on: Boolean) {
    val switch = rememberReminderSwitch()
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 58.dp)
            .toggleable(value = on, role = Role.Switch, onValueChange = switch)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconTile(AppIcons.Bell, size = 34.dp)
        Column(Modifier.weight(1f)) {
            Text("تذكير المواعيد والعلاج", style = AppType.body)
            Text("قبل الموعد بيوم وبساعتين، وعند وقت كل جرعة", style = AppType.caption, color = colors.muted)
        }
        AppSwitch(on)
    }
    if (on) {
        ExactTimeHint()
        if (stopsClosedApps) AutostartHint()
    }
}

/** بلا إذن المنبهات يؤخر أندرويد التذكير قليلاً ليوفر البطارية. */
@Composable
private fun ExactTimeHint() {
    val reminders = LocalApp.current.reminders
    val context = LocalContext.current
    var exact by remember { mutableStateOf(reminders.exact) }
    // قد يمنح المستخدم الإذن من الإعدادات ثم يرجع
    LifecycleResumeEffect(Unit) {
        exact = reminders.exact
        onPauseOrDispose { }
    }
    if (exact || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
    SettingsHint("قد يتأخر التذكير نحو 10 دقائق. ليصل في وقته تماماً، اسمح للتطبيق بالمنبهات.", "السماح بالمنبهات") {
        openSettings(context, Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
    }
}

/** هواتف شاومي وريدمي توقف التطبيقات المغلقة، فلا يصل التذكير إلا بإذن التشغيل التلقائي. */
private val stopsClosedApps = Build.MANUFACTURER.equals("xiaomi", ignoreCase = true)

@Composable
private fun AutostartHint() {
    val context = LocalContext.current
    SettingsHint("حتى يصل التذكير والتطبيق مغلق، فعّل «التشغيل التلقائي» (Autostart) من إعدادات التطبيق.", "افتح إعدادات التطبيق") {
        openSettings(context, Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
    }
}

@Composable
private fun SettingsHint(text: String, action: String, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 8.dp)) {
        Text(text, style = AppType.caption, color = colors.muted)
        LinkButton(action, onClick)
    }
}

private fun openSettings(context: Context, page: String) {
    try {
        context.startActivity(Intent(page, Uri.fromParts("package", context.packageName, null)))
    } catch (_: ActivityNotFoundException) {
        // هاتف بلا هذه الصفحة، ويبقى النص يشرح المطلوب
    }
}
