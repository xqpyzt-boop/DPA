package iq.pharmacy.app.ui.provider

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import iq.pharmacy.app.core.AppState
import iq.pharmacy.app.core.DemoCatalog
import iq.pharmacy.app.core.Fmt
import iq.pharmacy.app.core.Medicine
import iq.pharmacy.app.core.Order
import iq.pharmacy.app.core.OrderRules
import iq.pharmacy.app.core.OrderStatus
import iq.pharmacy.app.core.PrescriptionRequest
import iq.pharmacy.app.core.ProviderAccount
import iq.pharmacy.app.core.ScriptStatus
import iq.pharmacy.app.core.StockItem
import iq.pharmacy.app.core.StockRules
import iq.pharmacy.app.core.medicine
import iq.pharmacy.app.core.scriptsAtExamples
import iq.pharmacy.app.core.searchScore
import iq.pharmacy.app.core.toAsciiDigits
import iq.pharmacy.app.ui.components.AppCard
import iq.pharmacy.app.ui.components.AppScreen
import iq.pharmacy.app.ui.components.AppTextField
import iq.pharmacy.app.ui.components.Avatar
import iq.pharmacy.app.ui.components.Badge
import iq.pharmacy.app.ui.components.ChipRow
import iq.pharmacy.app.ui.components.DividerLine
import iq.pharmacy.app.ui.components.EmptyState
import iq.pharmacy.app.ui.components.ExpirySheet
import iq.pharmacy.app.ui.components.IconTile
import iq.pharmacy.app.ui.components.LinkButton
import iq.pharmacy.app.ui.components.LocalMessage
import iq.pharmacy.app.ui.components.MapButton
import iq.pharmacy.app.ui.components.MedicineCard
import iq.pharmacy.app.ui.components.NoteBox
import iq.pharmacy.app.ui.components.OptionsSheet
import iq.pharmacy.app.ui.components.OrderCard
import iq.pharmacy.app.ui.components.PickerField
import iq.pharmacy.app.ui.components.PrimaryButton
import iq.pharmacy.app.ui.components.RoundIconButton
import iq.pharmacy.app.ui.components.SecondaryButton
import iq.pharmacy.app.ui.components.SectionTitle
import iq.pharmacy.app.ui.components.Segmented
import iq.pharmacy.app.ui.components.SwitchLine
import iq.pharmacy.app.ui.components.TabScreen
import iq.pharmacy.app.ui.components.TabTitle
import iq.pharmacy.app.ui.components.Tone
import iq.pharmacy.app.ui.components.TwoLines
import iq.pharmacy.app.ui.components.WholePhoto
import iq.pharmacy.app.ui.components.rememberLast
import iq.pharmacy.app.ui.components.tone
import iq.pharmacy.app.ui.icons.AppIcons
import iq.pharmacy.app.ui.navigation.LocalApp
import iq.pharmacy.app.ui.navigation.LocalRouter
import iq.pharmacy.app.ui.navigation.Routes
import iq.pharmacy.app.ui.patient.MissingScreen
import iq.pharmacy.app.ui.patient.OrderBill
import iq.pharmacy.app.ui.theme.AppType
import iq.pharmacy.app.ui.theme.colors

private fun AppState.pharmacyOrders(): List<Order> = orders.filter { it.pharmacyId == providerAccount?.id }

/** الوصفات التي لم يختر صاحبها صيدلية بعد. */
private fun AppState.openPrescriptions(): List<PrescriptionRequest> = prescriptions.filter { it.orderId == null }

@Composable
fun PharmacyHomeTab(state: AppState, account: ProviderAccount) {
    val open = state.pharmacyOrders().filter { it.isOpen }
    val fresh = open.count { it.status == OrderStatus.SENT }
    val prescriptions = state.openPrescriptions()
    val scripts = state.doctorScripts(account).filter { it.status == ScriptStatus.SENT }
    val today = LocalApp.current.store.now().day
    TabScreen {
        item { ProviderGreeting(state, account) }
        placeReminder(account)
        item { FreePeriodCard(account) }
        item {
            StatRow(
                listOf(
                    StatItem(fresh.toString(), "طلبات جديدة", warn = fresh > 0),
                    StatItem(scripts.size.toString(), "وصفات أطباء", warn = scripts.isNotEmpty()),
                    ratingStat(state),
                ),
            )
        }
        elsewhere(state, account)
        if (scripts.isNotEmpty()) {
            item { SectionTitle("وصفات أطباء تنتظر الصرف") }
            scripts.forEach { script -> item(key = script.id) { ScriptCard(script, today) } }
        }
        if (prescriptions.isNotEmpty()) {
            item { SectionTitle("وصفات تنتظر سعرك") }
            prescriptions.forEach { request -> item(key = request.id) { PrescriptionQuoteCard(request, account) } }
        }
        item { SectionTitle("الطلبات المفتوحة") }
        if (open.isEmpty()) {
            item { AppCard { EmptyState(AppIcons.Box, "لا طلبات مفتوحة", "تظهر هنا طلبات الزبائن حالما تصل.") } }
        }
        open.forEach { order -> item(key = order.id) { IncomingOrder(order) } }
    }
}

