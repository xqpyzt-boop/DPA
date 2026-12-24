package iq.pharmacy.app.core

import java.time.Clock
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** من تشخيص الطبيب، إلى صرف الصيدلية، إلى مواعيد العلاج عند المراجع. */
class CareTest {
    private class TestClock(var time: LocalDateTime) : Clock() {
        override fun getZone(): ZoneId = ZoneOffset.UTC
        override fun withZone(zone: ZoneId): Clock = this
        override fun instant(): Instant = time.toInstant(ZoneOffset.UTC)
    }

    private val clock = TestClock(LocalDateTime.of(2026, 12, 24, 10, 0))
    private val store = AppStore(AppState(), clock, Random(7))
    private val state get() = store.state.value
    private val today get() = store.now().day

    private val clinicId = accountIdFor(ProviderType.DOCTOR)
    private val shopId = accountIdFor(ProviderType.PHARMACY)

    private val doctor = ProviderAccount(
        type = ProviderType.DOCTOR, ownerName = "سامر علي", specialty = "باطنية", governorate = "بغداد",
        area = "الكرادة", phone = "07701234567", freeFromDay = 0,
    )
    private val pharmacy = doctor.copy(type = ProviderType.PHARMACY, facilityName = "صيدلية بيتي")

    private fun medicine(id: String, vararg times: Int, days: Int = 5) = PrescribedMedicine(
        id = "", medicineId = id, name = state.medicine(id)!!.nameAr, dose = "حبة واحدة", times = times.toList(), days = days,
    )

    /** مراجع وعيادة وصيدلية على هاتف واحد، والمراجع حضر موعده. */
    private fun attendedBooking(): String {
        store.registerPatient("أحمد كريم", phone = "07701234567")
        store.stopTreatment("s-treatment")
        store.setAllergies("الأسبرين")
        store.activateProvider(pharmacy)
        store.activateProvider(doctor)
        val slot = BookingRules.freeSlots(state.provider(clinicId)!!.schedule, today, store.now(), state.takenSlots(clinicId, today)).first()
        val id = store.book(clinicId, null, today, slot, "أحمد كريم")!!
        store.acceptBooking(id)
        store.enterAttendanceCode(state.bookings.first { it.id == id }.code)
        return id
    }

    /** يكتب الطبيب المراجعة ويرسلها، ويعيد معرّف الوصفة. */
    private fun prescribe(bookingId: String, pharmacyId: String = shopId, vararg medicines: PrescribedMedicine): String {
        store.openAccount(clinicId)
        store.openDraft(bookingId)
        store.editDraft(bookingId) { it.copy(diagnosis = "ارتفاع ضغط الدم", advice = "قلّل الملح", pharmacyId = pharmacyId) }
        medicines.forEach { store.putMedicine(bookingId, it) }
        val visitId = store.finishVisit(bookingId)!!
        return state.scriptsOf(visitId).single().id
    }

    private fun script(id: String) = state.scripts.first { it.id == id }

    @Test
    fun `the prescription reaches the pharmacy, then the medicines reach the patient`() {
        val bookingId = attendedBooking()
        assertEquals("الأسبرين", state.bookings.first { it.id == bookingId }.allergies)
        val scriptId = prescribe(bookingId, shopId, medicine("amlodipine", 8 * 60, days = 30), medicine("paracetamol", 20 * 60, 8 * 60))

        assertTrue(state.drafts.isEmpty())
        assertEquals("ارتفاع ضغط الدم", state.visitOf(bookingId)!!.diagnosis)
        assertEquals(shopId, script(scriptId).pharmacyId)
        assertEquals(listOf(8 * 60, 20 * 60), script(scriptId).medicines[1].times)
        // المراجع لا يبدأ علاجه قبل أن يستلمه
        assertTrue(state.dosesOn(today).isEmpty())
        store.openAccount(shopId)
        assertEquals("وصفة طبيب", state.noticesFor(provider = true).first().title)

        val before = state.account(shopId)!!.stock.first { it.medicineId == "paracetamol" }.quantity!!
        val (first, second) = script(scriptId).medicines
        store.dispense(scriptId, listOf(AppStore.Decision(first.id, true, 1, 4_000), AppStore.Decision(second.id, true, 2, 1_500)))
        assertEquals(ScriptStatus.DISPENSED, script(scriptId).status)
        assertEquals(7_000, script(scriptId).total)
        assertEquals(before - 2, state.account(shopId)!!.stock.first { it.medicineId == "paracetamol" }.quantity)
        assertEquals("ردّت الصيدلية على وصفتك", state.notices.first { it.accountId == clinicId }.title)

        // الساعة 10 صباحاً: جرعة الثامنة فاتت اليوم، فتبدأ بجرعة المساء
        assertEquals(listOf(20 * 60), state.dosesOn(today).map { it.minute })
        assertEquals(listOf(8 * 60, 8 * 60, 20 * 60), state.dosesOn(today + 1).map { it.minute })
        // صرف الوصفة مرة ثانية لا يغيّر شيئاً
        store.dispense(scriptId, listOf(AppStore.Decision(first.id, false)))
        assertEquals(7_000, script(scriptId).total)
    }

