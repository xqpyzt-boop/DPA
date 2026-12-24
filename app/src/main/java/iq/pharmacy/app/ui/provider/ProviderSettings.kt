package iq.pharmacy.app.ui.provider

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import iq.pharmacy.app.core.AppState
import iq.pharmacy.app.core.BillingRules
import iq.pharmacy.app.core.Fmt
import iq.pharmacy.app.core.ProviderAccount
import iq.pharmacy.app.core.ProviderType
import iq.pharmacy.app.core.Schedule
import iq.pharmacy.app.core.usedUnits
import iq.pharmacy.app.ui.components.AppCard
import iq.pharmacy.app.ui.components.AppScreen
import iq.pharmacy.app.ui.components.AppTextField
import iq.pharmacy.app.ui.components.Badge
import iq.pharmacy.app.ui.components.ChipFlow
import iq.pharmacy.app.ui.components.ChoiceChip
import iq.pharmacy.app.ui.components.DividerLine
import iq.pharmacy.app.ui.components.EmptyState
import iq.pharmacy.app.ui.components.IconTile
import iq.pharmacy.app.ui.components.KeyValue
import iq.pharmacy.app.ui.components.LinkButton
import iq.pharmacy.app.ui.components.LocalMessage
import iq.pharmacy.app.ui.components.NoteBox
import iq.pharmacy.app.ui.components.OptionsSheet
import iq.pharmacy.app.ui.components.PickerField
import iq.pharmacy.app.ui.components.PrimaryButton
import iq.pharmacy.app.ui.components.ProgressBar
import iq.pharmacy.app.ui.components.SectionTitle
import iq.pharmacy.app.ui.components.SwitchLine
import iq.pharmacy.app.ui.components.TabScreen
import iq.pharmacy.app.ui.components.TabTitle
import iq.pharmacy.app.ui.components.Tone
import iq.pharmacy.app.ui.components.TwoLines
import iq.pharmacy.app.ui.icons.AppIcons
import iq.pharmacy.app.ui.navigation.LocalApp
import iq.pharmacy.app.ui.navigation.LocalRouter
import iq.pharmacy.app.ui.navigation.Routes
import iq.pharmacy.app.ui.patient.MissingScreen
import iq.pharmacy.app.ui.patient.OfferCard
import iq.pharmacy.app.ui.theme.AppType
import iq.pharmacy.app.ui.theme.colors

/** كل نصف ساعة من اليوم، لاختيار بداية الدوام ونهايته. */
private val halfHours = (0..24 * 60 step 30).toList()

private fun timeLabel(minute: Int): String = if (minute == 24 * 60) "12:00 منتصف الليل" else Fmt.time(minute)

@Composable
fun ClinicSettingsScreen(state: AppState) {
    val store = LocalApp.current.store
    val router = LocalRouter.current
    val message = LocalMessage.current
    val account = state.providerAccount ?: return MissingScreen()
    val pharmacy = account.type == ProviderType.PHARMACY
    var about by rememberSaveable { mutableStateOf(account.about) }
    var fee by rememberSaveable { mutableStateOf(account.fee.toString()) }
    var deliveryFee by rememberSaveable { mutableStateOf(account.deliveryFee.toString()) }
    var nightDuty by rememberSaveable { mutableStateOf(account.nightDuty) }
    var days by remember { mutableStateOf(account.schedule.days) }
    var start by rememberSaveable { mutableIntStateOf(account.schedule.startMinute) }
    var end by rememberSaveable { mutableIntStateOf(account.schedule.endMinute) }
    var picking by remember { mutableStateOf("") }
    val hoursRight = end > start

    AppScreen(
        title = if (account.type == ProviderType.DOCTOR) "الدوام والكشفية" else "الدوام والتفاصيل",
        onBack = router::back,
        bottom = {
            PrimaryButton(
                "حفظ",
                {
                    store.saveClinic(
                        about = about,
                        fee = fee.toIntOrNull() ?: account.fee,
                        schedule = Schedule(days, start, end, account.schedule.slotMinutes),
                        deliveryFee = deliveryFee.toIntOrNull() ?: account.deliveryFee,
                        nightDuty = nightDuty,
                    )
                    router.back()
                    message("حُفظت التغييرات")
                },
                Modifier.fillMaxWidth(),
                enabled = hoursRight && days.isNotEmpty(),
                large = true,
            )
        },
    ) {
        item { SectionTitle("أيام الدوام") }
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(6, 7, 1, 2, 3, 4, 5).forEach { day ->
                    ChoiceChip(Fmt.weekday(day), day in days, { days = if (day in days) days - day else days + day })
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PickerField("من الساعة", timeLabel(start), { picking = "start" }, Modifier.weight(1f))
                PickerField("إلى الساعة", timeLabel(end), { picking = "end" }, Modifier.weight(1f))
            }
        }
        if (!hoursRight) item { NoteBox("نهاية الدوام يجب أن تكون بعد بدايته.", icon = AppIcons.Alert, tone = Tone.WARN) }
        if (account.type == ProviderType.DOCTOR) item { PriceField(fee, { fee = it }, "الكشفية") }
        if (pharmacy) {
            item { PriceField(deliveryFee, { deliveryFee = it }, "أجرة التوصيل") }
            item { SwitchLine("صيدلية خافرة ليلاً", nightDuty, { nightDuty = it }, helper = "تظهر في فلتر «خافرة ليلاً»") }
        }
        item {
            AppTextField(about, { about = it }, "نبذة تظهر في صفحتك", placeholder = "مثال: خبرة 12 سنة في أمراض القلب", lines = 3)
        }
    }
    if (picking.isNotEmpty()) {
        val starting = picking == "start"
        OptionsSheet(
            if (starting) "بداية الدوام" else "نهاية الدوام",
            halfHours.map(::timeLabel),
            timeLabel(if (starting) start else end),
            { picking = "" },
        ) { label ->
            val minute = halfHours.first { timeLabel(it) == label }
            if (starting) start = minute else end = minute
        }
    }
}