/** للتجربة: وصفة كتبها صاحب الهاتف كطبيب واختار لها صيدلية مثال، فيبحث عنها هنا ولا يجدها. */
private fun LazyListScope.elsewhere(state: AppState, account: ProviderAccount) {
    state.scriptsAtExamples().forEach { script ->
        item(key = "elsewhere-${script.id}") {
            val store = LocalApp.current.store
            NoteBox(
                "وصفة ${script.patientName} التي كتبتها أُرسلت إلى ${script.pharmacyName}، وهي صيدلية مثال.",
                tone = Tone.WARN,
                action = "انقلها إلى صيدليتي",
                onAction = { store.moveScript(script.id, account.id) },
            )
        }
    }
}

@Composable
fun PharmacyOrdersTab(state: AppState, account: ProviderAccount) {
    var fromDoctors by rememberSaveable { mutableStateOf(false) }
    var finished by rememberSaveable { mutableStateOf(false) }
    val today = LocalApp.current.store.now().day
    TabScreen {
        item { TabTitle("الطلبات") }
        item {
            Segmented(
                listOf(false to "طلبات الزبائن", true to "وصفات الأطباء"), fromDoctors, { fromDoctors = it },
                Modifier.fillMaxWidth(),
            )
        }
        item { ChipRow(listOf(false to "المفتوحة", true to "المنتهية"), finished, { finished = it }) }
        if (fromDoctors) {
            val shown = state.doctorScripts(account).filter { (it.status != ScriptStatus.SENT) == finished }
            if (!finished) elsewhere(state, account)
            if (shown.isEmpty()) item { EmptyState(AppIcons.Document, "لا وصفات هنا", "تظهر الوصفة حالما يختار الطبيب صيدليتك.") }
            shown.forEach { script -> item(key = script.id) { ScriptCard(script, today) } }
        } else {
            val shown = state.pharmacyOrders().filter { it.isOpen != finished }
            if (shown.isEmpty()) item { EmptyState(AppIcons.Box, "لا طلبات هنا", "تظهر طلبات الزبائن حالما تصل.") }
            shown.forEach { order -> item(key = order.id) { IncomingOrder(order) } }
        }
    }
}

@Composable
private fun IncomingOrder(order: Order) {
    val store = LocalApp.current.store
    val router = LocalRouter.current
    OrderCard(order, onClick = { router.go(Routes.pharmacyOrder(order.id)) }, forProvider = true) {
        val next = OrderRules.nextAction(order.status, order.delivery)
        if (next != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PrimaryButton(next, { store.advanceOrder(order.id) }, Modifier.weight(1f))
                SecondaryButton("التفاصيل", { router.go(Routes.pharmacyOrder(order.id)) }, Modifier.weight(1f))
            }
        }
    }
}