    @Test
    fun `the pharmacy never receives the diagnosis or the advice`() {
        val bookingId = attendedBooking()
        val received = script(prescribe(bookingId, shopId, medicine("amlodipine", 8 * 60))).toString()
        assertFalse("ارتفاع" in received)
        assertFalse("الملح" in received)
        store.openAccount(shopId)
        assertTrue(state.noticesFor(provider = true).none { "ارتفاع" in it.body || "ارتفاع" in it.title })
    }

    @Test
    fun `the doctor may change the prescription until it is dispensed`() {
        val bookingId = attendedBooking()
        val scriptId = prescribe(bookingId, shopId, medicine("amlodipine", 8 * 60))
        store.openDraft(bookingId)
        assertEquals("قلّل الملح", state.drafts.single().advice)
        store.removeMedicine(bookingId, state.drafts.single().medicines.single().id)
        store.putMedicine(bookingId, medicine("valsartan", 8 * 60))
        store.finishVisit(bookingId)
        // تعديل الوصفة لا يرسل وصفة ثانية
        assertEquals(listOf("valsartan"), script(scriptId).medicines.map { it.medicineId })
        assertEquals(1, state.scriptsOf(state.visitOf(bookingId)!!.id).size)

    }

    /** وصفة من علاجين استلمهما المراجع كاملين. */
    private fun dispensedVisit(): Pair<String, List<PrescribedMedicine>> {
        val bookingId = attendedBooking()
        val scriptId = prescribe(bookingId, shopId, medicine("amlodipine", 8 * 60, days = 30), medicine("paracetamol", 8 * 60, 20 * 60))
        store.dispense(scriptId, script(scriptId).medicines.map { AppStore.Decision(it.id, true, 1, 4_000) })
        store.openAccount(clinicId)
        store.openDraft(bookingId)
        return bookingId to script(scriptId).medicines
    }

    @Test
    fun `the doctor changes a dose the patient already has`() {
        val (bookingId, lines) = dispensedVisit()
        store.setTaken(state.dosesOn(today).first { it.minute == 20 * 60 }, true)
        val draft = state.drafts.single().medicines.first { it.id == lines[0].id }
        store.putMedicine(bookingId, draft.copy(dose = "حبتان", times = listOf(21 * 60), days = 10))
        val visitId = store.finishVisit(bookingId)!!

        // لا وصفة ثانية إلى الصيدلية، وما صُرف يبقى مسجلاً
        val saved = state.scriptsOf(visitId).single()
        assertEquals(ScriptStatus.DISPENSED, saved.status)
        assertEquals("حبتان", saved.medicines.first { it.id == lines[0].id }.dose)
        assertEquals(8_000, saved.total)
        assertTrue("كان: حبة واحدة" in state.visitOf(bookingId)!!.changes.single().text)
        // الجرعة القديمة لا تظهر مع الجديدة، ولا يستطيع المراجع استئنافها
        assertEquals(listOf("حبتان"), state.dosesOn(today + 1).filter { it.treatment.line == lines[0].id }.map { it.treatment.dose })
        store.resumeTreatment(state.treatments.first { it.id == lines[0].id }.id)
        assertEquals(3, state.dosesOn(today + 1).size)
        // العلاج الذي لم يتغير يبقى كما هو بجرعاته المأخوذة
        assertTrue(state.dosesOn(today).first { it.minute == 20 * 60 }.taken)
        assertEquals("غيّر د. سامر علي علاجك", state.notices.first { !it.forProvider }.title)

        // تغيير ثانٍ يوقف الأول أيضاً
        store.openDraft(bookingId)
        store.putMedicine(bookingId, state.drafts.single().medicines.first { it.id == lines[0].id }.copy(dose = "نصف حبة"))
        store.finishVisit(bookingId)
        assertEquals(listOf("نصف حبة"), state.dosesOn(today + 2).filter { it.treatment.line == lines[0].id }.map { it.treatment.dose })
    }

