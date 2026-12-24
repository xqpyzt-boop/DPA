package iq.pharmacy.app.ui.patient

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import iq.pharmacy.app.BuildConfig
import iq.pharmacy.app.core.AppState
import iq.pharmacy.app.core.Appearance
import iq.pharmacy.app.core.Fmt
import iq.pharmacy.app.data.Notifications
import iq.pharmacy.app.ui.components.AppCard
import iq.pharmacy.app.ui.components.AppSwitch
import iq.pharmacy.app.ui.components.Avatar
import iq.pharmacy.app.ui.components.ConfirmDialog
import iq.pharmacy.app.ui.components.DividerLine
import iq.pharmacy.app.ui.components.EmptyState
import iq.pharmacy.app.ui.components.IconTile
import iq.pharmacy.app.ui.components.LinkButton
import iq.pharmacy.app.ui.components.LocalMessage
import iq.pharmacy.app.ui.components.SecondaryButton
import iq.pharmacy.app.ui.components.Segmented
import iq.pharmacy.app.ui.components.TabScreen
import iq.pharmacy.app.ui.components.TabTitle
import iq.pharmacy.app.ui.icons.AppIcons
import iq.pharmacy.app.ui.navigation.LocalApp
import iq.pharmacy.app.ui.navigation.LocalRouter
import iq.pharmacy.app.ui.navigation.Routes
import iq.pharmacy.app.ui.shared.TextPages
import iq.pharmacy.app.ui.theme.AppType
import iq.pharmacy.app.ui.theme.colors

@Composable
fun AccountTab(state: AppState) {
    val app = LocalApp.current
    val router = LocalRouter.current
    val profile = state.profile

    TabScreen {
        item { TabTitle("حسابي") }
        if (profile == null) {
            item {
                AppCard {
                    EmptyState(
                        AppIcons.User, "أنت تتصفح بلا حساب", "أنشئ حساباً مجانياً لتحجز وتطلب وتحفظ عناوينك.",
                        action = "إنشاء حساب", onAction = { router.go(Routes.PATIENT_SIGNUP) },
                    )
                }
            }
        } else {
            item {
                AppCard(onClick = { router.go(Routes.PROFILE) }) {
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Avatar(profile.name, size = 58.dp, photo = profile.photo)
                        Column(Modifier.weight(1f)) {
                            Text(profile.name, style = AppType.screen)
                            Text(
                                if (profile.phone.isNotEmpty()) Fmt.phone(profile.phone) else profile.email,
                                style = AppType.small.copy(textDirection = TextDirection.Ltr),
                                color = colors.muted,
                            )
                        }
                        Icon(AppIcons.Edit, contentDescription = "تعديل", modifier = Modifier.size(20.dp), tint = colors.muted)
                    }
                }
            }
            item {
                SettingsGroup("الحساب") {
                    if (profile.phone.isEmpty()) {
                        SettingRow(AppIcons.Mobile, "توثيق رقم الهاتف") { router.go(Routes.VERIFY_PHONE) }
                        DividerLine()
                    }
                    if (profile.passwordHash.isNotEmpty()) {
                        SettingRow(AppIcons.Lock, "تغيير كلمة السر") { router.go(Routes.PASSWORD) }
                        DividerLine()
                    }
                    SettingRow(AppIcons.Pin, "العناوين المحفوظة", profile.addresses.size.toString()) { router.go(Routes.ADDRESSES) }
                    DividerLine()
                    SettingRow(AppIcons.Users, "أفراد العائلة", profile.family.size.toString()) { router.go(Routes.FAMILY) }
                }
            }
        }
        item {
            SettingsGroup("مقدم الخدمة") {
                val account = state.providerAccount
                if (account == null) {
                    SettingRow(AppIcons.Stethoscope, "سجّل عيادتك أو صيدليتك") { router.go(Routes.PROVIDER_SIGNUP) }
                } else {
                    SettingRow(AppIcons.Repeat, "الانتقال إلى ${account.displayName}") {
                        app.store.openProviderSide()
                        router.restart(Routes.PROVIDER)
                    }
                }
            }
        }
        commonSettings(state, withReminders = true)
    }
}

