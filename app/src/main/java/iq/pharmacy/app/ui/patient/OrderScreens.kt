package iq.pharmacy.app.ui.patient

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import iq.pharmacy.app.core.Fmt
import iq.pharmacy.app.core.GeoPoint
import iq.pharmacy.app.core.Order
import iq.pharmacy.app.core.OrderRules
import iq.pharmacy.app.core.OrderStatus
import iq.pharmacy.app.core.cartLines
import iq.pharmacy.app.core.cartNeedsPrescription
import iq.pharmacy.app.core.provider
import iq.pharmacy.app.ui.components.AppCard
import iq.pharmacy.app.ui.components.AppScreen
import iq.pharmacy.app.ui.components.AppTextField
import iq.pharmacy.app.ui.components.Badge
import iq.pharmacy.app.ui.components.ChipFlow
import iq.pharmacy.app.ui.components.ConfirmDialog
import iq.pharmacy.app.ui.components.DeliveryPicker
import iq.pharmacy.app.ui.components.DividerLine
import iq.pharmacy.app.ui.components.EmptyState
import iq.pharmacy.app.ui.components.GpsButton
import iq.pharmacy.app.ui.components.IconTile
import iq.pharmacy.app.ui.components.KeyValue
import iq.pharmacy.app.ui.components.LocalMessage
import iq.pharmacy.app.ui.components.LocationSheet
import iq.pharmacy.app.ui.components.NoteBox
import iq.pharmacy.app.ui.components.PickerField
import iq.pharmacy.app.ui.components.PrimaryButton
import iq.pharmacy.app.ui.components.QuantityStepper
import iq.pharmacy.app.ui.components.SecondaryButton
import iq.pharmacy.app.ui.components.SectionTitle
import iq.pharmacy.app.ui.components.StarInput
import iq.pharmacy.app.ui.components.Tone
import iq.pharmacy.app.ui.components.TwoLines
import iq.pharmacy.app.ui.components.WholePhoto
import iq.pharmacy.app.ui.components.rememberPhotoPicker
import iq.pharmacy.app.ui.components.tone
import iq.pharmacy.app.ui.icons.AppIcons
import iq.pharmacy.app.ui.navigation.LocalApp
import iq.pharmacy.app.ui.navigation.LocalRouter
import iq.pharmacy.app.ui.navigation.Routes
import iq.pharmacy.app.ui.navigation.accountGate
import iq.pharmacy.app.ui.theme.AppType
import iq.pharmacy.app.ui.theme.colors

private const val PHOTO_FAILED = "تعذر فتح الصورة، جرّب صورة أخرى"

@Composable
fun CartScreen(state: AppState) {
    val store = LocalApp.current.store
    val router = LocalRouter.current
    val message = LocalMessage.current
    val gate = accountGate(state)
    val pharmacy = state.cart.pharmacyId?.let { state.provider(it) }
    val lines = state.cartLines(store.now().day)
    var delivery by rememberSaveable { mutableStateOf(true) }
    var addressId by rememberSaveable { mutableStateOf<String?>(null) }
    var note by rememberSaveable { mutableStateOf("") }
    var photo by rememberSaveable { mutableStateOf<String?>(null) }
    SelectNewestAddress(state, addressId) { addressId = it }

    if (pharmacy == null || lines.isEmpty()) {
        AppScreen(title = "السلة", onBack = router::back) {
            item {
                EmptyState(
                    AppIcons.Bag, "سلتك فارغة", "ابحث عن دواء وقارن سعره بين الصيدليات.",
                    action = "ابحث عن دواء", onAction = { router.replace(Routes.SEARCH) },
                )
            }
        }
        return
    }

    val address = state.profile?.addresses.orEmpty().firstOrNull { it.id == addressId }
    val needsPhoto = state.cartNeedsPrescription()
    val subtotal = lines.sumOf { it.price * it.quantity }
    val fee = if (delivery) pharmacy.deliveryFee else 0
    val missing = when {
        needsPhoto && photo == null -> "أضف صورة الوصفة لإكمال الطلب"
        delivery && state.isRegistered && address == null -> "أضف عنوان التوصيل لإكمال الطلب"
        else -> null
    }

    AppScreen(
        title = "السلة",
        onBack = router::back,
        bottom = {
            if (missing != null) Text(missing, style = AppType.small, color = colors.warn)
            PrimaryButton(
                "أرسل الطلب · ${Fmt.money(subtotal + fee)}",
                {
                    gate {
                        val id = store.placeOrder(delivery, address?.oneLine.orEmpty(), note, photo, address?.point)
                        if (id != null) {
                            router.replace(Routes.order(id))
                            message("وصل طلبك إلى ${pharmacy.name}")
                        }
                    }
                },
                Modifier.fillMaxWidth(),
                enabled = missing == null,
                large = true,
            )
        },
    ) {
        item {
            AppCard {
                TwoLines(pharmacy.name, listOf(pharmacy.area, Fmt.distance(pharmacy.distanceKm)).filter { it.isNotBlank() }.joinToString(" · "))
                lines.forEach { line ->
                    DividerLine()
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        TwoLines(line.name, Fmt.money(line.price * line.quantity), Modifier.weight(1f))
                        QuantityStepper(line.quantity, { store.setQuantity(line.medicineId, it) }, line.name)
                    }
                }
            }
        }
        if (needsPhoto) {
            item { SectionTitle("صورة الوصفة") }
            item { PhotoBox(photo, "في سلتك دواء يُصرف بوصفة طبية.") { photo = it } }
        }
        item { SectionTitle("طريقة الاستلام") }
        item { DeliveryPicker(state, delivery, addressId, { delivery = it }, { addressId = it }) }
        item {
            AppTextField(note, { note = it }, "ملاحظة للصيدلية (اختياري)", placeholder = "مثال: اتصلوا قبل الوصول", lines = 2)
        }
        item {
            AppCard(spacing = 8.dp) {
                KeyValue("الأدوية", Fmt.money(subtotal))
                KeyValue(if (delivery) "التوصيل" else "الاستلام من الصيدلية", if (delivery) Fmt.money(fee) else "مجاني")
                DividerLine()
                KeyValue("المجموع، يُدفع عند الاستلام", Fmt.money(subtotal + fee), strong = true)
            }
        }
    }
}

