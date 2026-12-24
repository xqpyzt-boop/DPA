package iq.pharmacy.app.ui.shared

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import iq.pharmacy.app.core.AppState
import iq.pharmacy.app.core.Fmt
import iq.pharmacy.app.core.Notice
import iq.pharmacy.app.core.noticesFor
import iq.pharmacy.app.ui.components.AppCard
import iq.pharmacy.app.ui.components.AppScreen
import iq.pharmacy.app.ui.components.EmptyState
import iq.pharmacy.app.ui.components.IconTile
import iq.pharmacy.app.ui.components.NoteBox
import iq.pharmacy.app.ui.components.SectionTitle
import iq.pharmacy.app.ui.components.Tone
import iq.pharmacy.app.ui.icons.AppIcons
import iq.pharmacy.app.ui.navigation.LocalApp
import iq.pharmacy.app.ui.navigation.LocalRouter
import iq.pharmacy.app.ui.theme.AppType
import iq.pharmacy.app.ui.theme.colors

@Composable
fun NoticesScreen(state: AppState, forProvider: Boolean) {
    val store = LocalApp.current.store
    val router = LocalRouter.current
    val notices = state.noticesFor(forProvider)
    LaunchedEffect(notices.size) { store.markNoticesRead(forProvider) }
    AppScreen(title = "الإشعارات", onBack = router::back) {
        if (notices.isEmpty()) {
            item { EmptyState(AppIcons.Bell, "لا إشعارات بعد", "تظهر هنا أخبار حجوزاتك وطلباتك.") }
        }
        notices.forEach { notice -> item(key = notice.id) { NoticeCard(notice, store.now().millis) } }
    }
}

@Composable
private fun NoticeCard(notice: Notice, nowMillis: Long) {
    AppCard(padding = 14.dp) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            IconTile(AppIcons.Bell, size = 40.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(notice.title, style = AppType.strong)
                Text(notice.body, style = AppType.note, color = colors.muted)
                Text(ago(nowMillis - notice.millis), style = AppType.caption, color = colors.muted)
            }
        }
    }
}

private fun ago(millis: Long): String {
    val minutes = (millis / 60_000).toInt()
    return when {
        minutes < 1 -> "الآن"
        minutes < 60 -> "قبل ${Fmt.count(minutes, "دقيقة واحدة", "دقيقتين", "دقائق", "دقيقة")}"
        minutes < 24 * 60 -> "قبل ${Fmt.count(minutes / 60, "ساعة واحدة", "ساعتين", "ساعات", "ساعة")}"
        else -> "قبل ${Fmt.count(minutes / (24 * 60), "يوم واحد", "يومين", "أيام", "يوماً")}"
    }
}

@Composable
fun SupportScreen() {
    val router = LocalRouter.current
    AppScreen(title = "الدعم والمساعدة", onBack = router::back) {
        item { NoteBox("رقم الدعم يُضاف قبل إطلاق التطبيق.", icon = AppIcons.Headset, tone = Tone.WARN) }
        item { SectionTitle("كيف أجرّب التطبيق كاملاً؟") }
        listOf(
            "جرّب الحجز من الطرفين" to
                "من «حسابي» سجّل كطبيب، ثم انتقل إلى حساب المراجع واحجز عند نفسك اليوم. ارجع إلى حساب الطبيب، أكّد الحجز وأدخل رمز الحضور، وستجد التقييم مفتوحاً عند المراجع.",
            "جرّب الوصفة من الأطراف الثلاثة" to
                "سجّل عيادة وصيدلية من «حسابي». بعد إدخال رمز الحضور اضغط «كتابة المراجعة»، اكتب التشخيص والعلاج واختر صيدليتك. انتقل إلى حساب الصيدلية واصرف الوصفة، وستجد مواعيد الجرعات في «علاجي» عند المراجع.",
            "جرّب الطلب من الطرفين" to
                "سجّل كصيدلية وأضف دواءً بسعرك، ثم ابحث عنه من حساب المراجع واطلبه. سيظهر الطلب في لوحة الصيدلية لتقبله وتوصله.",
            "لماذا لا يظهر حجزي على هاتف آخر؟" to
                "النسخة التجريبية تعمل على هاتف واحد بلا خادم. ربط الهواتف يأتي في المرحلة التالية.",
            "هل الأسماء والأسعار حقيقية؟" to
                "لا، كلها أمثلة. تحل محلها بيانات الصيدليات والأطباء عند تسجيلهم.",
        ).forEach { (question, answer) ->
            item {
                AppCard(spacing = 6.dp) {
                    Text(question, style = AppType.strong)
                    Text(answer, style = AppType.note, color = colors.muted)
                }
            }
        }
    }
}