    @Test
    fun `the doctor replaces a medicine, and only the new one goes to the pharmacy`() {
        val (bookingId, lines) = dispensedVisit()
        val new = medicine("valsartan", 9 * 60)
        // من صفحة التعديل نفسها: اسم آخر مكان الأول
        store.putMedicine(bookingId, new.copy(id = lines[0].id))
        val visitId = store.finishVisit(bookingId)!!
        val scripts = state.scriptsOf(visitId)
        val sent = scripts.single { it.status == ScriptStatus.SENT }
        assertEquals(listOf("valsartan"), sent.medicines.map { it.medicineId })
        assertTrue(sent.medicines.single().id != lines[0].id)
        assertTrue(scripts.single { it.status == ScriptStatus.DISPENSED }.medicines.first { it.id == lines[0].id }.stopped)
        assertTrue(state.dosesOn(today + 1).none { it.treatment.name == lines[0].name })
        assertEquals(2, state.dosesOn(today + 1).size)

        store.dispense(sent.id, listOf(AppStore.Decision(sent.medicines.single().id, true)))
        assertEquals(3, state.dosesOn(today + 1).size)
        // فتح المراجعة وحفظها بلا تغيير لا يرسل شيئاً ولا يكتب تغييراً
        val before = state.scripts to state.visitOf(bookingId)
        store.openAccount(clinicId)
        store.openDraft(bookingId)
        store.finishVisit(bookingId)
        assertEquals(before.first.toSet(), state.scripts.toSet())
        assertEquals(before.second, state.visitOf(bookingId))
    }

    @Test
    fun `changing a dose leaves the undispensed rest where it is`() {
        val bookingId = attendedBooking()
        val scriptId = prescribe(bookingId, shopId, medicine("amlodipine", 8 * 60), medicine("vitamind", 14 * 60))
        store.dispense(scriptId, listOf(AppStore.Decision(script(scriptId).medicines[0].id, true)))
        store.openAccount(clinicId)
        store.openDraft(bookingId)
        store.putMedicine(bookingId, state.drafts.single().medicines[0].copy(note = "مع الماء"))
        store.finishVisit(bookingId)
        assertEquals(listOf(Given.YES, Given.NO), script(scriptId).medicines.map { it.given })
        assertEquals("مع الماء", state.treatments.first { it.line == script(scriptId).medicines[0].id }.note)
        assertEquals(1, state.scriptsOf(state.visitOf(bookingId)!!.id).size)
        // أما إذا غيّر الناقص فيُرسل وحده
        store.openDraft(bookingId)
        store.removeMedicine(bookingId, state.drafts.single().medicines[1].id)
        store.putMedicine(bookingId, medicine("vitaminc", 9 * 60))
        store.finishVisit(bookingId)
        assertEquals(1, script(scriptId).medicines.size)
        assertEquals(listOf("vitaminc"), state.scripts.first { it.status == ScriptStatus.SENT && !it.sample }.medicines.map { it.medicineId })
    }

    @Test
    fun `a visit needs a diagnosis, and medicines need a pharmacy`() {
        val bookingId = attendedBooking()
        store.openDraft(bookingId)
        assertNull(store.finishVisit(bookingId))
        store.editDraft(bookingId) { it.copy(diagnosis = "فحص دوري") }
        store.putMedicine(bookingId, medicine("vitaminc", 8 * 60))
        assertNull(store.finishVisit(bookingId))
        store.removeMedicine(bookingId, state.drafts.single().medicines.single().id)
        assertNotNull(store.finishVisit(bookingId))
        assertTrue(state.scriptsOf(state.visitOf(bookingId)!!.id).isEmpty())
    }