/** يختار آخر عنوان أُضيف، حتى لا يضغط المستخدم مرتين بعد كتابته. */
@Composable
private fun SelectNewestAddress(state: AppState, current: String?, onSelect: (String?) -> Unit) {
    val ids = state.profile?.addresses.orEmpty().map { it.id }
    var known by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(ids) {
        if (ids.size > known || current !in ids) onSelect(ids.lastOrNull())
        known = ids.size
    }
}

@Composable
private fun PhotoBox(path: String?, hint: String, onChange: (String?) -> Unit) {
    val message = LocalMessage.current
    val picker = rememberPhotoPicker(onFailed = { message(PHOTO_FAILED) }, onPicked = { onChange(it) })
    AppCard {
        if (path != null) {
            WholePhoto(path, "صورة الوصفة", maxHeight = 380.dp)
            SecondaryButton("تغيير الصورة", { onChange(null) }, Modifier.fillMaxWidth(), icon = AppIcons.Repeat)
        } else {
            Text(hint, style = AppType.note, color = colors.muted)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PrimaryButton("التقط صورة", picker.fromCamera, Modifier.weight(1f), icon = AppIcons.Camera)
                SecondaryButton("من المعرض", picker.fromGallery, Modifier.weight(1f), icon = AppIcons.Image)
            }
        }
    }
}

@Composable
fun NewAddressScreen(state: AppState) {
    val store = LocalApp.current.store
    val router = LocalRouter.current
    var title by rememberSaveable { mutableStateOf("البيت") }
    var governorate by rememberSaveable { mutableStateOf(state.governorate) }
    var area by rememberSaveable { mutableStateOf(state.area) }
    var details by rememberSaveable { mutableStateOf("") }
    var checked by rememberSaveable { mutableStateOf(false) }
    var point by rememberSaveable { mutableStateOf("") }
    var picking by remember { mutableStateOf(false) }

    AppScreen(
        title = "عنوان جديد",
        onBack = router::back,
        bottom = {
            PrimaryButton(
                "حفظ العنوان",
                {
                    checked = true
                    if (details.isNotBlank()) {
                        store.addAddress(title, governorate, area, details, GeoPoint.parse(point))
                        router.back()
                    }
                },
                Modifier.fillMaxWidth(),
                large = true,
            )
        },
    ) {
        item { ChipFlow(listOf("البيت", "العمل", "بيت الأهل"), title) { title = it } }
        item {
            AppCard {
                TwoLines(
                    if (point.isEmpty()) "موقعك على الخريطة" else "حُدد موقعك على الخريطة",
                    if (point.isEmpty()) "اضغط الزر وأنت في هذا العنوان، ليصل إليك المندوب." else "يصل إلى الصيدلية مع طلبك.",
                )
                GpsButton(if (point.isEmpty()) "حدد موقعي بالـGPS" else "أعد التحديد", primary = point.isEmpty(), goodMetres = 20f) { found, name ->
                    point = found.point.text
                    governorate = name.governorate
                    area = name.area
                }
            }
        }
        item { PickerField("المحافظة والمنطقة", "$governorate · $area", { picking = true }) }
        item {
            AppTextField(
                details, { details = it }, "أقرب نقطة دالة والزقاق والدار",
                placeholder = "مثال: قرب جامع البنية، زقاق 12، دار 5",
                error = "اكتب وصفاً يساعد المندوب على الوصول".takeIf { checked && details.isBlank() },
                lines = 3,
            )
        }
    }
    if (picking) {
        LocationSheet(governorate, area, { picking = false }) { newGovernorate, newArea ->
            governorate = newGovernorate
            area = newArea
        }
    }
}

