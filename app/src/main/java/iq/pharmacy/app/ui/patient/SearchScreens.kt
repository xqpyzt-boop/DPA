package iq.pharmacy.app.ui.patient

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import iq.pharmacy.app.core.AppState
import iq.pharmacy.app.core.ArabicSearch
import iq.pharmacy.app.core.Fmt
import iq.pharmacy.app.core.Medicine
import iq.pharmacy.app.core.Mode
import iq.pharmacy.app.core.PharmacyPrice
import iq.pharmacy.app.core.Provider
import iq.pharmacy.app.core.ProviderType
import iq.pharmacy.app.core.Service
import iq.pharmacy.app.core.medicine
import iq.pharmacy.app.core.medicines
import iq.pharmacy.app.core.pricesOf
import iq.pharmacy.app.core.provider
import iq.pharmacy.app.core.providers
import iq.pharmacy.app.core.searchScore
import iq.pharmacy.app.ui.components.AppCard
import iq.pharmacy.app.ui.components.AppScreen
import iq.pharmacy.app.ui.components.AppTextField
import iq.pharmacy.app.ui.components.Avatar
import iq.pharmacy.app.ui.components.Badge
import iq.pharmacy.app.ui.components.ChipRow
import iq.pharmacy.app.ui.components.ConfirmDialog
import iq.pharmacy.app.ui.components.DividerLine
import iq.pharmacy.app.ui.components.EmptyState
import iq.pharmacy.app.ui.components.IconLabel
import iq.pharmacy.app.ui.components.IconTile
import iq.pharmacy.app.ui.components.LocalMessage
import iq.pharmacy.app.ui.components.MedicineCard
import iq.pharmacy.app.ui.components.NoteBox
import iq.pharmacy.app.ui.components.PlaceCard
import iq.pharmacy.app.ui.components.PrimaryButton
import iq.pharmacy.app.ui.components.ProviderCard
import iq.pharmacy.app.ui.components.RatingLabel
import iq.pharmacy.app.ui.components.RoundIconButton
import iq.pharmacy.app.ui.components.SecondaryButton
import iq.pharmacy.app.ui.components.SectionTitle
import iq.pharmacy.app.ui.components.Segmented
import iq.pharmacy.app.ui.components.Tone
import iq.pharmacy.app.ui.components.TwoLines
import iq.pharmacy.app.ui.components.icon
import iq.pharmacy.app.ui.components.isOpenNow
import iq.pharmacy.app.ui.components.place
import iq.pharmacy.app.ui.icons.AppIcons
import iq.pharmacy.app.ui.navigation.LocalApp
import iq.pharmacy.app.ui.navigation.LocalRouter
import iq.pharmacy.app.ui.navigation.Routes
import iq.pharmacy.app.ui.navigation.accountGate
import iq.pharmacy.app.ui.theme.AppType
import iq.pharmacy.app.ui.theme.colors

@Composable
private fun CartButton(state: AppState) {
    val router = LocalRouter.current
    if (state.cart.lines.isNotEmpty()) {
        RoundIconButton(AppIcons.Bag, "السلة", { router.go(Routes.CART) }, dot = true)
    }
}

@Composable
fun SearchScreen(state: AppState) {
    val router = LocalRouter.current
    val now = LocalApp.current.store.now()
    var query by rememberSaveable { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (query.isEmpty()) focus.requestFocus() }

    val medicines = remember(query, state.providerAccount) {
        state.medicines()
            .mapNotNull { item -> item.searchScore(query)?.let { it to item } }
            .sortedBy { it.first }
            .map { it.second }
    }
    val providers = remember(query, state.providerAccount) {
        if (query.isBlank()) {
            emptyList()
        } else {
            state.providers()
                .mapNotNull { item ->
                    ArabicSearch.score(query, item.name, item.specialty, item.area, item.type.label, item.services.joinToString(" ") { it.name })
                        ?.let { it to item }
                }
                .sortedBy { it.first }
                .map { it.second }
        }
    }

    AppScreen(title = "البحث", onBack = router::back, action = { CartButton(state) }) {
        item {
            AppTextField(
                query, { query = it }, "اسم الدواء أو الطبيب أو المختبر",
                Modifier.focusRequester(focus),
                placeholder = "مثال: بنادول",
                imeAction = ImeAction.Search,
            )
        }
        if (medicines.isEmpty() && providers.isEmpty()) {
            item { EmptyState(AppIcons.Search, "لا نتائج", "جرّب كتابة الاسم بشكل آخر، بالعربية أو الإنجليزية.") }
        }
        if (medicines.isNotEmpty()) item { SectionTitle(if (query.isBlank()) "كل الأدوية" else "الأدوية") }
        medicines.forEach { medicine ->
            item(key = medicine.id) {
                MedicineResult(state, medicine) { router.go(Routes.medicine(medicine.id)) }
            }
        }
        if (providers.isNotEmpty()) item { SectionTitle("الأطباء والمراكز والصيدليات") }
        providers.forEach { provider ->
            item(key = provider.id) { ProviderCard(provider, now) { router.go(Routes.profileOf(provider.id)) } }
        }
    }
}

