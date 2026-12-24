package iq.pharmacy.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import iq.pharmacy.app.core.Address
import iq.pharmacy.app.core.AppState
import iq.pharmacy.app.core.BookingRules
import iq.pharmacy.app.core.DemoCatalog
import iq.pharmacy.app.core.Fmt
import iq.pharmacy.app.core.Moment
import iq.pharmacy.app.core.PlaceName
import iq.pharmacy.app.core.Schedule
import iq.pharmacy.app.core.StockRules
import iq.pharmacy.app.data.FoundPlace
import iq.pharmacy.app.ui.icons.AppIcons
import iq.pharmacy.app.ui.navigation.LocalRouter
import iq.pharmacy.app.ui.navigation.Routes
import iq.pharmacy.app.ui.theme.AppType
import iq.pharmacy.app.ui.theme.colors
import java.time.LocalDate

@Composable
fun ConfirmDialog(
    title: String,
    text: String,
    confirm: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    dismiss: String = "تراجع",
    danger: Boolean = false,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, style = AppType.screen) },
        text = { Text(text, style = AppType.body, color = colors.muted) },
        confirmButton = {
            PrimaryButton(
                confirm,
                {
                    onDismiss()
                    onConfirm()
                },
                danger = danger,
            )
        },
        dismissButton = { LinkButton(dismiss, onDismiss) },
        shape = RoundedCornerShape(24.dp),
        containerColor = colors.card,
    )
}

@Composable
fun OptionsSheet(title: String, options: List<String>, selected: String, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    SheetFrame(onDismiss) {
        Text(title, style = AppType.screen)
        ChipFlow(options, selected) {
            onDismiss()
            onPick(it)
        }
    }
}

@Composable
fun LocationSheet(
    governorate: String,
    area: String,
    onDismiss: () -> Unit,
    /** يضيف زر الـGPS أعلى الاختيار اليدوي. */
    onGps: ((FoundPlace, PlaceName) -> Unit)? = null,
    onPick: (String, String) -> Unit,
) {
    var chosen by remember { mutableStateOf(governorate) }
    var place by remember { mutableStateOf(area) }
    SheetFrame(onDismiss) {
        if (onGps != null) {
            GpsButton("حدد موقعي بالـGPS") { found, name ->
                onDismiss()
                onGps(found, name)
            }
            Text("أو اختره بيدك", style = AppType.small, color = colors.muted)
        }
        Text("المحافظة", style = AppType.screen)
        ChipFlow(DemoCatalog.governorates, chosen) {
            if (it != chosen) place = ""
            chosen = it
        }
        if (chosen == "بغداد") {
            Text("المنطقة", style = AppType.screen)
            ChipFlow(DemoCatalog.baghdadAreas, place) { place = it }
        } else {
            AppTextField(place, { place = it }, "المنطقة", placeholder = "مثال: مركز المدينة")
        }
        PrimaryButton(
            "حفظ الموقع",
            {
                onDismiss()
                onPick(chosen, place.trim())
            },
            Modifier.fillMaxWidth(),
            enabled = place.isNotBlank(),
            large = true,
        )
    }
}

@Composable
private fun SheetFrame(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.card,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) { content() }
    }
}

@Composable
fun ChipFlow(options: List<String>, selected: String, onPick: (String) -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { option -> ChoiceChip(option, option == selected, { onPick(option) }) }
    }
}

/** كل نصف ساعة من اليوم، من منتصف الليل إلى منتصف الليل. */
val halfHours: List<Int> = (0..24 * 60 step 30).toList()

@Composable
fun TimeSheet(title: String, minute: Int, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    val times = halfHours.dropLast(1)
    OptionsSheet(title, times.map(Fmt::time), Fmt.time(minute), onDismiss) { label -> onPick(times.first { Fmt.time(it) == label }) }
}

