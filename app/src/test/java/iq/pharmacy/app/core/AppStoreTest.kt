package iq.pharmacy.app.core

import java.time.Clock
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppStoreTest {
    /** ساعة تتحرك في الاختبار فقط. */
    private class TestClock(var time: LocalDateTime) : Clock() {
        override fun getZone(): ZoneId = ZoneOffset.UTC
        override fun withZone(zone: ZoneId): Clock = this
        override fun instant(): Instant = time.toInstant(ZoneOffset.UTC)
    }

    private val clock = TestClock(LocalDateTime.of(2026, 12, 24, 10, 0))
    private val store = AppStore(AppState(), clock, Random(7))
    private val state get() = store.state.value
    private val today get() = store.now().day

    private fun doctor() = ProviderAccount(
        type = ProviderType.DOCTOR, ownerName = "سامر علي", specialty = "باطنية", governorate = "بغداد",
        area = "الكرادة", phone = "07701234567", freeFromDay = 0,
    )

    private fun pharmacy() = doctor().copy(type = ProviderType.PHARMACY, facilityName = "صيدلية بيتي")

    private val clinicId = accountIdFor(ProviderType.DOCTOR)
    private val shopId = accountIdFor(ProviderType.PHARMACY)

    private fun bookAtMyClinic(day: Long = today): Booking {
        val slot = BookingRules.freeSlots(state.provider(clinicId)!!.schedule, day, store.now(), state.takenSlots(clinicId, day)).first()
        val id = store.book(clinicId, null, day, slot, "أحمد")!!
        return booking(id)
    }

    private fun booking(id: String) = state.bookings.first { it.id == id }

    @Test
    fun `the whole visit works on one phone`() {
        store.registerPatient("أحمد كريم", phone = "07701234567")
        store.activateProvider(doctor())
        assertEquals("د. سامر علي", state.provider(clinicId)!!.name)

        store.openPatientSide()
        val visit = bookAtMyClinic()
        assertEquals(BookingStatus.NEEDS_PROVIDER, visit.status)
        assertEquals(1, state.unreadNotices(forProvider = true))

        store.acceptBooking(visit.id)
        assertEquals(BookingStatus.CONFIRMED, booking(visit.id).status)
        assertEquals(1, state.unreadNotices(forProvider = false))

        val usedBefore = state.usedUnits()
        assertTrue(store.enterAttendanceCode(visit.code) is AttendanceCheck.Accepted)
        assertEquals(BookingStatus.ATTENDED, booking(visit.id).status)
        assertEquals(usedBefore + 1, state.usedUnits())
        assertEquals(AttendanceCheck.AlreadyUsed, store.enterAttendanceCode(visit.code))

        store.rateBooking(visit.id, 4)
        assertEquals(4.0, state.provider(clinicId)!!.rating, 0.001)

        store.planNextSession(visit.id, 6, today + 7, 16 * 60)
        val next = state.bookings.last()
        assertEquals(2, next.session)
        assertEquals(6, next.sessionsTotal)
        assertEquals(6, booking(visit.id).sessionsTotal)
        assertEquals(BookingStatus.NEEDS_PATIENT, next.status)
        assertNotEquals(visit.code, next.code)
        store.confirmSession(next.id)
        assertEquals(BookingStatus.CONFIRMED, booking(next.id).status)
    }

    @Test
    fun `the code works on the day of the visit only`() {
        store.registerPatient("أحمد")
        store.activateProvider(doctor())
        val visit = bookAtMyClinic(day = today + 2)
        store.acceptBooking(visit.id)
        assertEquals(AttendanceCheck.WrongDay(today + 2), store.enterAttendanceCode(visit.code))
        assertEquals(AttendanceCheck.Unknown, store.enterAttendanceCode("0000"))
        clock.time = clock.time.plusDays(2)
        assertTrue(store.enterAttendanceCode(visit.code) is AttendanceCheck.Accepted)
    }

    @Test
    fun `denying a real visit is recorded as a dispute once`() {
        store.registerPatient("أحمد")
        store.activateProvider(doctor())
        val visit = bookAtMyClinic()
        store.acceptBooking(visit.id)
        store.markNoShow(visit.id)
        assertTrue(BookingRules.shouldAskAttendance(booking(visit.id), today))
        store.answerAttendance(visit.id, attended = true)
        assertEquals(BookingStatus.DISPUTED, booking(visit.id).status)
        assertEquals(1, state.providerAccount!!.disputes)
        store.answerAttendance(visit.id, attended = true)
        assertEquals(1, state.providerAccount!!.disputes)
    }

    @Test
    fun `a clinic that ignores the code is asked about too`() {
        store.registerPatient("أحمد")
        store.activateProvider(doctor())
        val visit = bookAtMyClinic()
        store.acceptBooking(visit.id)
        assertFalse(BookingRules.shouldAskAttendance(booking(visit.id), today))
        clock.time = clock.time.plusDays(1)
        assertTrue(BookingRules.shouldAskAttendance(booking(visit.id), today))
        store.answerAttendance(visit.id, attended = false)
        assertEquals(BookingStatus.NO_SHOW, booking(visit.id).status)
        assertFalse(BookingRules.shouldAskAttendance(booking(visit.id), today))
        assertEquals(0, state.providerAccount!!.disputes)
    }

    @Test
    fun `one patient rates the same doctor once`() {
        store.registerPatient("أحمد")
        val done = state.bookings.first { it.status == BookingStatus.ATTENDED }
        val before = state.provider(done.providerId)!!
        store.rateBooking(done.id, 5)
        store.rateBooking(done.id, 1)
        assertEquals(5, booking(done.id).stars)
        assertEquals(before.ratingCount + 1, state.provider(done.providerId)!!.ratingCount)

        val day = BookingRules.bookableDays(before.schedule, store.now()).first()
        val slot = BookingRules.freeSlots(before.schedule, day, store.now(), state.takenSlots(before.id, day)).first()
        val second = store.book(before.id, null, day, slot, "أحمد")!!
        store.tryAttendance(second)
        assertFalse(BookingRules.canRate(booking(second), state.bookings))
    }

    @Test
    fun `a taken time cannot be booked twice`() {
        store.registerPatient("أحمد")
        store.activateProvider(doctor())
        val visit = bookAtMyClinic()
        assertNull(store.book(clinicId, null, visit.day, visit.minute, "أحمد"))
        store.cancelBooking(visit.id)
        assertNotNull(store.book(clinicId, null, visit.day, visit.minute, "أحمد"))
    }

    @Test
    fun `the cart belongs to one pharmacy`() {
        store.registerPatient("أحمد")
        assertTrue(store.addToCart("ph-shifa", "paracetamol"))
        assertTrue(store.addToCart("ph-shifa", "paracetamol"))
        assertFalse(store.addToCart("ph-noor", "ors"))
        assertEquals(2, state.cart.count)
        assertTrue(store.addToCart("ph-noor", "ors", replace = true))
        assertEquals("ph-noor", state.cart.pharmacyId)
        store.setQuantity("ors", 0)
        assertNull(state.cart.pharmacyId)
    }

    @Test
    fun `an order is priced delivered and rated`() {
        store.registerPatient("أحمد")
        val price = state.pricesOf("paracetamol", today).first()
        store.addToCart(price.pharmacy.id, "paracetamol")
        store.setQuantity("paracetamol", 3)
        val id = store.placeOrder(delivery = true, address = "بغداد", note = "", prescriptionImage = null)!!
        fun order() = state.orders.first { it.id == id }
        assertEquals(price.price * 3 + price.pharmacy.deliveryFee, order().total)
        assertTrue(state.cart.lines.isEmpty())
        store.rateOrder(id, 5)
        assertEquals(0, order().stars)
        repeat(4) { store.advanceOrder(id) }
        assertEquals(OrderStatus.DELIVERED, order().status)
        store.advanceOrder(id)
        assertEquals(OrderStatus.DELIVERED, order().status)
        store.rateOrder(id, 5)
        assertEquals(5, order().stars)
        assertTrue(store.reorder(id))
        assertEquals(3, state.cart.count)
    }

    @Test
    fun `comparing prices is worth it`() {
        DemoCatalog.medicines.forEach { medicine ->
            val prices = state.pricesOf(medicine.id, today).map { it.price }
            assertTrue(medicine.id, prices.size >= 2)
            assertEquals(medicine.id, prices.size, prices.distinct().size)
            assertEquals(medicine.id, prices.sorted(), prices)
            assertTrue(medicine.id, prices.all { it > 0 && it % 250 == 0 })
        }
    }

    @Test
    fun `every pharmacy quotes its own price`() {
        store.registerPatient("أحمد")
        repeat(20) {
            val id = store.sendPrescription("photo.jpg", "")
            val quotes = state.prescriptions.first { it.id == id }.quotes
            assertEquals(3, quotes.size)
            assertEquals(3, quotes.distinctBy { it.total }.size)
        }
    }

    @Test
    fun `antibiotics need a prescription`() {
        store.registerPatient("أحمد")
        store.addToCart("ph-shifa", "paracetamol")
        assertFalse(state.cartNeedsPrescription())
        store.addToCart("ph-shifa", "amoxicillin")
        assertTrue(state.cartNeedsPrescription())
    }

    @Test
    fun `my pharmacy sells what it adds and quotes prescriptions`() {
        store.registerPatient("أحمد")
        store.activateProvider(pharmacy())
        store.addCustomMedicine("مرهم حروق", "30 غم", 4_000, needsPrescription = false)
        val medicine = state.medicines().last()
        assertEquals("مرهم حروق", medicine.nameAr)
        assertEquals(4_000, state.pricesOf(medicine.id, today).single().price)

        store.openPatientSide()
        val request = store.sendPrescription("photo.jpg", "بدون بدائل")
        store.quotePrescription(request, 21_000, "متوفر الآن")
        val used = state.usedUnits()
        val order = store.chooseQuote(request, shopId, delivery = false, address = "")!!
        assertEquals(21_000, state.orders.first { it.id == order }.total)
        assertEquals(used, state.usedUnits())
        store.advanceOrder(order)
        assertEquals(used + 1, state.usedUnits())
        assertNull(store.chooseQuote(request, shopId, delivery = false, address = ""))
    }

    @Test
    fun `rejected orders do not use the pharmacy balance`() {
        store.registerPatient("أحمد")
        store.activateProvider(pharmacy())
        val used = state.usedUnits()
        store.addToCart(shopId, "ibuprofen")
        val id = store.placeOrder(delivery = false, address = "", note = "", prescriptionImage = null)!!
        store.rejectOrder(id, "نفد من عندنا")
        assertEquals(OrderStatus.REJECTED, state.orders.first { it.id == id }.status)
        assertEquals(used, state.usedUnits())
    }

    @Test
    fun `samples disappear in one tap and deleting the account leaves nothing`() {
        store.registerPatient("أحمد")
        store.setAppearance(Appearance.DARK)
        assertTrue(state.hasSamples)
        // الأقرب موعداً يظهر أولاً، والجلسة التي تنتظر التأكيد تظهر بعده ولا تحجبه
        assertEquals("4821", state.nextBooking(today)!!.code)
        val session = state.sessionsToConfirm(today).single()
        assertEquals("6072", session.code)
        store.confirmSession(session.id)
        assertTrue(state.sessionsToConfirm(today).isEmpty())
        store.clearSamples()
        assertFalse(state.hasSamples)
        assertNull(state.nextBooking(today))
        store.deleteEverything()
        assertEquals(AppState(appearance = Appearance.DARK), state)
    }

    @Test
    fun `five disputes hide the clinic from search`() {
        store.registerPatient("أحمد")
        store.activateProvider(doctor())
        repeat(5) {
            assertNotNull(state.provider(clinicId))
            val visit = bookAtMyClinic()
            store.acceptBooking(visit.id)
            store.markNoShow(visit.id)
            store.answerAttendance(visit.id, attended = true)
        }
        assertEquals(5, state.providerAccount!!.disputes)
        assertNull(state.provider(clinicId))
    }

    private fun reminders(days: Long = 30) =
        ReminderPlan.between(state, store.now().millis, store.now().millis + days * 24 * 60 * 60_000L, ZoneOffset.UTC)

    @Test
    fun `reminders are planned for confirmed visits only`() {
        store.registerPatient("أحمد")
        store.stopTreatment("s-treatment")
        assertNull(ReminderPlan.next(state, store.now(), ZoneOffset.UTC))
        store.setReminders(true)
        // المثال المؤكد موعده اليوم 11:00 ص، فلم يبق إلا ما بعد وقته
        assertNull(ReminderPlan.next(state, store.now(), ZoneOffset.UTC))
        store.confirmSession("s-session")
        val visit = booking("s-session")
        val first = ReminderPlan.next(state, store.now(), ZoneOffset.UTC)!!
        assertEquals(LocalDateTime.of(2026, 12, 25, 16, 30).toInstant(ZoneOffset.UTC).toEpochMilli(), first.atMillis)
        assertEquals(today + 2, visit.day)
        assertEquals(2, reminders().count { it.key == first.key })
    }

    @Test
    fun `a reminder checks the booking again when it arrives`() {
        store.registerPatient("أحمد")
        store.stopTreatment("s-treatment")
        store.setReminders(true)
        store.confirmSession("s-session")
        val visit = booking("s-session")
        val reminder = ReminderPlan.next(state, store.now(), ZoneOffset.UTC)!!
        fun textAt(day: Long, minute: Int) = ReminderPlan.text(state, reminder, Moment(day, minute, 0))

        assertEquals("موعدك غداً الساعة 4:30 م", textAt(visit.day - 1, visit.minute)!!.title)
        assertEquals("موعدك اليوم الساعة 4:30 م", textAt(visit.day, visit.minute - 30)!!.title)
        assertEquals("د. زينب كريم · الكرادة", textAt(visit.day, 0)!!.text)
        // وصل متأخراً لأن الهاتف كان مطفأً
        assertNull(textAt(visit.day, visit.minute))

        store.setReminders(false)
        assertNull(textAt(visit.day, 0))
        store.setReminders(true)
        store.moveBooking(visit.id, visit.day + 1, visit.minute)
        assertNull(textAt(visit.day, 0))
        store.cancelBooking(visit.id)
        assertNull(ReminderPlan.next(state, store.now(), ZoneOffset.UTC))
    }

    @Test
    fun `passwords are stored as a fingerprint`() {
        val stored = Passwords.hash("Baghdad2026")
        assertFalse("Baghdad2026" in stored)
        assertTrue(Passwords.matches("Baghdad2026", stored))
        assertFalse(Passwords.matches("baghdad2026", stored))
        assertFalse(Passwords.matches("Baghdad2026", ""))
        assertNotEquals(stored, Passwords.hash("Baghdad2026"))
    }

    @Test
    fun `offers expire`() {
        assertTrue(state.offers(today).all { it.endsOnDay >= today })
        store.activateProvider(pharmacy())
        store.addOffer("خصم 10%", "أجهزة الضغط", "", today + 3)
        assertEquals(shopId, state.offers(today).first().providerId)
        assertTrue(state.offers(today + 4).none { it.providerId == shopId })
    }
}