@Composable
fun PharmacyOrderScreen(state: AppState, orderId: String) {
    val store = LocalApp.current.store
    val router = LocalRouter.current
    val message = LocalMessage.current
    val order = state.orders.firstOrNull { it.id == orderId } ?: return MissingScreen()
    val next = OrderRules.nextAction(order.status, order.delivery)
    var rejecting by remember { mutableStateOf(false) }

    AppScreen(
        title = "طلب رقم ${order.number}",
        onBack = router::back,
        bottom = if (next == null) {
            null
        } else {
            {
                PrimaryButton(next, { store.advanceOrder(order.id) }, Modifier.fillMaxWidth(), large = true)
                if (order.status == OrderStatus.SENT) {
                    SecondaryButton("الاعتذار عن الطلب", { rejecting = true }, Modifier.fillMaxWidth(), danger = true)
                }
            }
        },
    ) {
        item {
            AppCard {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Avatar(order.customerName)
                    TwoLines(order.customerName, if (order.delivery) "توصيل" else "يستلمه بنفسه", Modifier.weight(1f))
                    Badge(OrderRules.label(order.status, order.delivery), order.status.tone())
                }
            }
        }
        if (order.status == OrderStatus.SENT) {
            item { NoteBox("يُخصم الطلب من رصيدك عند قبوله فقط.") }
        }
        item { OrderBill(order) }
        order.point?.let { door -> item { MapButton(door, order.customerName, "موقع الزبون في الخرائط") } }
        if (order.prescriptionImage != null) item { WholePhoto(order.prescriptionImage, "صورة الوصفة") }
    }
    if (rejecting) {
        OptionsSheet(
            "سبب الاعتذار",
            listOf("الدواء غير متوفر", "خارج منطقة التوصيل", "صورة الوصفة غير واضحة", "الصيدلية مغلقة الآن"),
            "",
            { rejecting = false },
        ) { reason ->
            store.rejectOrder(order.id, reason)
            message("وصل اعتذارك إلى الزبون")
        }
    }
}

@Composable
private fun PrescriptionQuoteCard(request: PrescriptionRequest, account: ProviderAccount) {
    val store = LocalApp.current.store
    val message = LocalMessage.current
    val sent = request.quotes.firstOrNull { it.pharmacyId == account.id }
    var price by rememberSaveable(request.id) { mutableStateOf("") }
    var note by rememberSaveable(request.id) { mutableStateOf("") }
    val amount = price.toIntOrNull() ?: 0
    AppCard {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            IconTile(AppIcons.Camera)
            TwoLines(request.customerName, request.note.ifBlank { "بلا ملاحظات" }, Modifier.weight(1f))
            if (sent != null) Badge("أُرسل السعر", Tone.OK)
        }
        if (request.image != null) {
            WholePhoto(request.image, "صورة الوصفة")
        } else {
            Hint("وصفة مثال، بلا صورة.")
        }
        if (sent != null) {
            Text("سعرك: ${Fmt.money(sent.total)}. ننتظر اختيار الزبون.", style = AppType.noteStrong)
        } else {
            PriceField(price, { price = it }, "سعر الأدوية كلها")
            AppTextField(note, { note = it }, "ملاحظة (اختياري)", placeholder = "مثال: كل الأدوية متوفرة", imeAction = ImeAction.Done)
            PrimaryButton(
                "أرسل السعر",
                {
                    store.quotePrescription(request.id, amount, note)
                    message("وصل سعرك إلى ${request.customerName}")
                },
                Modifier.fillMaxWidth(),
                enabled = amount > 0,
            )
        }
    }
}

private enum class StockFilter { ALL, LOW, EXPIRING }

@Composable
fun StockTab(state: AppState, account: ProviderAccount) {
    val router = LocalRouter.current
    val today = LocalApp.current.store.now().day
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(StockFilter.ALL) }
    val low = account.stock.count { StockRules.isLow(it) }
    val expiring = account.stock.count { StockRules.expiresSoon(it, today) }
    val shown = account.stock
        .filter {
            when (filter) {
                StockFilter.ALL -> true
                StockFilter.LOW -> StockRules.isLow(it)
                StockFilter.EXPIRING -> StockRules.expiresSoon(it, today)
            }
        }
        .mapNotNull { item -> state.medicine(item.medicineId)?.let { it to item } }
        .filter { (medicine, _) -> medicine.searchScore(query) != null }

    TabScreen {
        item { TabTitle("أدويتي وأسعارها", "ما توقفه أو تنفد كميته لا يظهر للزبائن") }
        item { PrimaryButton("إضافة دواء", { router.go(Routes.NEW_STOCK) }, Modifier.fillMaxWidth(), icon = AppIcons.Plus, large = true) }
        if (account.stock.isEmpty()) {
            item { EmptyState(AppIcons.Pill, "لا توجد أدوية", "أضف أدويتك بأسعارها حتى يجدها الزبائن.") }
        } else {
            item { AppTextField(query, { query = it }, "ابحث في أدويتك", imeAction = ImeAction.Search) }
            item {
                ChipRow(
                    listOf(
                        StockFilter.ALL to "الكل",
                        StockFilter.LOW to "قاربت على النفاد ($low)",
                        StockFilter.EXPIRING to "قريبة الانتهاء ($expiring)",
                    ),
                    filter,
                    { filter = it },
                )
            }
            if (shown.isEmpty()) item { EmptyState(AppIcons.Search, "لا أدوية هنا", "جرّب اسماً آخر أو اختر «الكل».") }
        }
        shown.forEach { (medicine, item) -> item(key = medicine.id) { StockCard(medicine, item, today) } }
    }
}

