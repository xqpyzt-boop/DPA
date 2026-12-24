package iq.pharmacy.app.core

import java.time.Clock
import java.time.LocalDateTime
import java.util.UUID
import kotlin.random.Random
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** كل ما يفعله المراجع ومقدم الخدمة يمر من هنا، فتبقى القواعد في مكان واحد قابل للاختبار. */
class AppStore(
    initial: AppState,
    private val clock: Clock,
    private val random: Random = Random.Default,
) {
    private val current = MutableStateFlow(initial)
    val state: StateFlow<AppState> = current.asStateFlow()

    fun now(): Moment {
        val time = LocalDateTime.now(clock)
        return Moment(time.toLocalDate().toEpochDay(), time.hour * 60 + time.minute, clock.millis())
    }

    private fun newId(): String = UUID.randomUUID().toString()

    private fun AppState.withNotice(title: String, body: String, forProvider: Boolean): AppState {
        val notice = Notice(newId(), title, body, now().millis, forProvider)
        return copy(notices = (listOf(notice) + notices).take(MAX_NOTICES))
    }

    private fun AppState.mapBooking(id: String, change: (Booking) -> Booking): AppState =
        copy(bookings = bookings.map { if (it.id == id) change(it) else it })

    private fun AppState.mapOrder(id: String, change: (Order) -> Order): AppState =
        copy(orders = orders.map { if (it.id == id) change(it) else it })

    private fun updateAccount(change: (ProviderAccount) -> ProviderAccount) = current.update { s ->
        s.providerAccount?.let { s.copy(providerAccount = change(it)) } ?: s
    }

    private fun updateProfile(change: (Profile) -> Profile) = current.update { s ->
        s.profile?.let { s.copy(profile = change(it)) } ?: s
    }

    // ———————————————————————— الحساب ————————————————————————

    fun browseAsGuest() = current.update { it.copy(mode = Mode.GUEST) }

    fun registerPatient(name: String, phone: String = "", email: String = "", passwordHash: String = "") {
        val moment = now()
        current.update { s ->
            val profile = Profile(name = name.trim(), phone = phone, email = email, passwordHash = passwordHash)
            s.copy(
                mode = Mode.PATIENT,
                profile = profile,
                bookings = s.bookings.filterNot { it.byMe } + Samples.patientBookings(moment, profile.name),
                orders = s.orders.filterNot { it.byMe } + Samples.patientOrders(moment, profile.name),
            )
        }
    }

    fun openPatientSide() = current.update { it.copy(mode = if (it.profile == null) Mode.GUEST else Mode.PATIENT) }

    fun openProviderSide() = current.update { if (it.providerAccount == null) it else it.copy(mode = Mode.PROVIDER) }

    fun logout() = current.update { it.copy(mode = Mode.WELCOME) }

    /** يمسح كل شيء من الهاتف، ويبقي المظهر فقط. */
    fun deleteEverything() = current.update { AppState(appearance = it.appearance) }

    fun clearSamples() = current.update { s ->
        s.copy(
            bookings = s.bookings.filterNot { it.sample && it.byMe },
            orders = s.orders.filterNot { it.sample && it.byMe },
        )
    }

    fun setAppearance(appearance: Appearance) = current.update { it.copy(appearance = appearance) }

    fun setReminders(on: Boolean) = current.update { it.copy(remindersOn = on) }

    fun setLocation(governorate: String, area: String) =
        current.update { it.copy(governorate = governorate, area = area) }

    fun renameProfile(name: String) = updateProfile { it.copy(name = name.trim()) }

    fun setPhoto(path: String?) = updateProfile { it.copy(photo = path) }

    fun setPhone(phone: String) = updateProfile { it.copy(phone = phone) }

    fun setPasswordHash(hash: String) = updateProfile { it.copy(passwordHash = hash) }

    fun addAddress(title: String, governorate: String, area: String, details: String): String {
        val id = newId()
        updateProfile { it.copy(addresses = it.addresses + Address(id, title.trim(), governorate, area, details.trim())) }
        return id
    }

    fun removeAddress(id: String) = updateProfile { p -> p.copy(addresses = p.addresses.filterNot { it.id == id }) }

    fun addFamilyMember(name: String, relation: String, phone: String) = updateProfile {
        it.copy(family = it.family + FamilyMember(newId(), name.trim(), relation.trim(), phone))
    }

    fun removeFamilyMember(id: String) = updateProfile { p -> p.copy(family = p.family.filterNot { it.id == id }) }

    fun markNoticesRead(forProvider: Boolean) = current.update { s ->
        s.copy(notices = s.notices.map { if (it.forProvider == forProvider) it.copy(read = true) else it })
    }

    // ———————————————————————— السلة والطلبات ————————————————————————

    /** يعيد false إذا كانت السلة لصيدلية أخرى، لأن كل طلب يذهب إلى صيدلية واحدة. */
    fun addToCart(pharmacyId: String, medicineId: String, replace: Boolean = false): Boolean {
        val cart = state.value.cart
        if (!replace && cart.lines.isNotEmpty() && cart.pharmacyId != pharmacyId) return false
        current.update { s ->
            val lines = if (s.cart.pharmacyId == pharmacyId) s.cart.lines else emptyList()
            val existing = lines.firstOrNull { it.medicineId == medicineId }
            val updated = if (existing == null) {
                lines + CartLine(medicineId, 1)
            } else {
                lines.map { if (it === existing) it.copy(quantity = (it.quantity + 1).coerceAtMost(MAX_QUANTITY)) else it }
            }
            s.copy(cart = Cart(pharmacyId, updated))
        }
        return true
    }

    fun setQuantity(medicineId: String, quantity: Int) = current.update { s ->
        val lines = s.cart.lines.mapNotNull { line ->
            when {
                line.medicineId != medicineId -> line
                quantity <= 0 -> null
                else -> line.copy(quantity = quantity.coerceAtMost(MAX_QUANTITY))
            }
        }
        s.copy(cart = if (lines.isEmpty()) Cart() else s.cart.copy(lines = lines))
    }

    fun placeOrder(delivery: Boolean, address: String, note: String, prescriptionImage: String?): String? {
        val before = state.value
        val pharmacy = before.cart.pharmacyId?.let { before.provider(it) } ?: return null
        val lines = before.cartLines()
        if (lines.isEmpty()) return null
        return addOrder(pharmacy, lines, delivery, address, note, prescriptionImage) { it.copy(cart = Cart()) }
    }

    private fun addOrder(
        pharmacy: Provider,
        lines: List<OrderLine>,
        delivery: Boolean,
        address: String,
        note: String,
        prescriptionImage: String?,
        after: (AppState) -> AppState,
    ): String {
        val id = newId()
        current.update { s ->
            val order = Order(
                id = id, number = s.nextOrderNumber, pharmacyId = pharmacy.id, pharmacyName = pharmacy.name,
                customerName = s.profile?.name.orEmpty(), byMe = true, lines = lines, delivery = delivery,
                deliveryFee = pharmacy.deliveryFee, address = if (delivery) address else "", note = note.trim(),
                prescriptionImage = prescriptionImage, day = now().day,
            )
            val added = s.copy(orders = listOf(order) + s.orders, nextOrderNumber = s.nextOrderNumber + 1)
            val noticed = if (pharmacy.mine) {
                added.withNotice("طلب جديد", "طلب رقم ${order.number} من ${order.customerName}", forProvider = true)
            } else {
                added
            }
            after(noticed)
        }
        return id
    }

    fun advanceOrder(id: String) = current.update { s ->
        val order = s.orders.firstOrNull { it.id == id } ?: return@update s
        val next = OrderRules.next(order.status) ?: return@update s
        val moved = s.mapOrder(id) { it.copy(status = next) }
        if (!order.byMe) return@update moved
        val body = when (next) {
            OrderStatus.ACCEPTED -> "${order.pharmacyName} قبلت طلبك رقم ${order.number}"
            OrderStatus.PREPARING -> "${order.pharmacyName} تجهّز طلبك رقم ${order.number}"
            OrderStatus.ON_THE_WAY ->
                if (order.delivery) "طلبك رقم ${order.number} في الطريق إليك" else "طلبك رقم ${order.number} جاهز للاستلام"
            else -> "اكتمل طلبك رقم ${order.number}. قيّم الصيدلية."
        }
        moved.withNotice("حالة الطلب", body, forProvider = false)
    }

    fun rejectOrder(id: String, reason: String) = current.update { s ->
        val order = s.orders.firstOrNull { it.id == id && it.status == OrderStatus.SENT } ?: return@update s
        val rejected = s.mapOrder(id) { it.copy(status = OrderStatus.REJECTED, rejectReason = reason) }
        if (!order.byMe) return@update rejected
        rejected.withNotice("اعتذرت الصيدلية", "${order.pharmacyName}: $reason", forProvider = false)
    }

    fun cancelOrder(id: String) = current.update { s ->
        s.mapOrder(id) { if (OrderRules.canCancel(it.status)) it.copy(status = OrderStatus.CANCELLED) else it }
    }

    fun rateOrder(id: String, stars: Int) = current.update { s ->
        s.mapOrder(id) {
            if (it.byMe && it.status == OrderStatus.DELIVERED && it.stars == 0) it.copy(stars = stars.coerceIn(1, 5)) else it
        }
    }

    /** يعيد أدوية طلب سابق إلى السلة. يعيد false إذا لم يبق منها شيء متوفر. */
    fun reorder(id: String): Boolean {
        val s = state.value
        val order = s.orders.firstOrNull { it.id == id } ?: return false
        val stock = s.provider(order.pharmacyId)?.stock.orEmpty().filter { it.available }.map { it.medicineId }.toSet()
        val lines = order.lines.filter { it.medicineId in stock }.map { CartLine(it.medicineId, it.quantity) }
        if (lines.isEmpty()) return false
        current.update { it.copy(cart = Cart(order.pharmacyId, lines)) }
        return true
    }

    // ———————————————————————— اطلب بالوصفة ————————————————————————

    fun sendPrescription(image: String, note: String): String {
        val id = newId()
        current.update { s ->
            val nearby = s.providers()
                .filter { it.type == ProviderType.PHARMACY && !it.mine }
                .sortedBy { it.distanceKm }
                .take(3)
            val base = random.nextInt(56, 92)
            val steps = listOf(-6, 0, 5).shuffled(random)
            val quotes = nearby.mapIndexed { index, pharmacy ->
                Quote(
                    pharmacyId = pharmacy.id, pharmacyName = pharmacy.name, distanceKm = pharmacy.distanceKm,
                    total = (base + steps[index % steps.size]) * 250,
                    note = if (index == 1) "دواء واحد يتوفر غداً" else "كل الأدوية متوفرة",
                )
            }
            val request = PrescriptionRequest(
                id = id, customerName = s.profile?.name.orEmpty(), byMe = true, image = image, note = note.trim(),
                day = now().day, quotes = quotes,
            )
            val added = s.copy(prescriptions = listOf(request) + s.prescriptions)
            if (s.providerAccount?.type == ProviderType.PHARMACY) {
                added.withNotice("وصفة جديدة", "وصفة من ${request.customerName} بانتظار تسعيرك", forProvider = true)
            } else {
                added
            }
        }
        return id
    }

    fun chooseQuote(requestId: String, pharmacyId: String, delivery: Boolean, address: String): String? {
        val s = state.value
        val request = s.prescriptions.firstOrNull { it.id == requestId && it.orderId == null } ?: return null
        val quote = request.quotes.firstOrNull { it.pharmacyId == pharmacyId } ?: return null
        val pharmacy = s.provider(pharmacyId) ?: return null
        val lines = listOf(OrderLine("", "أدوية حسب الوصفة", quote.total, 1))
        val orderId = addOrder(pharmacy, lines, delivery, address, request.note, request.image) { it }
        current.update { state ->
            state.copy(
                prescriptions = state.prescriptions.map { if (it.id == requestId) it.copy(orderId = orderId) else it },
            )
        }
        return orderId
    }

    // ———————————————————————— الحجوزات ————————————————————————

    fun book(
        providerId: String,
        serviceId: String?,
        day: Long,
        minute: Int,
        patientName: String,
        relative: String = "",
    ): String? {
        val before = state.value
        val provider = before.provider(providerId) ?: return null
        if (minute !in BookingRules.freeSlots(provider.schedule, day, now(), before.takenSlots(providerId, day))) return null
        val service = provider.services.firstOrNull { it.id == serviceId }
        val id = newId()
        current.update { s ->
            val booking = Booking(
                id = id, providerId = provider.id, providerName = provider.name, providerType = provider.type,
                detail = service?.name ?: provider.specialty, area = provider.area, price = service?.price ?: provider.fee,
                patientName = patientName, byMe = true, relative = relative, day = day, minute = minute,
                code = BookingRules.newCode(s.usedCodes(provider.id), random),
                // العيادات المثال تؤكد فوراً، أما حسابك أنت فتؤكد منه بنفسك
                status = if (provider.mine) BookingStatus.NEEDS_PROVIDER else BookingStatus.CONFIRMED,
            )
            val added = s.copy(bookings = s.bookings + booking)
            if (provider.mine) {
                added.withNotice(
                    "حجز جديد",
                    "$patientName، ${Fmt.fullDate(day)} الساعة ${Fmt.time(minute)}",
                    forProvider = true,
                )
            } else {
                added
            }
        }
        return id
    }

    fun confirmSession(id: String) = current.update { s ->
        val booking = s.bookings.firstOrNull { it.id == id && it.status == BookingStatus.NEEDS_PATIENT } ?: return@update s
        val confirmed = s.mapBooking(id) { it.copy(status = BookingStatus.CONFIRMED) }
        if (booking.providerId != MY_PROVIDER_ID) return@update confirmed
        confirmed.withNotice("المراجع أكّد الجلسة", "${booking.patientName}، ${Fmt.fullDate(booking.day)}", forProvider = true)
    }

    fun moveBooking(id: String, day: Long, minute: Int) = current.update { s ->
        val booking = s.bookings.firstOrNull { it.id == id && it.isOpen } ?: return@update s
        val mine = booking.providerId == MY_PROVIDER_ID
        val moved = s.mapBooking(id) {
            it.copy(
                day = day,
                minute = minute,
                code = BookingRules.newCode(s.usedCodes(it.providerId), random),
                status = if (mine) BookingStatus.NEEDS_PROVIDER else BookingStatus.CONFIRMED,
            )
        }
        if (!mine) return@update moved
        moved.withNotice("طلب تغيير موعد", "${booking.patientName}، ${Fmt.fullDate(day)} الساعة ${Fmt.time(minute)}", forProvider = true)
    }

    fun cancelBooking(id: String) = current.update { s ->
        val booking = s.bookings.firstOrNull { it.id == id && it.isOpen } ?: return@update s
        val cancelled = s.mapBooking(id) { it.copy(status = BookingStatus.CANCELLED) }
        if (booking.providerId != MY_PROVIDER_ID) return@update cancelled
        cancelled.withNotice("أُلغي حجز", "${booking.patientName}، ${Fmt.fullDate(booking.day)}", forProvider = true)
    }

    fun rateBooking(id: String, stars: Int) = current.update { s ->
        val booking = s.bookings.firstOrNull { it.id == id } ?: return@update s
        if (!BookingRules.canRate(booking, s.bookings)) return@update s
        s.mapBooking(id) { it.copy(stars = stars.coerceIn(1, 5)) }
    }

    /** جواب المراجع عن سؤال «هل حضرت؟». إذا قال نعم يُسجَّل خلاف على العيادة. */
    fun answerAttendance(id: String, attended: Boolean) = current.update { s ->
        val booking = s.bookings.firstOrNull { it.id == id } ?: return@update s
        if (!BookingRules.shouldAskAttendance(booking, now().day)) return@update s
        val status = if (attended) BookingStatus.DISPUTED else BookingStatus.NO_SHOW
        val answered = s.mapBooking(id) { it.copy(status = status, answered = true) }
        val account = s.providerAccount
        if (!attended || booking.providerId != MY_PROVIDER_ID || account == null) return@update answered
        answered
            .copy(providerAccount = account.copy(disputes = account.disputes + 1))
            .withNotice("خلاف على الحضور", "${booking.patientName} يقول إنه حضر موعد ${Fmt.fullDate(booking.day)}", forProvider = true)
    }

    /** للتجربة فقط: العيادات المثال لا يوجد فيها من يُدخل الرمز. */
    fun tryAttendance(id: String) = current.update { s ->
        s.mapBooking(id) {
            if (it.byMe && it.providerId != MY_PROVIDER_ID && it.status == BookingStatus.CONFIRMED) {
                it.copy(status = BookingStatus.ATTENDED)
            } else {
                it
            }
        }
    }

    // ———————————————————————— مقدم الخدمة ————————————————————————

    fun activateProvider(account: ProviderAccount) {
        val moment = now()
        current.update { s ->
            val ready = account.copy(
                freeFromDay = moment.day,
                services = account.services.ifEmpty { DemoCatalog.starterServices(account.type) },
                stock = if (account.type == ProviderType.PHARMACY) DemoCatalog.starterStock() else emptyList(),
            )
            val pharmacy = account.type == ProviderType.PHARMACY
            s.copy(
                mode = Mode.PROVIDER,
                providerAccount = ready,
                bookings = s.bookings.filterNot { it.providerId == MY_PROVIDER_ID } +
                    if (pharmacy) emptyList() else Samples.clinicBookings(ready, moment),
                orders = s.orders.filterNot { it.pharmacyId == MY_PROVIDER_ID } +
                    if (pharmacy) Samples.pharmacyOrders(ready, moment) else emptyList(),
                prescriptions = s.prescriptions.filter { it.byMe } +
                    if (pharmacy) listOf(Samples.pharmacyPrescription(moment)) else emptyList(),
                notices = s.notices.filterNot { it.forProvider },
            )
        }
    }

    fun acceptBooking(id: String) = current.update { s ->
        val booking = s.bookings.firstOrNull { it.id == id && it.status == BookingStatus.NEEDS_PROVIDER } ?: return@update s
        val accepted = s.mapBooking(id) { it.copy(status = BookingStatus.CONFIRMED) }
        if (!booking.byMe) return@update accepted
        accepted.withNotice(
            "تأكد حجزك",
            "${booking.providerName}، ${Fmt.fullDate(booking.day)} الساعة ${Fmt.time(booking.minute)}",
            forProvider = false,
        )
    }

    fun declineBooking(id: String) = current.update { s ->
        val booking = s.bookings.firstOrNull { it.id == id && it.isOpen } ?: return@update s
        val declined = s.mapBooking(id) { it.copy(status = BookingStatus.CANCELLED) }
        if (!booking.byMe) return@update declined
        declined.withNotice(
            "اعتذرت العيادة عن موعدك",
            "${booking.providerName}، ${Fmt.fullDate(booking.day)}. اختر موعداً آخر.",
            forProvider = false,
        )
    }

    fun enterAttendanceCode(code: String): AttendanceCheck {
        val clinic = state.value.bookings.filter { it.providerId == MY_PROVIDER_ID }
        val result = BookingRules.checkAttendance(clinic, code, now().day)
        if (result is AttendanceCheck.Accepted) {
            current.update { s ->
                val attended = s.mapBooking(result.booking.id) { it.copy(status = BookingStatus.ATTENDED) }
                if (!result.booking.byMe) return@update attended
                attended.withNotice("تم تسجيل حضورك", "كيف كانت زيارتك عند ${result.booking.providerName}؟", forProvider = false)
            }
        }
        return result
    }

    fun markNoShow(id: String) = current.update { s ->
        val today = now().day
        val booking = s.bookings.firstOrNull { it.id == id && it.status == BookingStatus.CONFIRMED && it.day <= today }
            ?: return@update s
        val marked = s.mapBooking(id) { it.copy(status = BookingStatus.NO_SHOW) }
        if (!booking.byMe) return@update marked
        marked.withNotice("سجّلت العيادة أنك لم تحضر", "إذا كنت قد حضرت، افتح الحجز وأخبرنا.", forProvider = false)
    }

    /** يحدد الطبيب الجلسة التالية بعد الزيارة، ثم يؤكدها المراجع أو يغيّرها. */
    fun planNextSession(id: String, sessionsTotal: Int, day: Long, minute: Int) = current.update { s ->
        val booking = s.bookings.firstOrNull { it.id == id && it.status == BookingStatus.ATTENDED } ?: return@update s
        val next = booking.copy(
            id = newId(),
            day = day,
            minute = minute,
            code = BookingRules.newCode(s.usedCodes(booking.providerId), random),
            status = BookingStatus.NEEDS_PATIENT,
            session = booking.session + 1,
            sessionsTotal = sessionsTotal.coerceAtLeast(booking.session + 1),
            stars = 0,
            answered = false,
        )
        val planned = s.copy(
            bookings = s.bookings.map {
                if (it.id == id) it.copy(sessionsTotal = next.sessionsTotal) else it
            } + next,
        )
        if (!booking.byMe) return@update planned
        planned.withNotice(
            "حدّد الطبيب جلستك التالية",
            "${booking.providerName}، ${Fmt.fullDate(day)} الساعة ${Fmt.time(minute)}. أكّد الموعد أو غيّره.",
            forProvider = false,
        )
    }

    fun saveClinic(about: String, fee: Int, schedule: Schedule, deliveryFee: Int, nightDuty: Boolean) = updateAccount {
        it.copy(about = about.trim(), fee = fee, schedule = schedule, deliveryFee = deliveryFee, nightDuty = nightDuty)
    }

    fun putStock(medicineId: String, price: Int, available: Boolean = true) = updateAccount { account ->
        val item = StockItem(medicineId, price, available)
        val exists = account.stock.any { it.medicineId == medicineId }
        account.copy(
            stock = if (exists) account.stock.map { if (it.medicineId == medicineId) item else it } else listOf(item) + account.stock,
        )
    }

    fun addCustomMedicine(name: String, form: String, price: Int, needsPrescription: Boolean) {
        val medicine = Medicine("my-${newId()}", name.trim(), "", form.trim(), "أدوية الصيدلية", needsPrescription)
        updateAccount { it.copy(customMedicines = it.customMedicines + medicine) }
        putStock(medicine.id, price)
    }

    fun removeStock(medicineId: String) = updateAccount { account ->
        account.copy(
            stock = account.stock.filterNot { it.medicineId == medicineId },
            customMedicines = account.customMedicines.filterNot { it.id == medicineId },
        )
    }

    fun putService(id: String?, name: String, price: Int) = updateAccount { account ->
        if (id == null) {
            account.copy(services = account.services + Service(newId(), name.trim(), price))
        } else {
            account.copy(services = account.services.map { if (it.id == id) it.copy(name = name.trim(), price = price) else it })
        }
    }

    fun removeService(id: String) = updateAccount { a -> a.copy(services = a.services.filterNot { it.id == id }) }

    fun addOffer(badge: String, title: String, extra: String, endsOnDay: Long) = updateAccount { account ->
        val offer = Offer(
            id = newId(), providerId = MY_PROVIDER_ID, type = account.type, badge = badge.trim(), title = title.trim(),
            place = "${account.displayName} · ${account.area}", endsOnDay = endsOnDay, extra = extra.trim(),
        )
        account.copy(offers = listOf(offer) + account.offers)
    }

    fun removeOffer(id: String) = updateAccount { a -> a.copy(offers = a.offers.filterNot { it.id == id }) }

    fun quotePrescription(requestId: String, total: Int, note: String) = current.update { s ->
        val account = s.providerAccount ?: return@update s
        val request = s.prescriptions.firstOrNull { it.id == requestId } ?: return@update s
        val quote = Quote(MY_PROVIDER_ID, account.displayName, total, note.trim())
        val quoted = s.copy(
            prescriptions = s.prescriptions.map { item ->
                if (item.id != requestId) {
                    item
                } else {
                    item.copy(quotes = listOf(quote) + item.quotes.filterNot { it.pharmacyId == MY_PROVIDER_ID })
                }
            },
        )
        if (!request.byMe) return@update quoted
        quoted.withNotice("عرض سعر جديد", "${account.displayName}: ${Fmt.money(total)}", forProvider = false)
    }

    private companion object {
        const val MAX_NOTICES = 60
        const val MAX_QUANTITY = 20
    }
}