@Composable
fun BillingScreen(state: AppState) {
    val router = LocalRouter.current
    val account = state.providerAccount ?: return MissingScreen()
    val today = LocalApp.current.store.now().day
    val left = BillingRules.freeDaysLeft(account.freeFromDay, today)
    val unit = if (account.type == ProviderType.PHARMACY) "الطلبات التي قبلتها" else "الحجوزات المكتملة"

    AppScreen(title = "الرصيد والباقات", onBack = router::back) {
        item {
            AppCard {
                Text("الفترة المجانية", style = AppType.heading)
                Text(if (left > 0) "متبقٍ ${Fmt.days(left)}" else "انتهت", style = AppType.number, color = colors.primaryText)
                ProgressBar(left / BillingRules.FREE_DAYS.toFloat())
                KeyValue("تنتهي في", Fmt.fullDate(account.freeFromDay + BillingRules.FREE_DAYS))
                KeyValue("$unit حتى الآن", Fmt.number(state.usedUnits()))
            }
        }
        item { SectionTitle("بعد الفترة المجانية") }
        item {
            AppCard {
                TwoLines(BillingRules.packLine(account.type), "الرصيد لا ينتهي بمرور الوقت")
                DividerLine()
                Hint(
                    if (account.type == ProviderType.PHARMACY) {
                        "يُخصم طلب واحد عند قبوله فقط. الطلب المرفوض لا يُحسب."
                    } else {
                        "يُخصم حجز واحد عند إدخال رمز الحضور فقط. من لم يحضر لا يُحسب."
                    },
                )
            }
        }
        item { SectionTitle("طرق الدفع") }
        item {
            AppCard {
                listOf("زين كاش", "كي كارد").forEachIndexed { index, method ->
                    if (index > 0) DividerLine()
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconTile(AppIcons.Card, size = 40.dp)
                        Text(method, Modifier.weight(1f), style = AppType.strong)
                        Badge("عند الإطلاق", Tone.INFO)
                    }
                }
            }
        }
        if (account.type.takesBookings) item { StandingNote(account.disputes) }
    }
}

@Composable
fun ProviderOffersTab(account: ProviderAccount) {
    val store = LocalApp.current.store
    val router = LocalRouter.current
    val today = store.now().day
    TabScreen {
        item { TabTitle("عروضي", "تظهر للمراجعين في صفحة العروض") }
        item { PrimaryButton("عرض جديد", { router.go(Routes.NEW_OFFER) }, Modifier.fillMaxWidth(), icon = AppIcons.Plus, large = true) }
        if (account.offers.isEmpty()) {
            item { EmptyState(AppIcons.Tag, "لا توجد عروض", "أضف خصماً أو باقة لتجذب مراجعين جدداً.") }
        }
        account.offers.forEach { offer ->
            item(key = offer.id) {
                OfferCard(offer) {
                    DividerLine()
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val active = offer.endsOnDay >= today
                        Text(
                            if (active) "ظاهر الآن" else "انتهى",
                            Modifier.weight(1f),
                            style = AppType.smallStrong,
                            color = if (active) colors.ok else colors.muted,
                        )
                        LinkButton("حذف العرض", { store.removeOffer(offer.id) }, color = colors.danger)
                    }
                }
            }
        }
    }
}

@Composable
fun NewOfferScreen() {
    val store = LocalApp.current.store
    val router = LocalRouter.current
    val message = LocalMessage.current
    var badge by rememberSaveable { mutableStateOf("خصم 10%") }
    var title by rememberSaveable { mutableStateOf("") }
    var extra by rememberSaveable { mutableStateOf("") }
    var length by rememberSaveable { mutableStateOf("أسبوعان") }
    val lengths = mapOf("أسبوع" to 7, "أسبوعان" to 14, "شهر" to 30)

    AppScreen(
        title = "عرض جديد",
        onBack = router::back,
        bottom = {
            PrimaryButton(
                "نشر العرض",
                {
                    store.addOffer(badge, title, extra, store.now().day + lengths.getValue(length))
                    router.back()
                    message("ظهر عرضك في صفحة العروض")
                },
                Modifier.fillMaxWidth(),
                enabled = title.isNotBlank(),
                large = true,
            )
        },
    ) {
        item { AppTextField(title, { title = it }, "على ماذا العرض؟", placeholder = "مثال: خصم على أجهزة قياس الضغط") }
        item { SectionTitle("نوع العرض") }
        item { ChipFlow(listOf("خصم 10%", "خصم 15%", "خصم 20%", "كشفية مخفضة", "باقة"), badge) { badge = it } }
        item { SectionTitle("مدة العرض") }
        item { ChipFlow(lengths.keys.toList(), length) { length = it } }
        item { SectionTitle("ميزة إضافية (اختياري)") }
        item {
            ChipFlow(listOf("توصيل مجاني", "سحب العينة من المنزل", "الاستشارة الأولى مجانية"), extra) { extra = if (extra == it) "" else it }
        }
        item { NoteBox("عند إطلاق التطبيق يراجع المشرف كل عرض قبل نشره.", icon = AppIcons.Shield) }
    }
}
