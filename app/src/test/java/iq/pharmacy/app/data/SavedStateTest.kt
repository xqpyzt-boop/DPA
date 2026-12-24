package iq.pharmacy.app.data

import iq.pharmacy.app.core.AppState
import iq.pharmacy.app.core.AppStore
import iq.pharmacy.app.core.BookingStatus
import iq.pharmacy.app.core.ProviderAccount
import iq.pharmacy.app.core.ProviderType
import iq.pharmacy.app.core.noticesFor
import iq.pharmacy.app.core.provider
import java.time.Clock
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** من يحدّث التطبيق يجب أن يجد بياناته كما تركها. */
class SavedStateTest {
    private val json = Json { ignoreUnknownKeys = true }

    /** ملف كما حفظته أول نسخة تجريبية: حساب واحد بلا معرّف، ولا مراجعات ولا علاج ولا كميات. */
    private val firstTrial = """
        {"mode":"PROVIDER",
         "profile":{"name":"أحمد كريم","phone":"07701234567","addresses":[{"id":"a","title":"البيت","governorate":"بغداد","area":"الكرادة","details":"دار 5"}]},
         "providerAccount":{"type":"PHARMACY","ownerName":"سامر علي","facilityName":"صيدلية بيتي","governorate":"بغداد","area":"الكرادة",
           "phone":"07701234567","freeFromDay":20810,"stock":[{"medicineId":"paracetamol","price":1750}]},
         "orders":[{"id":"o","number":10483,"pharmacyId":"me","pharmacyName":"صيدلية بيتي","customerName":"أحمد كريم","byMe":true,
           "lines":[{"medicineId":"paracetamol","name":"باراسيتامول 500 ملغم","price":1750,"quantity":2}],"delivery":false,"deliveryFee":2000,"address":"","day":20811}],
         "bookings":[{"id":"b","providerId":"dr-ali","providerName":"د. علي حسن","providerType":"DOCTOR","detail":"طب الأطفال","area":"المنصور",
           "price":25000,"patientName":"أحمد كريم","byMe":true,"day":20812,"minute":990,"code":"4821","status":"CONFIRMED"}],
         "notices":[{"id":"n","title":"طلب جديد","body":"طلب رقم 10483","millis":1,"forProvider":true}],
         "nextOrderNumber":10484}
    """.trimIndent()

    @Test
    fun `data saved by the first trial opens in this version`() {
        val state = json.decodeFromString(AppState.serializer(), firstTrial)
        assertEquals("أحمد كريم", state.profile!!.name)
        assertEquals(BookingStatus.CONFIRMED, state.bookings.single().status)
        assertEquals(1, state.noticesFor(provider = true).size)
        val shop = state.provider(state.providerAccount!!.id)!!
        assertNull(shop.stock.single().quantity)
        assertTrue(state.isMine(state.orders.single().pharmacyId))

        // الحساب القديم يعمل مع القواعد الجديدة، ويبقى عند إضافة عيادة
        val store = AppStore(state, Clock.systemUTC())
        store.advanceOrder("o")
        store.activateProvider(ProviderAccount(type = ProviderType.DOCTOR, ownerName = "سامر علي", governorate = "بغداد", area = "الكرادة", phone = "07701234567", freeFromDay = 0))
        assertEquals(listOf("د. سامر علي", "صيدلية بيتي"), store.state.value.accounts.map { it.displayName })
    }

    @Test
    fun `everything saved now is read back unchanged`() {
        val store = AppStore(AppState(), Clock.systemUTC())
        store.registerPatient("أحمد كريم", phone = "07701234567")
        store.activateProvider(ProviderAccount(type = ProviderType.DOCTOR, ownerName = "سامر علي", governorate = "بغداد", area = "الكرادة", phone = "07701234567", freeFromDay = 0))
        store.activateProvider(ProviderAccount(type = ProviderType.PHARMACY, ownerName = "سامر علي", facilityName = "صيدلية بيتي", governorate = "بغداد", area = "الكرادة", phone = "07701234567", freeFromDay = 0))
        val state = store.state.value
        assertTrue(state.visits.isNotEmpty() && state.scripts.isNotEmpty() && state.treatments.isNotEmpty())
        val text = json.encodeToString(AppState.serializer(), state)
        assertEquals(state, json.decodeFromString(AppState.serializer(), text))
    }
}
