package iq.pharmacy.app.ui.navigation

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import iq.pharmacy.app.core.Mode
import iq.pharmacy.app.core.ProviderType
import iq.pharmacy.app.ui.components.MessageHost
import iq.pharmacy.app.ui.patient.AddressesScreen
import iq.pharmacy.app.ui.patient.BookScreen
import iq.pharmacy.app.ui.patient.BookingScreen
import iq.pharmacy.app.ui.patient.CartScreen
import iq.pharmacy.app.ui.patient.DirectoryScreen
import iq.pharmacy.app.ui.patient.FamilyScreen
import iq.pharmacy.app.ui.patient.MedicineScreen
import iq.pharmacy.app.ui.patient.MoveBookingScreen
import iq.pharmacy.app.ui.patient.MoveScriptScreen
import iq.pharmacy.app.ui.patient.NewAddressScreen
import iq.pharmacy.app.ui.patient.OrderScreen
import iq.pharmacy.app.ui.patient.PasswordScreen
import iq.pharmacy.app.ui.patient.PatientMain
import iq.pharmacy.app.ui.patient.PatientTab
import iq.pharmacy.app.ui.patient.PrescriptionScreen
import iq.pharmacy.app.ui.patient.ProfileScreen
import iq.pharmacy.app.ui.patient.ProviderScreen
import iq.pharmacy.app.ui.patient.QuotesScreen
import iq.pharmacy.app.ui.patient.SearchScreen
import iq.pharmacy.app.ui.patient.TreatmentScreen
import iq.pharmacy.app.ui.patient.VisitScreen
import iq.pharmacy.app.ui.provider.AttendanceCodeScreen
import iq.pharmacy.app.ui.provider.BillingScreen
import iq.pharmacy.app.ui.provider.ClinicBookingScreen
import iq.pharmacy.app.ui.provider.ClinicSettingsScreen
import iq.pharmacy.app.ui.provider.DispenseScreen
import iq.pharmacy.app.ui.provider.MedicineEditorScreen
import iq.pharmacy.app.ui.provider.NewOfferScreen
import iq.pharmacy.app.ui.provider.NewStockScreen
import iq.pharmacy.app.ui.provider.NextSessionScreen
import iq.pharmacy.app.ui.provider.PharmacyOrderScreen
import iq.pharmacy.app.ui.provider.PlaceScreen
import iq.pharmacy.app.ui.provider.PosScreen
import iq.pharmacy.app.ui.provider.ProviderMain
import iq.pharmacy.app.ui.provider.ProviderSignupScreen
import iq.pharmacy.app.ui.provider.RecordScreen
import iq.pharmacy.app.ui.provider.StockItemScreen
import iq.pharmacy.app.ui.provider.VisitEditorScreen
import iq.pharmacy.app.ui.provider.VisitPharmacyScreen
import iq.pharmacy.app.ui.shared.EmergencyScreen
import iq.pharmacy.app.ui.shared.NoticesScreen
import iq.pharmacy.app.ui.shared.SupportScreen
import iq.pharmacy.app.ui.shared.TextPageScreen
import iq.pharmacy.app.ui.theme.colors
import iq.pharmacy.app.ui.welcome.LoginScreen
import iq.pharmacy.app.ui.welcome.PatientSignupScreen
import iq.pharmacy.app.ui.welcome.VerifyPhoneScreen
import iq.pharmacy.app.ui.welcome.WelcomeScreen

private const val MOVE_MS = 240

private val NavBackStackEntry.itemId: String get() = arguments?.getString(Routes.ID).orEmpty()
private val NavBackStackEntry.extra: String get() = arguments?.getString(Routes.EXTRA).orEmpty()

private val extraArgument = listOf(
    navArgument(Routes.EXTRA) {
        type = NavType.StringType
        defaultValue = ""
    },
)

