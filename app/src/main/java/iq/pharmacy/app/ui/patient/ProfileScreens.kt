package iq.pharmacy.app.ui.patient

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import iq.pharmacy.app.core.AppState
import iq.pharmacy.app.core.Passwords
import iq.pharmacy.app.core.Phone
import iq.pharmacy.app.ui.components.AppCard
import iq.pharmacy.app.ui.components.AppScreen
import iq.pharmacy.app.ui.components.AppTextField
import iq.pharmacy.app.ui.components.Avatar
import iq.pharmacy.app.ui.components.ChipFlow
import iq.pharmacy.app.ui.components.EmptyState
import iq.pharmacy.app.ui.components.IconTile
import iq.pharmacy.app.ui.components.LinkButton
import iq.pharmacy.app.ui.components.LocalMessage
import iq.pharmacy.app.ui.components.PrimaryButton
import iq.pharmacy.app.ui.components.RoundIconButton
import iq.pharmacy.app.ui.components.SecondaryButton
import iq.pharmacy.app.ui.components.SectionTitle
import iq.pharmacy.app.ui.components.TwoLines
import iq.pharmacy.app.ui.components.rememberPhotoPicker
import iq.pharmacy.app.ui.icons.AppIcons
import iq.pharmacy.app.ui.navigation.LocalApp
import iq.pharmacy.app.ui.navigation.LocalRouter
import iq.pharmacy.app.ui.navigation.Routes
import iq.pharmacy.app.ui.theme.colors
import iq.pharmacy.app.ui.welcome.PasswordField
import iq.pharmacy.app.ui.welcome.PhoneField
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun ProfileScreen(state: AppState) {
    val store = LocalApp.current.store
    val router = LocalRouter.current
    val message = LocalMessage.current
    val profile = state.profile ?: return MissingScreen()
    var name by rememberSaveable { mutableStateOf(profile.name) }
    var allergies by rememberSaveable { mutableStateOf(profile.allergies) }
    val picker = rememberPhotoPicker(onFailed = { message("تعذر فتح الصورة، جرّب صورة أخرى") }, onPicked = { store.setPhoto(it) })

    AppScreen(
        title = "بياناتي",
        onBack = router::back,
        bottom = {
            PrimaryButton(
                "حفظ",
                {
                    store.renameProfile(name)
                    store.setAllergies(allergies)
                    router.back()
                    message("حُفظت بياناتك")
                },
                Modifier.fillMaxWidth(),
                enabled = name.isNotBlank(),
                large = true,
            )
        },
    ) {
        item {
            Column(
                Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Avatar(profile.name, size = 104.dp, photo = profile.photo)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SecondaryButton("التقط صورة", picker.fromCamera, icon = AppIcons.Camera)
                    SecondaryButton("من المعرض", picker.fromGallery, icon = AppIcons.Image)
                }
                if (profile.photo != null) LinkButton("إزالة الصورة", { store.setPhoto(null) }, color = colors.danger)
            }
        }
        item { AppTextField(name, { name = it }, "الاسم الكامل") }
        item {
            AppTextField(
                allergies, { allergies = it }, "حساسية من دواء (اختياري)",
                placeholder = "مثال: البنسلين",
                imeAction = ImeAction.Done,
                helper = "يراها الطبيب عند كتابة وصفتك، في حجوزاتك القادمة لنفسك",
            )
        }
    }
}

@Composable
fun PasswordScreen(state: AppState) {
    val store = LocalApp.current.store
    val router = LocalRouter.current
    val message = LocalMessage.current
    val scope = rememberCoroutineScope()
    var current by rememberSaveable { mutableStateOf("") }
    var next by rememberSaveable { mutableStateOf("") }
    var currentError by rememberSaveable { mutableStateOf<String?>(null) }
    var checked by rememberSaveable { mutableStateOf(false) }
    val nextError = "8 أحرف أو أكثر".takeIf { checked && next.length < Passwords.MIN_LENGTH }

    AppScreen(
        title = "تغيير كلمة السر",
        onBack = router::back,
        bottom = {
            PrimaryButton(
                "حفظ كلمة السر",
                {
                    checked = true
                    if (next.length >= Passwords.MIN_LENGTH) {
                        scope.launch {
                            val stored = state.profile?.passwordHash.orEmpty()
                            val hash = withContext(Dispatchers.Default) {
                                if (Passwords.matches(current, stored)) Passwords.hash(next) else null
                            }
                            if (hash == null) {
                                currentError = "كلمة السر الحالية غير صحيحة"
                            } else {
                                store.setPasswordHash(hash)
                                router.back()
                                message("تغيّرت كلمة السر")
                            }
                        }
                    }
                },
                Modifier.fillMaxWidth(),
                large = true,
            )
        },
    ) {
        item {
            PasswordField(
                current,
                {
                    current = it
                    currentError = null
                },
                "كلمة السر الحالية",
                currentError,
            )
        }
        item { PasswordField(next, { next = it }, "كلمة السر الجديدة", nextError, "8 أحرف أو أكثر") }
    }
}