@Composable
private fun MedicineResult(state: AppState, medicine: Medicine, onClick: () -> Unit) {
    val today = LocalApp.current.store.now().day
    val prices = remember(medicine.id, state.accounts, today) { state.pricesOf(medicine.id, today) }
    MedicineCard(
        medicine,
        if (prices.isEmpty()) "${medicine.form} · غير متوفر الآن" else "${medicine.form} · في ${Fmt.pharmacies(prices.size)}",
        prices.firstOrNull()?.let { "من ${Fmt.money(it.price)}" },
        onClick,
    )
}

@Composable
fun MedicineScreen(state: AppState, medicineId: String) {
    val router = LocalRouter.current
    val now = LocalApp.current.store.now()
    val medicine = state.medicine(medicineId) ?: return MissingScreen()
    var nearest by rememberSaveable { mutableStateOf(false) }
    val prices = state.pricesOf(medicineId, now.day)
    // لا معنى لكلمة «الأرخص» إذا تساوت كل الأسعار
    val cheapest = prices.firstOrNull()?.price?.takeIf { lowest -> prices.any { it.price > lowest } }
    val sorted = if (nearest) prices.sortedBy { it.pharmacy.distanceKm ?: 0.0 } else prices

    AppScreen(title = medicine.nameAr, onBack = router::back, action = { CartButton(state) }) {
        item {
            AppCard {
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconTile(AppIcons.Pill, size = 60.dp)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(medicine.nameAr, style = AppType.screen)
                        if (medicine.nameEn.isNotBlank()) Text(medicine.nameEn, style = AppType.small, color = colors.muted)
                        Text("${medicine.category} · ${medicine.form}", style = AppType.small, color = colors.muted)
                        if (medicine.brands.isNotBlank()) {
                            Text("معروف باسم ${medicine.brands}", style = AppType.small, color = colors.muted)
                        }
                    }
                }
                if (medicine.needsPrescription) {
                    NoteBox("يُصرف بوصفة طبية فقط. ستُطلب صورة الوصفة عند الطلب.", icon = AppIcons.Document, tone = Tone.WARN)
                }
            }
        }
        if (prices.isEmpty()) {
            item { EmptyState(AppIcons.Pill, "غير متوفر الآن", "لا توجد صيدلية قريبة يتوفر عندها هذا الدواء حالياً.") }
        } else {
            item { SectionTitle("السعر في ${Fmt.pharmacies(prices.size)}") }
            item {
                Segmented(listOf(false to "الأرخص أولاً", true to "الأقرب أولاً"), nearest, { nearest = it }, Modifier.fillMaxWidth())
            }
            sorted.forEach { price ->
                item(key = price.pharmacy.id) {
                    PriceCard(state, medicine, price, cheapest = price.price == cheapest, open = isOpenNow(price.pharmacy.schedule, now))
                }
            }
            item { Text("الأسعار أمثلة للتجربة وليست أسعاراً حقيقية.", style = AppType.caption, color = colors.muted) }
        }
    }
}

@Composable
private fun PriceCard(state: AppState, medicine: Medicine, price: PharmacyPrice, cheapest: Boolean, open: Boolean) {
    val router = LocalRouter.current
    val pharmacy = price.pharmacy
    AppCard(onClick = { router.go(Routes.profileOf(pharmacy.id)) }, padding = 14.dp) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(pharmacy.name, style = AppType.heading)
                Text(
                    listOf(pharmacy.area, Fmt.distance(pharmacy.distanceKm)).filter { it.isNotBlank() }.joinToString(" · "),
                    style = AppType.small,
                    color = colors.muted,
                )
                Text(if (open) "مفتوح الآن" else "مغلق الآن", style = AppType.captionStrong, color = if (open) colors.ok else colors.muted)
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(Fmt.money(price.price), style = AppType.heading)
                if (cheapest) Badge("الأرخص", Tone.OK)
            }
        }
        AddToCartButton(state, pharmacy.id, medicine, Modifier.fillMaxWidth())
    }
}

