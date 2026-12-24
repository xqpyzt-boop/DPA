package iq.pharmacy.app.ui.welcome

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import iq.pharmacy.app.ui.components.AppCard
import iq.pharmacy.app.ui.components.IconTile
import iq.pharmacy.app.ui.components.LinkButton
import iq.pharmacy.app.ui.icons.AppIcons
import iq.pharmacy.app.ui.navigation.LocalApp
import iq.pharmacy.app.ui.navigation.LocalRouter
import iq.pharmacy.app.ui.navigation.Routes
import iq.pharmacy.app.ui.theme.AppType
import iq.pharmacy.app.ui.theme.colors

@Composable
fun WelcomeScreen() {
    val app = LocalApp.current
    val router = LocalRouter.current
    Column(
        Modifier
            .fillMaxSize()
            .background(colors.bg)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Brand()
        Artwork()
        Text(
            "صحتك كلها في تطبيق واحد",
            Modifier.padding(top = 12.dp).semantics { heading() },
            style = AppType.hero,
        )
        Text(
            "ابحث عن دوائك وقارن أسعار الصيدليات، واحجز عند الطبيب أو المختبر القريب منك.",
            style = AppType.body,
            color = colors.muted,
        )
        Text("كيف ستستخدم التطبيق؟", Modifier.padding(top = 10.dp), style = AppType.heading)
        RoleCard(AppIcons.User, "مراجع", "ابحث عن دواء أو طبيب، اطلب واحجز. التسجيل مجاني.") {
            router.go(Routes.PATIENT_SIGNUP)
        }
        RoleCard(AppIcons.Stethoscope, "مقدم خدمة", "طبيب، صيدلية، مختبر، أشعة وسونار، مستشفى أهلي") {
            router.go(Routes.PROVIDER_SIGNUP)
        }
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            LinkButton("تصفّح بدون تسجيل", {
                app.store.browseAsGuest()
                router.restart(Routes.PATIENT)
            })
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("لديك حساب؟", style = AppType.note, color = colors.muted)
                LinkButton("تسجيل الدخول", { router.go(Routes.LOGIN) })
            }
            Text(
                "نسخة تجريبية: الأسماء والأسعار فيها أمثلة",
                style = AppType.caption,
                color = colors.muted,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun Brand() {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        IconTile(AppIcons.Logo, size = 46.dp, background = colors.primary, tint = colors.onPrimary)
        Column {
            Text("Pharmacy", style = AppType.title)
            Text("صيدليات وأطباء العراق في مكان واحد", style = AppType.caption, color = colors.muted)
        }
    }
}

@Composable
private fun Artwork() {
    Box(
        Modifier
            .fillMaxWidth()
            .height(172.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(colors.soft),
    ) {
        Ring(Modifier.align(Alignment.TopEnd).offset(x = 60.dp, y = (-80).dp), 200)
        Ring(Modifier.align(Alignment.BottomStart).offset(x = (-50).dp, y = 70.dp), 170)
        Box(
            Modifier.align(Alignment.Center).size(84.dp).background(colors.primary, RoundedCornerShape(26.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(AppIcons.Logo, contentDescription = null, modifier = Modifier.size(44.dp), tint = colors.onPrimary)
        }
        Floating(AppIcons.Pill, Modifier.align(Alignment.TopStart).padding(start = 40.dp, top = 22.dp))
        Floating(AppIcons.Stethoscope, Modifier.align(Alignment.TopEnd).padding(end = 42.dp, top = 30.dp))
        Floating(AppIcons.Flask, Modifier.align(Alignment.BottomStart).padding(start = 64.dp, bottom = 18.dp))
        Floating(AppIcons.Scan, Modifier.align(Alignment.BottomEnd).padding(end = 64.dp, bottom = 20.dp))
    }
}

@Composable
private fun Ring(modifier: Modifier, size: Int) {
    Box(modifier.size(size.dp).alpha(0.5f).border(22.dp, colors.card, CircleShape))
}

@Composable
private fun Floating(icon: ImageVector, modifier: Modifier) {
    IconTile(icon, modifier, size = 50.dp, background = colors.card)
}

@Composable
private fun RoleCard(icon: ImageVector, title: String, text: String, onClick: () -> Unit) {
    AppCard(onClick = onClick) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            IconTile(icon, size = 52.dp)
            Column(Modifier.weight(1f)) {
                Text(title, style = AppType.screen)
                Text(text, style = AppType.small, color = colors.muted)
            }
            Icon(AppIcons.Forward, contentDescription = null, modifier = Modifier.size(22.dp), tint = colors.muted)
        }
    }
}