@Composable
fun AddressesScreen(state: AppState) {
    val store = LocalApp.current.store
    val router = LocalRouter.current
    val addresses = state.profile?.addresses.orEmpty()
    AppScreen(
        title = "العناوين المحفوظة",
        onBack = router::back,
        bottom = {
            PrimaryButton("عنوان جديد", { router.go(Routes.NEW_ADDRESS) }, Modifier.fillMaxWidth(), icon = AppIcons.Plus, large = true)
        },
    ) {
        if (addresses.isEmpty()) {
            item { EmptyState(AppIcons.Pin, "لا توجد عناوين", "احفظ عنوان البيت أو العمل لتطلب أسرع.") }
        }
        addresses.forEach { address ->
            item(key = address.id) {
                AppCard {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconTile(AppIcons.Pin)
                        TwoLines(address.title, address.oneLine, Modifier.weight(1f))
                        RoundIconButton(AppIcons.Trash, "حذف ${address.title}", { store.removeAddress(address.id) }, tint = colors.danger)
                    }
                }
            }
        }
    }
}

@Composable
fun FamilyScreen(state: AppState) {
    val store = LocalApp.current.store
    val router = LocalRouter.current
    val message = LocalMessage.current
    val family = state.profile?.family.orEmpty()
    var name by rememberSaveable { mutableStateOf("") }
    var relation by rememberSaveable { mutableStateOf("ابني") }
    var phone by rememberSaveable { mutableStateOf("") }
    var checked by rememberSaveable { mutableStateOf(false) }
    val number = Phone.normalize(phone)
    val phoneError = "الرقم غير صحيح. اتركه فارغاً إن لم تحتجه".takeIf { checked && phone.isNotBlank() && number == null }

    AppScreen(title = "أفراد العائلة", onBack = router::back) {
        if (family.isEmpty()) {
            item { EmptyState(AppIcons.Users, "أضف عائلتك", "احجز لطفلك أو والديك من حسابك، وأرسل موقعك إليهم عند الطوارئ.") }
        }
        family.forEach { person ->
            item(key = person.id) {
                AppCard {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Avatar(person.name)
                        TwoLines(
                            person.name,
                            if (person.phone.isBlank()) person.relation else "${person.relation} · رقمه محفوظ للطوارئ",
                            Modifier.weight(1f),
                        )
                        RoundIconButton(AppIcons.Trash, "حذف ${person.name}", { store.removeFamilyMember(person.id) }, tint = colors.danger)
                    }
                }
            }
        }
        item { SectionTitle("إضافة فرد") }
        item {
            AppCard(spacing = 14.dp) {
                AppTextField(name, { name = it }, "الاسم", error = "اكتب الاسم".takeIf { checked && name.isBlank() })
                ChipFlow(listOf("ابني", "ابنتي", "زوجتي", "زوجي", "والدي", "والدتي"), relation) { relation = it }
                PhoneField(phone, { phone = it }, phoneError, "رقم هاتفه (اختياري)")
                PrimaryButton(
                    "إضافة",
                    {
                        checked = true
                        if (name.isNotBlank() && (phone.isBlank() || number != null)) {
                            store.addFamilyMember(name, relation, number.orEmpty())
                            message("أُضيف ${name.trim()}")
                            name = ""
                            phone = ""
                            checked = false
                        }
                    },
                    Modifier.fillMaxWidth(),
                    icon = AppIcons.Plus,
                )
            }
        }
    }
}