    @Test
    fun `the patient moves only what was not dispensed`() {
        val bookingId = attendedBooking()
        val scriptId = prescribe(bookingId, "ph-shifa", medicine("amlodipine", 8 * 60), medicine("vitamind", 14 * 60))
        val visitId = state.visitOf(bookingId)!!.id
        store.dispense(scriptId, listOf(AppStore.Decision(script(scriptId).medicines[0].id, true, 1, 4_000)))
        assertEquals(1, script(scriptId).notGiven.size)
        assertNull(store.moveScript(scriptId, "ph-shifa"))

        val moved = store.moveScript(scriptId, shopId)!!
        assertEquals(listOf("vitamind"), script(moved).medicines.map { it.medicineId })
        assertEquals(ScriptStatus.SENT, script(moved).status)
        assertEquals(listOf("amlodipine"), script(scriptId).medicines.map { it.medicineId })
        assertEquals(2, state.scriptsOf(visitId).size)
        assertNull(store.moveScript(scriptId, "ph-noor"))

        store.dispense(moved, listOf(AppStore.Decision(script(moved).medicines.single().id, true)))
        assertEquals(2, state.activeTreatments(today).count { it.visitId == visitId })
    }

    @Test
    fun `a pharmacy without the medicine loses the prescription when the patient moves it`() {
        val bookingId = attendedBooking()
        val scriptId = prescribe(bookingId, shopId, medicine("valsartan", 8 * 60))
        store.dispense(scriptId, emptyList())
        assertEquals(ScriptStatus.UNAVAILABLE, script(scriptId).status)
        assertTrue(state.dosesOn(today + 1).isEmpty())
        // يستطيع الطبيب أن يكتب بديلاً، لأن شيئاً لم يُصرف
        store.openDraft(bookingId)
        assertEquals(Given.WAITING, state.drafts.single().medicines.single().given)
        // الخروج بلا تغيير لا يترك مسودة
        store.leaveDraft(bookingId)
        assertTrue(state.drafts.isEmpty())
        val moved = store.moveScript(scriptId, "ph-noor")!!
        assertEquals(listOf(moved), state.scriptsOf(state.visitOf(bookingId)!!.id).map { it.id })
    }

    @Test
    fun `a prescription sent to an example pharmacy can be brought to my pharmacy`() {
        val bookingId = attendedBooking()
        val scriptId = prescribe(bookingId, "ph-shifa", medicine("amlodipine", 8 * 60))
        assertEquals(listOf(scriptId), state.scriptsAtExamples().map { it.id })
        val moved = store.moveScript(scriptId, shopId)!!
        assertTrue(state.scriptsAtExamples().isEmpty())
        assertEquals(shopId, script(moved).pharmacyId)
        assertEquals(listOf(moved), state.scriptsOf(state.visitOf(bookingId)!!.id).map { it.id })
    }

    @Test
    fun `registering the pharmacy again keeps the prescriptions my doctor sent to it`() {
        val bookingId = attendedBooking()
        val scriptId = prescribe(bookingId, shopId, medicine("amlodipine", 8 * 60))
        store.activateProvider(pharmacy)
        assertEquals(shopId, script(scriptId).pharmacyId)
        assertEquals(ScriptStatus.SENT, script(scriptId).status)
    }

    @Test
    fun `every prescribed dose is counted, whenever the treatment starts`() {
        val prescribed = medicine("amoxicillin", 8 * 60, 14 * 60, 20 * 60, days = 5)
        val treatment = Treatments.start(prescribed, "v", "", Moment(100, 15 * 60, 0))
        assertEquals(listOf(20 * 60), Treatments.dosesOn(treatment, 100).map { it.minute })
        assertEquals(15, (90L..120L).sumOf { Treatments.dosesOn(treatment, it).size })
        assertEquals(105L, Treatments.lastDay(treatment))
        assertEquals(listOf(8 * 60, 14 * 60), Treatments.dosesOn(treatment, 105).map { it.minute })
        assertFalse(Treatments.isActive(treatment, 106))

        // بعد آخر جرعة في اليوم يبدأ العلاج صباح الغد
        val night = Treatments.start(prescribed, "v", "", Moment(100, 23 * 60, 0))
        assertEquals(101L, night.startDay)
        assertEquals(105L, Treatments.lastDay(night))

        val ongoing = Treatments.start(prescribed.copy(days = 0), "v", "", Moment(100, 0, 0))
        assertNull(Treatments.lastDay(ongoing))
        assertEquals(3, Treatments.dosesOn(ongoing, 5_000).size)
    }

