package iq.pharmacy.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import iq.pharmacy.app.R
import iq.pharmacy.app.core.Appearance

private val LocalPharmacyColors = staticCompositionLocalOf { LightColors }

/** ألوان التطبيق الحالية: فاتحة أو داكنة حسب اختيار المستخدم. */
val colors: PharmacyColors
    @Composable
    @ReadOnlyComposable
    get() = LocalPharmacyColors.current

@Composable
fun isDark(appearance: Appearance): Boolean = when (appearance) {
    Appearance.SYSTEM -> isSystemInDarkTheme()
    Appearance.LIGHT -> false
    Appearance.DARK -> true
}

@Composable
fun PharmacyTheme(dark: Boolean, content: @Composable () -> Unit) {
    val palette = if (dark) DarkColors else LightColors
    CompositionLocalProvider(
        LocalPharmacyColors provides palette,
        // الواجهة عربية دائماً، مهما كانت لغة الهاتف
        LocalLayoutDirection provides LayoutDirection.Rtl,
    ) {
        MaterialTheme(colorScheme = palette.toMaterial()) {
            CompositionLocalProvider(
                LocalContentColor provides palette.text,
                LocalTextStyle provides AppType.body,
                content = content,
            )
        }
    }
}

/** مكونات Material الجاهزة (النوافذ والمفاتيح) تأخذ الألوان نفسها. */
private fun PharmacyColors.toMaterial() = (if (isDark) darkColorScheme() else lightColorScheme()).copy(
    primary = primary,
    onPrimary = onPrimary,
    primaryContainer = soft,
    onPrimaryContainer = primaryText,
    secondary = primary,
    onSecondary = onPrimary,
    secondaryContainer = soft,
    onSecondaryContainer = primaryText,
    tertiary = primary,
    onTertiary = onPrimary,
    background = bg,
    onBackground = text,
    surface = card,
    onSurface = text,
    surfaceVariant = soft,
    onSurfaceVariant = muted,
    surfaceTint = card,
    surfaceBright = card,
    surfaceDim = bg,
    surfaceContainerLowest = card,
    surfaceContainerLow = card,
    surfaceContainer = card,
    surfaceContainerHigh = card,
    surfaceContainerHighest = soft,
    outline = border,
    outlineVariant = border,
    error = danger,
    onError = card,
    errorContainer = dangerBg,
    onErrorContainer = danger,
)

/** ألوان التصميم المعتمد. ثابتة ولا تتبع خلفية الهاتف حتى تبقى هوية التطبيق. */
@Immutable
data class PharmacyColors(
    val isDark: Boolean,
    val bg: Color,
    val card: Color,
    val soft: Color,
    val text: Color,
    val muted: Color,
    val border: Color,
    val primary: Color,
    val onPrimary: Color,
    val tint: Color,
    val primaryText: Color,
    val okBg: Color,
    val ok: Color,
    val warnBg: Color,
    val warn: Color,
    val dangerBg: Color,
    val danger: Color,
    val star: Color,
)

internal val LightColors = PharmacyColors(
    isDark = false,
    bg = Color(0xFFF5FAFE),
    card = Color(0xFFFFFFFF),
    soft = Color(0xFFE3F1FC),
    text = Color(0xFF0F2A43),
    muted = Color(0xFF5B7088),
    border = Color(0xFFDCE8F3),
    primary = Color(0xFF0A64A8),
    onPrimary = Color(0xFFFFFFFF),
    tint = Color(0x2EFFFFFF),
    primaryText = Color(0xFF0A64A8),
    okBg = Color(0xFFE6F6EC),
    ok = Color(0xFF166B3F),
    warnBg = Color(0xFFFFF3DC),
    warn = Color(0xFF8A5300),
    dangerBg = Color(0xFFFDECEA),
    danger = Color(0xFFB42318),
    star = Color(0xFFC77700),
)

internal val DarkColors = PharmacyColors(
    isDark = true,
    bg = Color(0xFF0B1622),
    card = Color(0xFF13212F),
    soft = Color(0xFF123A5A),
    text = Color(0xFFE8F1F8),
    muted = Color(0xFF9DB2C6),
    border = Color(0xFF22364A),
    primary = Color(0xFF5CB8F5),
    onPrimary = Color(0xFF06233A),
    tint = Color(0x2906233A),
    primaryText = Color(0xFF7CC6F8),
    okBg = Color(0xFF12382A),
    ok = Color(0xFF6FD39B),
    warnBg = Color(0xFF3A2C10),
    warn = Color(0xFFF5C46B),
    dangerBg = Color(0xFF3D1F1D),
    danger = Color(0xFFFF8A80),
    star = Color(0xFFF5C46B),
)

private val PlexArabic = FontFamily(
    Font(R.font.plex_arabic_regular, FontWeight.Normal),
    Font(R.font.plex_arabic_medium, FontWeight.Medium),
    Font(R.font.plex_arabic_semibold, FontWeight.SemiBold),
    Font(R.font.plex_arabic_bold, FontWeight.Bold),
)

private fun style(size: Int, line: Int, weight: FontWeight = FontWeight.Normal) = TextStyle(
    fontFamily = PlexArabic,
    fontSize = size.sp,
    lineHeight = line.sp,
    fontWeight = weight,
    letterSpacing = 0.sp,
    // كل النصوص عربية، فيبقى السطر من اليمين حتى لو بدأ برقم أو كلمة إنجليزية
    textDirection = TextDirection.Rtl,
    lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
)

object AppType {
    val hero = style(26, 36, FontWeight.Bold)
    val title = style(22, 30, FontWeight.Bold)
    val screen = style(18, 26, FontWeight.Bold)
    val heading = style(16, 24, FontWeight.Bold)
    val strong = style(15, 22, FontWeight.SemiBold)
    val body = style(15, 23)
    val note = style(14, 21)
    val noteStrong = style(14, 21, FontWeight.SemiBold)
    val small = style(13, 20)
    val smallStrong = style(13, 20, FontWeight.SemiBold)
    val caption = style(12, 17)
    val captionStrong = style(12, 17, FontWeight.SemiBold)
    val number = style(24, 32, FontWeight.Bold)
}
