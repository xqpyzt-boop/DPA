package iq.pharmacy.app.ui.provider

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import iq.pharmacy.app.core.AppState
import iq.pharmacy.app.core.BillingRules
import iq.pharmacy.app.core.DemoCatalog
import iq.pharmacy.app.core.Fmt
import iq.pharmacy.app.core.GeoPoint
import iq.pharmacy.app.core.Mode
import iq.pharmacy.app.core.Phone
import iq.pharmacy.app.core.ProviderAccount
import iq.pharmacy.app.core.ProviderType
import iq.pharmacy.app.core.firstSchedule
import iq.pharmacy.app.ui.components.AppCard
import iq.pharmacy.app.ui.components.AppScreen
import iq.pharmacy.app.ui.components.AppTextField
import iq.pharmacy.app.ui.components.EmptyState
import iq.pharmacy.app.ui.components.IconLabel
import iq.pharmacy.app.ui.components.LinkButton
import iq.pharmacy.app.ui.components.LocalMessage
import iq.pharmacy.app.ui.components.LocationSheet
import iq.pharmacy.app.ui.components.NoteBox
import iq.pharmacy.app.ui.components.OptionsSheet
import iq.pharmacy.app.ui.components.PickerField
import iq.pharmacy.app.ui.components.PrimaryButton
import iq.pharmacy.app.ui.components.SecondaryButton
import iq.pharmacy.app.ui.components.Tone
import iq.pharmacy.app.ui.components.WholePhoto
import iq.pharmacy.app.ui.components.icon
import iq.pharmacy.app.ui.components.placeFields
import iq.pharmacy.app.ui.components.rememberPhotoPicker
import iq.pharmacy.app.ui.icons.AppIcons
import iq.pharmacy.app.ui.navigation.LocalApp
import iq.pharmacy.app.ui.navigation.LocalRouter
import iq.pharmacy.app.ui.navigation.Routes
import iq.pharmacy.app.ui.theme.AppType
import iq.pharmacy.app.ui.theme.colors
import iq.pharmacy.app.ui.welcome.CodeScreen
import iq.pharmacy.app.ui.welcome.PhoneField

private val steps = listOf("البيانات", "الإجازة", "المراجعة", "التفعيل")
private const val DETAILS = 0
private const val VERIFY = 10
private const val LICENSE = 1
private const val REVIEW = 2
private const val DONE = 3

