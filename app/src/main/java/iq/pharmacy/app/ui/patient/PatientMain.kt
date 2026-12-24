package iq.pharmacy.app.ui.patient

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import iq.pharmacy.app.core.AppState
import iq.pharmacy.app.core.Booking
import iq.pharmacy.app.core.BookingStatus
import iq.pharmacy.app.core.Fmt
import iq.pharmacy.app.core.Order
import iq.pharmacy.app.core.OrderRules
import iq.pharmacy.app.core.OrderStatus
import iq.pharmacy.app.core.ProviderType
import iq.pharmacy.app.core.dosesOn
import iq.pharmacy.app.core.nextBooking
import iq.pharmacy.app.core.sessionsToConfirm
import iq.pharmacy.app.core.unreadNotices
import iq.pharmacy.app.ui.components.AppCard
import iq.pharmacy.app.ui.components.AttendanceCodeBox
import iq.pharmacy.app.ui.components.BookingCard
import iq.pharmacy.app.ui.components.BottomBar
import iq.pharmacy.app.ui.components.EmptyState
import iq.pharmacy.app.ui.components.GpsButton
import iq.pharmacy.app.ui.components.IconTile
import iq.pharmacy.app.ui.components.LocalMessage
import iq.pharmacy.app.ui.components.LocationSheet
import iq.pharmacy.app.ui.components.NoteBox
import iq.pharmacy.app.ui.components.PrimaryButton
import iq.pharmacy.app.ui.components.RoundIconButton
import iq.pharmacy.app.ui.components.SecondaryButton
import iq.pharmacy.app.ui.components.SectionTitle
import iq.pharmacy.app.ui.components.TabItem
import iq.pharmacy.app.ui.components.TabScreen
import iq.pharmacy.app.ui.components.TwoLines
import iq.pharmacy.app.ui.components.icon
import iq.pharmacy.app.ui.icons.AppIcons
import iq.pharmacy.app.ui.navigation.LocalApp
import iq.pharmacy.app.ui.navigation.LocalRouter
import iq.pharmacy.app.ui.navigation.Routes
import iq.pharmacy.app.ui.navigation.accountGate
import iq.pharmacy.app.ui.theme.AppType
import iq.pharmacy.app.ui.theme.colors

enum class PatientTab(val item: TabItem) {
    HOME(TabItem("الرئيسية", AppIcons.Home)),
    CARE(TabItem("علاجي", AppIcons.Pill)),
    BOOKINGS(TabItem("حجوزاتي", AppIcons.Calendar)),
    OFFERS(TabItem("العروض", AppIcons.Tag)),
    ACCOUNT(TabItem("حسابي", AppIcons.User)),
}

@Composable
fun PatientMain(state: AppState, first: PatientTab = PatientTab.HOME) {
    var tab by rememberSaveable { mutableStateOf(first) }
    var showOrders by rememberSaveable { mutableStateOf(false) }
    val holder = rememberSaveableStateHolder()
    BackHandler(enabled = tab != PatientTab.HOME) { tab = PatientTab.HOME }

    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) {
            holder.SaveableStateProvider(tab.name) {
                when (tab) {
                    PatientTab.HOME -> HomeTab(
                        state,
                        openBookings = {
                            showOrders = false
                            tab = PatientTab.BOOKINGS
                        },
                        openCare = { tab = PatientTab.CARE },
                    )
                    PatientTab.CARE -> CareTab(state)
                    PatientTab.BOOKINGS -> BookingsTab(state, showOrders) { showOrders = it }
                    PatientTab.OFFERS -> OffersTab(state)
                    PatientTab.ACCOUNT -> AccountTab(state)
                }
            }
        }
        BottomBar(PatientTab.entries.map { it.item }, tab.ordinal) { tab = PatientTab.entries[it] }
    }
}

