package iq.pharmacy.app.core

/** دليل البحث: مقدمو الخدمة المثال، ومعهم حسابات مقدم الخدمة المسجّلة على هذا الهاتف. */
fun AppState.providers(): List<Provider> {
    val catalog = DemoCatalog.providers.map { provider ->
        val mine = if (provider.type.takesBookings) {
            bookings.filter { it.byMe && it.providerId == provider.id }.map { it.stars }
        } else {
            orders.filter { it.byMe && it.pharmacyId == provider.id }.map { it.stars }
        }
        provider.withStars(mine.filter { it > 0 })
    }
    // الحساب الموقوف بسبب الخلافات لا يظهر في البحث ولا يُحجز عنده
    return accounts.filter { BookingRules.standing(it.disputes) != Standing.SUSPENDED }.map { asProvider(it) } + catalog.map { it.near(point) }
}

/** أمثلة الدليل بلا عنوان حقيقي، فنقيس بعدها من مركز منطقتها. */
private fun Provider.near(from: GeoPoint?): Provider {
    val centre = from?.let { Places.centreOf(governorate, area) } ?: return this
    return copy(distanceKm = from.kmTo(centre))
}

private fun AppState.asProvider(account: ProviderAccount): Provider {
    val own = Provider(
        id = account.id, type = account.type, name = account.displayName, governorate = account.governorate,
        area = account.area, specialty = account.specialty, about = account.about, fee = account.fee,
        schedule = account.schedule, services = account.services, stock = account.stock,
        deliveryFee = account.deliveryFee, nightDuty = account.nightDuty, mine = true,
        point = account.point, landmark = account.landmark,
        distanceKm = account.point?.let { place -> point?.kmTo(place) },
        confirmedVisits = if (account.type.takesBookings) {
            bookings.count { it.providerId == account.id && it.status == BookingStatus.ATTENDED }
        } else {
            orders.count { it.pharmacyId == account.id && it.status == OrderStatus.DELIVERED }
        },
    )
    val stars = if (account.type.takesBookings) {
        bookings.filter { it.providerId == account.id }.map { it.stars }
    } else {
        orders.filter { it.pharmacyId == account.id }.map { it.stars }
    }
    return own.withStars(stars.filter { it > 0 })
}

private fun Provider.withStars(stars: List<Int>): Provider {
    if (stars.isEmpty()) return this
    val count = ratingCount + stars.size
    return copy(rating = (rating * ratingCount + stars.sum()) / count, ratingCount = count)
}

fun AppState.provider(id: String): Provider? = providers().firstOrNull { it.id == id }

fun AppState.medicines(): List<Medicine> = DemoCatalog.medicines + accounts.flatMap { it.customMedicines }

fun AppState.medicine(id: String): Medicine? = medicines().firstOrNull { it.id == id }

data class PharmacyPrice(val pharmacy: Provider, val price: Int)

/** الصيدليات التي يتوفر عندها الدواء الآن، من الأرخص إلى الأغلى. */
fun AppState.pricesOf(medicineId: String, today: Long): List<PharmacyPrice> = providers()
    .filter { it.type == ProviderType.PHARMACY }
    .mapNotNull { pharmacy ->
        pharmacy.stock.firstOrNull { it.medicineId == medicineId && it.canSell(today) }
            ?.let { PharmacyPrice(pharmacy, it.price) }
    }
    .sortedWith(compareBy({ it.price }, { it.pharmacy.distanceKm ?: 0.0 }))

fun AppState.offers(today: Long): List<Offer> =
    (accounts.flatMap { it.offers } + DemoCatalog.offers(today)).filter { it.endsOnDay >= today }

/** أسطر السلة بأسعار الصيدلية الحالية. */
fun AppState.cartLines(today: Long): List<OrderLine> {
    val pharmacy = cart.pharmacyId?.let { provider(it) } ?: return emptyList()
    return cart.lines.mapNotNull { line ->
        val item = pharmacy.stock.firstOrNull { it.medicineId == line.medicineId && it.canSell(today) }
        val medicine = medicine(line.medicineId)
        if (item == null || medicine == null) null else OrderLine(medicine.id, medicine.nameAr, item.price, line.quantity)
    }
}

fun AppState.cartNeedsPrescription(): Boolean =
    cart.lines.any { line -> medicine(line.medicineId)?.needsPrescription == true }

/** مواعيد لا يمكن حجزها: المحجوزة فعلاً، ومواعيد مثال مشغولة عند العيادات المثال. */
fun AppState.takenSlots(providerId: String, day: Long): Set<Int> {
    val booked = bookings
        .filter { it.providerId == providerId && it.day == day && it.status != BookingStatus.CANCELLED }
        .map { it.minute }
        .toSet()
    if (isMine(providerId)) return booked
    val seed = providerId.sumOf { it.code } + day.toInt()
    return booked + (0 until 48).filter { (it * 7 + seed) % 4 == 0 }.map { it * 30 }
}

fun AppState.usedCodes(providerId: String): Set<String> =
    bookings.filter { it.providerId == providerId }.map { it.code }.toSet()

private fun AppState.upcoming(today: Long): List<Booking> = bookings
    .filter { it.byMe && it.isOpen && it.day >= today }
    .sortedWith(compareBy({ it.day }, { it.minute }))

/** أقرب موعد للمراجع. موعد اليوم يبقى ظاهراً حتى يُسجَّل حضوره أو ينتهي اليوم. */
fun AppState.nextBooking(today: Long): Booking? = upcoming(today).firstOrNull()

/** الجلسات التي حدّدها الطبيب وتنتظر تأكيد المراجع، ما عدا الموعد الأقرب لأنه ظاهر وحده. */
fun AppState.sessionsToConfirm(today: Long): List<Booking> =
    upcoming(today).drop(1).filter { it.status == BookingStatus.NEEDS_PATIENT }

/** إشعارات المراجع، أو إشعارات حساب مقدم الخدمة المفتوح الآن. */
fun AppState.noticesFor(provider: Boolean): List<Notice> =
    notices.filter { it.forProvider == provider && (!provider || it.accountId == providerAccount?.id) }

fun AppState.unreadNotices(forProvider: Boolean): Int = noticesFor(forProvider).count { !it.read }

/** ما استُهلك من الباقة: الطلبات المقبولة للصيدلية، والحجوزات المثبتة لغيرها. */
fun AppState.usedUnits(): Int {
    val account = providerAccount ?: return 0
    return if (account.type == ProviderType.PHARMACY) {
        orders.count {
            it.pharmacyId == account.id && it.status != OrderStatus.SENT &&
                it.status != OrderStatus.REJECTED && it.status != OrderStatus.CANCELLED
        }
    } else {
        bookings.count { it.providerId == account.id && it.status == BookingStatus.ATTENDED }
    }
}
