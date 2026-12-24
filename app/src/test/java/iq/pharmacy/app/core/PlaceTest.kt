package iq.pharmacy.app.core

import java.time.Clock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** من نقطة الـGPS إلى محافظة ومنطقة ومسافة. */
class PlaceTest {
    private val karrada = GeoPoint(33.3005, 44.4245)
    private val store = AppStore(AppState(), Clock.systemUTC())
    private val state get() = store.state.value

    @Test
    fun `a point becomes a governorate and an area without internet`() {
        assertEquals(PlaceName("بغداد", "الكرادة"), Places.nameOf(karrada))
        assertEquals(PlaceName("البصرة", Places.HERE), Places.nameOf(GeoPoint(30.51, 47.80)))
        assertEquals("نينوى", Places.nameOf(GeoPoint(36.34, 43.13))!!.governorate)
        assertNull(Places.nameOf(GeoPoint(37.42, -122.08)))
    }

    @Test
    fun `the phone's own map names win over the nearest centre`() {
        // الفلوجة أقرب إلى مركز بغداد، لكنها في الأنبار
        val falluja = GeoPoint(33.35, 43.78)
        assertEquals(PlaceName("الأنبار", "الفلوجة"), Places.nameOf(falluja, "محافظة الانبار", "الفلوجة"))
        assertEquals("القادسية", Places.nameOf(GeoPoint(31.99, 44.92), "محافظة الديوانية")!!.governorate)
    }

    @Test
    fun `coordinates are written the way maps read them`() {
        assertEquals("33.30050,44.42450", karrada.text)
        assertEquals(karrada, GeoPoint.parse(karrada.text))
        assertNull(GeoPoint.parse(""))
        assertNull(GeoPoint.parse("95,44"))
    }

    @Test
    fun `distance is measured from the patient to the place`() {
        store.activateProvider(
            ProviderAccount(
                type = ProviderType.PHARMACY, ownerName = "سامر", facilityName = "صيدلية بيتي", governorate = "بغداد",
                area = "الكرادة", phone = "07701234567", freeFromDay = 0,
            ),
        )
        val id = accountIdFor(ProviderType.PHARMACY)
        assertNull(state.provider(id)!!.distanceKm)
        store.setPlace("بغداد", "المنصور", " قرب الساحة ", GeoPoint(33.312, 44.343))
        store.setGpsLocation(karrada, PlaceName("بغداد", "الكرادة"))
        val shop = state.provider(id)!!
        assertEquals("قرب الساحة", shop.landmark)
        assertEquals(7.7, shop.distanceKm!!, 0.2)
        assertTrue(state.provider("ph-shifa")!!.distanceKm!! < 0.5)

        // الاختيار اليدوي يوقف التحديد التلقائي
        store.setLocation("النجف", "الكوفة")
        assertFalse(state.autoLocation)
        assertNull(state.point)
    }
}