@Composable
private fun StockCard(medicine: Medicine, item: StockItem, today: Long) {
    val store = LocalApp.current.store
    val router = LocalRouter.current
    val edit = { router.go(Routes.stockItem(medicine.id)) }
    AppCard(onClick = edit, padding = 14.dp, spacing = 8.dp) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            TwoLines(medicine.nameAr, "${medicine.form} · ${Fmt.money(item.price)}", Modifier.weight(1f))
            RoundIconButton(AppIcons.Edit, "تعديل ${medicine.nameAr}", edit)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            val left = item.quantity
            when {
                left == null -> Hint("الكمية غير مسجّلة")
                left == 0 -> Badge("نفدت الكمية", Tone.DANGER)
                StockRules.isLow(item) -> Badge("بقي $left فقط", Tone.WARN)
                else -> Badge("بقي $left", Tone.INFO)
            }
            item.expiresOn?.let { day ->
                when {
                    item.isExpired(today) -> Badge("انتهت صلاحيته", Tone.DANGER)
                    StockRules.expiresSoon(item, today) -> Badge("ينتهي ${Fmt.expiry(day)}", Tone.WARN)
                    else -> Hint("ينتهي ${Fmt.expiry(day)}")
                }
            }
        }
        DividerLine()
        SwitchLine("متوفر الآن", item.available, { store.putStock(item.copy(available = it)) })
    }
}

/** سعر الدواء وكميته وتاريخ انتهائه. الصفحة نفسها للإضافة وللتعديل. */
@Composable
fun StockItemScreen(state: AppState, medicineId: String) {
    val store = LocalApp.current.store
    val router = LocalRouter.current
    val message = LocalMessage.current
    val today = store.now().day
    val medicine = rememberLast(state.medicine(medicineId)) ?: return MissingScreen()
    val old = state.providerAccount?.stock.orEmpty().firstOrNull { it.medicineId == medicineId }
    var price by rememberSaveable { mutableStateOf((old?.price ?: DemoCatalog.suggestedPrice(medicineId)).toString()) }
    var quantity by rememberSaveable { mutableStateOf(old?.quantity?.toString().orEmpty()) }
    var expiresOn by rememberSaveable { mutableStateOf(old?.expiresOn) }
    var picking by remember { mutableStateOf(false) }
    // لا يتغير عنوان الصفحة لحظة الحفظ أو الحذف
    val adding = rememberSaveable { old == null }
    val amount = price.toIntOrNull() ?: 0

    AppScreen(
        title = if (adding) "إضافة إلى أدويتي" else "تعديل الدواء",
        onBack = router::back,
        bottom = {
            PrimaryButton(
                "حفظ",
                {
                    store.putStock(StockItem(medicineId, amount, old?.available ?: true, quantity.toIntOrNull(), expiresOn))
                    router.back()
                    message(if (adding) "أُضيف ${medicine.nameAr}" else "حُفظ التعديل")
                },
                Modifier.fillMaxWidth(),
                enabled = amount > 0,
                large = true,
            )
        },
    ) {
        item { AppCard(padding = 14.dp) { TwoLines(medicine.nameAr, medicine.details) } }
        item { PriceField(price, { price = it }, "سعر العلبة") }
        item {
            AppTextField(
                quantity,
                { typed -> quantity = typed.toAsciiDigits().filter { it.isDigit() }.take(5) },
                "عدد العلب عندك (اختياري)",
                placeholder = "0",
                keyboardType = KeyboardType.Number,
                imeAction = ImeAction.Done,
                helper = "ينقص وحده مع كل طلب تقبله ووصفة تصرفها",
                ltr = true,
            )
        }
        item {
            PickerField(
                "تاريخ الانتهاء (اختياري)", expiresOn?.let { Fmt.expiry(it) }.orEmpty(), { picking = true },
                placeholder = "الشهر والسنة كما على العلبة",
            )
        }
        if (!adding) {
            item {
                SecondaryButton(
                    "حذف من أدويتي",
                    {
                        router.back()
                        store.removeStock(medicineId)
                        message("حُذف ${medicine.nameAr}")
                    },
                    Modifier.fillMaxWidth(), icon = AppIcons.Trash, danger = true,
                )
            }
        }
    }
    if (picking) ExpirySheet(today, expiresOn, { picking = false }) { expiresOn = it }
}