/** الإعدادات والمساعدة والخروج: مشتركة بين حساب المراجع وحساب مقدم الخدمة. */
fun LazyListScope.commonSettings(state: AppState, withReminders: Boolean) {
    item {
        SettingsGroup("الإعدادات") {
            AppearanceRow(state.appearance)
            if (withReminders) {
                DividerLine()
                RemindersRow(state.remindersOn)
            }
        }
    }
    item {
        val router = LocalRouter.current
        SettingsGroup("المساعدة") {
            SettingRow(AppIcons.Headset, "الدعم والمساعدة") { router.go(Routes.SUPPORT) }
            DividerLine()
            SettingRow(AppIcons.Shield, "سياسة الخصوصية") { router.go(Routes.page(TextPages.PRIVACY)) }
            DividerLine()
            SettingRow(AppIcons.Document, "شروط الاستخدام") { router.go(Routes.page(TextPages.TERMS)) }
            DividerLine()
            SettingRow(AppIcons.Info, "التراخيص") { router.go(Routes.page(TextPages.LICENSES)) }
        }
    }
    item { ExitButtons() }
    item {
        Text(
            "Pharmacy ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
            Modifier.fillMaxWidth(),
            style = AppType.caption,
            color = colors.muted,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
fun SettingsGroup(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, Modifier.padding(horizontal = 4.dp), style = AppType.smallStrong, color = colors.muted)
        AppCard(padding = 0.dp, spacing = 0.dp) { content() }
    }
}

@Composable
fun SettingRow(icon: ImageVector, label: String, value: String = "", color: Color = colors.text, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 54.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconTile(icon, size = 34.dp)
        Text(label, Modifier.weight(1f), style = AppType.body, color = color)
        if (value.isNotEmpty()) Text(value, style = AppType.note, color = colors.muted)
        Icon(AppIcons.Forward, contentDescription = null, modifier = Modifier.size(18.dp), tint = colors.muted)
    }
}

@Composable
private fun AppearanceRow(selected: Appearance) {
    val store = LocalApp.current.store
    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            IconTile(AppIcons.Moon, size = 34.dp)
            Text("المظهر", style = AppType.body)
        }
        Segmented(Appearance.entries.map { it to it.label }, selected, store::setAppearance, Modifier.fillMaxWidth())
    }
}

@Composable
private fun RemindersRow(on: Boolean) {
    val store = LocalApp.current.store
    val context = LocalContext.current
    val message = LocalMessage.current
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        store.setReminders(granted)
        if (!granted) message("اسمح بالإشعارات من إعدادات الهاتف أولاً")
    }
    fun change(wanted: Boolean) {
        when {
            !wanted -> store.setReminders(false)
            Notifications.allowed(context) -> store.setReminders(true)
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> ask.launch(Manifest.permission.POST_NOTIFICATIONS)
            else -> message("اسمح بالإشعارات من إعدادات الهاتف أولاً")
        }
    }
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 58.dp)
            .toggleable(value = on, role = Role.Switch, onValueChange = ::change)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconTile(AppIcons.Bell, size = 34.dp)
        Column(Modifier.weight(1f)) {
            Text("تذكير المواعيد", style = AppType.body)
            Text("قبل الموعد بيوم، وقبله بساعتين", style = AppType.caption, color = colors.muted)
        }
        AppSwitch(on)
    }
    if (on && stopsClosedApps) AutostartHint()
}

/** هواتف شاومي وريدمي توقف التطبيقات المغلقة، فلا يصل التذكير إلا بإذن التشغيل التلقائي. */
private val stopsClosedApps = Build.MANUFACTURER.equals("xiaomi", ignoreCase = true)

@Composable
private fun AutostartHint() {
    val context = LocalContext.current
    Column(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 8.dp)) {
        Text(
            "حتى يصل التذكير والتطبيق مغلق، فعّل «التشغيل التلقائي» (Autostart) من إعدادات التطبيق.",
            style = AppType.caption,
            color = colors.muted,
        )
        LinkButton(
            "افتح إعدادات التطبيق",
            {
                val app = Uri.fromParts("package", context.packageName, null)
                try {
                    context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, app))
                } catch (_: ActivityNotFoundException) {
                    // هاتف بلا صفحة إعدادات للتطبيقات، ويبقى النص يشرح المطلوب
                }
            },
        )
    }
}

@Composable
private fun ExitButtons() {
    val app = LocalApp.current
    val router = LocalRouter.current
    var deleting by remember { mutableStateOf(false) }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        SecondaryButton(
            "تسجيل الخروج",
            {
                app.store.logout()
                router.restart(Routes.WELCOME)
            },
            Modifier.weight(1f),
            icon = AppIcons.Logout,
        )
        SecondaryButton("حذف الحساب", { deleting = true }, Modifier.weight(1f), icon = AppIcons.Trash, danger = true)
    }
    if (deleting) {
        ConfirmDialog(
            title = "حذف الحساب؟",
            text = "يُمسح كل ما حفظه التطبيق على هذا الهاتف: الحساب والحجوزات والطلبات والصور. لا يمكن التراجع.",
            confirm = "احذف كل شيء",
            onConfirm = {
                app.deleteEverything()
                router.restart(Routes.WELCOME)
            },
            onDismiss = { deleting = false },
            danger = true,
        )
    }
}