object TextPages {
    const val PRIVACY = "privacy"
    const val TERMS = "terms"
    const val LICENSES = "licenses"

    val privacy = listOf(
        "نسخة تجريبية" to "هذه السياسة تصف النسخة التجريبية فقط. تُستبدل بسياسة كاملة يراجعها محامٍ قبل إطلاق التطبيق للناس.",
        "ما نحفظه" to "اسمك ورقم هاتفك أو إيميلك، وعناوينك، وأفراد عائلتك الذين تضيفهم، وحجوزاتك وطلباتك وصور الوصفات، وحساسيتك من الأدوية إن كتبتها، ومراجعاتك وعلاجك ومواعيد جرعاته.",
        "أين يُحفظ" to "على هذا الهاتف وحده، داخل مساحة التطبيق الخاصة. لا يتصل التطبيق بالإنترنت، ولا يرسل بياناتك إلى أحد.",
        "من يرى مراجعتك" to "يرى التشخيص طبيبك وأنت فقط. تصل إلى الصيدلية أسماء العلاجات وجرعاتها ومواعيدها، بلا تشخيص.",
        "الموقع" to "يُقرأ والتطبيق مفتوح فقط: في صفحة الطوارئ، وعند الضغط على زر الـGPS، ويتجدد عند فتح الرئيسية إذا حددته من قبل. يُحفظ على هذا الهاتف وحده. يرى المراجعون موقع العيادة أو الصيدلية، وترى الصيدلية عنوان التوصيل مع طلبك.",
        "الكاميرا والصور" to "يأخذ التطبيق الصورة التي تختارها أو تلتقطها فقط، ولا يطّلع على بقية صورك.",
        "حذف بياناتك" to "من «حسابي» اضغط «حذف الحساب»، فيُمسح كل شيء من الهاتف فوراً.",
    )

    val terms = listOf(
        "للتجربة فقط" to "الأسماء والأسعار والمواعيد والتقييمات في هذه النسخة أمثلة. الحجز أو الطلب فيها لا يصل إلى عيادة أو صيدلية حقيقية.",
        "ليس بديلاً عن الطبيب" to "التطبيق يساعدك على البحث والحجز والطلب، ولا يقدم تشخيصاً ولا ينصح بدواء.",
        "الوصفة والعلاج" to "الطبيب وحده يحدد العلاج وجرعته، والتطبيق يرتّب له أسماء الأدوية فقط. يدقق الصيدلي الوصفة قبل صرفها. التذكير يساعدك ولا يغني عن تعليمات الطبيب.",
        "الأدوية التي تحتاج وصفة" to "لا تُطلب إلا مع صورة وصفة، والقرار الأخير للصيدلي.",
        "الطوارئ" to "عند الخطر اتصل بالرقم 911. التطبيق يفتح لوحة الاتصال ويعرض موقعك، ولا يرسل بلاغاً بدلاً عنك.",
        "الحضور والتقييم" to "يُفتح التقييم بعد إثبات الحضور بالرمز. رمز كل موعد يصلح يوم الموعد فقط ومرة واحدة.",
    )
}

@Composable
fun TextPageScreen(page: String) {
    val router = LocalRouter.current
    if (page == TextPages.LICENSES) return LicensesScreen()
    val sections = if (page == TextPages.TERMS) TextPages.terms else TextPages.privacy
    AppScreen(title = if (page == TextPages.TERMS) "شروط الاستخدام" else "سياسة الخصوصية", onBack = router::back) {
        sections.forEach { (title, text) ->
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(title, style = AppType.heading)
                    Text(text, style = AppType.body, color = colors.muted)
                }
            }
        }
    }
}

@Composable
private fun LicensesScreen() {
    val router = LocalRouter.current
    val context = LocalContext.current
    val files = remember {
        context.assets.list("licenses").orEmpty().sorted().map { name ->
            context.assets.open("licenses/$name").bufferedReader().use { it.readText() }
        }
    }
    AppScreen(title = "التراخيص", onBack = router::back) {
        item { Text("يستخدم التطبيق هذه المكونات المفتوحة المصدر، وهذه نصوص تراخيصها.", style = AppType.body, color = colors.muted) }
        files.forEach { text ->
            item {
                AppCard {
                    Text(text, style = AppType.caption.copy(textDirection = TextDirection.Ltr, textAlign = TextAlign.Left))
                }
            }
        }
    }
}