@Composable
fun OrderScreen(state: AppState, orderId: String) {
    val store = LocalApp.current.store
    val router = LocalRouter.current
    val message = LocalMessage.current
    val order = state.orders.firstOrNull { it.id == orderId } ?: return MissingScreen()
    var cancelling by remember { mutableStateOf(false) }

    AppScreen(title = "طلب رقم ${order.number}", onBack = router::back) {
        item {
            AppCard {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconTile(AppIcons.Pill)
                    TwoLines(order.pharmacyName, Fmt.fullDate(order.day), Modifier.weight(1f))
                    Badge(OrderRules.label(order.status, order.delivery), order.status.tone())
                }
                if (order.status == OrderStatus.REJECTED) {
                    NoteBox("اعتذرت الصيدلية: ${order.rejectReason}", icon = AppIcons.Alert, tone = Tone.DANGER)
                } else if (order.status != OrderStatus.CANCELLED) {
                    OrderTimeline(order)
                }
            }
        }
        if (order.isOpen && !state.isMine(order.pharmacyId)) {
            item {
                NoteBox(
                    "للتجربة: هذه صيدلية مثال، فلا يوجد فيها من يحرّك الطلب.",
                    action = "انقله إلى المرحلة التالية",
                    onAction = { store.advanceOrder(order.id) },
                )
            }
        }
        if (order.status == OrderStatus.DELIVERED) {
            item {
                AppCard {
                    Text(if (order.stars > 0) "تقييمك للصيدلية" else "كيف كانت الخدمة؟", style = AppType.heading)
                    StarInput(
                        order.stars,
                        {
                            store.rateOrder(order.id, it)
                            message("شكراً، وصل تقييمك")
                        },
                        enabled = order.stars == 0,
                    )
                }
            }
        }
        item { OrderBill(order) }
        if (order.prescriptionImage != null) item { WholePhoto(order.prescriptionImage, "صورة الوصفة") }
        if (OrderRules.canCancel(order.status)) {
            item { SecondaryButton("إلغاء الطلب", { cancelling = true }, Modifier.fillMaxWidth(), danger = true) }
        }
        if (!order.isOpen && order.lines.any { it.medicineId.isNotEmpty() }) {
            item {
                PrimaryButton(
                    "اطلب الأدوية نفسها مرة أخرى",
                    { if (store.reorder(order.id)) router.go(Routes.CART) else message("هذه الأدوية غير متوفرة الآن") },
                    Modifier.fillMaxWidth(),
                    icon = AppIcons.Repeat,
                    large = true,
                )
            }
        }
    }
    if (cancelling) {
        ConfirmDialog(
            title = "إلغاء الطلب؟",
            text = "الصيدلية لم تقبل طلبك بعد، ويمكنك إلغاؤه مجاناً.",
            confirm = "إلغاء الطلب",
            onConfirm = {
                store.cancelOrder(order.id)
                message("أُلغي الطلب")
            },
            onDismiss = { cancelling = false },
            danger = true,
        )
    }
}

@Composable
private fun OrderTimeline(order: Order) {
    val reached = OrderRules.track.indexOf(order.status)
    Column {
        OrderRules.track.forEachIndexed { index, status ->
            val done = index <= reached
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier.size(24.dp).background(if (done) colors.primary else colors.soft, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (done) Icon(AppIcons.Check, contentDescription = "تم", modifier = Modifier.size(14.dp), tint = colors.onPrimary)
                    }
                    if (index < OrderRules.track.lastIndex) {
                        Box(Modifier.width(2.dp).height(18.dp).background(if (index < reached) colors.primary else colors.soft))
                    }
                }
                Text(
                    OrderRules.label(status, order.delivery),
                    style = if (index == reached) AppType.strong else AppType.body,
                    color = if (done) colors.text else colors.muted,
                )
            }
        }
    }
}

