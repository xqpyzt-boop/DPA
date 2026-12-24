package iq.pharmacy.app.core

import java.time.LocalDate

/** سجلات مثال تظهر بعد التسجيل حتى يجرّب المستخدم كل الشاشات، ويمسحها بضغطة واحدة. */
internal object Samples {
    fun patientBookings(now: Moment, patientName: String): List<Booking> {
        val zainab = DemoCatalog.providers.first { it.id == "dr-zainab" }
        val ali = DemoCatalog.providers.first { it.id == "dr-ali" }
        val haider = DemoCatalog.providers.first { it.id == "dr-haider" }
        return listOf(
            sample(
                zainab, "s-session", patientName, workday(now.day + 2), 16 * 60 + 30, "6072",
                BookingStatus.NEEDS_PATIENT,
            ).copy(session = 3, sessionsTotal = 8),
            sample(ali, "s-today", "يوسف", now.day, soon(now), "4821", BookingStatus.CONFIRMED)
                .copy(relative = "ابني"),
            sample(haider, "s-done", patientName, now.day - 12, 18 * 60, "1938", BookingStatus.ATTENDED),
        )
    }

    fun patientOrders(now: Moment, customerName: String): List<Order> = listOf(
        Order(
            id = "s-order-1", number = 10_482, pharmacyId = "ph-shifa", pharmacyName = "صيدلية الشفاء",
            customerName = customerName, byMe = true,
            lines = listOf(
                line("paracetamol", 1_500, 2),
                line("vitamind", 9_000, 1),
                line("vitaminc", 4_500, 1),
            ),
            delivery = true, deliveryFee = 2_000, address = "بغداد · الكرادة",
            status = OrderStatus.ON_THE_WAY, day = now.day, sample = true,
        ),
        Order(
            id = "s-order-2", number = 10_455, pharmacyId = "ph-noor", pharmacyName = "صيدلية النور",
            customerName = customerName, byMe = true,
            lines = listOf(line("omeprazole", 4_000, 1), line("ors", 3_000, 1)),
            delivery = true, deliveryFee = 2_500, address = "بغداد · الكرادة",
            status = OrderStatus.DELIVERED, day = now.day - 10, sample = true,
        ),
    )

    /** مراجعة كاملة: التشخيص، والوصفة، وما صُرف منها، والعلاج الذي بدأ بعدها. */
    class Care(val visit: Visit, val script: DoctorScript, val treatment: Treatment)

    private const val HYPERTENSION = "ارتفاع ضغط الدم"

    private fun amlodipine(id: String, given: Boolean) = PrescribedMedicine(
        id = id, medicineId = "amlodipine", name = "أملوديبين 5 ملغم", dose = "حبة واحدة", times = listOf(8 * 60), days = 30,
        given = if (given) Given.YES else Given.WAITING, quantity = if (given) 1 else 0, price = if (given) 4_000 else 0,
    )

    /** مراجعة سابقة عند د. حيدر، حتى يرى المراجع سجله ومواعيد علاجه من أول يوم. */
    fun patientCare(now: Moment, patientName: String): Care {
        val haider = DemoCatalog.providers.first { it.id == "dr-haider" }
        val medicine = amlodipine("s-treatment", given = true)
        val visit = Visit(
            id = "s-visit", bookingId = "s-done", doctorId = haider.id, doctorName = haider.name, specialty = haider.specialty,
            patientName = patientName, byMe = true, day = now.day - 12, minute = 18 * 60, diagnosis = HYPERTENSION,
            advice = "قلّل الملح، وقِس الضغط صباحاً ومساءً، وسجّل القراءات للموعد القادم.", sample = true,
        )
        val script = script("s-script", visit, "ph-shifa", "صيدلية الشفاء", listOf(medicine)).copy(status = ScriptStatus.DISPENSED)
        val start = now.day - 12
        val treatment = Treatments.start(medicine, visit.id, "", Moment(start, 0, 0), sample = true)
            .copy(taken = (start until now.day).map { "$it:0" }.toSet())
        return Care(visit, script, treatment)
    }

    /** مراجعة مكتوبة لأول مراجع حضر اليوم في عيادة الطبيب. */
    fun clinicCare(account: ProviderAccount, now: Moment): Care {
        val medicine = amlodipine("${account.id}-medicine", given = true)
        val visit = Visit(
            id = "${account.id}-visit", bookingId = "${account.id}-0", doctorId = account.id, doctorName = account.displayName,
            specialty = account.specialty, patientName = "مصطفى علي", byMe = false, day = now.day, minute = firstVisit(account),
            diagnosis = HYPERTENSION, advice = "مراجعة بعد شهر مع قراءات الضغط.", sample = true,
        )
        val script = script("${account.id}-script", visit, "ph-shifa", "صيدلية الشفاء", listOf(medicine)).copy(status = ScriptStatus.DISPENSED)
        return Care(visit, script, Treatments.start(medicine, visit.id, "", now, sample = true))
    }

