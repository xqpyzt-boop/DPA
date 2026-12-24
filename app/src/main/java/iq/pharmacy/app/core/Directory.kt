package iq.pharmacy.app.core

/** دليل البحث: مقدمو الخدمة المثال، ومعهم حساب مقدم الخدمة المسجّل على هذا الهاتف. */
fun AppState.providers(): List<Provider> {
    val catalog = DemoCatalog.providers.map { provider ->
        val mine = if (provider.type.takesBookings) {
            bookings.filter { it.byMe && it.providerId == provider.id }.map { it.stars }
        } else {
            orders.filter { it.byMe && it.pharmacyId == provider.id }.map { it.stars }
        }
        provider.withStars(mine.filter { it > 0 })
    }
    val account = providerAccount ?: return catalog
    // الحساب الموقوف بسبب الخلافات لا يظهر في البحث ولا يُحجز عنده
    if (BookingRules.standing(account.disputes) == Standing.SUSPENDED) return catalog
    val own = Provider(
        id = MY_PROVIDER_ID, type = account.type, name = account.displayName, governorate = account.governorate,
        area = account.area, specialty = account.specialty, about = account.about, fee = account.fee,
        schedule = account.schedule, services = account.services, stock = account.stock,
        deliveryFee = account.deliveryFee, nightDuty = account.nightDuty, mine = true,
        confirmedVisits = if (account.type.takesBookings) {
            bookings.count { it.providerId == MY_PROVIDER_ID && it.status == BookingStatus.ATTENDED }
        } else {
            orders.count { it.pharmacyId == MY_PROVIDER_ID && it.status == OrderStatus.DELIVERED }
        },
    )
    val stars = if (account.type.takesBookings) {
        bookings.filter { it.providerId == MY_PROVIDER_ID }.map { it.stars }
    } else {
        orders.filter { it.pharmacyId == MY_PROVIDER_ID }.map { it.stars }
    }
    return listOf(own.withStars(stars.filter { it > 0 })) + catalog
}

private fun Provider.withStars(stars: List<Int>): Provider {
    if (stars.isEmpty()) return this
    val count = ratingCount + stars.size
    return copy(rating = (rating * ratingCount + stars.sum()) / count, ratingCount = count)
}

fun AppState.provider(id: String): Provider? = providers().firstOrNull { it.id == id }

fun AppState.medicines(): List<Medicine> = DemoCatalog.medicines + providerAccount?.customMedicines.orEmpty()

fun AppState.medicine(id: String): Medicine? = medicines().firstOrNull { it.id == id }

data class PharmacyPrice(val pharmacy: Provider, val price: Int)

/** الصيدليات التي يتوفر عندها الدواء الآن، من الأرخص إلى الأغلى. */
fun AppState.pricesOf(medicineId: String): List<PharmacyPrice> = providers()
    .filter { it.type == ProviderType.PHARMACY }
    .mapNotNull { pharmacy ->
        pharmacy.stock.firstOrNull { it.medicineId == medicineId && it.available }
            ?.let { PharmacyPrice(pharmacy, it.price) }
    }
    .sortedWith(compareBy({ it.price }, { it.pharmacy.distanceKm ?: 0.0 }))

fun AppState.offers(today: Long): List<Offer> =
    (providerAccount?.offers.orEmpty() + DemoCatalog.offers(today)).filter { it.endsOnDay >= today }

/** أسطر السلة بأسعار الصيدلية الحالية. */
fun AppState.cartLines(): List<OrderLine> {
    val pharmacy = cart.pharmacyId?.let { provider(it) } ?: return emptyList()
    return cart.lines.mapNotNull { line ->
        val item = pharmacy.stock.firstOrNull { it.medicineId == line.medicineId && it.available }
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
    if (providerId == MY_PROVIDER_ID) return booked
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

fun AppState.unreadNotices(forProvider: Boolean): Int = notices.count { it.forProvider == forProvider && !it.read }

/** ما استُهلك من الباقة: الطلبات المقبولة للصيدلية، والحجوزات المثبتة لغيرها. */
fun AppState.usedUnits(): Int {
    val type = providerAccount?.type ?: return 0
    return if (type == ProviderType.PHARMACY) {
        orders.count {
            it.pharmacyId == MY_PROVIDER_ID && it.status != OrderStatus.SENT &&
                it.status != OrderStatus.REJECTED && it.status != OrderStatus.CANCELLED
        }
    } else {
        bookings.count { it.providerId == MY_PROVIDER_ID && it.status == BookingStatus.ATTENDED }
    }
}
