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
) {
    /** الاسم العلمي والعبوة. الدواء الذي أضافه الصيدلي بيده لا اسم علمياً له. */
    val details: String get() = if (nameEn.isBlank()) form else "${Fmt.latin(nameEn)} · $form"
}

@Serializable
data class StockItem(
    val medicineId: String,
    val price: Int,
    /** يوقفه الصيدلي بيده، حتى لو بقيت منه كمية. */
    val available: Boolean = true,
    /** عدد العلب المتبقية، أو null إذا لم يسجّلها الصيدلي. */
    val quantity: Int? = null,
    /** آخر يوم في صلاحية العلب الموجودة. */
    val expiresOn: Long? = null,
) {
    /** لا يُباع دواء انتهت صلاحيته، حتى لو بقيت منه كمية. */
    fun canSell(today: Long): Boolean = available && quantity != 0 && !isExpired(today)

    fun isExpired(today: Long): Boolean = expiresOn != null && expiresOn < today
}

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

/**
 * الدوام الذي يبدأ به الحساب الجديد، ثم يعدّله صاحبه.
 * واسع في النسخة التجريبية، ليستطيع المستخدم أن يحجز عند نفسه ويجرّب المراجعة في أي يوم وأي ساعة.
 */
fun firstSchedule(): Schedule = Schedule(days = (1..7).toSet(), startMinute = 8 * 60, endMinute = 23 * 60 + 30)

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
    /** موقع المكان كما حدده صاحبه بالـGPS، ومعه أقرب نقطة دالة. */
    val point: GeoPoint? = null,
    val landmark: String = "",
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
    val point: GeoPoint? = null,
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
    /** أدوية تسبب له حساسية. يراها الطبيب عند كتابة الوصفة. */
    val allergies: String = "",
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
    val allergies: String = "",
    val sample: Boolean = false,
) {
    /** «ابني يوسف»، أو فارغ إذا كان الحجز لصاحب الهاتف نفسه. */
    val person: String get() = if (relative.isEmpty()) "" else "$relative $patientName"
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
    /** باب الزبون على الخريطة، للمندوب. */
    val point: GeoPoint? = null,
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
    /** الحساب الذي يخصه الإشعار، لأن الهاتف قد يحمل حساب عيادة وحساب صيدلية. */
    val accountId: String = MY_PROVIDER_ID,
)

@Serializable
data class ProviderAccount(
    val id: String = MY_PROVIDER_ID,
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
    val point: GeoPoint? = null,
    val landmark: String = "",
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
    /** حساب مقدم الخدمة المفتوح الآن. */
    val providerAccount: ProviderAccount? = null,
    val otherAccounts: List<ProviderAccount> = emptyList(),
    val governorate: String = "بغداد",
    val area: String = "الكرادة",
    /** موقع المراجع بالـGPS، أو null إذا اختاره يدوياً أو لم يحدده بعد. */
    val point: GeoPoint? = null,
    /** يتجدد الموقع بالـGPS عند فتح التطبيق، حتى يختار المراجع مكاناً آخر بيده. */
    val autoLocation: Boolean = true,
    val appearance: Appearance = Appearance.SYSTEM,
    val remindersOn: Boolean = false,
    val cart: Cart = Cart(),
    val orders: List<Order> = emptyList(),
    val prescriptions: List<PrescriptionRequest> = emptyList(),
    val bookings: List<Booking> = emptyList(),
    val visits: List<Visit> = emptyList(),
    val scripts: List<DoctorScript> = emptyList(),
    val drafts: List<VisitDraft> = emptyList(),
    val treatments: List<Treatment> = emptyList(),
    val notices: List<Notice> = emptyList(),
    val nextOrderNumber: Int = 10_483,
) {
    /** المراجع المسجّل. الزائر يتصفح فقط ولا يحجز ولا يطلب. */
    val isRegistered: Boolean get() = profile != null && mode != Mode.GUEST
    val hasSamples: Boolean
        get() = orders.any { it.sample && it.byMe } || bookings.any { it.sample && it.byMe } || visits.any { it.sample && it.byMe }

    /** كل حسابات مقدم الخدمة على هذا الهاتف: قد يكون لصاحبه عيادة وصيدلية معاً. */
    val accounts: List<ProviderAccount> get() = listOfNotNull(providerAccount) + otherAccounts

    fun account(id: String): ProviderAccount? = accounts.firstOrNull { it.id == id }

    fun isMine(providerId: String): Boolean = account(providerId) != null
}

/** معرّف الحساب في أول نسخة تجريبية، حين كان الهاتف يحمل حساباً واحداً. */
const val MY_PROVIDER_ID = "me"

/** معرّف حساب من هذا النوع على هذا الهاتف. حساب واحد لكل نوع يكفي للتجربة. */
fun accountIdFor(type: ProviderType): String = "$MY_PROVIDER_ID-${type.name.lowercase()}"
