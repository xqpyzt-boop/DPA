package iq.pharmacy.app.ui.patient

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import iq.pharmacy.app.core.AppState
import iq.pharmacy.app.core.Booking
import iq.pharmacy.app.core.BookingRules
import iq.pharmacy.app.core.BookingStatus
import iq.pharmacy.app.core.Order
import iq.pharmacy.app.core.OrderStatus
import iq.pharmacy.app.core.PrescriptionRequest
import iq.pharmacy.app.core.ProviderType
import iq.pharmacy.app.ui.components.AppCard
import iq.pharmacy.app.ui.components.AttendanceCodeBox
import iq.pharmacy.app.ui.components.Badge
import iq.pharmacy.app.ui.components.BookingCard
import iq.pharmacy.app.ui.components.DividerLine
import iq.pharmacy.app.ui.components.EmptyState
import iq.pharmacy.app.ui.components.IconTile
import iq.pharmacy.app.ui.components.LocalMessage
import iq.pharmacy.app.ui.components.OrderCard
import iq.pharmacy.app.ui.components.PrimaryButton
import iq.pharmacy.app.ui.components.SecondaryButton
import iq.pharmacy.app.ui.components.SectionTitle
import iq.pharmacy.app.ui.components.Segmented
import iq.pharmacy.app.ui.components.StarInput
import iq.pharmacy.app.ui.components.TabScreen
import iq.pharmacy.app.ui.components.TabTitle
import iq.pharmacy.app.ui.components.Tone
import iq.pharmacy.app.ui.components.TwoLines
import iq.pharmacy.app.ui.icons.AppIcons
import iq.pharmacy.app.ui.navigation.LocalApp
import iq.pharmacy.app.ui.navigation.LocalRouter
import iq.pharmacy.app.ui.navigation.Routes
import iq.pharmacy.app.ui.theme.AppType

@Composable
fun BookingsTab(state: AppState, showOrders: Boolean, onShowOrders: (Boolean) -> Unit) {
    val router = LocalRouter.current
    TabScreen {
        item { TabTitle("حجوزاتي وطلباتي") }
        item {
            Segmented(listOf(false to "الحجوزات", true to "الطلبات"), showOrders, onShowOrders, Modifier.fillMaxWidth())
        }
        if (showOrders) {
            orders(state) { router.go(Routes.SEARCH) }
        } else {
            bookings(state) { router.go(Routes.directory(ProviderType.DOCTOR)) }
        }
    }
}

private fun LazyListScope.bookings(state: AppState, onFindDoctor: () -> Unit) {
    val mine = state.bookings.filter { it.byMe }
    val open = mine.filter { it.isOpen }.sortedWith(compareBy({ it.day }, { it.minute }))
    val past = mine.filterNot { it.isOpen }.sortedWith(compareByDescending<Booking> { it.day }.thenByDescending { it.minute })
    if (mine.isEmpty()) {
        item {
            EmptyState(
                AppIcons.CalendarCheck, "لا توجد حجوزات", "ستجد هنا مواعيدك ورمز الحضور لكل موعد.",
                action = "ابحث عن طبيب", onAction = onFindDoctor,
            )
        }
    }
    open.forEach { booking -> item(key = booking.id) { MyBooking(state, booking) } }
    if (past.isNotEmpty()) item { SectionTitle("السابقة") }
    past.forEach { booking -> item(key = booking.id) { MyBooking(state, booking) } }
}

private fun LazyListScope.orders(state: AppState, onSearch: () -> Unit) {
    val mine = state.orders.filter { it.byMe }
    val waiting = state.prescriptions.filter { it.byMe && it.orderId == null }
    if (mine.isEmpty() && waiting.isEmpty()) {
        item {
            EmptyState(
                AppIcons.Bag, "لا توجد طلبات", "ابحث عن دواء وقارن سعره بين الصيدليات.",
                action = "ابحث عن دواء", onAction = onSearch,
            )
        }
    }
    waiting.forEach { request -> item(key = request.id) { WaitingPrescription(request) } }
    mine.filter { it.isOpen }.forEach { order -> item(key = order.id) { MyOrder(order) } }
    val past = mine.filterNot { it.isOpen }
    if (past.isNotEmpty()) item { SectionTitle("السابقة") }
    past.forEach { order -> item(key = order.id) { MyOrder(order) } }
}

@Composable
private fun MyBooking(state: AppState, booking: Booking) {
    val store = LocalApp.current.store
    val router = LocalRouter.current
    val message = LocalMessage.current
    val today = store.now().day
    BookingCard(booking, today, onClick = { router.go(Routes.booking(booking.id)) }) {
        when {
            booking.status == BookingStatus.NEEDS_PATIENT -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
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
            booking.status == BookingStatus.CONFIRMED && booking.day == today -> AttendanceCodeBox(booking.code)
            BookingRules.shouldAskAttendance(booking, today) ->
                SecondaryButton("هل حضرت هذا الموعد؟", { router.go(Routes.booking(booking.id)) }, Modifier.fillMaxWidth())
            BookingRules.canRate(booking, state.bookings) || booking.stars > 0 -> RateRow(
                if (booking.stars > 0) "تقييمك" else "كيف كانت زيارتك؟",
                booking.stars,
            ) {
                store.rateBooking(booking.id, it)
                message("شكراً، وصل تقييمك")
            }
        }
    }
}

@Composable
private fun MyOrder(order: Order) {
    val store = LocalApp.current.store
    val router = LocalRouter.current
    val message = LocalMessage.current
    OrderCard(order, onClick = { router.go(Routes.order(order.id)) }) {
        if (order.status == OrderStatus.DELIVERED) {
            RateRow(if (order.stars > 0) "تقييمك" else "قيّم الصيدلية", order.stars) {
                store.rateOrder(order.id, it)
                message("شكراً، وصل تقييمك")
            }
        }
    }
}

@Composable
fun RateRow(label: String, stars: Int, onRate: (Int) -> Unit) {
    DividerLine()
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = AppType.noteStrong)
        StarInput(stars, onRate, enabled = stars == 0)
    }
}

@Composable
private fun WaitingPrescription(request: PrescriptionRequest) {
    val router = LocalRouter.current
    AppCard(onClick = { router.go(Routes.quotes(request.id)) }) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            IconTile(AppIcons.Camera)
            TwoLines("طلب بالوصفة", "أُرسلت إلى الصيدليات القريبة", Modifier.weight(1f))
            Badge(if (request.quotes.isEmpty()) "بانتظار الأسعار" else "${request.quotes.size} عروض أسعار", Tone.WARN)
        }
        PrimaryButton("قارن الأسعار واختر صيدلية", { router.go(Routes.quotes(request.id)) }, Modifier.fillMaxWidth())
    }
}