/** يضيف الدواء، ويسأل أولاً إذا كانت السلة لصيدلية أخرى. */
@Composable
private fun AddToCartButton(
    state: AppState,
    pharmacyId: String,
    medicine: Medicine,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val store = LocalApp.current.store
    val message = LocalMessage.current
    var asking by remember { mutableStateOf(false) }
    val inCart = state.cart.takeIf { it.pharmacyId == pharmacyId }?.lines?.firstOrNull { it.medicineId == medicine.id }?.quantity ?: 0
    val add = {
        if (store.addToCart(pharmacyId, medicine.id)) message("أُضيف إلى السلة") else asking = true
    }
    if (inCart > 0) {
        SecondaryButton("في السلة: $inCart · أضف واحداً", add, modifier, icon = AppIcons.Bag)
    } else {
        PrimaryButton("أضف إلى السلة", add, modifier, enabled = enabled, icon = AppIcons.Bag)
    }
    if (asking) {
        ConfirmDialog(
            title = "نبدأ سلة جديدة؟",
            text = "سلتك فيها أدوية من صيدلية أخرى، وكل طلب يذهب إلى صيدلية واحدة.",
            confirm = "ابدأ سلة جديدة",
            onConfirm = {
                store.addToCart(pharmacyId, medicine.id, replace = true)
                message("أُضيف إلى سلة جديدة")
            },
            onDismiss = { asking = false },
        )
    }
}

@Composable
fun DirectoryScreen(state: AppState, type: ProviderType) {
    val router = LocalRouter.current
    val now = LocalApp.current.store.now()
    var topRated by rememberSaveable { mutableStateOf(false) }
    var filter by rememberSaveable { mutableStateOf("") }
    val all = state.providers().filter { it.type == type }
    val filters = when (type) {
        ProviderType.DOCTOR -> all.map { it.specialty }.filter { it.isNotBlank() }.distinct().map { it to it }
        ProviderType.PHARMACY -> listOf("open" to "مفتوح الآن", "night" to "خافرة ليلاً")
        else -> listOf("open" to "مفتوح الآن")
    }
    val shown = all
        .filter { item ->
            when (filter) {
                "" -> true
                "open" -> isOpenNow(item.schedule, now)
                "night" -> item.nightDuty
                else -> item.specialty == filter
            }
        }
        .let { list ->
            if (topRated) list.sortedByDescending { it.rating } else list.sortedBy { it.distanceKm ?: 0.0 }
        }

    AppScreen(title = type.plural, onBack = router::back) {
        item {
            Segmented(listOf(false to "الأقرب", true to "الأعلى تقييماً"), topRated, { topRated = it }, Modifier.fillMaxWidth())
        }
        item { ChipRow(listOf("" to "الكل") + filters, filter, { filter = it }) }
        if (state.governorate != "بغداد") {
            item { NoteBox("النسخة التجريبية فيها أمثلة من بغداد فقط، لا من ${state.governorate}.") }
        }
        if (shown.isEmpty()) {
            item { EmptyState(type.icon, "لا نتائج بهذا الاختيار", "جرّب خياراً آخر.") }
        }
        shown.forEach { provider ->
            item(key = provider.id) { ProviderCard(provider, now) { router.go(Routes.profileOf(provider.id)) } }
        }
    }
}

@Composable
fun ProviderScreen(state: AppState, providerId: String) {
    val router = LocalRouter.current
    val gate = accountGate(state)
    val provider = state.provider(providerId) ?: return MissingScreen()
    val books = provider.type.takesBookings
    val today = LocalApp.current.store.now().day
    // صاحب الحساب يعاين صفحته فقط، ولا يحجز عند نفسه من لوحة العمل
    val preview = provider.mine && state.mode == Mode.PROVIDER
    val cartHere = state.cart.pharmacyId == provider.id && state.cart.lines.isNotEmpty()

    AppScreen(
        title = provider.type.label,
        onBack = router::back,
        action = { CartButton(state) },
        bottom = when {
            preview -> null
            provider.type == ProviderType.DOCTOR -> {
                {
                    PrimaryButton(
                        "احجز موعداً · ${Fmt.money(provider.fee)}",
                        { gate { router.go(Routes.book(provider.id)) } },
                        Modifier.fillMaxWidth(),
                        icon = AppIcons.Calendar,
                        large = true,
                    )
                }
            }
            cartHere -> {
                { PrimaryButton("عرض السلة", { router.go(Routes.CART) }, Modifier.fillMaxWidth(), icon = AppIcons.Bag, large = true) }
            }
            else -> null
        },
    ) {
        if (preview) item { NoteBox("هكذا تظهر صفحتك للمراجعين. الأزرار تعمل من حساب المراجع فقط.") }
        item { ProviderHeader(provider) }
        if (provider.point != null || provider.landmark.isNotBlank()) item { ProviderPlace(provider) }
        item { ProviderHours(provider) }
        if (provider.about.isNotBlank()) {
            item {
                AppCard(spacing = 6.dp) {
                    Text("نبذة", style = AppType.heading)
                    Text(provider.about, style = AppType.body, color = colors.muted)
                }
            }
        }
        if (books && provider.type != ProviderType.DOCTOR) {
            item { SectionTitle("الخدمات والأسعار") }
            item {
                ServiceList(provider.services, enabled = !preview) { service ->
                    gate { router.go(Routes.book(provider.id, service.id)) }
                }
            }
        }
        if (!books) {
            item { SectionTitle("الأدوية المتوفرة") }
            provider.stock.filter { it.canSell(today) }.forEach { stock ->
                val medicine = state.medicine(stock.medicineId)
                if (medicine != null) {
                    item(key = stock.medicineId) {
                        AppCard(padding = 14.dp) {
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                TwoLines(
                                    medicine.nameAr,
                                    medicine.form + if (medicine.needsPrescription) " · يحتاج وصفة" else "",
                                    Modifier.weight(1f),
                                )
                                Text(Fmt.money(stock.price), style = AppType.strong)
                            }
                            AddToCartButton(state, provider.id, medicine, Modifier.fillMaxWidth(), enabled = !preview)
                        }
                    }
                }
            }
        }
    }
}