@Composable
fun HomeTab(state: AppState, openBookings: () -> Unit, openCare: () -> Unit) {
    val store = LocalApp.current.store
    val router = LocalRouter.current
    val gate = accountGate(state)
    val today = store.now().day
    val next = state.nextBooking(today)
    val sessions = state.sessionsToConfirm(today)
    val order = state.orders.firstOrNull { it.byMe && it.isOpen }
    val doses = state.dosesOn(today)
    val app = LocalApp.current
    LaunchedEffect(Unit) { app.refreshLocation() }

    TabScreen {
        item { HomeHeader(state) }
        if (state.autoLocation && state.point == null) {
            item {
                AppCard {
                    TwoLines("أين أنت الآن؟", "نحدد موقعك بالـGPS لنعرض الأقرب إليك.")
                    GpsButton("حدد موقعي بالـGPS") { found, name -> store.setGpsLocation(found.point, name) }
                }
            }
        }
        item { SearchButton { router.go(Routes.SEARCH) } }
        item { PrescriptionBanner { gate { router.go(Routes.PRESCRIPTION) } } }
        item { Categories { router.go(Routes.directory(it)) } }
        if (state.cart.lines.isNotEmpty()) {
            item {
                Strip(AppIcons.Bag, "سلتك فيها ${Fmt.medicines(state.cart.lines.size)}", "أكمل الطلب والدفع عند الاستلام") {
                    router.go(Routes.CART)
                }
            }
        }
        if (doses.isNotEmpty()) item { TodayDoses(doses, openCare) }
        item { SectionTitle("موعدك القادم", action = "كل الحجوزات", onAction = openBookings) }
        item {
            when {
                next != null -> NextBooking(next, today)
                state.isRegistered -> AppCard {
                    EmptyState(
                        AppIcons.CalendarCheck, "لا مواعيد قادمة", "احجز عند طبيب أو مختبر قريب منك.",
                        action = "ابحث عن طبيب", onAction = { router.go(Routes.directory(ProviderType.DOCTOR)) },
                    )
                }
                else -> AppCard {
                    EmptyState(
                        AppIcons.User, "أنت تتصفح بلا حساب", "أنشئ حساباً مجانياً لتحجز وتطلب.",
                        action = "إنشاء حساب", onAction = { router.go(Routes.PATIENT_SIGNUP) },
                    )
                }
            }
        }
        if (sessions.isNotEmpty()) {
            item { SectionTitle(if (sessions.size == 1) "جلسة تنتظر تأكيدك" else "جلسات تنتظر تأكيدك") }
            sessions.forEach { session -> item(key = session.id) { NextBooking(session, today) } }
        }
        if (order != null) {
            item { OrderStrip(order) { router.go(Routes.order(order.id)) } }
        }
        if (state.hasSamples) {
            item {
                NoteBox(
                    "المواعيد والطلبات والعلاج الظاهر الآن أمثلة لتجربة التطبيق.",
                    action = "امسح الأمثلة",
                    onAction = store::clearSamples,
                )
            }
        }
    }
}

@Composable
private fun HomeHeader(state: AppState) {
    val store = LocalApp.current.store
    val router = LocalRouter.current
    var picking by remember { mutableStateOf(false) }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier
                .weight(1f)
                .clip(RoundedCornerShape(14.dp))
                .clickable(role = Role.Button) { picking = true },
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconTile(AppIcons.Pin, size = 42.dp)
            Column(Modifier.weight(1f)) {
                Text("موقعك", style = AppType.caption, color = colors.muted)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("${state.governorate} · ${state.area}", Modifier.weight(1f, fill = false), style = AppType.strong, maxLines = 1)
                    Icon(AppIcons.Down, contentDescription = "تغيير الموقع", modifier = Modifier.size(16.dp))
                }
            }
        }
        EmergencyButton { router.go(Routes.EMERGENCY) }
        RoundIconButton(
            AppIcons.Bell, "الإشعارات", { router.go(Routes.notices(forProvider = false)) },
            dot = state.unreadNotices(forProvider = false) > 0,
        )
    }
    if (picking) {
        LocationSheet(
            state.governorate, state.area, { picking = false },
            onGps = { found, name -> store.setGpsLocation(found.point, name) },
            onPick = store::setLocation,
        )
    }
}