@Composable
fun OrderBill(order: Order) {
    AppCard(spacing = 8.dp) {
        order.lines.forEach { line ->
            KeyValue(if (line.quantity > 1) "${line.name} × ${line.quantity}" else line.name, Fmt.money(line.price * line.quantity))
        }
        if (order.delivery) KeyValue("التوصيل", Fmt.money(order.deliveryFee))
        DividerLine()
        KeyValue("المجموع، يُدفع عند الاستلام", Fmt.money(order.total), strong = true)
        if (order.address.isNotBlank()) KeyValue("العنوان", order.address)
        if (order.note.isNotBlank()) KeyValue("ملاحظة", order.note)
    }
}

@Composable
fun PrescriptionScreen() {
    val store = LocalApp.current.store
    val router = LocalRouter.current
    var photo by rememberSaveable { mutableStateOf<String?>(null) }
    var note by rememberSaveable { mutableStateOf("") }
    AppScreen(
        title = "اطلب بالوصفة",
        onBack = router::back,
        bottom = {
            PrimaryButton(
                "أرسل إلى الصيدليات القريبة",
                { photo?.let { router.replace(Routes.quotes(store.sendPrescription(it, note))) } },
                Modifier.fillMaxWidth(),
                enabled = photo != null,
                large = true,
            )
        },
    ) {
        item { PhotoBox(photo, "صوّر الوصفة كاملة في ضوء جيد، حتى يقرأ الصيدلي كل الأسماء.") { photo = it } }
        item { AppTextField(note, { note = it }, "ملاحظة (اختياري)", placeholder = "مثال: أحتاج الدواء اليوم", lines = 2) }
        item { NoteBox("الوصفة لا يراها إلا الصيدليات التي تطلب منها السعر.", icon = AppIcons.Shield) }
    }
}

@Composable
fun QuotesScreen(state: AppState, requestId: String) {
    val store = LocalApp.current.store
    val router = LocalRouter.current
    val message = LocalMessage.current
    val request = state.prescriptions.firstOrNull { it.id == requestId } ?: return MissingScreen()
    var delivery by rememberSaveable { mutableStateOf(true) }
    var addressId by rememberSaveable { mutableStateOf<String?>(null) }
    SelectNewestAddress(state, addressId) { addressId = it }
    val address = state.profile?.addresses.orEmpty().firstOrNull { it.id == addressId }
    val ready = !delivery || address != null

    AppScreen(title = "أسعار وصفتك", onBack = router::back) {
        item { SectionTitle("طريقة الاستلام") }
        item { DeliveryPicker(state, delivery, addressId, { delivery = it }, { addressId = it }) }
        item { SectionTitle("عروض الأسعار") }
        if (request.quotes.isEmpty()) {
            item { EmptyState(AppIcons.Clock, "بانتظار ردود الصيدليات", "يصلك إشعار عند وصول أول سعر.") }
        }
        request.quotes.sortedBy { it.total }.forEach { quote ->
            item(key = quote.pharmacyId) {
                AppCard {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconTile(AppIcons.Pill)
                        TwoLines(
                            quote.pharmacyName,
                            listOf(quote.note, Fmt.distance(quote.distanceKm)).filter { it.isNotBlank() }.joinToString(" · "),
                            Modifier.weight(1f),
                        )
                        Text(Fmt.money(quote.total), style = AppType.heading)
                    }
                    PrimaryButton(
                        if (ready) "اختر هذه الصيدلية" else "أضف العنوان أولاً",
                        {
                            val id = store.chooseQuote(request.id, quote.pharmacyId, delivery, address?.oneLine.orEmpty(), address?.point)
                            if (id != null) {
                                router.replace(Routes.order(id))
                                message("وصل طلبك إلى ${quote.pharmacyName}")
                            }
                        },
                        Modifier.fillMaxWidth(),
                        enabled = ready,
                    )
                }
            }
        }
        if (request.image != null) item { WholePhoto(request.image, "صورة الوصفة") }
        item { Text("الأسعار أمثلة للتجربة، ولم تُرسل صورتك إلى أحد.", style = AppType.caption, color = colors.muted) }
    }
}