/** عنوان المكان الذي حدده صاحبه، مع زر يفتحه في الخرائط. */
@Composable
fun ProviderPlace(provider: Provider) {
    PlaceCard(
        "موقع ${provider.type.place}", provider.name, provider.governorate, provider.area, provider.landmark, provider.point, provider.distanceKm,
    )
}

@Composable
private fun ProviderHeader(provider: Provider) {
    AppCard {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            if (provider.type == ProviderType.DOCTOR) Avatar(provider.name, size = 64.dp) else IconTile(provider.type.icon, size = 64.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(provider.name, style = AppType.screen)
                if (provider.specialty.isNotBlank()) Text(provider.specialty, style = AppType.note, color = colors.muted)
                IconLabel(
                    AppIcons.Pin,
                    listOf(provider.governorate, provider.area, Fmt.distance(provider.distanceKm)).filter { it.isNotBlank() }.joinToString(" · "),
                    color = colors.muted,
                )
            }
        }
        DividerLine()
        Row(Modifier.fillMaxWidth()) {
            Stat(Modifier.weight(1f), if (provider.type.takesBookings) "مراجع مؤكد" else "طلب مكتمل", Fmt.number(provider.confirmedVisits))
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                RatingLabel(provider.rating, provider.ratingCount, Modifier.padding(vertical = 4.dp))
                Text("التقييم", style = AppType.caption, color = colors.muted)
            }
            if (provider.type == ProviderType.DOCTOR) {
                Stat(Modifier.weight(1f), "الكشفية", Fmt.money(provider.fee))
            } else if (!provider.type.takesBookings) {
                Stat(Modifier.weight(1f), "أجرة التوصيل", Fmt.money(provider.deliveryFee))
            }
        }
    }
}

@Composable
private fun Stat(modifier: Modifier, label: String, value: String) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = AppType.strong, textAlign = TextAlign.Center)
        Text(label, style = AppType.caption, color = colors.muted, textAlign = TextAlign.Center)
    }
}

@Composable
private fun ProviderHours(provider: Provider) {
    val schedule = provider.schedule
    val allDay = schedule.startMinute == 0 && schedule.endMinute == 24 * 60
    AppCard(spacing = 8.dp) {
        IconLabel(AppIcons.Calendar, Fmt.scheduleDays(schedule.days))
        IconLabel(
            AppIcons.Clock,
            if (allDay) "على مدار الساعة" else "من ${Fmt.time(schedule.startMinute)} إلى ${Fmt.time(schedule.endMinute)}",
        )
        if (provider.nightDuty) IconLabel(AppIcons.Moon, "صيدلية خافرة ليلاً")
        if (provider.homeVisit) IconLabel(AppIcons.Home, "سحب العينة من المنزل")
    }
}

@Composable
private fun ServiceList(services: List<Service>, enabled: Boolean, onBook: (Service) -> Unit) {
    AppCard(padding = 14.dp) {
        services.forEachIndexed { index, service ->
            if (index > 0) DividerLine()
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                TwoLines(service.name, Fmt.money(service.price), Modifier.weight(1f))
                PrimaryButton("احجز", { onBook(service) }, enabled = enabled)
            }
        }
    }
}

/** تظهر إذا حُذف العنصر أثناء فتح صفحته. */
@Composable
fun MissingScreen() {
    val router = LocalRouter.current
    AppScreen(title = "", onBack = router::back) {
        item { EmptyState(AppIcons.Info, "لم يعد هذا العنصر موجوداً", "ارجع إلى الصفحة السابقة.") }
    }
}