@Composable
private fun EmergencyButton(onClick: () -> Unit) {
    Row(
        Modifier
            .heightIn(min = 46.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(colors.dangerBg)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(AppIcons.Phone, contentDescription = null, modifier = Modifier.size(18.dp), tint = colors.danger)
        Text("طوارئ", style = AppType.noteStrong, color = colors.danger)
    }
}

@Composable
private fun SearchButton(onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(shape)
            .background(colors.card)
            .border(1.dp, colors.border, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(AppIcons.Search, contentDescription = null, modifier = Modifier.size(20.dp), tint = colors.muted)
        Text("ابحث عن دواء، طبيب، مختبر…", style = AppType.body, color = colors.muted)
    }
}

@Composable
private fun PrescriptionBanner(onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(colors.primary)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconTile(AppIcons.Camera, background = colors.tint, tint = colors.onPrimary)
        Column(Modifier.weight(1f)) {
            Text("اطلب بالوصفة", style = AppType.heading, color = colors.onPrimary)
            Text("صوّر وصفتك وقارن أسعار الصيدليات", style = AppType.small, color = colors.onPrimary)
        }
    }
}

@Composable
private fun Categories(onOpen: (ProviderType) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(
            ProviderType.PHARMACY,
            ProviderType.DOCTOR,
            ProviderType.LAB,
            ProviderType.RADIOLOGY,
            ProviderType.HOSPITAL,
        ).forEach { type ->
            Column(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(18.dp))
                    .clickable(role = Role.Button) { onOpen(type) }
                    .padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                IconTile(type.icon, size = 54.dp)
                Text(type.plural, style = AppType.captionStrong, textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
private fun NextBooking(booking: Booking, today: Long) {
    val store = LocalApp.current.store
    val router = LocalRouter.current
    val message = LocalMessage.current
    BookingCard(booking, today, onClick = { router.go(Routes.booking(booking.id)) }) {
        when {
            booking.status == BookingStatus.NEEDS_PATIENT -> {
                Text("حدّد الطبيب موعد جلستك التالية، أكّد حضورك.", style = AppType.small, color = colors.muted)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PrimaryButton(
                        "تأكيد الموعد",
                        {
                            store.confirmSession(booking.id)
                            message("تأكد موعدك")
                        },
                        Modifier.weight(1f),
                    )
                    SecondaryButton("تغيير الموعد", { router.go(Routes.move(booking.id)) }, Modifier.weight(1f))
                }
            }
            booking.status == BookingStatus.CONFIRMED && booking.day == today -> AttendanceCodeBox(booking.code)
        }
    }
}

@Composable
private fun OrderStrip(order: Order, onClick: () -> Unit) {
    val title = when (order.status) {
        OrderStatus.SENT -> "طلبك بانتظار الصيدلية"
        OrderStatus.ON_THE_WAY -> if (order.delivery) "طلبك في الطريق إليك" else "طلبك جاهز للاستلام"
        else -> "طلبك ${OrderRules.label(order.status, order.delivery)}"
    }
    Strip(AppIcons.Truck, title, "${order.pharmacyName} · ${Fmt.money(order.total)}", onClick)
}

@Composable
private fun Strip(icon: ImageVector, title: String, text: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(colors.okBg)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(24.dp)) { Icon(icon, contentDescription = null, tint = colors.ok) }
        Column(Modifier.weight(1f)) {
            Text(title, style = AppType.noteStrong, color = colors.ok)
            Text(text, style = AppType.caption, color = colors.ok)
        }
        Icon(AppIcons.Forward, contentDescription = null, modifier = Modifier.size(20.dp), tint = colors.ok)
    }
}
