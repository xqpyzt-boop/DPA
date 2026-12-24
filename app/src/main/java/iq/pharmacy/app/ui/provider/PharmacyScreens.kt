package iq.pharmacy.app.ui.provider

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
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
import iq.pharmacy.app.core.ArabicSearch
import iq.pharmacy.app.core.DemoCatalog
import iq.pharmacy.app.core.Fmt
import iq.pharmacy.app.core.MY_PROVIDER_ID
import iq.pharmacy.app.core.Medicine
import iq.pharmacy.app.core.Order
import iq.pharmacy.app.core.OrderRules
import iq.pharmacy.app.core.OrderStatus
import iq.pharmacy.app.core.PrescriptionRequest
import iq.pharmacy.app.core.ProviderAccount
import iq.pharmacy.app.core.medicine
import iq.pharmacy.app.core.toAsciiDigits
import iq.pharmacy.app.ui.components.AppCard
import iq.pharmacy.app.ui.components.AppScreen
import iq.pharmacy.app.ui.components.AppTextField
import iq.pharmacy.app.ui.components.Avatar
import iq.pharmacy.app.ui.components.Badge
import iq.pharmacy.app.ui.components.DividerLine
import iq.pharmacy.app.ui.components.EmptyState
import iq.pharmacy.app.ui.components.IconTile
import iq.pharmacy.app.ui.components.LinkButton
import iq.pharmacy.app.ui.components.LocalMessage
import iq.pharmacy.app.ui.components.MedicineCard
import iq.pharmacy.app.ui.components.NoteBox
import iq.pharmacy.app.ui.components.OptionsSheet
import iq.pharmacy.app.ui.components.OrderCard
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
import iq.pharmacy.app.ui.components.tone
import iq.pharmacy.app.ui.icons.AppIcons
import iq.pharmacy.app.ui.navigation.LocalApp
import iq.pharmacy.app.ui.navigation.LocalRouter
import iq.pharmacy.app.ui.navigation.Routes
import iq.pharmacy.app.ui.patient.MissingScreen
import iq.pharmacy.app.ui.patient.OrderBill
import iq.pharmacy.app.ui.theme.AppType
import iq.pharmacy.app.ui.theme.colors

private fun AppState.pharmacyOrders(): List<Order> = orders.filter { it.pharmacyId == MY_PROVIDER_ID }

/** الوصفات التي لم يختر صاحبها صيدلية بعد. */
private fun AppState.openPrescriptions(): List<PrescriptionRequest> = prescriptions.filter { it.orderId == null }

@Composable
fun PharmacyHomeTab(state: AppState, account: ProviderAccount) {
    val open = state.pharmacyOrders().filter { it.isOpen }
    val fresh = open.count { it.status == OrderStatus.SENT }
    val prescriptions = state.openPrescriptions()
    TabScreen {
        item { ProviderGreeting(state, account) }
        item { FreePeriodCard(account) }
        item {
            StatRow(
                listOf(
                    StatItem(fresh.toString(), "طلبات جديدة", warn = fresh > 0),
                    StatItem((open.size - fresh).toString(), "قيد العمل"),
                    ratingStat(state),
                ),
            )
        }
        if (prescriptions.isNotEmpty()) {
            item { SectionTitle("وصفات تنتظر سعرك") }
            prescriptions.forEach { request -> item(key = request.id) { PrescriptionQuoteCard(request) } }
        }
        item { SectionTitle("الطلبات المفتوحة") }
        if (open.isEmpty()) {
            item { AppCard { EmptyState(AppIcons.Box, "لا طلبات مفتوحة", "تظهر هنا طلبات الزبائن حالما تصل.") } }
        }
        open.forEach { order -> item(key = order.id) { IncomingOrder(order) } }
    }
}

@Composable
fun PharmacyOrdersTab(state: AppState) {
    var finished by rememberSaveable { mutableStateOf(false) }
    val shown = state.pharmacyOrders().filter { it.isOpen != finished }
    TabScreen {
        item { TabTitle("الطلبات") }
        item { Segmented(listOf(false to "المفتوحة", true to "المنتهية"), finished, { finished = it }, Modifier.fillMaxWidth()) }
        if (shown.isEmpty()) item { EmptyState(AppIcons.Box, "لا طلبات هنا", "تظهر طلبات الزبائن حالما تصل.") }
        shown.forEach { order -> item(key = order.id) { IncomingOrder(order) } }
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
private fun PrescriptionQuoteCard(request: PrescriptionRequest) {
    val store = LocalApp.current.store
    val message = LocalMessage.current
    val sent = request.quotes.firstOrNull { it.pharmacyId == MY_PROVIDER_ID }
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

@Composable
fun StockTab(state: AppState, account: ProviderAccount) {
    val store = LocalApp.current.store
    val router = LocalRouter.current
    var editing by remember { mutableStateOf<String?>(null) }
    TabScreen {
        item { TabTitle("أدويتي وأسعارها", "ما توقفه لا يظهر للزبائن") }
        item { PrimaryButton("إضافة دواء", { router.go(Routes.NEW_STOCK) }, Modifier.fillMaxWidth(), icon = AppIcons.Plus, large = true) }
        if (account.stock.isEmpty()) {
            item { EmptyState(AppIcons.Pill, "لا توجد أدوية", "أضف أدويتك بأسعارها حتى يجدها الزبائن.") }
        }
        account.stock.forEach { stock ->
            val medicine = state.medicine(stock.medicineId)
            if (medicine != null) {
                item(key = stock.medicineId) {
                    AppCard(padding = 14.dp, spacing = 8.dp) {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            TwoLines(medicine.nameAr, "${medicine.form} · ${Fmt.money(stock.price)}", Modifier.weight(1f))
                            RoundIconButton(AppIcons.Edit, "تعديل سعر ${medicine.nameAr}", { editing = stock.medicineId })
                            RoundIconButton(AppIcons.Trash, "حذف ${medicine.nameAr}", { store.removeStock(stock.medicineId) }, tint = colors.danger)
                        }
                        DividerLine()
                        SwitchLine("متوفر الآن", stock.available, { store.putStock(stock.medicineId, stock.price, it) })
                    }
                }
            }
        }
    }
    val stock = account.stock.firstOrNull { it.medicineId == editing }
    if (stock != null) {
        PriceDialog(state.medicine(stock.medicineId)?.nameAr.orEmpty(), stock.price, { editing = null }) { price ->
            store.putStock(stock.medicineId, price, stock.available)
        }
    }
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
    var pricing by remember { mutableStateOf<Medicine?>(null) }
    val owned = state.providerAccount?.stock.orEmpty().map { it.medicineId }.toSet()
    val amount = price.toIntOrNull() ?: 0
    val found = DemoCatalog.medicines.filter { it.id !in owned && ArabicSearch.matches(query, it.nameAr, it.nameEn, it.category) }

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
                    MedicineCard(medicine, "${medicine.category} · ${medicine.form}", "إضافة") { pricing = medicine }
                }
            }
        }
    }
    pricing?.let { medicine ->
        PriceDialog(medicine.nameAr, DemoCatalog.suggestedPrice(medicine.id), { pricing = null }) { value ->
            store.putStock(medicine.id, value)
            message("أُضيف ${medicine.nameAr}")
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
fun PriceDialog(name: String, price: Int, onDismiss: () -> Unit, onSave: (Int) -> Unit) {
    var text by remember { mutableStateOf(price.toString()) }
    val amount = text.toIntOrNull() ?: 0
    FormDialog(name, amount > 0, onDismiss, { onSave(amount) }) {
        PriceField(text, { text = it }, "السعر")
    }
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
