package iq.pharmacy.app.ui.welcome

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import iq.pharmacy.app.core.AppState
import iq.pharmacy.app.core.Email
import iq.pharmacy.app.core.Fmt
import iq.pharmacy.app.core.Passwords
import iq.pharmacy.app.core.Phone
import iq.pharmacy.app.core.ProviderAccount
import iq.pharmacy.app.ui.components.AppCard
import iq.pharmacy.app.ui.components.AppScreen
import iq.pharmacy.app.ui.components.AppTextField
import iq.pharmacy.app.ui.components.CODE_LENGTH
import iq.pharmacy.app.ui.components.CodeInput
import iq.pharmacy.app.ui.components.NoteBox
import iq.pharmacy.app.ui.components.PrimaryButton
import iq.pharmacy.app.ui.components.Segmented
import iq.pharmacy.app.ui.components.TwoLines
import iq.pharmacy.app.ui.navigation.LocalApp
import iq.pharmacy.app.ui.navigation.LocalRouter
import iq.pharmacy.app.ui.navigation.Routes
import iq.pharmacy.app.ui.theme.AppType
import iq.pharmacy.app.ui.theme.colors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** النسخة التجريبية لا ترسل رسائل، فالرمز ثابت ومكتوب أمام المستخدم. */
private const val TRIAL_CODE = "1234"

private const val PHONE_ERROR = "اكتب رقماً عراقياً من 11 رقماً يبدأ بـ 07"
private const val EMAIL_ERROR = "اكتب إيميلاً صحيحاً"

@Composable
fun PatientSignupScreen() {
    val store = LocalApp.current.store
    val router = LocalRouter.current
    val scope = rememberCoroutineScope()
    var name by rememberSaveable { mutableStateOf("") }
    var byPhone by rememberSaveable { mutableStateOf(true) }
    var phone by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var checked by rememberSaveable { mutableStateOf(false) }
    var verifying by rememberSaveable { mutableStateOf(false) }
    var busy by rememberSaveable { mutableStateOf(false) }

    val number = Phone.normalize(phone)
    val nameError = if (name.isBlank()) "اكتب اسمك" else null
    val contactError = when {
        byPhone && number == null -> PHONE_ERROR
        !byPhone && !Email.isValid(email) -> EMAIL_ERROR
        else -> null
    }
    val passwordError = if (!byPhone && password.length < Passwords.MIN_LENGTH) "8 أحرف أو أكثر" else null

    if (verifying && number != null) {
        CodeScreen(number, onBack = { verifying = false }) {
            store.registerPatient(name, phone = number)
            router.finishSignup()
        }
        return
    }

    AppScreen(
        title = "إنشاء حساب مراجع",
        onBack = router::back,
        bottom = {
            PrimaryButton(
                if (byPhone) "أرسل رمز التحقق" else "إنشاء الحساب",
                {
                    checked = true
                    when {
                        nameError != null || contactError != null || passwordError != null -> Unit
                        byPhone -> verifying = true
                        else -> {
                            busy = true
                            scope.launch {
                                val hash = withContext(Dispatchers.Default) { Passwords.hash(password) }
                                store.registerPatient(name, email = email.trim(), passwordHash = hash)
                                router.finishSignup()
                            }
                        }
                    }
                },
                Modifier.fillMaxWidth(),
                enabled = !busy,
                large = true,
            )
        },
    ) {
        item {
            AppTextField(
                name, { name = it }, "الاسم الكامل",
                placeholder = "مثال: أحمد كريم",
                error = nameError.takeIf { checked },
            )
        }
        item {
            Segmented(listOf(true to "رقم الهاتف", false to "الإيميل"), byPhone, { byPhone = it }, Modifier.fillMaxWidth())
        }
        if (byPhone) {
            item { PhoneField(phone, { phone = it }, contactError.takeIf { checked }) }
        } else {
            item { EmailField(email, { email = it }, contactError.takeIf { checked }) }
            item {
                PasswordField(password, { password = it }, "كلمة السر", passwordError.takeIf { checked }, "8 أحرف أو أكثر")
            }
            item { NoteBox("سنطلب توثيق رقم هاتفك قبل أول حجز أو طلب.") }
        }
        item { NoteBox("بياناتك تبقى على هذا الهاتف. النسخة التجريبية لا تتصل بالإنترنت.") }
    }
}

@Composable
fun VerifyPhoneScreen() {
    val store = LocalApp.current.store
    val router = LocalRouter.current
    var phone by rememberSaveable { mutableStateOf("") }
    var checked by rememberSaveable { mutableStateOf(false) }
    var verifying by rememberSaveable { mutableStateOf(false) }
    val number = Phone.normalize(phone)

    if (verifying && number != null) {
        CodeScreen(number, onBack = { verifying = false }) {
            store.setPhone(number)
            router.back()
        }
        return
    }
    AppScreen(
        title = "توثيق رقم الهاتف",
        onBack = router::back,
        bottom = {
            PrimaryButton(
                "أرسل رمز التحقق",
                {
                    checked = true
                    if (number != null) verifying = true
                },
                Modifier.fillMaxWidth(),
                large = true,
            )
        },
    ) {
        item {
            Text(
                "تتصل بك العيادة أو الصيدلية على هذا الرقم إذا احتاجت.",
                style = AppType.body,
                color = colors.muted,
            )
        }
        item { PhoneField(phone, { phone = it }, PHONE_ERROR.takeIf { checked && number == null }) }
    }
}

