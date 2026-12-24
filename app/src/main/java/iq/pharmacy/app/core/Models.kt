package iq.pharmacy.app.core

import kotlinx.serialization.Serializable

/** وقت الهاتف مقسوماً كما تحتاجه القواعد: اليوم، والدقيقة من اليوم، والوقت المطلق. */
data class Moment(val day: Long, val minute: Int, val millis: Long)

@Serializable
enum class ProviderType(val label: String, val plural: String) {
    DOCTOR("طبيب", "أطباء"),
    PHARMACY("صيدلية", "صيدليات"),
    LAB("مختبر", "مختبرات"),
    RADIOLOGY("أشعة وسونار", "أشعة وسونار"),
    HOSPITAL("مستشفى أهلي", "مستشفيات أهلية"),
    ;

    /** الصيدلية وحدها تستقبل طلبات، والباقي يستقبل حجوزات. */
    val takesBookings: Boolean get() = this != PHARMACY
}

@Serializable
enum class Mode { WELCOME, GUEST, PATIENT, PROVIDER }

@Serializable
enum class Appearance(val label: String) {
    SYSTEM("حسب الهاتف"),
    LIGHT("فاتح"),
    DARK("داكن"),
}

@Serializable
data class Medicine(
    val id: String,
    val nameAr: String,
    val nameEn: String,
    val form: String,
    val category: String,
    val needsPrescription: Boolean = false,
    /** الأسماء التجارية المعروفة، بالعربية والإنجليزية. */
    val brands: String = "",
)

@Serializable
data class StockItem(val medicineId: String, val price: Int, val available: Boolean = true)

@Serializable
data class Service(val id: String, val name: String, val price: Int)

/** أيام الدوام بترقيم ISO: الاثنين 1 والأحد 7. الجمعة (5) عطلة افتراضياً. */
@Serializable
data class Schedule(
    val days: Set<Int> = setOf(1, 2, 3, 4, 6, 7),
    val startMinute: Int = 16 * 60,
    val endMinute: Int = 21 * 60,
    val slotMinutes: Int = 30,
)

@Serializable
data class Provider(
    val id: String,
    val type: ProviderType,
    val name: String,
    val governorate: String,
    val area: String,
    val specialty: String = "",
    val about: String = "",
    val distanceKm: Double? = null,
    val fee: Int = 0,
    val schedule: Schedule = Schedule(),
    val rating: Double = 0.0,
    val ratingCount: Int = 0,
    val confirmedVisits: Int = 0,
    val services: List<Service> = emptyList(),
    val stock: List<StockItem> = emptyList(),
    val deliveryFee: Int = 0,
    val nightDuty: Boolean = false,
    val homeVisit: Boolean = false,
    val mine: Boolean = false,
)

@Serializable
data class Offer(
    val id: String,
    val providerId: String,
    val type: ProviderType,
    val badge: String,
    val title: String,
    val place: String,
    val endsOnDay: Long,
    val extra: String = "",
)

@Serializable
data class Address(
    val id: String,
    val title: String,
    val governorate: String,
    val area: String,
    val details: String,
) {
    val oneLine: String get() = listOf(governorate, area, details).filter { it.isNotBlank() }.joinToString(" · ")
}

@Serializable
data class FamilyMember(
    val id: String,
    val name: String,
    val relation: String,
    val phone: String = "",
)

@Serializable
data class Profile(
    val name: String,
    val phone: String = "",
    val email: String = "",
    val passwordHash: String = "",
    val photo: String? = null,
    val addresses: List<Address> = emptyList(),
    val family: List<FamilyMember> = emptyList(),
)

@Serializable
enum class BookingStatus {
    /** حدد الطبيب الجلسة التالية وينتظر موافقة المراجع. */
    NEEDS_PATIENT,

    /** حجز المراجع وينتظر تأكيد العيادة. */
    NEEDS_PROVIDER,
    CONFIRMED,
    ATTENDED,
    NO_SHOW,

    /** العيادة لم تسجّل الحضور والمراجع يقول إنه حضر. */
    DISPUTED,
    CANCELLED,
}

