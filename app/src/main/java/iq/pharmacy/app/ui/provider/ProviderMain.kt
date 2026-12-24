package iq.pharmacy.app.ui.provider

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import iq.pharmacy.app.core.AppState
import iq.pharmacy.app.core.BillingRules
import iq.pharmacy.app.core.BookingRules
import iq.pharmacy.app.core.Fmt
import iq.pharmacy.app.core.ProviderAccount
import iq.pharmacy.app.core.ProviderType
import iq.pharmacy.app.core.Standing
import iq.pharmacy.app.core.provider
import iq.pharmacy.app.core.unreadNotices
import iq.pharmacy.app.ui.components.AppCard
import iq.pharmacy.app.ui.components.BottomBar
import iq.pharmacy.app.ui.components.DividerLine
import iq.pharmacy.app.ui.components.IconTile
import iq.pharmacy.app.ui.components.LinkButton
import iq.pharmacy.app.ui.components.NoteBox
import iq.pharmacy.app.ui.components.PlaceCard
import iq.pharmacy.app.ui.components.PrimaryButton
import iq.pharmacy.app.ui.components.ProviderFace
import iq.pharmacy.app.ui.components.RoundIconButton
import iq.pharmacy.app.ui.components.TabItem
import iq.pharmacy.app.ui.components.TabScreen
import iq.pharmacy.app.ui.components.TabTitle
import iq.pharmacy.app.ui.components.Tone
import iq.pharmacy.app.ui.components.TwoLines
import iq.pharmacy.app.ui.components.icon
import iq.pharmacy.app.ui.components.place
import iq.pharmacy.app.ui.icons.AppIcons
import iq.pharmacy.app.ui.navigation.LocalApp
import iq.pharmacy.app.ui.navigation.LocalRouter
import iq.pharmacy.app.ui.navigation.Routes
import iq.pharmacy.app.ui.patient.SettingRow
import iq.pharmacy.app.ui.patient.SettingsGroup
import iq.pharmacy.app.ui.patient.commonSettings
import iq.pharmacy.app.ui.theme.AppType
import iq.pharmacy.app.ui.theme.colors

private enum class ProviderTab(val item: TabItem) {
    HOME(TabItem("الرئيسية", AppIcons.Home)),
    BOOKINGS(TabItem("المواعيد", AppIcons.Calendar)),
    RECORDS(TabItem("المراجعات", AppIcons.Document)),
    ORDERS(TabItem("الطلبات", AppIcons.Box)),
    SERVICES(TabItem("خدماتي", AppIcons.Document)),
    STOCK(TabItem("أدويتي", AppIcons.Pill)),
    OFFERS(TabItem("عروضي", AppIcons.Tag)),
    ACCOUNT(TabItem("حسابي", AppIcons.User)),
}

private fun tabsFor(type: ProviderType): List<ProviderTab> = when (type) {
    ProviderType.PHARMACY ->
        listOf(ProviderTab.HOME, ProviderTab.ORDERS, ProviderTab.STOCK, ProviderTab.OFFERS, ProviderTab.ACCOUNT)
    ProviderType.DOCTOR ->
        listOf(ProviderTab.HOME, ProviderTab.BOOKINGS, ProviderTab.RECORDS, ProviderTab.OFFERS, ProviderTab.ACCOUNT)
    else -> listOf(ProviderTab.HOME, ProviderTab.BOOKINGS, ProviderTab.SERVICES, ProviderTab.OFFERS, ProviderTab.ACCOUNT)
}

