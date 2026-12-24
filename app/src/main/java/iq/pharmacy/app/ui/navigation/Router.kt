package iq.pharmacy.app.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.Lifecycle
import androidx.navigation.NavHostController
import iq.pharmacy.app.core.AppState
import iq.pharmacy.app.core.ProviderType
import iq.pharmacy.app.data.AppContainer
import iq.pharmacy.app.data.Notifications

val LocalApp = staticCompositionLocalOf<AppContainer> { error("AppContainer is not provided") }
val LocalRouter = staticCompositionLocalOf<Router> { error("Router is not provided") }

object Routes {
    const val WELCOME = "welcome"
    const val LOGIN = "login"
    const val PATIENT_SIGNUP = "patient-signup"
    const val PROVIDER_SIGNUP = "provider-signup"
    const val VERIFY_PHONE = "verify-phone"
    const val PATIENT = "patient"
    /** حساب المراجع مفتوحاً على «علاجي»، عند الضغط على تذكير جرعة. */
    const val CARE = "care"
    const val PROVIDER = "provider"

    const val SEARCH = "search"
    const val CART = "cart"
    const val NEW_ADDRESS = "new-address"
    const val PRESCRIPTION = "prescription"
    const val EMERGENCY = "emergency"
    const val FAMILY = "family"
    const val ADDRESSES = "addresses"
    const val PROFILE = "profile"
    const val PASSWORD = "password"
    const val SUPPORT = "support"

    const val ATTENDANCE_CODE = "attendance-code"
    const val CLINIC_SETTINGS = "clinic-settings"
    const val PLACE = "place"
    const val BILLING = "billing"
    const val NEW_STOCK = "new-stock"
    const val NEW_OFFER = "new-offer"
    const val POS = "pos"

    const val ID = "id"
    const val EXTRA = "extra"

    const val DIRECTORY = "directory/{$ID}"
    const val MEDICINE = "medicine/{$ID}"
    const val PROFILE_OF = "profile-of/{$ID}"
    const val BOOK = "book/{$ID}?$EXTRA={$EXTRA}"
    const val MOVE = "move/{$ID}"
    const val BOOKING = "booking/{$ID}"
    const val ORDER = "order/{$ID}"
    const val QUOTES = "quotes/{$ID}"
    const val NOTICES = "notices/{$ID}"
    const val PAGE = "page/{$ID}"
    const val NEXT_SESSION = "next-session/{$ID}"
    const val CLINIC_BOOKING = "clinic-booking/{$ID}"
    const val PHARMACY_ORDER = "pharmacy-order/{$ID}"
    const val STOCK_ITEM = "stock-item/{$ID}"
    const val DISPENSE = "dispense/{$ID}"
    const val VISIT_EDITOR = "visit-editor/{$ID}"
    const val VISIT_MEDICINE = "visit-medicine/{$ID}?$EXTRA={$EXTRA}"
    const val VISIT_PHARMACY = "visit-pharmacy/{$ID}"
    const val RECORD = "record/{$ID}"
    const val VISIT = "visit/{$ID}"
    const val MOVE_SCRIPT = "move-script/{$ID}"
    const val TREATMENT = "treatment/{$ID}"

    fun directory(type: ProviderType) = "directory/${type.name}"
    fun medicine(id: String) = "medicine/$id"
    fun profileOf(id: String) = "profile-of/$id"
    fun book(providerId: String, serviceId: String? = null) = "book/$providerId?$EXTRA=${serviceId.orEmpty()}"
    fun move(bookingId: String) = "move/$bookingId"
    fun booking(id: String) = "booking/$id"
    fun order(id: String) = "order/$id"
    fun quotes(id: String) = "quotes/$id"
    fun notices(forProvider: Boolean) = "notices/${if (forProvider) PROVIDER else PATIENT}"
    fun page(page: String) = "page/$page"
    fun nextSession(bookingId: String) = "next-session/$bookingId"
    fun clinicBooking(id: String) = "clinic-booking/$id"
    fun pharmacyOrder(id: String) = "pharmacy-order/$id"
    fun stockItem(medicineId: String) = "stock-item/$medicineId"
    fun dispense(scriptId: String) = "dispense/$scriptId"
    fun visitEditor(bookingId: String) = "visit-editor/$bookingId"
    fun visitMedicine(bookingId: String, lineId: String = "") = "visit-medicine/$bookingId?$EXTRA=$lineId"
    fun visitPharmacy(bookingId: String) = "visit-pharmacy/$bookingId"
    fun record(visitId: String) = "record/$visitId"
    fun visit(visitId: String) = "visit/$visitId"
    fun moveScript(scriptId: String) = "move-script/$scriptId"
    fun treatment(id: String) = "treatment/$id"
}

class Router(private val nav: NavHostController) {
    /** يتجاهل الضغطة الثانية السريعة، حتى لا تُفتح الصفحة مرتين. */
    private val ready: Boolean
        get() = nav.currentBackStackEntry?.lifecycle?.currentState?.isAtLeast(Lifecycle.State.RESUMED) != false

    fun go(route: String) {
        if (ready) nav.navigate(route) { launchSingleTop = true }
    }

    fun back() {
        if (ready && nav.previousBackStackEntry != null) nav.popBackStack()
    }

    /** ينتقل إلى الصفحة مكان الصفحة الحالية، فلا يعود إليها زر الرجوع. */
    fun replace(route: String) {
        val current = nav.currentBackStackEntry?.destination?.route ?: return go(route)
        nav.navigate(route) {
            popUpTo(current) { inclusive = true }
            launchSingleTop = true
        }
    }

    /** يبدأ من صفحة جديدة ويمسح كل ما قبلها. */
    fun restart(route: String) {
        nav.navigate(route) {
            popUpTo(nav.graph.id) { inclusive = true }
            launchSingleTop = true
        }
    }

    /** ما ضغطه المستخدم في الإشعار: صفحة العلاج، أو صفحة الحجز فوق الرئيسية. */
    fun openNotice(target: String, state: AppState) {
        if (target == Notifications.OPEN_CARE) return restart(Routes.CARE)
        restart(Routes.PATIENT)
        if (state.bookings.any { it.id == target }) nav.navigate(Routes.booking(target))
    }

    /** بعد التسجيل: يعود إلى ما كان يفعله، أو يفتح الرئيسية إذا جاء من شاشة الترحيب. */
    fun finishSignup() {
        val cameFrom = nav.previousBackStackEntry?.destination?.route
        if (cameFrom == null || cameFrom == Routes.WELCOME || cameFrom == Routes.LOGIN) restart(Routes.PATIENT) else nav.popBackStack()
    }
}

/** الحجز والطلب يحتاجان حساباً ورقم هاتف موثّقاً، أما التصفح فلا. */
@Composable
fun accountGate(state: AppState): (() -> Unit) -> Unit {
    val router = LocalRouter.current
    return { action ->
        when {
            !state.isRegistered -> router.go(Routes.PATIENT_SIGNUP)
            state.profile?.phone.isNullOrBlank() -> router.go(Routes.VERIFY_PHONE)
            else -> action()
        }
    }
}