@Composable
fun NewStockScreen(state: AppState) {
    val store = LocalApp.current.store
    val router = LocalRouter.current
    val message = LocalMessage.current
    var manual by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf("") }
    var form by rememberSaveable { mutableStateOf("") }
    var price by rememberSaveable { mutableStateOf("") }
    var needsPrescription by rememberSaveable { mutableStateOf(false) }
    val owned = state.providerAccount?.stock.orEmpty().map { it.medicineId }.toSet()
    val amount = price.toIntOrNull() ?: 0
    val found = DemoCatalog.medicines.filter { it.id !in owned && it.searchScore(query) != null }

    AppScreen(
        title = "إضافة دواء",
        onBack = router::back,
        bottom = if (!manual) {
            null
        } else {
            {
                PrimaryButton(
                    "إضافة الدواء",
                    {
                        store.addCustomMedicine(name, form, amount, needsPrescription)
                        router.back()
                        message("أُضيف ${name.trim()}")
                    },
                    Modifier.fillMaxWidth(),
                    enabled = name.isNotBlank() && amount > 0,
                    large = true,
                )
            }
        },
    ) {
        item { Segmented(listOf(false to "من القائمة", true to "كتابة يدوية"), manual, { manual = it }, Modifier.fillMaxWidth()) }
        if (manual) {
            item { AppTextField(name, { name = it }, "اسم الدواء وتركيزه", placeholder = "مثال: باراسيتامول 500 ملغم") }
            item { AppTextField(form, { form = it }, "العبوة", placeholder = "مثال: 20 حبة") }
            item { PriceField(price, { price = it }, "السعر") }
            item { SwitchLine("يحتاج وصفة طبية", needsPrescription, { needsPrescription = it }, helper = "لا يُطلب إلا مع صورة الوصفة") }
        } else {
            item { AppTextField(query, { query = it }, "ابحث في قائمة الأدوية", imeAction = ImeAction.Search) }
            if (found.isEmpty()) {
                item { EmptyState(AppIcons.Pill, "لا يوجد في القائمة", "أضفه من «كتابة يدوية».") }
            }
            found.forEach { medicine ->
                item(key = medicine.id) {
                    MedicineCard(medicine, "${medicine.category} · ${medicine.form}", "إضافة") { router.go(Routes.stockItem(medicine.id)) }
                }
            }
        }
    }
}

@Composable
fun PriceField(value: String, onValueChange: (String) -> Unit, label: String) {
    AppTextField(
        value,
        { typed -> onValueChange(typed.toAsciiDigits().filter { it.isDigit() }.take(8)) },
        "$label بالدينار",
        placeholder = "0",
        keyboardType = KeyboardType.Number,
        imeAction = ImeAction.Done,
        helper = value.toIntOrNull()?.takeIf { it > 0 }?.let { Fmt.money(it) },
        ltr = true,
    )
}

@Composable
fun NamePriceDialog(title: String, name: String, price: Int?, onDismiss: () -> Unit, onSave: (String, Int) -> Unit) {
    var newName by remember { mutableStateOf(name) }
    var text by remember { mutableStateOf(price?.toString().orEmpty()) }
    val amount = text.toIntOrNull() ?: 0
    FormDialog(title, newName.isNotBlank() && amount > 0, onDismiss, { onSave(newName, amount) }) {
        AppTextField(newName, { newName = it }, "الاسم")
        PriceField(text, { text = it }, "السعر")
    }
}

@Composable
private fun FormDialog(title: String, ready: Boolean, onDismiss: () -> Unit, onSave: () -> Unit, fields: @Composable () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, style = AppType.screen) },
        text = { Column(verticalArrangement = Arrangement.spacedBy(14.dp)) { fields() } },
        confirmButton = {
            PrimaryButton(
                "حفظ",
                {
                    onDismiss()
                    onSave()
                },
                enabled = ready,
            )
        },
        dismissButton = { LinkButton("تراجع", onDismiss) },
        shape = RoundedCornerShape(24.dp),
        containerColor = colors.card,
    )
}