@Composable
fun ProviderMain(state: AppState) {
    // يختفي الحساب لحظة حذفه، قبل الانتقال إلى شاشة الترحيب
    val account = state.providerAccount ?: return
    val tabs = tabsFor(account.type)
    var index by rememberSaveable { mutableIntStateOf(0) }
    val holder = rememberSaveableStateHolder()
    BackHandler(enabled = index != 0) { index = 0 }

    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) {
            val tab = tabs.getOrElse(index) { ProviderTab.HOME }
            holder.SaveableStateProvider(tab.name) {
                when (tab) {
                    ProviderTab.HOME ->
                        if (account.type == ProviderType.PHARMACY) PharmacyHomeTab(state, account) else ClinicHomeTab(state, account)
                    ProviderTab.BOOKINGS -> ClinicBookingsTab(state)
                    ProviderTab.RECORDS -> RecordsTab(state, account)
                    ProviderTab.ORDERS -> PharmacyOrdersTab(state, account)
                    ProviderTab.SERVICES -> ServicesTab(account)
                    ProviderTab.STOCK -> StockTab(state, account)
                    ProviderTab.OFFERS -> ProviderOffersTab(account)
                    ProviderTab.ACCOUNT -> ProviderAccountTab(state, account)
                }
            }
        }
        BottomBar(tabs.map { it.item }, index) { index = it }
    }
}

@Composable
fun ProviderGreeting(state: AppState, account: ProviderAccount) {
    val router = LocalRouter.current
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        ProviderFace(account.type, account.displayName)
        Column(Modifier.weight(1f)) {
            Text("أهلاً بك", style = AppType.small, color = colors.muted)
            Text(account.displayName, style = AppType.screen, maxLines = 1)
        }
        RoundIconButton(
            AppIcons.Bell, "الإشعارات", { router.go(Routes.notices(forProvider = true)) },
            dot = state.unreadNotices(forProvider = true) > 0,
        )
    }
}

/** يظهر في رئيسية مقدم الخدمة حتى يحدد مكانه على الخريطة. */
fun LazyListScope.placeReminder(account: ProviderAccount) {
    if (account.point != null) return
    item {
        val router = LocalRouter.current
        NoteBox(
            "لم تحدد موقع ${account.type.place} على الخريطة بعد.",
            icon = AppIcons.Pin, tone = Tone.WARN, action = "حدد الموقع", onAction = { router.go(Routes.PLACE) },
        )
    }
}

@Composable
fun FreePeriodCard(account: ProviderAccount) {
    val router = LocalRouter.current
    val left = BillingRules.freeDaysLeft(account.freeFromDay, LocalApp.current.store.now().day)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(colors.soft)
            .clickable(role = Role.Button) { router.go(Routes.BILLING) }
            .padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconTile(AppIcons.CalendarCheck, size = 42.dp, background = colors.card)
        Column(Modifier.weight(1f)) {
            Text(
                if (left > 0) "الفترة المجانية: متبقٍ ${Fmt.days(left)}" else "انتهت الفترة المجانية",
                style = AppType.noteStrong,
            )
            Text("بعدها ${BillingRules.packLine(account.type)}", style = AppType.small)
        }
        Icon(AppIcons.Forward, contentDescription = null, modifier = Modifier.size(20.dp), tint = colors.muted)
    }
}

data class StatItem(val value: String, val label: String, val warn: Boolean = false, val star: Boolean = false)

@Composable
fun StatRow(items: List<StatItem>) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items.forEach { stat ->
            AppCard(Modifier.weight(1f), padding = 12.dp, spacing = 2.dp) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (stat.star) Icon(AppIcons.StarFilled, contentDescription = null, modifier = Modifier.size(18.dp), tint = colors.star)
                    Text(stat.value, style = AppType.number, color = if (stat.warn) colors.warn else colors.text)
                }
                Text(stat.label, style = AppType.caption, color = colors.muted)
            }
        }
    }
}

fun ratingStat(state: AppState): StatItem {
    val me = state.providerAccount?.let { state.provider(it.id) }
    val count = me?.ratingCount ?: 0
    return if (me == null || count == 0) StatItem("—", "لا تقييم بعد") else StatItem(Fmt.rating(me.rating), "من $count تقييم", star = true)
}