    @Test
    fun `the patient follows the doses`() {
        store.registerPatient("أحمد")
        val dose = state.dosesOn(today).single()
        assertFalse(dose.taken)
        store.setTaken(dose, true)
        assertTrue(state.dosesOn(today).single().taken)
        store.setTaken(dose, false)
        store.markTaken(today, 8 * 60)
        assertTrue(state.dosesOn(today).single().taken)

        // ينقل الموعد إلى ساعة تناسبه، ولا يستطيع حذف جرعة
        store.setTimes("s-treatment", listOf(9 * 60))
        assertEquals(9 * 60, state.dosesOn(today).single().minute)
        store.setTimes("s-treatment", emptyList())
        assertEquals(1, state.dosesOn(today).size)

        store.stopTreatment("s-treatment")
        assertEquals(1, state.dosesOn(today).size)
        assertTrue(state.dosesOn(today + 1).isEmpty())
        assertTrue(state.activeTreatments(today).isEmpty())
        store.resumeTreatment("s-treatment")
        assertEquals(1, state.dosesOn(today + 1).size)
    }

    @Test
    fun `a missed dose is never offered as the next one`() {
        val treatment = Treatments.start(medicine("ibuprofen", 8 * 60, 20 * 60), "v", "", Moment(today, 0, 0))
        val doses = Treatments.dosesOn(treatment, today)
        fun nextAt(minute: Int) = doses.nextDose(Moment(today, minute, 0))?.minute
        assertEquals(8 * 60, nextAt(6 * 60))
        assertEquals(8 * 60, nextAt(9 * 60 + 30))
        assertEquals(20 * 60, nextAt(9 * 60 + 31))
        assertTrue(doses.first().isMissed(Moment(today, 12 * 60, 0)))
        assertNull(nextAt(22 * 60))
    }

    @Test
    fun `a dose reminder arrives on time and never late`() {
        store.registerPatient("أحمد")
        store.setReminders(true)
        val next = ReminderPlan.next(state, store.now(), ZoneOffset.UTC)!!
        assertEquals(DoseTime(today + 1, 8 * 60), next.dose)
        assertEquals("موعد العلاج، 8:00 ص", ReminderPlan.text(state, next, Moment(today + 1, 8 * 60, 0))!!.title)
        assertEquals("أملوديبين 5 ملغم: حبة واحدة", ReminderPlan.text(state, next, Moment(today + 1, 9 * 60, 0))!!.text)
        assertNull(ReminderPlan.text(state, next, Moment(today + 1, 10 * 60, 0)))

        store.markTaken(today + 1, 8 * 60)
        assertNull(ReminderPlan.text(state, next, Moment(today + 1, 8 * 60, 0)))
        assertEquals(DoseTime(today + 2, 8 * 60), ReminderPlan.next(state, store.now(), ZoneOffset.UTC)!!.dose)

        // الهاتف كان مطفأً أسبوعاً: لا تتراكم التذكيرات القديمة
        val week = store.now().millis + 7 * 24 * 60 * 60_000L
        assertTrue(ReminderPlan.between(state, store.now().millis, week, ZoneOffset.UTC).count { it.dose != null } <= 3)
        store.setReminders(false)
        assertNull(ReminderPlan.next(state, store.now(), ZoneOffset.UTC))
    }