@Composable
fun ProviderSignupScreen(state: AppState) {
    val store = LocalApp.current.store
    val router = LocalRouter.current
    var step by rememberSaveable { mutableIntStateOf(DETAILS) }
    var type by rememberSaveable { mutableStateOf(ProviderType.DOCTOR) }
    var ownerName by rememberSaveable { mutableStateOf("") }
    var facilityName by rememberSaveable { mutableStateOf("") }
    var specialty by rememberSaveable { mutableStateOf("") }
    var governorate by rememberSaveable { mutableStateOf(state.governorate) }
    var area by rememberSaveable { mutableStateOf(state.area) }
    var landmark by rememberSaveable { mutableStateOf("") }
    var point by rememberSaveable { mutableStateOf("") }
    var metres by rememberSaveable { mutableIntStateOf(0) }
    var phone by rememberSaveable { mutableStateOf(state.profile?.phone.orEmpty()) }
    var photo by rememberSaveable { mutableStateOf<String?>(null) }
    var checked by rememberSaveable { mutableStateOf(false) }
    var picking by remember { mutableStateOf("") }

    val doctor = type == ProviderType.DOCTOR
    val number = Phone.normalize(phone)
    val complete = ownerName.isNotBlank() && number != null && (if (doctor) specialty.isNotBlank() else facilityName.isNotBlank())

    fun goBack() {
        when (step) {
            DETAILS -> router.back()
            LICENSE, VERIFY -> step = DETAILS
            REVIEW -> step = LICENSE
        }
    }
    BackHandler(enabled = step != DETAILS && step != DONE) { goBack() }

    if (step == VERIFY && number != null) {
        CodeScreen(number, onBack = ::goBack) { step = LICENSE }
        return
    }

    AppScreen(
        title = "إنشاء حساب مقدم خدمة",
        onBack = if (step == DONE) null else ::goBack,
        bottom = {
            when (step) {
                DETAILS -> PrimaryButton(
                    "التالي: إجازة العمل",
                    {
                        checked = true
                        // الرقم الموثّق في حساب المراجع لا يحتاج توثيقاً ثانياً
                        if (complete) step = if (number == state.profile?.phone) LICENSE else VERIFY
                    },
                    Modifier.fillMaxWidth(),
                    large = true,
                )
                LICENSE -> PrimaryButton(
                    if (photo == null) "تخطَّ في النسخة التجريبية" else "أرسل للمراجعة",
                    { step = REVIEW },
                    Modifier.fillMaxWidth(),
                    large = true,
                )
                REVIEW -> PrimaryButton(
                    "وافق على الطلب للتجربة",
                    {
                        store.activateProvider(
                            ProviderAccount(
                                type = type,
                                ownerName = ownerName.trim(),
                                facilityName = facilityName.trim(),
                                specialty = if (doctor) specialty else "",
                                governorate = governorate,
                                area = area,
                                landmark = landmark.trim(),
                                point = GeoPoint.parse(point),
                                phone = number.orEmpty(),
                                licensePhoto = photo,
                                freeFromDay = store.now().day,
                                schedule = firstSchedule(),
                            ),
                        )
                        step = DONE
                    },
                    Modifier.fillMaxWidth(),
                    large = true,
                )
                else -> PrimaryButton("ابدأ العمل", { router.restart(Routes.PROVIDER) }, Modifier.fillMaxWidth(), large = true)
            }
        },
    ) {
        item { StepBar(if (step == VERIFY) DETAILS else step) }
        when (step) {
            DETAILS -> {
                item { TypePicker(type) { type = it } }
                state.accounts.firstOrNull { it.type == type }?.let { existing ->
                    item {
                        NoteBox(
                            "على هذا الهاتف ${type.label} باسم ${existing.displayName}. التسجيل من جديد يستبدل هذا الحساب وسجلاته.",
                            icon = AppIcons.Alert,
                            tone = Tone.WARN,
                            action = if (state.mode == Mode.WELCOME) "ادخل إلى الحساب الموجود" else null,
                            onAction = { router.go(Routes.LOGIN) },
                        )
                    }
                }
                item {
                    AppTextField(
                        ownerName, { ownerName = it }, if (doctor) "الاسم الكامل" else "اسم صاحب الإجازة",
                        placeholder = "كما في إجازة ممارسة المهنة",
                        error = "اكتب الاسم".takeIf { checked && ownerName.isBlank() },
                    )
                }
                item {
                    if (doctor) {
                        PickerField("التخصص", specialty, { picking = "specialty" })
                        if (checked && specialty.isBlank()) Text("اختر التخصص", style = AppType.caption, color = colors.danger)
                    } else {
                        AppTextField(
                            facilityName, { facilityName = it }, facilityLabel(type),
                            placeholder = "الاسم كما في الإجازة",
                            error = "اكتب الاسم".takeIf { checked && facilityName.isBlank() },
                        )
                    }
                }
                placeFields(
                    type, governorate, area, landmark, GeoPoint.parse(point), metres,
                    onFound = { found, name ->
                        point = found.point.text
                        metres = found.metres
                        governorate = name.governorate
                        area = name.area
                    },
                    onPickArea = { picking = "location" },
                    onLandmark = { landmark = it },
                )
                item {
                    PhoneField(phone, { phone = it }, "اكتب رقماً عراقياً من 11 رقماً يبدأ بـ 07".takeIf { checked && number == null })
                }
                item {
                    NoteBox("لا دفع الآن: بعد مراجعة إجازتك يُفعَّل حسابك مجاناً لمدة 3 أشهر.", icon = AppIcons.Shield)
                }
            }
            LICENSE -> license(photo) { photo = it }
            REVIEW -> review()
            DONE -> done(state)
        }
    }

    when (picking) {
        "specialty" -> OptionsSheet("التخصص", DemoCatalog.specialties, specialty, { picking = "" }) { specialty = it }
        "location" -> LocationSheet(governorate, area, { picking = "" }) { newGovernorate, newArea ->
            governorate = newGovernorate
            area = newArea
        }
    }
}

private fun facilityLabel(type: ProviderType): String = when (type) {
    ProviderType.PHARMACY -> "اسم الصيدلية"
    ProviderType.LAB -> "اسم المختبر"
    ProviderType.RADIOLOGY -> "اسم مركز الأشعة"
    else -> "اسم المستشفى"
}