@Composable
fun AppNavigation() {
    val app = LocalApp.current
    val store = app.store
    val state by store.state.collectAsStateWithLifecycle()
    val nav = rememberNavController()
    val router = remember(nav) { Router(nav) }
    // تُحسب مرة واحدة عند فتح التطبيق، وبعدها ينتقل المستخدم بنفسه
    val start = remember {
        when (store.state.value.mode) {
            Mode.WELCOME -> Routes.WELCOME
            Mode.GUEST, Mode.PATIENT -> Routes.PATIENT
            Mode.PROVIDER -> Routes.PROVIDER
        }
    }

    LaunchedEffect(router) {
        app.opened.collect { target ->
            // من سجّل خروجه يبدأ من شاشة الترحيب، حتى لو ضغط على تذكير قديم
            if (target.isNotEmpty() && store.state.value.profile != null && store.state.value.mode != Mode.WELCOME) {
                store.openPatientSide()
                router.openNotice(target, store.state.value)
            }
            app.opened.value = ""
        }
    }

    CompositionLocalProvider(LocalRouter provides router) {
        MessageHost {
            NavHost(
                navController = nav,
                startDestination = start,
                modifier = Modifier.fillMaxSize().background(colors.bg),
                // الصفحة التالية تدخل من اليسار لأن القراءة من اليمين
                enterTransition = { slideInHorizontally(tween(MOVE_MS)) { -it / 5 } + fadeIn(tween(MOVE_MS)) },
                exitTransition = { fadeOut(tween(MOVE_MS)) },
                popEnterTransition = { fadeIn(tween(MOVE_MS)) },
                popExitTransition = { slideOutHorizontally(tween(MOVE_MS)) { -it / 5 } + fadeOut(tween(MOVE_MS)) },
            ) {
                composable(Routes.WELCOME) { WelcomeScreen() }
                composable(Routes.LOGIN) { LoginScreen(state) }
                composable(Routes.PATIENT_SIGNUP) { PatientSignupScreen() }
                composable(Routes.PROVIDER_SIGNUP) { ProviderSignupScreen(state) }
                composable(Routes.VERIFY_PHONE) { VerifyPhoneScreen() }

                composable(Routes.PATIENT) { PatientMain(state) }
                composable(Routes.CARE) { PatientMain(state, PatientTab.CARE) }
                composable(Routes.SEARCH) { SearchScreen(state) }
                composable(Routes.CART) { CartScreen(state) }
                composable(Routes.NEW_ADDRESS) { NewAddressScreen(state) }
                composable(Routes.PRESCRIPTION) { PrescriptionScreen() }
                composable(Routes.VISIT) { VisitScreen(state, it.itemId) }
                composable(Routes.MOVE_SCRIPT) { MoveScriptScreen(state, it.itemId) }
                composable(Routes.TREATMENT) { TreatmentScreen(state, it.itemId) }
                composable(Routes.PROFILE) { ProfileScreen(state) }
                composable(Routes.PASSWORD) { PasswordScreen(state) }
                composable(Routes.ADDRESSES) { AddressesScreen(state) }
                composable(Routes.FAMILY) { FamilyScreen(state) }
                composable(Routes.DIRECTORY) { DirectoryScreen(state, ProviderType.valueOf(it.itemId)) }
                composable(Routes.MEDICINE) { MedicineScreen(state, it.itemId) }
                composable(Routes.PROFILE_OF) { ProviderScreen(state, it.itemId) }
                composable(Routes.BOOK, extraArgument) { BookScreen(state, it.itemId, it.extra) }
                composable(Routes.MOVE) { MoveBookingScreen(state, it.itemId) }
                composable(Routes.BOOKING) { BookingScreen(state, it.itemId) }
                composable(Routes.ORDER) { OrderScreen(state, it.itemId) }
                composable(Routes.QUOTES) { QuotesScreen(state, it.itemId) }

                composable(Routes.PROVIDER) { ProviderMain(state) }
                composable(Routes.ATTENDANCE_CODE) { AttendanceCodeScreen(state) }
                composable(Routes.CLINIC_BOOKING) { ClinicBookingScreen(state, it.itemId) }
                composable(Routes.NEXT_SESSION) { NextSessionScreen(state, it.itemId) }
                composable(Routes.VISIT_EDITOR) { VisitEditorScreen(state, it.itemId) }
                composable(Routes.VISIT_MEDICINE, extraArgument) { MedicineEditorScreen(state, it.itemId, it.extra) }
                composable(Routes.VISIT_PHARMACY) { VisitPharmacyScreen(state, it.itemId) }
                composable(Routes.RECORD) { RecordScreen(state, it.itemId) }
                composable(Routes.PHARMACY_ORDER) { PharmacyOrderScreen(state, it.itemId) }
                composable(Routes.DISPENSE) { DispenseScreen(state, it.itemId) }
                composable(Routes.CLINIC_SETTINGS) { ClinicSettingsScreen(state) }
                composable(Routes.PLACE) { PlaceScreen(state) }
                composable(Routes.BILLING) { BillingScreen(state) }
                composable(Routes.NEW_STOCK) { NewStockScreen(state) }
                composable(Routes.STOCK_ITEM) { StockItemScreen(state, it.itemId) }
                composable(Routes.POS) { PosScreen() }
                composable(Routes.NEW_OFFER) { NewOfferScreen() }

                composable(Routes.EMERGENCY) { EmergencyScreen(state) }
                composable(Routes.NOTICES) { NoticesScreen(state, forProvider = it.itemId == Routes.PROVIDER) }
                composable(Routes.SUPPORT) { SupportScreen() }
                composable(Routes.PAGE) { TextPageScreen(it.itemId) }
            }
        }
    }
}