    @Test
    fun `suggestions follow the diagnosis and what this doctor writes`() {
        store.activateProvider(doctor)
        fun found(diagnosis: String, typed: String) = MedicineSuggestions.find(state, clinicId, diagnosis, typed).map { it.medicine.id }
        assertTrue(found("التهاب المسالك البولية", "ا").isEmpty())
        assertEquals("amlodipine", found("ضغط", "أم").first())
        assertEquals("amlodipine", found("Hypertension", "am").first())
        assertTrue(found("التهاب اللوزتين البكتيري", "ام").first().startsWith("amox"))
        assertTrue(found("", "zzz").isEmpty())
        // لا نقدّم المضاد الحيوي لما هو فيروسي غالباً، ويبقى الاسم متاحاً لمن يكتبه
        assertTrue(MedicineSuggestions.find(state, clinicId, "التهاب القصبات", "ازي").none { it.related })
        assertEquals("azithromycin", found("التهاب القصبات", "ازي").first())

        assertEquals(listOf("ارتفاع ضغط الدم"), Diagnoses.suggest("hyperten"))
        assertTrue("ارتفاع ضغط الدم" in Diagnoses.suggest("ضغط"))
    }

    @Test
    fun `what the doctor wrote before for the same diagnosis comes first`() {
        val bookingId = attendedBooking()
        fun found() = MedicineSuggestions.find(state, clinicId, "ارتفاع ضغط الدم", "لو")
        assertEquals("losartan", found().first().medicine.id)
        assertTrue(found().first().related)
        prescribe(bookingId, shopId, medicine("loratadine", 20 * 60))
        assertEquals("loratadine", found().first().medicine.id)
        assertEquals(1, found().first().before)
    }

    @Test
    fun `the doctor is warned about a known allergy`() {
        fun conflict(allergies: String, id: String) = Allergies.conflict(allergies, state.medicine(id)!!)
        assertEquals("البنسلين", conflict("حساسية من البنسلين", "coamoxiclav"))
        assertEquals("البنسلين", conflict("penicillin", "amoxicillin"))
        assertNull(conflict("البنسلين", "azithromycin"))
        assertNotNull(conflict("بروفين", "diclofenac"))
        assertNotNull(conflict("أوميبرازول", "omeprazole"))
        assertNull(conflict("لا توجد", "omeprazole"))
        assertNull(conflict("", "amoxicillin"))
    }

    @Test
    fun `boxes are counted from the dose and the pack`() {
        fun boxes(id: String, dose: String, times: Int, days: Int) = Treatments.boxesFor(
            PrescribedMedicine(id = "", medicineId = id, name = "", dose = dose, times = List(times) { it * 60 }, days = days),
            state.medicine(id)!!.form,
        )
        assertEquals(1, boxes("amlodipine", "حبة واحدة", 1, 30))
        assertEquals(1, boxes("amoxicillin", "كبسولة واحدة", 3, 7))
        assertEquals(2, boxes("amoxicillin", "كبسولة واحدة", 3, 10))
        assertEquals(1, boxes("amlodipine", "نصف حبة", 1, 30))
        assertNull(boxes("amlodipine", "حبة واحدة", 1, 0))
        assertNull(boxes("amoxicillinsyrup", "5 مل", 3, 7))
        assertTrue("5 مل" in Treatments.dosesFor(state.medicine("amoxicillinsyrup")))
        assertEquals("كبسولة واحدة", Treatments.dosesFor(state.medicine("amoxicillin")).first())
        assertEquals("قطرة واحدة", Treatments.dosesFor(state.medicine("tears")).first())
        assertEquals("بخة واحدة", Treatments.dosesFor(state.medicine("salbutamol")).first())
        assertEquals("طبقة رقيقة", Treatments.dosesFor(state.medicine("fusidic")).first())
    }

    @Test
    fun `an expired or finished medicine is not offered to patients`() {
        store.activateProvider(pharmacy)
        fun offered() = state.pricesOf("paracetamol", today).any { it.pharmacy.id == shopId }
        assertTrue(offered())
        store.putStock(StockItem("paracetamol", 1_500, quantity = 5, expiresOn = today - 1))
        assertFalse(offered())
        store.putStock(StockItem("paracetamol", 1_500, quantity = 5, expiresOn = today))
        assertTrue(offered())
        store.putStock(StockItem("paracetamol", 1_500, quantity = 0, expiresOn = today + 100))
        assertFalse(offered())
    }

