package iq.pharmacy.app.ui.provider

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import iq.pharmacy.app.ui.components.AppCard
import iq.pharmacy.app.ui.components.AppScreen
import iq.pharmacy.app.ui.components.DividerLine
import iq.pharmacy.app.ui.components.EmptyState
import iq.pharmacy.app.ui.components.NoteBox
import iq.pharmacy.app.ui.components.PrimaryButton
import iq.pharmacy.app.ui.icons.AppIcons
import iq.pharmacy.app.ui.navigation.LocalRouter
import iq.pharmacy.app.ui.theme.AppType
import iq.pharmacy.app.ui.theme.colors

private const val POS_LINK = "https://github.com/xqpyzt-boop/DPA/releases/latest/download/Pharmacy-POS.html"

private val posSteps = listOf(
    "أرسل الرابط إلى حاسوب الصيدلية، وافتحه هناك لينزل ملف واحد.",
    "افتح الملف في متصفح Chrome أو Edge. لا يحتاج إلى تنصيب ولا إنترنت.",
    "أدخل أدويتك من ملف Excel، أو امسح كل علبة بقارئ الباركود واكتب سعرها.",
    "عند البيع امسح العلبة، فيظهر سعرها وتاريخ انتهائها والكمية المتبقية، ثم المجموع.",
)

/** نظام البيع يعمل على حاسوب الصيدلية، وهذه الصفحة توصله إليه. */
@Composable
fun PosScreen() {
    val router = LocalRouter.current
    val context = LocalContext.current
    AppScreen(
        title = "نظام البيع على الحاسوب",
        onBack = router::back,
        bottom = {
            PrimaryButton(
                "أرسل الرابط إلى الحاسوب",
                {
                    val link = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, POS_LINK)
                    try {
                        context.startActivity(Intent.createChooser(link, null))
                    } catch (_: ActivityNotFoundException) {
                        // لا يوجد تطبيق يرسل النصوص، والرابط مكتوب في الصفحة
                    }
                },
                Modifier.fillMaxWidth(),
                icon = AppIcons.Share,
                large = true,
            )
        },
    ) {
        item {
            EmptyState(AppIcons.Scan, "بديل برنامج الصيدلية", "بيع وجرد وتقارير على حاسوبك، مع قارئ الباركود الذي عندك.")
        }
        item {
            AppCard {
                posSteps.forEachIndexed { index, step ->
                    if (index > 0) DividerLine()
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(30.dp).background(colors.soft, CircleShape), contentAlignment = Alignment.Center) {
                            Text("${index + 1}", style = AppType.smallStrong, color = colors.primaryText)
                        }
                        Text(step, Modifier.weight(1f), style = AppType.body)
                    }
                }
            }
        }
        item { NoteBox("البيع داخل الصيدلية لا يُحسب من باقتك.", icon = AppIcons.Card) }
        item { NoteBox("بيانات الحاسوب منفصلة عن الهاتف الآن. يربطهما الخادم في المرحلة التالية.") }
    }
}