    /** وصفة طبيب تنتظر الصرف في الصيدلية الجديدة. */
    fun pharmacyScript(account: ProviderAccount, now: Moment): DoctorScript {
        val ahmed = DemoCatalog.providers.first { it.id == "dr-ahmed" }
        val visit = Visit(
            id = "${account.id}-visit", bookingId = "", doctorId = ahmed.id, doctorName = ahmed.name, specialty = ahmed.specialty,
            patientName = "زهراء محمد", byMe = false, day = now.day, minute = now.minute, diagnosis = "",
        )
        val medicines = listOf(
            amlodipine("${account.id}-m1", given = false),
            PrescribedMedicine(
                id = "${account.id}-m2", medicineId = "atorvastatin", name = "أتورفاستاتين 20 ملغم", dose = "حبة واحدة",
                times = listOf(22 * 60), days = 30,
            ),
            PrescribedMedicine(
                id = "${account.id}-m3", medicineId = "paracetamol", name = "باراسيتامول 500 ملغم", dose = "حبة واحدة",
                times = listOf(8 * 60, 14 * 60, 20 * 60), days = 3, food = Food.AFTER, note = "عند الصداع فقط",
            ),
        )
        return script("${account.id}-script", visit, account.id, account.displayName, medicines)
    }

    private fun script(id: String, visit: Visit, pharmacyId: String, pharmacyName: String, medicines: List<PrescribedMedicine>) = DoctorScript(
        id = id, visitId = visit.id, doctorId = visit.doctorId, doctorName = visit.doctorName, specialty = visit.specialty,
        patientName = visit.patientName, byMe = visit.byMe, pharmacyId = pharmacyId, pharmacyName = pharmacyName, medicines = medicines,
        day = visit.day, minute = visit.minute, sample = true,
    )

    /** المراجعون المثال يأتون مساءً، مثل أغلب العيادات، حتى لو كان الدوام طول النهار. */
    private fun firstVisit(account: ProviderAccount): Int = maxOf(account.schedule.startMinute, 16 * 60)

    fun clinicBookings(account: ProviderAccount, now: Moment): List<Booking> {
        val start = firstVisit(account)
        val service = account.services.firstOrNull()?.name ?: "كشف أولي"
        val price = account.services.firstOrNull()?.price ?: account.fee
        fun one(
            index: Int,
            name: String,
            code: String,
            status: BookingStatus,
            session: Int = 1,
            total: Int = 1,
        ) = Booking(
            id = "${account.id}-$index", providerId = account.id, providerName = account.displayName,
            providerType = account.type, detail = service, area = account.area, price = price,
            patientName = name, byMe = false, day = now.day, minute = start + index * account.schedule.slotMinutes,
            code = code, status = status, session = session, sessionsTotal = total, sample = true,
        )
        val sessions = account.type == ProviderType.DOCTOR
        return listOf(
            one(0, "مصطفى علي", "2946", BookingStatus.ATTENDED),
            one(1, "نور حسين", "3518", BookingStatus.CONFIRMED, if (sessions) 3 else 1, if (sessions) 8 else 1)
                .copy(allergies = "البنسلين"),
            one(2, "كرار عباس", "5630", BookingStatus.NEEDS_PROVIDER),
            one(3, "زهراء محمد", "7264", BookingStatus.CONFIRMED, if (sessions) 5 else 1, if (sessions) 6 else 1),
            one(4, "حسن جبار", "8107", BookingStatus.NEEDS_PROVIDER),
        )
    }

    fun pharmacyOrders(account: ProviderAccount, now: Moment): List<Order> {
        fun one(
            index: Int,
            number: Int,
            name: String,
            status: OrderStatus,
            delivery: Boolean,
            lines: List<OrderLine>,
        ) = Order(
            id = "${account.id}-$index", number = number, pharmacyId = account.id, pharmacyName = account.displayName,
            customerName = name, byMe = false, lines = lines, delivery = delivery, deliveryFee = account.deliveryFee,
            address = "${account.governorate} · ${account.area}", status = status, day = now.day, sample = true,
        )
        return listOf(
            one(
                1, 10_471, "مصطفى علي", OrderStatus.SENT, true,
                listOf(line("paracetamol", 1_500, 2), line("vitaminc", 5_000, 1)),
            ),
            one(2, 10_468, "نور حسين", OrderStatus.PREPARING, false, listOf(line("metformin", 4_500, 2))),
            one(3, 10_460, "زهراء محمد", OrderStatus.DELIVERED, true, listOf(line("vitamind", 9_000, 1))),
        )
    }

    fun pharmacyPrescription(now: Moment) = PrescriptionRequest(
        id = "s-prescription", customerName = "كرار عباس", byMe = false, image = null,
        note = "أحتاج الدواء اليوم إن أمكن.", day = now.day, sample = true,
    )

    private fun sample(
        provider: Provider,
        id: String,
        patientName: String,
        day: Long,
        minute: Int,
        code: String,
        status: BookingStatus,
    ) = Booking(
        id = id, providerId = provider.id, providerName = provider.name, providerType = provider.type,
        detail = provider.specialty, area = provider.area, price = provider.fee, patientName = patientName,
        byMe = true, day = day, minute = minute, code = code, status = status, sample = true,
    )

    private fun line(medicineId: String, price: Int, quantity: Int) =
        OrderLine(medicineId, DemoCatalog.medicines.first { it.id == medicineId }.nameAr, price, quantity)

    /** أول يوم دوام ابتداءً من اليوم المطلوب، لأن الجمعة عطلة. */
    private fun workday(day: Long): Long =
        if (LocalDate.ofEpochDay(day).dayOfWeek.value == 5) day + 1 else day

    /** موعد قريب اليوم: بداية النصف ساعة بعد القادمة، ولا يتجاوز آخر اليوم. */
    private fun soon(now: Moment): Int = ((now.minute / 30 + 2) * 30).coerceAtMost(23 * 60 + 30)
}
