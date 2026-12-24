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

    private fun AppState.withNotice(title: String, body: String, accountId: String? = null): AppState {
        val notice = Notice(newId(), title, body, now().millis, forProvider = accountId != null, accountId = accountId.orEmpty())
        return copy(notices = (listOf(notice) + notices).take(MAX_NOTICES))
    }

    private fun AppState.mapAccount(id: String, change: (ProviderAccount) -> ProviderAccount): AppState = copy(
        providerAccount = providerAccount?.let { if (it.id == id) change(it) else it },
        otherAccounts = otherAccounts.map { if (it.id == id) change(it) else it },
    )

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
            val care = Samples.patientCare(moment, profile.name)
            s.copy(
                mode = Mode.PATIENT,
                profile = profile,
                bookings = s.bookings.filterNot { it.byMe } + Samples.patientBookings(moment, profile.name),
                orders = s.orders.filterNot { it.byMe } + Samples.patientOrders(moment, profile.name),
                visits = s.visits.filterNot { it.byMe } + care.visit,
                scripts = s.scripts.filterNot { it.byMe } + care.script,
                treatments = listOf(care.treatment),
            )
        }
    }

    fun openPatientSide() = current.update { it.copy(mode = if (it.profile == null) Mode.GUEST else Mode.PATIENT) }

    fun openProviderSide() = current.update { if (it.providerAccount == null) it else it.copy(mode = Mode.PROVIDER) }

    /** ينتقل إلى حساب آخر على الهاتف نفسه، مثل الصيدلية والعيادة لصاحب واحد. */
    fun openAccount(id: String) = current.update { s ->
        val account = s.account(id) ?: return@update s
        s.copy(mode = Mode.PROVIDER, providerAccount = account, otherAccounts = s.accounts.filterNot { it.id == id })
    }

    fun logout() = current.update { it.copy(mode = Mode.WELCOME) }

    /** يمسح كل شيء من الهاتف، ويبقي المظهر فقط. */
    fun deleteEverything() = current.update { AppState(appearance = it.appearance) }

    fun clearSamples() = current.update { s ->
        s.copy(
            bookings = s.bookings.filterNot { it.sample && it.byMe },
            orders = s.orders.filterNot { it.sample && it.byMe },
            visits = s.visits.filterNot { it.sample && it.byMe },
            scripts = s.scripts.filterNot { it.sample && it.byMe },
            treatments = s.treatments.filterNot { it.sample },
        )
    }

    fun setAppearance(appearance: Appearance) = current.update { it.copy(appearance = appearance) }

    fun setReminders(on: Boolean) = current.update { it.copy(remindersOn = on) }

    fun setLocation(governorate: String, area: String) =
        current.update { it.copy(governorate = governorate, area = area, point = null, autoLocation = false) }

    /** موقع المراجع كما قرأه الـGPS. */
    fun setGpsLocation(point: GeoPoint, name: PlaceName) =
        current.update { it.copy(governorate = name.governorate, area = name.area, point = point, autoLocation = true) }

    /** موقع عيادة أو صيدلية على الخريطة، ويراه المراجعون. */
    fun setPlace(governorate: String, area: String, landmark: String, point: GeoPoint?) = updateAccount {
        it.copy(governorate = governorate, area = area, landmark = landmark.trim(), point = point)
    }

    fun renameProfile(name: String) = updateProfile { it.copy(name = name.trim()) }

    fun setPhoto(path: String?) = updateProfile { it.copy(photo = path) }

    fun setAllergies(text: String) = updateProfile { it.copy(allergies = text.trim()) }

    fun setPhone(phone: String) = updateProfile { it.copy(phone = phone) }

    fun setPasswordHash(hash: String) = updateProfile { it.copy(passwordHash = hash) }

    fun addAddress(title: String, governorate: String, area: String, details: String, point: GeoPoint? = null): String {
        val id = newId()
        updateProfile { it.copy(addresses = it.addresses + Address(id, title.trim(), governorate, area, details.trim(), point)) }
        return id
    }

    fun removeAddress(id: String) = updateProfile { p -> p.copy(addresses = p.addresses.filterNot { it.id == id }) }

    fun addFamilyMember(name: String, relation: String, phone: String) = updateProfile {
        it.copy(family = it.family + FamilyMember(newId(), name.trim(), relation.trim(), phone))
    }

    fun removeFamilyMember(id: String) = updateProfile { p -> p.copy(family = p.family.filterNot { it.id == id }) }

    fun markNoticesRead(forProvider: Boolean) = current.update { s ->
        val mine = s.noticesFor(forProvider).map { it.id }.toSet()
        s.copy(notices = s.notices.map { if (it.id in mine) it.copy(read = true) else it })
    }

    // ———————————————————————— السلة والطلبات ————————————————————————

    /** يعيد false إذا كانت السلة لصيدلية أخرى، لأن كل طلب يذهب إلى صيدلية واحدة. */
    fun addToCart(pharmacyId: String, medicineId: String, replace: Boolean = false): Boolean {
        val cart = state.value.cart
        if (!replace && cart.lines.isNotEmpty() && cart.pharmacyId != pharmacyId) return false
        current.update { s ->
            val lines = if (s.cart.pharmacyId == pharmacyId) s.cart.lines else emptyList()
            val existing = lines.firstOrNull { it.medicineId == medicineId }
            val most = s.mostOf(pharmacyId, medicineId)
            val updated = if (existing == null) {
                lines + CartLine(medicineId, 1)
            } else {
                lines.map { if (it === existing) it.copy(quantity = (it.quantity + 1).coerceAtMost(most)) else it }
            }
            s.copy(cart = Cart(pharmacyId, updated))
        }
        return true
    }

    /** لا يطلب المراجع أكثر مما بقي في الصيدلية، إذا سجّلت الكمية. */
    private fun AppState.mostOf(pharmacyId: String, medicineId: String): Int {
        val left = provider(pharmacyId)?.stock?.firstOrNull { it.medicineId == medicineId }?.quantity ?: MAX_QUANTITY
        return left.coerceIn(1, MAX_QUANTITY)
    }

    fun setQuantity(medicineId: String, quantity: Int) = current.update { s ->
        val lines = s.cart.lines.mapNotNull { line ->
            when {
                line.medicineId != medicineId -> line
                quantity <= 0 -> null
                else -> line.copy(quantity = quantity.coerceAtMost(s.mostOf(s.cart.pharmacyId.orEmpty(), medicineId)))
            }
        }
        s.copy(cart = if (lines.isEmpty()) Cart() else s.cart.copy(lines = lines))
    }

    fun placeOrder(delivery: Boolean, address: String, note: String, prescriptionImage: String?, point: GeoPoint? = null): String? {
        val before = state.value
        val pharmacy = before.cart.pharmacyId?.let { before.provider(it) } ?: return null
        val lines = before.cartLines(now().day)
        if (lines.isEmpty()) return null
        return addOrder(pharmacy, lines, delivery, address, point, note, prescriptionImage) { it.copy(cart = Cart()) }
    }

    private fun addOrder(
        pharmacy: Provider,
        lines: List<OrderLine>,
        delivery: Boolean,
        address: String,
        point: GeoPoint?,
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
                prescriptionImage = prescriptionImage, day = now().day, point = point.takeIf { delivery },
            )
            val added = s.copy(orders = listOf(order) + s.orders, nextOrderNumber = s.nextOrderNumber + 1)
            val noticed = if (pharmacy.mine) {
                added.withNotice("طلب جديد", "طلب رقم ${order.number} من ${order.customerName}", pharmacy.id)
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
        val changed = s.mapOrder(id) { it.copy(status = next) }
        // الكمية تنقص عند قبول الطلب، لأن العلب تُحجز لصاحبه
        val moved = if (next == OrderStatus.ACCEPTED) {
            changed.mapAccount(order.pharmacyId) { it.withdraw(order.lines.map { line -> line.medicineId to line.quantity }) }
        } else {
            changed
        }
        if (!order.byMe) return@update moved
        val body = when (next) {
            OrderStatus.ACCEPTED -> "${order.pharmacyName} قبلت طلبك رقم ${order.number}"
            OrderStatus.PREPARING -> "${order.pharmacyName} تجهّز طلبك رقم ${order.number}"
            OrderStatus.ON_THE_WAY ->
                if (order.delivery) "طلبك رقم ${order.number} في الطريق إليك" else "طلبك رقم ${order.number} جاهز للاستلام"
            else -> "اكتمل طلبك رقم ${order.number}. قيّم الصيدلية."
        }
        moved.withNotice("حالة الطلب", body)
    }

    fun rejectOrder(id: String, reason: String) = current.update { s ->
        val order = s.orders.firstOrNull { it.id == id && it.status == OrderStatus.SENT } ?: return@update s
        val rejected = s.mapOrder(id) { it.copy(status = OrderStatus.REJECTED, rejectReason = reason) }
        if (!order.byMe) return@update rejected
        rejected.withNotice("اعتذرت الصيدلية", "${order.pharmacyName}: $reason")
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
        val today = now().day
        val stock = s.provider(order.pharmacyId)?.stock.orEmpty().filter { it.canSell(today) }.map { it.medicineId }.toSet()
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
            s.accounts.filter { it.type == ProviderType.PHARMACY }.fold(added) { state, pharmacy ->
                state.withNotice("وصفة جديدة", "وصفة من ${request.customerName} بانتظار تسعيرك", pharmacy.id)
            }
        }
        return id
    }

    fun chooseQuote(requestId: String, pharmacyId: String, delivery: Boolean, address: String, point: GeoPoint? = null): String? {
        val s = state.value
        val request = s.prescriptions.firstOrNull { it.id == requestId && it.orderId == null } ?: return null
        val quote = request.quotes.firstOrNull { it.pharmacyId == pharmacyId } ?: return null
        val pharmacy = s.provider(pharmacyId) ?: return null
        val lines = listOf(OrderLine("", "أدوية حسب الوصفة", quote.total, 1))
        val orderId = addOrder(pharmacy, lines, delivery, address, point, request.note, request.image) { it }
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
                // الحساسية المحفوظة تخص صاحب الهاتف، وليس أفراد عائلته
                allergies = if (relative.isEmpty()) s.profile?.allergies.orEmpty() else "",
            )
            val added = s.copy(bookings = s.bookings + booking)
            if (provider.mine) {
                added.withNotice(
                    "حجز جديد",
                    "$patientName، ${Fmt.fullDate(day)} الساعة ${Fmt.time(minute)}",
                    provider.id,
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
        if (!s.isMine(booking.providerId)) return@update confirmed
        confirmed.withNotice("المراجع أكّد الجلسة", "${booking.patientName}، ${Fmt.fullDate(booking.day)}", booking.providerId)
    }

    fun moveBooking(id: String, day: Long, minute: Int) = current.update { s ->
        val booking = s.bookings.firstOrNull { it.id == id && it.isOpen } ?: return@update s
        val mine = s.isMine(booking.providerId)
        val moved = s.mapBooking(id) {
            it.copy(
                day = day,
                minute = minute,
                code = BookingRules.newCode(s.usedCodes(it.providerId), random),
                status = if (mine) BookingStatus.NEEDS_PROVIDER else BookingStatus.CONFIRMED,
            )
        }
        if (!mine) return@update moved
        moved.withNotice("طلب تغيير موعد", "${booking.patientName}، ${Fmt.fullDate(day)} الساعة ${Fmt.time(minute)}", booking.providerId)
    }

    fun cancelBooking(id: String) = current.update { s ->
        val booking = s.bookings.firstOrNull { it.id == id && it.isOpen } ?: return@update s
        val cancelled = s.mapBooking(id) { it.copy(status = BookingStatus.CANCELLED) }
        if (!s.isMine(booking.providerId)) return@update cancelled
        cancelled.withNotice("أُلغي حجز", "${booking.patientName}، ${Fmt.fullDate(booking.day)}", booking.providerId)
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
        if (!attended || !s.isMine(booking.providerId)) return@update answered
        answered
            .mapAccount(booking.providerId) { it.copy(disputes = it.disputes + 1) }
            .withNotice("خلاف على الحضور", "${booking.patientName} يقول إنه حضر موعد ${Fmt.fullDate(booking.day)}", booking.providerId)
    }

    /** للتجربة فقط: العيادات المثال لا يوجد فيها من يُدخل الرمز. */
    fun tryAttendance(id: String) = current.update { s ->
        s.mapBooking(id) {
            if (it.byMe && !s.isMine(it.providerId) && it.status == BookingStatus.CONFIRMED) {
                it.copy(status = BookingStatus.ATTENDED)
            } else {
                it
            }
        }
    }

    // ———————————————————————— مقدم الخدمة ————————————————————————

    /** يضيف الحساب إلى الهاتف ويفتحه. التسجيل من جديد بالنوع نفسه يستبدل الحساب السابق وسجلاته. */
    fun activateProvider(account: ProviderAccount) {
        val moment = now()
        current.update { s ->
            val pharmacy = account.type == ProviderType.PHARMACY
            val ready = account.copy(
                id = accountIdFor(account.type),
                freeFromDay = moment.day,
                services = account.services.ifEmpty { DemoCatalog.starterServices(account.type) },
                stock = if (pharmacy) DemoCatalog.starterStock(moment.day) else emptyList(),
            )
            val replaced = s.accounts.filter { it.type == account.type }.map { it.id }.toSet() + ready.id
            val care = if (account.type == ProviderType.DOCTOR) Samples.clinicCare(ready, moment) else null
            s.copy(
                mode = Mode.PROVIDER,
                providerAccount = ready,
                otherAccounts = s.accounts.filterNot { it.id in replaced },
                bookings = s.bookings.filterNot { it.providerId in replaced } +
                    if (pharmacy) emptyList() else Samples.clinicBookings(ready, moment),
                orders = s.orders.filterNot { it.pharmacyId in replaced } +
                    if (pharmacy) Samples.pharmacyOrders(ready, moment) else emptyList(),
                prescriptions = if (pharmacy) s.prescriptions.filter { it.byMe } + Samples.pharmacyPrescription(moment) else s.prescriptions,
                visits = s.visits.filterNot { it.doctorId in replaced } + listOfNotNull(care?.visit),
                scripts = s.scripts.mapNotNull { script ->
                    when {
                        script.doctorId in replaced -> null
                        script.pharmacyId !in replaced -> script
                        // وصفة كتبها طبيب على هذا الهاتف تبقى عند صيدليته ولو سجّلها من جديد
                        s.isMine(script.doctorId) && !script.sample -> script.copy(pharmacyId = ready.id, pharmacyName = ready.displayName)
                        else -> null
                    }
                } + listOfNotNull(care?.script) +
                    if (pharmacy) listOf(Samples.pharmacyScript(ready, moment)) else emptyList(),
                drafts = if (account.type == ProviderType.DOCTOR) emptyList() else s.drafts,
                notices = s.notices.filterNot { it.forProvider && it.accountId in replaced },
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
        )
    }

    fun declineBooking(id: String) = current.update { s ->
        val booking = s.bookings.firstOrNull { it.id == id && it.isOpen } ?: return@update s
        val declined = s.mapBooking(id) { it.copy(status = BookingStatus.CANCELLED) }
        if (!booking.byMe) return@update declined
        declined.withNotice(
            "اعتذرت العيادة عن موعدك",
            "${booking.providerName}، ${Fmt.fullDate(booking.day)}. اختر موعداً آخر.",
        )
    }

    fun enterAttendanceCode(code: String): AttendanceCheck {
        val clinic = state.value.bookings.filter { it.providerId == state.value.providerAccount?.id }
        val result = BookingRules.checkAttendance(clinic, code, now().day)
        if (result is AttendanceCheck.Accepted) {
            current.update { s ->
                val attended = s.mapBooking(result.booking.id) { it.copy(status = BookingStatus.ATTENDED) }
                if (!result.booking.byMe) return@update attended
                attended.withNotice("تم تسجيل حضورك", "كيف كانت زيارتك عند ${result.booking.providerName}؟")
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
        marked.withNotice("سجّلت العيادة أنك لم تحضر", "إذا كنت قد حضرت، افتح الحجز وأخبرنا.")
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
        )
    }

    fun saveClinic(about: String, fee: Int, schedule: Schedule, deliveryFee: Int, nightDuty: Boolean) = updateAccount {
        it.copy(about = about.trim(), fee = fee, schedule = schedule, deliveryFee = deliveryFee, nightDuty = nightDuty)
    }

    fun putStock(item: StockItem) = updateAccount { account ->
        val exists = account.stock.any { it.medicineId == item.medicineId }
        account.copy(
            stock = if (exists) account.stock.map { if (it.medicineId == item.medicineId) item else it } else listOf(item) + account.stock,
        )
    }

    fun addCustomMedicine(name: String, form: String, price: Int, needsPrescription: Boolean) {
        val medicine = Medicine("my-${newId()}", name.trim(), "", form.trim(), "أدوية الصيدلية", needsPrescription)
        updateAccount { it.copy(customMedicines = it.customMedicines + medicine) }
        putStock(StockItem(medicine.id, price))
    }

    /** ينقص الكميات المسجّلة، ولا يمس دواءً لم يسجّل الصيدلي كميته. */
    private fun ProviderAccount.withdraw(boxes: List<Pair<String, Int>>): ProviderAccount = copy(
        stock = stock.map { item ->
            val taken = boxes.filter { (id, _) -> id == item.medicineId }.sumOf { (_, count) -> count }
            if (item.quantity == null) item else item.copy(quantity = (item.quantity - taken).coerceAtLeast(0))
        },
    )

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
            id = newId(), providerId = account.id, type = account.type, badge = badge.trim(), title = title.trim(),
            place = "${account.displayName} · ${account.area}", endsOnDay = endsOnDay, extra = extra.trim(),
        )
        account.copy(offers = listOf(offer) + account.offers)
    }

    fun removeOffer(id: String) = updateAccount { a -> a.copy(offers = a.offers.filterNot { it.id == id }) }

    fun quotePrescription(requestId: String, total: Int, note: String) = current.update { s ->
        val account = s.providerAccount ?: return@update s
        val request = s.prescriptions.firstOrNull { it.id == requestId } ?: return@update s
        val quote = Quote(account.id, account.displayName, total, note.trim())
        val quoted = s.copy(
            prescriptions = s.prescriptions.map { item ->
                if (item.id != requestId) {
                    item
                } else {
                    item.copy(quotes = listOf(quote) + item.quotes.filterNot { it.pharmacyId == account.id })
                }
            },
        )
        if (!request.byMe) return@update quoted
        quoted.withNotice("عرض سعر جديد", "${account.displayName}: ${Fmt.money(total)}")
    }

    // ———————————————————————— المراجعة ووصفة الطبيب ————————————————————————

    /** المراجعة كما هي محفوظة، أو صفحة فارغة إذا لم تُكتب بعد. */
    private fun AppState.savedDraft(bookingId: String): VisitDraft {
        val visit = visitOf(bookingId)
        val scripts = visit?.let { scriptsOf(it.id) }.orEmpty()
        // الوصفة التي لم تُصرف بعد أولى باختيار الصيدلية من وصفة انتهت
        val script = scripts.firstOrNull { it.status != ScriptStatus.DISPENSED } ?: scripts.firstOrNull()
        return VisitDraft(
            bookingId = bookingId, diagnosis = visit?.diagnosis.orEmpty(), advice = visit?.advice.orEmpty(),
            medicines = scripts.flatMap { it.medicines }.filter { !it.stopped }.map { it.waiting() }, pharmacyId = script?.pharmacyId.orEmpty(),
        )
    }

    /** العلاج كما كتبه الطبيب، بلا رد الصيدلية السابقة. */
    private fun PrescribedMedicine.waiting() = copy(given = Given.WAITING, quantity = 0, price = 0)

    /** يفتح المراجعة للكتابة، ويكمل ما بدأه الطبيب من قبل إن وُجد. */
    fun openDraft(bookingId: String) = current.update { s ->
        if (s.drafts.any { it.bookingId == bookingId }) s else s.copy(drafts = s.drafts + s.savedDraft(bookingId))
    }

    /** عند الخروج: تبقى المسودة إذا كُتب فيها شيء جديد فقط. */
    fun leaveDraft(bookingId: String) = current.update { s ->
        val unchanged = s.savedDraft(bookingId)
        s.copy(drafts = s.drafts.filterNot { it == unchanged })
    }

    fun editDraft(bookingId: String, change: (VisitDraft) -> VisitDraft) = current.update { s ->
        s.copy(drafts = s.drafts.map { if (it.bookingId == bookingId) change(it) else it })
    }

    fun dropDraft(bookingId: String) = current.update { s -> s.copy(drafts = s.drafts.filterNot { it.bookingId == bookingId }) }

    fun putMedicine(bookingId: String, medicine: PrescribedMedicine) = editDraft(bookingId) { draft ->
        val sorted = medicine.copy(id = medicine.id.ifEmpty { newId() }, times = medicine.times.distinct().sorted())
        val exists = draft.medicines.any { it.id == sorted.id }
        draft.copy(medicines = if (exists) draft.medicines.map { if (it.id == sorted.id) sorted else it } else draft.medicines + sorted)
    }

    fun removeMedicine(bookingId: String, id: String) =
        editDraft(bookingId) { draft -> draft.copy(medicines = draft.medicines.filterNot { it.id == id }) }

    /**
     * يحفظ المراجعة ويرسل وصفتها. ما لم يُصرف بعد يتغير بحرية، أما ما استلمه المراجع:
     * فتغيير جرعته يغيّر مواعيده، وحذفه يوقفه، والعلاج الجديد يذهب وحده إلى الصيدلية.
     */
    fun finishVisit(bookingId: String): String? {
        val before = state.value
        val draft = before.drafts.firstOrNull { it.bookingId == bookingId && it.ready } ?: return null
        val booking = before.bookings.firstOrNull { it.id == bookingId && it.status == BookingStatus.ATTENDED } ?: return null
        val account = before.providerAccount ?: return null
        val pharmacy = before.provider(draft.pharmacyId)
        val moment = now()
        val old = before.visitOf(bookingId)
        val scripts = old?.let { before.scriptsOf(it.id) }.orEmpty()
        val given = old?.let { before.givenIn(it.id) }.orEmpty()

        // العلاج نفسه بجرعة أخرى يبقى علاجاً واحداً، أما اسم آخر مكانه فهو إيقاف للأول وعلاج جديد
        val kept = given.mapNotNull { line -> draft.medicines.firstOrNull { it.id == line.id && it.isSameMedicine(line) }?.let { line to it } }
        val stopped = given.filter { line -> kept.none { it.first.id == line.id } }
        val changed = kept.filter { (was, now) -> was.waiting() != now.waiting() }
        val waiting = draft.medicines
            .filter { line -> kept.none { it.first.id == line.id } }
            .map { line -> if (stopped.any { it.id == line.id }) line.copy(id = newId()) else line }

        if (waiting.isNotEmpty() && pharmacy == null) return null

        val visitId = old?.id ?: newId()
        val changes = stopped.map { "أوقف ${it.name}" } +
            changed.map { (was, now) -> "غيّر ${was.name} إلى: ${now.dose} · ${now.schedule}. كان: ${was.dose} · ${was.schedule}" }
        val visit = Visit(
            id = visitId, bookingId = bookingId, doctorId = account.id, doctorName = account.displayName,
            specialty = account.specialty, patientName = booking.patientName, byMe = booking.byMe, relative = booking.relative,
            day = booking.day, minute = booking.minute, diagnosis = draft.diagnosis.trim(), advice = draft.advice.trim(),
            changes = changes.map { VisitChange(moment.day, moment.minute, it) } + old?.changes.orEmpty(),
        )

        val open = scripts.flatMap { it.notGiven }
        // علاجات لم تتغير وصيدلية لم تتغير: لا نرسل الوصفة نفسها مرة ثانية
        val sameOrder = waiting.map { it.waiting() } == open.map { it.waiting() } &&
            (waiting.isEmpty() || scripts.any { it.notGiven.isNotEmpty() && it.pharmacyId == draft.pharmacyId })
        val sent = if (waiting.isEmpty() || sameOrder || pharmacy == null) {
            null
        } else {
            DoctorScript(
                id = scripts.firstOrNull { it.given.isEmpty() }?.id ?: newId(), visitId = visitId, doctorId = account.id,
                doctorName = account.displayName, specialty = account.specialty, patientName = booking.patientName, byMe = booking.byMe,
                pharmacyId = pharmacy.id, pharmacyName = pharmacy.name, medicines = waiting.map { it.waiting() },
                day = moment.day, minute = moment.minute,
            )
        }
        val finished = scripts.mapNotNull { script ->
            val lines = script.medicines.filter { it.given == Given.YES || sameOrder }.map { line ->
                val now = changed.firstOrNull { it.first.id == line.id }?.second
                when {
                    stopped.any { it.id == line.id } -> line.copy(stopped = true)
                    now != null -> now.copy(given = line.given, quantity = line.quantity, price = line.price)
                    else -> line
                }
            }
            script.copy(medicines = lines).takeIf { lines.isNotEmpty() }
        }
        current.update { s ->
            val saved = s.copy(
                visits = listOf(visit) + s.visits.filterNot { it.id == visit.id },
                scripts = listOfNotNull(sent) + finished + s.scripts.filterNot { it.visitId == visit.id },
                drafts = s.drafts.filterNot { it.bookingId == bookingId },
                treatments = s.treatments.changedBy(stopped, changed, moment),
            )
            val told = if (booking.byMe) {
                val news = changes + listOfNotNull(sent?.let { "الوصفة في الطريق إلى ${it.pharmacyName}" })
                saved.withNotice(
                    when {
                        changes.isNotEmpty() -> "غيّر ${account.displayName} علاجك"
                        old == null -> "كتب ${account.displayName} مراجعتك"
                        else -> "عدّل ${account.displayName} مراجعتك"
                    },
                    if (news.isEmpty()) "التشخيص محفوظ في مراجعاتك." else news.joinToString(". ") + ".",
                )
            } else {
                saved
            }
            if (sent != null && s.isMine(sent.pharmacyId)) told.scriptArrived(sent) else told
        }
        return visit.id
    }

    private fun PrescribedMedicine.isSameMedicine(other: PrescribedMedicine) = medicineId == other.medicineId && name == other.name

    /** العلاج الموقوف يتوقف الآن. وتغيير الجرعة أو المواعيد أو المدة يبدأ من الجرعة القادمة، والمدة تُحسب من اليوم. */
    private fun List<Treatment>.changedBy(
        stopped: List<PrescribedMedicine>,
        changed: List<Pair<PrescribedMedicine, PrescribedMedicine>>,
        moment: Moment,
    ): List<Treatment> {
        val started = mutableListOf<Treatment>()
        val updated = map { treatment ->
            val change = changed.firstOrNull { it.first.id == treatment.line }
            when {
                treatment.stoppedByDoctor -> treatment
                stopped.any { it.id == treatment.line } -> treatment.stopped(moment)
                change == null -> treatment
                change.first.sameDoses(change.second) -> treatment.copy(food = change.second.food, note = change.second.note)
                else -> {
                    started += Treatments.start(change.second, treatment.visitId, treatment.person, moment).copy(id = newId(), lineId = treatment.line)
                    treatment.stopped(moment)
                }
            }
        }
        return started + updated
    }

    private fun Treatment.stopped(moment: Moment) = copy(stoppedOn = stoppedOn ?: moment.day, stoppedByDoctor = true)

    private fun PrescribedMedicine.sameDoses(other: PrescribedMedicine) = dose == other.dose && times == other.times && days == other.days

    private fun AppState.scriptArrived(script: DoctorScript): AppState =
        withNotice("وصفة طبيب", "${script.doctorName}، للمراجع ${script.patientName}", script.pharmacyId)

    /** ما قرره الصيدلي لعلاج واحد بعد تدقيقه. */
    data class Decision(val id: String, val given: Boolean, val quantity: Int = 1, val price: Int = 0)

    /** يسجّل ما صُرف فعلاً، وينقص الكمية، ويبدأ مواعيد العلاج عند المراجع. */
    fun dispense(scriptId: String, decisions: List<Decision>) = current.update { s ->
        val script = s.scripts.firstOrNull { it.id == scriptId && it.status == ScriptStatus.SENT } ?: return@update s
        val chosen = decisions.associateBy { it.id }
        val medicines = script.medicines.map { medicine ->
            val decision = chosen[medicine.id]
            if (decision?.given == true) {
                medicine.copy(given = Given.YES, quantity = decision.quantity.coerceAtLeast(1), price = decision.price)
            } else {
                medicine.copy(given = Given.NO)
            }
        }
        val done = script.copy(
            medicines = medicines,
            status = if (medicines.any { it.given == Given.YES }) ScriptStatus.DISPENSED else ScriptStatus.UNAVAILABLE,
        )
        val saved = s
            .copy(scripts = s.scripts.map { if (it.id == scriptId) done else it })
            .mapAccount(script.pharmacyId) { account ->
                account.withdraw(done.given.map { it.medicineId to it.quantity })
            }
        val reported = if (s.isMine(script.doctorId)) {
            saved.withNotice("ردّت الصيدلية على وصفتك", "${script.pharmacyName}: ${summary(done)} للمراجع ${script.patientName}", script.doctorId)
        } else {
            saved
        }
        if (!script.byMe) return@update reported
        val person = s.visits.firstOrNull { it.id == script.visitId }?.let { if (it.relative.isEmpty()) "" else "${it.relative} ${it.patientName}" }.orEmpty()
        val started = done.given.map { Treatments.start(it, script.visitId, person, now()) }
        reported
            .copy(treatments = started + reported.treatments)
            .withNotice(
                if (started.isEmpty()) "وصفتك غير متوفرة في ${script.pharmacyName}" else "صُرف علاجك في ${script.pharmacyName}",
                if (started.isEmpty()) "اختر صيدلية أخرى من مراجعتك." else "${summary(done)}. تجد مواعيد كل علاج في «علاجي».",
            )
    }

    private fun summary(script: DoctorScript): String {
        val missing = script.notGiven.size
        return when {
            missing == 0 -> "صُرف ${Fmt.medicines(script.given.size)}"
            script.given.isEmpty() -> "لا يتوفر شيء من الوصفة"
            else -> "صُرف ${Fmt.medicines(script.given.size)}، ولم يتوفر ${Fmt.medicines(missing)}"
        }
    }

    /** ينقل المراجع ما لم يُصرف بعد إلى صيدلية أخرى، إذا لم يتوفر الدواء في صيدلية الطبيب. */
    fun moveScript(scriptId: String, pharmacyId: String): String? {
        val before = state.value
        val script = before.scripts.firstOrNull { it.id == scriptId } ?: return null
        val pharmacy = before.provider(pharmacyId) ?: return null
        val rest = script.notGiven
        if (rest.isEmpty() || pharmacyId == script.pharmacyId) return null
        val moment = now()
        val moved = script.copy(
            id = newId(), pharmacyId = pharmacy.id, pharmacyName = pharmacy.name, status = ScriptStatus.SENT,
            medicines = rest.map { it.waiting() }, day = moment.day, minute = moment.minute,
        )
        current.update { s ->
            val kept = script.copy(medicines = script.given).takeIf { it.medicines.isNotEmpty() }
            val changed = s.copy(scripts = listOf(moved) + s.scripts.mapNotNull { if (it.id == scriptId) kept else it })
            val told = if (script.status == ScriptStatus.SENT && s.isMine(script.pharmacyId)) {
                changed.withNotice("نقل المراجع وصفته", "${script.patientName} اختار صيدلية أخرى", script.pharmacyId)
            } else {
                changed
            }
            if (pharmacy.mine) told.scriptArrived(moved) else told
        }
        return moved.id
    }

    /** للتجربة فقط: الصيدليات المثال لا يوجد فيها من يصرف الوصفة. */
    fun tryDispense(scriptId: String) {
        val s = state.value
        val script = s.scripts.firstOrNull { it.id == scriptId && !s.isMine(it.pharmacyId) } ?: return
        val today = now().day
        val stock = s.provider(script.pharmacyId)?.stock.orEmpty().filter { it.canSell(today) }.associateBy { it.medicineId }
        dispense(
            scriptId,
            script.medicines.map { medicine ->
                val item = stock[medicine.medicineId]
                Decision(medicine.id, given = item != null, price = item?.price ?: 0)
            },
        )
    }

    // ———————————————————————— علاج المراجع ————————————————————————

    private fun updateTreatment(id: String, change: (Treatment) -> Treatment) = current.update { s ->
        s.copy(treatments = s.treatments.map { if (it.id == id) change(it) else it })
    }

    fun setTaken(dose: Dose, taken: Boolean) = updateTreatment(dose.treatment.id) {
        it.copy(taken = if (taken) it.taken + dose.key else it.taken - dose.key)
    }

    /** زر «أخذته» في التذكير: يشمل كل علاجات هذا الوقت. */
    fun markTaken(day: Long, minute: Int) = state.value.dosesOn(day).filter { it.minute == minute }.forEach { setTaken(it, true) }

    /** يغيّر المراجع الساعة لتناسب يومه، ويبقى عدد الجرعات كما كتبه الطبيب. */
    fun setTimes(id: String, times: List<Int>) = updateTreatment(id) {
        val sorted = times.distinct().sorted()
        if (sorted.size == it.times.size) it.copy(times = sorted) else it
    }

    fun stopTreatment(id: String) = updateTreatment(id) { it.copy(stoppedOn = now().day) }

    fun resumeTreatment(id: String) = updateTreatment(id) { if (it.stoppedByDoctor) it else it.copy(stoppedOn = null) }

    private companion object {
        const val MAX_NOTICES = 60
        const val MAX_QUANTITY = 20
    }
}