    @Test
    fun `pharmacies are ordered by what they have, not by who owns them`() {
        store.activateProvider(pharmacy)
        val wanted = listOf(medicine("amlodipine", 8 * 60), medicine("omeprazole", 8 * 60))
        val matches = state.pharmaciesFor(wanted, today)
        assertEquals(matches.map { it.available }.sortedDescending(), matches.map { it.available })
        assertEquals(1, matches.first { it.pharmacy.id == shopId }.available)
        assertEquals(2, matches.first().available)
        // عند التساوي تظهر الأقرب
        assertEquals("ph-shifa", state.pharmaciesFor(listOf(medicine("omeprazole", 8 * 60)), today).first().pharmacy.id)
    }

    @Test
    fun `a pack is good until the last day of its month`() {
        val item = StockItem("ors", 3_000, quantity = 6, expiresOn = StockRules.lastDayOf(2028, 2))
        assertEquals("2/2028", Fmt.expiry(item.expiresOn!!))
        assertFalse(item.isExpired(item.expiresOn!!))
        assertTrue(item.isExpired(item.expiresOn!! + 1))
        assertTrue(StockRules.expiresSoon(item, item.expiresOn!! - 90))
        assertFalse(StockRules.expiresSoon(item, item.expiresOn!! - 91))
        assertFalse(StockRules.isLow(item))
        assertTrue(StockRules.isLow(item.copy(quantity = 5)))
        assertFalse(StockRules.isLow(item.copy(quantity = null)))
    }

    @Test
    fun `an accepted order takes its boxes from the shelf`() {
        store.registerPatient("أحمد", phone = "07701234567")
        store.activateProvider(pharmacy)
        store.putStock(StockItem("ibuprofen", 3_000, quantity = 3))
        repeat(6) { store.addToCart(shopId, "ibuprofen") }
        assertEquals(3, state.cart.count)
        val order = store.placeOrder(delivery = false, address = "", note = "", prescriptionImage = null)!!
        assertEquals(3, state.account(shopId)!!.stock.first { it.medicineId == "ibuprofen" }.quantity)
        store.advanceOrder(order)
        assertEquals(0, state.account(shopId)!!.stock.first { it.medicineId == "ibuprofen" }.quantity)
    }

    @Test
    fun `a new clinic can be booked on any day, even a holiday`() {
        clock.time = LocalDateTime.of(2026, 12, 25, 21, 0) // الجمعة ليلاً
        store.registerPatient("أحمد", phone = "07701234567")
        store.activateProvider(doctor.copy(schedule = firstSchedule()))
        val free = BookingRules.freeSlots(state.provider(clinicId)!!.schedule, today, store.now(), state.takenSlots(clinicId, today))
        assertEquals(21 * 60 + 30, free.first())
        assertEquals(16 * 60, state.bookings.first { it.providerId == clinicId }.minute)
    }

    @Test
    fun `one owner may have a clinic and a pharmacy`() {
        store.activateProvider(doctor)
        store.activateProvider(pharmacy)
        assertEquals(shopId, state.providerAccount!!.id)
        assertEquals(2, state.accounts.size)
        assertNotNull(state.provider(clinicId))
        store.openAccount(clinicId)
        assertEquals("د. سامر علي", state.providerAccount!!.displayName)
        assertEquals(2, state.accounts.size)

        // تسجيل العيادة من جديد لا يمس الصيدلية
        store.activateProvider(doctor.copy(ownerName = "علي حسن"))
        assertEquals(listOf("د. علي حسن", "صيدلية بيتي"), state.accounts.map { it.displayName })
        assertTrue(state.orders.any { it.pharmacyId == shopId })
        assertEquals(1, state.scripts.count { it.pharmacyId == shopId })
    }

    @Test
    fun `clearing the samples keeps what the patient added`() {
        val bookingId = attendedBooking()
        val scriptId = prescribe(bookingId, shopId, medicine("amlodipine", 8 * 60))
        store.dispense(scriptId, listOf(AppStore.Decision(script(scriptId).medicines.single().id, true)))
        store.clearSamples()
        assertFalse(state.hasSamples)
        assertEquals(1, state.treatments.size)
        assertEquals(listOf(bookingId), state.visits.filter { it.byMe }.map { it.bookingId })
    }
}