@Composable
fun LoginScreen(state: AppState) {
    val store = LocalApp.current.store
    val router = LocalRouter.current
    val scope = rememberCoroutineScope()
    var byPhone by rememberSaveable { mutableStateOf(true) }
    var phone by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    var verifying by rememberSaveable { mutableStateOf(false) }
    var choosing by rememberSaveable { mutableStateOf(false) }

    val number = Phone.normalize(phone)
    val patient = state.profile?.takeIf { it.phone.isNotEmpty() && it.phone == number }
    val providers = state.accounts.filter { it.phone == number }

    fun openPatient() {
        store.openPatientSide()
        router.restart(Routes.PATIENT)
    }

    fun openProvider(account: ProviderAccount) {
        store.openAccount(account.id)
        router.restart(Routes.PROVIDER)
    }

    if (verifying && number != null) {
        CodeScreen(number, onBack = { verifying = false }) {
            when {
                providers.size + (if (patient == null) 0 else 1) > 1 -> {
                    verifying = false
                    choosing = true
                }
                patient != null -> openPatient()
                else -> providers.firstOrNull()?.let(::openProvider)
            }
        }
        return
    }

    if (choosing) {
        AppScreen(title = "بأي حساب تدخل؟", onBack = { choosing = false }) {
            if (patient != null) item { AppCard(onClick = ::openPatient) { TwoLines(patient.name, "حساب مراجع") } }
            providers.forEach { account ->
                item(key = account.id) {
                    AppCard(onClick = { openProvider(account) }) { TwoLines(account.displayName, "حساب ${account.type.label}") }
                }
            }
        }
        return
    }

    AppScreen(
        title = "تسجيل الدخول",
        onBack = router::back,
        bottom = {
            PrimaryButton(
                if (byPhone) "أرسل رمز التحقق" else "دخول",
                {
                    if (byPhone) {
                        error = when {
                            number == null -> PHONE_ERROR
                            patient == null && providers.isEmpty() -> "لا يوجد حساب بهذا الرقم على هذا الهاتف"
                            else -> null
                        }
                        if (error == null) verifying = true
                    } else {
                        val profile = state.profile?.takeIf { it.email.equals(email.trim(), ignoreCase = true) && it.passwordHash.isNotEmpty() }
                        scope.launch {
                            val right = profile != null &&
                                withContext(Dispatchers.Default) { Passwords.matches(password, profile.passwordHash) }
                            if (right) openPatient() else error = "الإيميل أو كلمة السر غير صحيحة"
                        }
                    }
                },
                Modifier.fillMaxWidth(),
                large = true,
            )
        },
    ) {
        item {
            Segmented(
                listOf(true to "رقم الهاتف", false to "الإيميل"),
                byPhone,
                {
                    byPhone = it
                    error = null
                },
                Modifier.fillMaxWidth(),
            )
        }
        if (byPhone) {
            item { PhoneField(phone, { phone = it }, error) }
        } else {
            item { EmailField(email, { email = it }, null) }
            item { PasswordField(password, { password = it }, "كلمة السر", error) }
        }
        item { NoteBox("في النسخة التجريبية يُحفظ الحساب على الهاتف الذي أنشأته عليه فقط.") }
    }
}

@Composable
fun CodeScreen(phone: String, onBack: () -> Unit, onVerified: () -> Unit) {
    var code by rememberSaveable { mutableStateOf("") }
    val wrong = code.length == CODE_LENGTH && code != TRIAL_CODE
    AppScreen(title = "رمز التحقق", onBack = onBack) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("اكتب الرمز المرسل إلى الرقم", style = AppType.body, color = colors.muted)
                PhoneText(phone)
            }
        }
        item {
            CodeInput(
                code,
                {
                    code = it
                    if (it == TRIAL_CODE) onVerified()
                },
                "رمز التحقق",
                Modifier.fillMaxWidth(),
                error = wrong,
            )
        }
        if (wrong) item { Text("الرمز غير صحيح", style = AppType.noteStrong, color = colors.danger) }
        item { NoteBox("النسخة التجريبية لا ترسل رسائل. اكتب الرمز $TRIAL_CODE") }
    }
}

@Composable
private fun PhoneText(phone: String) {
    Text(
        Fmt.phone(phone),
        style = AppType.heading.copy(textDirection = TextDirection.Ltr),
    )
}

@Composable
fun PhoneField(value: String, onValueChange: (String) -> Unit, error: String?, label: String = "رقم الهاتف") {
    AppTextField(
        value, onValueChange, label,
        placeholder = "07XX XXX XXXX",
        keyboardType = KeyboardType.Phone,
        error = error,
        ltr = true,
    )
}

@Composable
private fun EmailField(value: String, onValueChange: (String) -> Unit, error: String?) {
    AppTextField(
        value, onValueChange, "الإيميل",
        placeholder = "name@example.com",
        keyboardType = KeyboardType.Email,
        error = error,
        ltr = true,
    )
}

@Composable
fun PasswordField(value: String, onValueChange: (String) -> Unit, label: String, error: String?, helper: String? = null) {
    AppTextField(
        value, onValueChange, label,
        keyboardType = KeyboardType.Password,
        imeAction = ImeAction.Done,
        error = error,
        helper = helper,
        ltr = true,
        password = true,
    )
}