private fun LazyListScope.license(photo: String?, onChange: (String?) -> Unit) {
    item {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("صورة الإجازة", style = AppType.screen)
            Text("يراجعها المشرف قبل تفعيل حسابك، ولا تظهر للمراجعين.", style = AppType.note, color = colors.muted)
        }
    }
    item { LicensePhoto(photo, onChange) }
}

@Composable
private fun LicensePhoto(photo: String?, onChange: (String?) -> Unit) {
    val message = LocalMessage.current
    val picker = rememberPhotoPicker(onFailed = { message("تعذر فتح الصورة، جرّب صورة أخرى") }, onPicked = { onChange(it) })
    AppCard {
        if (photo == null) {
            EmptyState(AppIcons.Document, "صوّر الإجازة كاملة", "تأكد أن الاسم والرقم والتاريخ واضحة.")
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PrimaryButton("التقط صورة", picker.fromCamera, Modifier.weight(1f), icon = AppIcons.Camera)
                SecondaryButton("من المعرض", picker.fromGallery, Modifier.weight(1f), icon = AppIcons.Image)
            }
        } else {
            WholePhoto(photo, "صورة الإجازة", maxHeight = 380.dp)
            LinkButton("تغيير الصورة", { onChange(null) })
        }
    }
}

private fun LazyListScope.review() {
    item {
        EmptyState(
            AppIcons.Clock,
            "طلبك قيد المراجعة",
            "يتأكد المشرف من الإجازة ثم يفعّل الحساب. في النسخة التجريبية توافق أنت على الطلب من الزر في الأسفل.",
        )
    }
}

private fun LazyListScope.done(state: AppState) {
    item {
        EmptyState(AppIcons.Shield, "تم تفعيل حسابك", "صار ${state.providerAccount?.displayName.orEmpty()} ظاهراً في البحث.")
    }
    item {
        val account = state.providerAccount ?: return@item
        AppCard(spacing = 10.dp) {
            IconLabel(AppIcons.Gift, "مجاني حتى ${Fmt.shortDate(account.freeFromDay + BillingRules.FREE_DAYS)}")
            IconLabel(AppIcons.Card, "بعدها ${BillingRules.packLine(account.type)}")
            IconLabel(AppIcons.Info, "أضفنا سجلات مثال لتجرّب اللوحة")
        }
    }
}

@Composable
private fun StepBar(step: Int) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        steps.forEachIndexed { index, label ->
            val reached = index <= step
            Column(
                Modifier.width(66.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    Modifier
                        .size(28.dp)
                        .background(if (reached) colors.primary else colors.card, CircleShape)
                        .border(1.5.dp, if (reached) colors.primary else colors.border, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    if (index < step) {
                        Icon(AppIcons.Check, contentDescription = "تم", modifier = Modifier.size(16.dp), tint = colors.onPrimary)
                    } else {
                        Text("${index + 1}", style = AppType.smallStrong, color = if (reached) colors.onPrimary else colors.muted)
                    }
                }
                Text(
                    label,
                    style = if (index == step) AppType.captionStrong else AppType.caption,
                    color = if (index == step) colors.primaryText else colors.muted,
                )
            }
            if (index < steps.lastIndex) {
                Box(
                    Modifier
                        .weight(1f)
                        .padding(top = 13.dp)
                        .heightIn(min = 2.dp)
                        .background(if (index < step) colors.primary else colors.border),
                )
            }
        }
    }
}

@Composable
private fun TypePicker(selected: ProviderType, onSelect: (ProviderType) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("نوع الخدمة", style = AppType.smallStrong)
        ProviderType.entries.chunked(3).forEach { rowTypes ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                rowTypes.forEach { type ->
                    val active = type == selected
                    val shape = RoundedCornerShape(16.dp)
                    Column(
                        Modifier
                            .weight(1f)
                            .heightIn(min = 72.dp)
                            .clip(shape)
                            .background(if (active) colors.soft else colors.card)
                            .border(if (active) 2.dp else 1.dp, if (active) colors.primary else colors.border, shape)
                            .selectable(selected = active, role = Role.RadioButton) { onSelect(type) }
                            .padding(6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
                    ) {
                        val ink = if (active) colors.primaryText else colors.text
                        Icon(type.icon, contentDescription = null, modifier = Modifier.size(22.dp), tint = ink)
                        Text(type.label, style = AppType.smallStrong, color = ink, textAlign = TextAlign.Center)
                    }
                }
                repeat(3 - rowTypes.size) { Box(Modifier.weight(1f)) }
            }
        }
    }
}