/** شهر انتهاء الصلاحية وسنته، كما يُطبعان على العلبة. */
@Composable
fun ExpirySheet(today: Long, expiresOn: Long?, onDismiss: () -> Unit, onPick: (Long?) -> Unit) {
    val now = LocalDate.ofEpochDay(today)
    val old = expiresOn?.let(LocalDate::ofEpochDay)
    var year by remember { mutableStateOf((old?.year ?: (now.year + 1)).toString()) }
    var month by remember { mutableStateOf(old?.monthValue?.toString().orEmpty()) }
    SheetFrame(onDismiss) {
        Text("سنة الانتهاء", style = AppType.screen)
        ChipFlow((now.year..now.year + 6).map { it.toString() }, year) { year = it }
        Text("الشهر", style = AppType.screen)
        ChipFlow((1..12).map { it.toString() }, month) { month = it }
        PrimaryButton(
            "حفظ التاريخ",
            {
                onDismiss()
                onPick(StockRules.lastDayOf(year.toInt(), month.toInt()))
            },
            Modifier.fillMaxWidth(),
            enabled = month.isNotEmpty(),
            large = true,
        )
        if (expiresOn != null) {
            LinkButton(
                "احذف التاريخ",
                {
                    onDismiss()
                    onPick(null)
                },
                color = colors.danger,
            )
        }
    }
}

/** اختيار اليوم ثم الساعة من جدول العيادة. */
@Composable
fun SlotPicker(
    schedule: Schedule,
    now: Moment,
    taken: (Long) -> Set<Int>,
    day: Long?,
    minute: Int?,
    firstDay: Long = now.day,
    onPick: (Long, Int?) -> Unit,
) {
    val days = remember(schedule, now.day, now.minute, firstDay) {
        BookingRules.bookableDays(schedule, now).filter { it >= firstDay }
    }
    if (days.isEmpty()) {
        NoteBox("لا توجد مواعيد متاحة حالياً.", icon = AppIcons.Calendar, tone = Tone.WARN)
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(days) { item -> DayChip(item, now.day, item == day) { onPick(item, null) } }
        }
        if (day != null) {
            val free = BookingRules.freeSlots(schedule, day, now, taken(day))
            if (free.isEmpty()) {
                Text("كل مواعيد هذا اليوم محجوزة، اختر يوماً آخر.", style = AppType.note, color = colors.muted)
            } else {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    free.forEach { slot -> ChoiceChip(Fmt.time(slot), slot == minute, { onPick(day, slot) }) }
                }
            }
        }
    }
}

@Composable
private fun DayChip(day: Long, today: Long, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    val ink = if (selected) colors.onPrimary else colors.text
    Column(
        Modifier
            .widthIn(min = 72.dp)
            .clip(shape)
            .background(if (selected) colors.primary else colors.card)
            .border(1.dp, if (selected) colors.primary else colors.border, shape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val name = if (day - today in 0..1) Fmt.date(day, today) else Fmt.weekdayOf(day)
        Text(name, style = AppType.captionStrong, color = ink)
        Text(Fmt.dayOfMonth(day).toString(), style = AppType.screen, color = ink)
        Text(Fmt.shortDate(day).substringAfter(" "), style = AppType.caption, color = ink)
    }
}

/** التوصيل أو الاستلام، مع العنوان. يُستخدم في السلة وعند اختيار عرض سعر الوصفة. */
@Composable
fun DeliveryPicker(
    state: AppState,
    delivery: Boolean,
    addressId: String?,
    onDelivery: (Boolean) -> Unit,
    onAddress: (String) -> Unit,
) {
    val router = LocalRouter.current
    val addresses = state.profile?.addresses.orEmpty()
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Segmented(listOf(true to "توصيل", false to "أستلمه بنفسي"), delivery, onDelivery, Modifier.fillMaxWidth())
        if (delivery) {
            addresses.forEach { address -> AddressRow(address, address.id == addressId) { onAddress(address.id) } }
            SecondaryButton(
                if (addresses.isEmpty()) "أضف عنوان التوصيل" else "عنوان جديد",
                { router.go(Routes.NEW_ADDRESS) },
                Modifier.fillMaxWidth(),
                icon = AppIcons.Pin,
            )
        }
    }
}

@Composable
private fun AddressRow(address: Address, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (selected) colors.soft else colors.card)
            .border(if (selected) 1.5.dp else 1.dp, if (selected) colors.primary else colors.border, shape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(AppIcons.Pin, contentDescription = null, tint = colors.primaryText)
        Column(Modifier.weight(1f)) {
            Text(address.title, style = AppType.strong)
            Text(address.oneLine, style = AppType.small, color = colors.muted)
        }
        if (selected) Icon(AppIcons.Check, contentDescription = null, tint = colors.primaryText)
    }
}