@Composable
private fun ProviderAccountTab(state: AppState, account: ProviderAccount) {
    val app = LocalApp.current
    val router = LocalRouter.current
    TabScreen {
        item { TabTitle("حسابي") }
        item {
            AppCard {
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    ProviderFace(account.type, account.displayName)
                    TwoLines(
                        account.displayName,
                        listOf(account.specialty.ifBlank { account.type.label }, account.governorate, account.area).joinToString(" · "),
                        Modifier.weight(1f),
                    )
                }
                if (account.type.takesBookings) StandingNote(account.disputes)
            }
        }
        item {
            PlaceCard("موقع ${account.type.place}", account.displayName, account.governorate, account.area, account.landmark, account.point) {
                if (account.point == null) {
                    Hint("لم تحدده على الخريطة بعد، فلا يعرف المراجع بعدك عنه.", colors.warn)
                    PrimaryButton("حدد الموقع بالـGPS", { router.go(Routes.PLACE) }, Modifier.fillMaxWidth(), icon = AppIcons.Pin)
                } else {
                    LinkButton("تغيير الموقع", { router.go(Routes.PLACE) })
                }
            }
        }
        item {
            SettingsGroup("العمل") {
                SettingRow(AppIcons.Clock, if (account.type == ProviderType.DOCTOR) "الدوام والكشفية" else "الدوام والتفاصيل") {
                    router.go(Routes.CLINIC_SETTINGS)
                }
                DividerLine()
                SettingRow(AppIcons.Card, "الرصيد والباقات") { router.go(Routes.BILLING) }
                DividerLine()
                SettingRow(AppIcons.User, "كيف يراك المراجعون") { router.go(Routes.profileOf(account.id)) }
                if (account.type == ProviderType.PHARMACY) {
                    DividerLine()
                    SettingRow(AppIcons.Scan, "نظام البيع على الحاسوب") { router.go(Routes.POS) }
                }
            }
        }
        item {
            SettingsGroup("حساباتي الأخرى") {
                SettingRow(AppIcons.Repeat, "الانتقال إلى حساب المراجع") {
                    app.store.openPatientSide()
                    router.restart(Routes.PATIENT)
                }
                DividerLine()
                AccountRows(state.otherAccounts)
            }
        }
        commonSettings(state, withReminders = false)
    }
}

/** سطر لكل حساب مقدم خدمة على هذا الهاتف، ثم إضافة حساب جديد: قد يملك الشخص عيادة وصيدلية معاً. */
@Composable
fun AccountRows(accounts: List<ProviderAccount>) {
    val store = LocalApp.current.store
    val router = LocalRouter.current
    accounts.forEach { account ->
        SettingRow(account.type.icon, "الانتقال إلى ${account.displayName}") {
            store.openAccount(account.id)
            router.restart(Routes.PROVIDER)
        }
        DividerLine()
    }
    SettingRow(AppIcons.Plus, "إضافة عيادة أو صيدلية") { router.go(Routes.PROVIDER_SIGNUP) }
}

/** عدد الخلافات على الحضور، وما يعنيه للحساب. */
@Composable
fun StandingNote(disputes: Int) {
    when (BookingRules.standing(disputes)) {
        Standing.GOOD -> if (disputes > 0) {
            NoteBox("خلافات على الحضور: $disputes. يصلك تنبيه عند ${BookingRules.WARNING_DISPUTES}.")
        }
        Standing.WARNED -> NoteBox(
            "تنبيه: $disputes خلافات على الحضور. يُوقف الحساب مؤقتاً عند ${BookingRules.SUSPENSION_DISPUTES}.",
            icon = AppIcons.Alert,
            tone = Tone.WARN,
        )
        Standing.SUSPENDED -> NoteBox(
            "حسابك موقوف مؤقتاً بسبب $disputes خلافات على الحضور، ويراجعه المشرف.",
            icon = AppIcons.Alert,
            tone = Tone.DANGER,
        )
    }
}

@Composable
fun Hint(text: String, color: Color = colors.muted) {
    Text(text, style = AppType.small, color = color)
}
