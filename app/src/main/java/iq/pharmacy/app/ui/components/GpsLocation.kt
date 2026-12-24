package iq.pharmacy.app.ui.components

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import iq.pharmacy.app.core.Fmt
import iq.pharmacy.app.core.GeoPoint
import iq.pharmacy.app.core.PlaceName
import iq.pharmacy.app.core.ProviderType
import iq.pharmacy.app.data.FoundPlace
import iq.pharmacy.app.data.LocationReader
import iq.pharmacy.app.ui.icons.AppIcons
import iq.pharmacy.app.ui.navigation.LocalApp
import iq.pharmacy.app.ui.theme.AppType
import iq.pharmacy.app.ui.theme.colors

private enum class Gps { IDLE, SEARCHING, DENIED, OFF, FAILED, OUTSIDE }

/** زر واحد يطلب الإذن ويشغّل الـGPS ويعيد المكان، ويشرح ما يمنعه إذا لم ينجح. */
@Composable
fun GpsButton(
    text: String,
    modifier: Modifier = Modifier,
    primary: Boolean = true,
    /** تكفي 100 متر لمعرفة المنطقة، أما باب الصيدلية فيحتاج دقة أعلى. */
    goodMetres: Float = 100f,
    onFound: (FoundPlace, PlaceName) -> Unit,
) {
    val context = LocalContext.current
    val reader = LocalApp.current.location
    val found by rememberUpdatedState(onFound)
    var status by remember { mutableStateOf(Gps.IDLE) }
    var search by remember { mutableIntStateOf(0) }

    fun start() {
        if (reader.turnedOn()) {
            status = Gps.SEARCHING
            search++
        } else {
            status = Gps.OFF
        }
    }
    val askPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (reader.allowed()) start() else status = Gps.DENIED
    }
    LaunchedEffect(search) {
        if (search == 0) return@LaunchedEffect
        val place = reader.find(goodMetres)
        val name = place?.name
        status = when {
            place == null -> Gps.FAILED
            name == null -> Gps.OUTSIDE
            else -> Gps.IDLE
        }
        if (place != null && name != null) found(place, name)
    }

    val label = if (status == Gps.SEARCHING) "نبحث عن موقعك…" else text
    val press = { if (reader.allowed()) start() else askPermission.launch(LocationReader.PERMISSIONS) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (primary) {
            PrimaryButton(label, press, Modifier.fillMaxWidth(), enabled = status != Gps.SEARCHING, icon = AppIcons.Pin)
        } else {
            SecondaryButton(label, press, Modifier.fillMaxWidth(), enabled = status != Gps.SEARCHING, icon = AppIcons.Pin)
        }
        when (status) {
            Gps.IDLE, Gps.SEARCHING -> Unit
            Gps.DENIED -> NoteBox(
                "لم تسمح بالموقع. اسمح به من إعدادات التطبيق ثم اضغط الزر.", tone = Tone.WARN,
                action = "افتح إعدادات التطبيق", onAction = { context.openAppSettings(Settings.ACTION_APPLICATION_DETAILS_SETTINGS) },
            )
            Gps.OFF -> NoteBox(
                "الموقع مغلق في هاتفك. شغّله ثم اضغط الزر.", tone = Tone.WARN,
                action = "شغّل الموقع", onAction = { context.open(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) },
            )
            Gps.FAILED -> NoteBox("لم تصل إشارة الـGPS. اقترب من نافذة أو مكان مفتوح ثم اضغط الزر.", tone = Tone.WARN)
            Gps.OUTSIDE -> NoteBox("الموقع الذي وصل خارج العراق. اختر المحافظة والمنطقة بيدك.", tone = Tone.WARN)
        }
    }
}

/** عنوان عيادة أو صيدلية كما يراه المراجع، ويراه صاحبها في حسابه. */
@Composable
fun PlaceCard(
    title: String,
    name: String,
    governorate: String,
    area: String,
    landmark: String,
    point: GeoPoint?,
    distanceKm: Double? = null,
    actions: @Composable () -> Unit = {},
) {
    AppCard {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            IconTile(AppIcons.Pin)
            TwoLines(title, listOf(governorate, area, Fmt.distance(distanceKm)).filter { it.isNotBlank() }.joinToString(" · "), Modifier.weight(1f))
        }
        if (landmark.isNotBlank()) Text(landmark, style = AppType.body)
        if (point != null) MapButton(point, name)
        actions()
    }
}

@Composable
fun MapButton(point: GeoPoint, name: String, text: String = "افتح في الخرائط") {
    val context = LocalContext.current
    val message = LocalMessage.current
    SecondaryButton(
        text, { if (!context.openMap(point, name)) message("لا يوجد تطبيق خرائط في هذا الجهاز") },
        Modifier.fillMaxWidth(), icon = AppIcons.Pin,
    )
}

/** موقع مقدم الخدمة: نقطة الـGPS، ثم المحافظة والمنطقة، ثم أقرب نقطة دالة. */
fun LazyListScope.placeFields(
    type: ProviderType,
    governorate: String,
    area: String,
    landmark: String,
    point: GeoPoint?,
    metres: Int,
    onFound: (FoundPlace, PlaceName) -> Unit,
    onPickArea: () -> Unit,
    onLandmark: (String) -> Unit,
) {
    item {
        AppCard {
            if (point == null) {
                TwoLines("موقع ${type.place} على الخريطة", "اضغط الزر وأنت داخل ${type.place}، ليصل إليك المراجعون.")
                GpsButton("حدد الموقع بالـGPS", goodMetres = DOOR_METRES, onFound = onFound)
            } else {
                TwoLines("حُدد موقع ${type.place}", if (metres > 0) "الدقة نحو ${Fmt.metres(metres)}" else "")
                if (metres > POOR_METRES) {
                    NoteBox("الدقة ضعيفة. اقترب من الباب أو من نافذة ثم أعد التحديد.", icon = AppIcons.Alert, tone = Tone.WARN)
                }
                MapButton(point, "موقع ${type.place}", "تأكد منه في الخرائط")
                GpsButton("أعد التحديد من مكاني الآن", primary = false, goodMetres = DOOR_METRES, onFound = onFound)
            }
        }
    }
    item { PickerField("المحافظة والمنطقة", "$governorate · $area", onPickArea) }
    item {
        AppTextField(landmark, onLandmark, "أقرب نقطة دالة (اختياري)", placeholder = "مثال: مقابل جامع البنية، الطابق الثاني")
    }
}

private const val DOOR_METRES = 15f
private const val POOR_METRES = 60

/** «موقع الصيدلية»، «موقع العيادة». */
val ProviderType.place: String
    get() = when (this) {
        ProviderType.DOCTOR -> "العيادة"
        ProviderType.PHARMACY -> "الصيدلية"
        ProviderType.LAB -> "المختبر"
        ProviderType.RADIOLOGY -> "المركز"
        ProviderType.HOSPITAL -> "المستشفى"
    }

fun Context.openAppSettings(page: String) = open(Intent(page, Uri.fromParts("package", packageName, null)))

/** يفتح النقطة في خرائط الهاتف، أو في المتصفح إذا لم يوجد تطبيق خرائط. */
private fun Context.openMap(point: GeoPoint, name: String): Boolean =
    open(Intent(Intent.ACTION_VIEW, Uri.parse("geo:${point.text}?q=${point.text}(${Uri.encode(name)})"))) ||
        open(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/maps/search/?api=1&query=${point.text}")))

private fun Context.open(intent: Intent): Boolean = try {
    startActivity(intent)
    true
} catch (_: ActivityNotFoundException) {
    false
}
