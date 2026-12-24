package iq.pharmacy.app.core

import java.util.Locale
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.serialization.Serializable

/** نقطة على الخريطة كما قرأها الـGPS. */
@Serializable
data class GeoPoint(val lat: Double, val lon: Double) {
    /** بأرقام إنجليزية دائماً، لأن تطبيقات الخرائط تقرأها. */
    val text: String get() = String.format(Locale.US, "%.5f,%.5f", lat, lon)

    /** المسافة المستقيمة، لا مسافة الطريق. */
    fun kmTo(other: GeoPoint): Double {
        val dLat = Math.toRadians(other.lat - lat)
        val dLon = Math.toRadians(other.lon - lon)
        val a = sin(dLat / 2).pow(2) + cos(Math.toRadians(lat)) * cos(Math.toRadians(other.lat)) * sin(dLon / 2).pow(2)
        return 2 * EARTH_KM * asin(sqrt(a))
    }

    companion object {
        private const val EARTH_KM = 6_371.0

        fun parse(text: String): GeoPoint? {
            val (lat, lon) = text.split(",").mapNotNull { it.trim().toDoubleOrNull() }.takeIf { it.size == 2 } ?: return null
            return GeoPoint(lat, lon).takeIf { lat in -90.0..90.0 && lon in -180.0..180.0 }
        }
    }
}

/** المحافظة والمنطقة كما نكتبهما للناس. */
data class PlaceName(val governorate: String, val area: String)

/** يحوّل نقطة الـGPS إلى محافظة ومنطقة، حتى بلا إنترنت. المراكز تقريبية، وتكفي للتسمية لا للقياس. */
object Places {
    const val HERE = "موقعي الحالي"
    private const val NEAR_AREA_KM = 5.0
    private const val IRAQ_KM = 260.0

    private val centres = mapOf(
        "بغداد" to GeoPoint(33.315, 44.366), "البصرة" to GeoPoint(30.508, 47.780), "نينوى" to GeoPoint(36.345, 43.145),
        "أربيل" to GeoPoint(36.191, 44.009), "السليمانية" to GeoPoint(35.561, 45.430), "دهوك" to GeoPoint(36.862, 43.000),
        "كركوك" to GeoPoint(35.468, 44.392), "النجف" to GeoPoint(32.000, 44.335), "كربلاء" to GeoPoint(32.616, 44.025),
        "بابل" to GeoPoint(32.464, 44.420), "ذي قار" to GeoPoint(31.043, 46.268), "الأنبار" to GeoPoint(33.426, 43.299),
        "ديالى" to GeoPoint(33.750, 44.640), "صلاح الدين" to GeoPoint(34.607, 43.678), "واسط" to GeoPoint(32.513, 45.818),
        "ميسان" to GeoPoint(31.836, 47.144), "المثنى" to GeoPoint(31.319, 45.281), "القادسية" to GeoPoint(31.993, 44.926),
        "حلبجة" to GeoPoint(35.178, 45.986),
    )

    private val baghdad = mapOf(
        "الكرادة" to GeoPoint(33.300, 44.425), "المنصور" to GeoPoint(33.312, 44.343), "زيونة" to GeoPoint(33.328, 44.456),
        "الجادرية" to GeoPoint(33.276, 44.386), "الأعظمية" to GeoPoint(33.368, 44.372), "الكاظمية" to GeoPoint(33.380, 44.340),
        "الحارثية" to GeoPoint(33.313, 44.362), "مدينة الصدر" to GeoPoint(33.389, 44.459), "الدورة" to GeoPoint(33.250, 44.390),
        "حي الجامعة" to GeoPoint(33.327, 44.315), "الشعب" to GeoPoint(33.406, 44.413), "البياع" to GeoPoint(33.272, 44.340),
        "العامرية" to GeoPoint(33.300, 44.285), "بغداد الجديدة" to GeoPoint(33.299, 44.483),
    )

    /** أسماء تكتبها خدمة الخرائط بدل اسم المحافظة الرسمي. */
    private val otherNames = mapOf("الموصل" to "نينوى", "الديوانية" to "القادسية", "الناصرية" to "ذي قار", "البصره" to "البصرة")

    /** مركز تقريبي لمقدم خدمة مثال، لحساب بعده فقط. لا نعرضه على الخريطة كأنه عنوان. */
    fun centreOf(governorate: String, area: String): GeoPoint? = if (governorate == "بغداد") baghdad[area] ?: centres[governorate] else centres[governorate]

    /**
     * [region] و[district] ما قالته خدمة الخرائط في الهاتف، وقد يكونان فارغين.
     * يعيد null إذا كانت النقطة خارج العراق.
     */
    fun nameOf(point: GeoPoint, region: String = "", district: String = ""): PlaceName? {
        val nearest = centres.minBy { it.value.kmTo(point) }
        if (nearest.value.kmTo(point) > IRAQ_KM) return null
        val governorate = known(region) ?: nearest.key
        val area = district.trim().ifEmpty {
            baghdad.minBy { it.value.kmTo(point) }.takeIf { governorate == "بغداد" && it.value.kmTo(point) <= NEAR_AREA_KM }?.key ?: HERE
        }
        return PlaceName(governorate, area)
    }

    private fun known(region: String): String? {
        if (region.isBlank()) return null
        val clean = ArabicSearch.normalize(region)
        fun has(name: String) = ArabicSearch.normalize(name) in clean
        return centres.keys.firstOrNull(::has) ?: otherNames.entries.firstOrNull { has(it.key) }?.value
    }
}