@Serializable
data class Booking(
    val id: String,
    val providerId: String,
    val providerName: String,
    val providerType: ProviderType,
    val detail: String,
    val area: String,
    val price: Int,
    val patientName: String,
    /** حجزه صاحب هذا الهاتف، وليس مراجعاً مثالاً في لوحة العيادة. */
    val byMe: Boolean,
    val relative: String = "",
    val day: Long,
    val minute: Int,
    val code: String,
    val status: BookingStatus,
    val session: Int = 1,
    val sessionsTotal: Int = 1,
    val stars: Int = 0,
    /** أجاب المراجع عن سؤال «هل حضرت؟»، فلا يتكرر السؤال. */
    val answered: Boolean = false,
    val sample: Boolean = false,
) {
    val isOpen: Boolean
        get() = status == BookingStatus.NEEDS_PATIENT ||
            status == BookingStatus.NEEDS_PROVIDER ||
            status == BookingStatus.CONFIRMED
}

@Serializable
data class CartLine(val medicineId: String, val quantity: Int)

@Serializable
data class Cart(val pharmacyId: String? = null, val lines: List<CartLine> = emptyList()) {
    val count: Int get() = lines.sumOf { it.quantity }
}

@Serializable
enum class OrderStatus { SENT, ACCEPTED, PREPARING, ON_THE_WAY, DELIVERED, REJECTED, CANCELLED }

@Serializable
data class OrderLine(val medicineId: String, val name: String, val price: Int, val quantity: Int)

@Serializable
data class Order(
    val id: String,
    val number: Int,
    val pharmacyId: String,
    val pharmacyName: String,
    val customerName: String,
    val byMe: Boolean,
    val lines: List<OrderLine>,
    val delivery: Boolean,
    val deliveryFee: Int,
    val address: String,
    val note: String = "",
    val prescriptionImage: String? = null,
    val status: OrderStatus = OrderStatus.SENT,
    val rejectReason: String = "",
    val day: Long,
    val stars: Int = 0,
    val sample: Boolean = false,
) {
    val subtotal: Int get() = lines.sumOf { it.price * it.quantity }
    val total: Int get() = subtotal + if (delivery) deliveryFee else 0
    val isOpen: Boolean
        get() = status != OrderStatus.DELIVERED &&
            status != OrderStatus.REJECTED &&
            status != OrderStatus.CANCELLED
}

@Serializable
data class Quote(
    val pharmacyId: String,
    val pharmacyName: String,
    val total: Int,
    val note: String,
    val distanceKm: Double? = null,
)

@Serializable
data class PrescriptionRequest(
    val id: String,
    val customerName: String,
    val byMe: Boolean,
    val image: String?,
    val note: String,
    val day: Long,
    val quotes: List<Quote> = emptyList(),
    val orderId: String? = null,
    val sample: Boolean = false,
)

@Serializable
data class Notice(
    val id: String,
    val title: String,
    val body: String,
    val millis: Long,
    val forProvider: Boolean,
    val read: Boolean = false,
)

@Serializable
data class ProviderAccount(
    val type: ProviderType,
    val ownerName: String,
    val facilityName: String = "",
    val specialty: String = "",
    val governorate: String,
    val area: String,
    val phone: String,
    val licensePhoto: String? = null,
    val freeFromDay: Long,
    val about: String = "",
    val fee: Int = 15_000,
    val schedule: Schedule = Schedule(),
    val services: List<Service> = emptyList(),
    val stock: List<StockItem> = emptyList(),
    val customMedicines: List<Medicine> = emptyList(),
    val offers: List<Offer> = emptyList(),
    val deliveryFee: Int = 2_000,
    val nightDuty: Boolean = false,
    val disputes: Int = 0,
) {
    val displayName: String
        get() = when {
            type != ProviderType.DOCTOR -> facilityName
            ownerName.startsWith("د.") -> ownerName
            else -> "د. $ownerName"
        }
}

@Serializable
data class AppState(
    val mode: Mode = Mode.WELCOME,
    val profile: Profile? = null,
    val providerAccount: ProviderAccount? = null,
    val governorate: String = "بغداد",
    val area: String = "الكرادة",
    val appearance: Appearance = Appearance.SYSTEM,
    val remindersOn: Boolean = false,
    val cart: Cart = Cart(),
    val orders: List<Order> = emptyList(),
    val prescriptions: List<PrescriptionRequest> = emptyList(),
    val bookings: List<Booking> = emptyList(),
    val notices: List<Notice> = emptyList(),
    val nextOrderNumber: Int = 10_483,
) {
    /** المراجع المسجّل. الزائر يتصفح فقط ولا يحجز ولا يطلب. */
    val isRegistered: Boolean get() = profile != null && mode != Mode.GUEST
    val hasSamples: Boolean
        get() = orders.any { it.sample && it.byMe } || bookings.any { it.sample && it.byMe }
}

/** معرّف حساب مقدم الخدمة المسجّل على هذا الهاتف داخل دليل البحث. */
const val MY_PROVIDER_ID = "me"
