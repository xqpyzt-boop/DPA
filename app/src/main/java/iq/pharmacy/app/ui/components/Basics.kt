package iq.pharmacy.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import iq.pharmacy.app.core.Fmt
import iq.pharmacy.app.ui.icons.AppIcons
import iq.pharmacy.app.ui.theme.AppType
import iq.pharmacy.app.ui.theme.colors

enum class Tone { OK, WARN, INFO, DANGER, NEUTRAL }

val Tone.background: Color
    @Composable get() = when (this) {
        Tone.OK -> colors.okBg
        Tone.WARN -> colors.warnBg
        Tone.INFO -> colors.soft
        Tone.DANGER -> colors.dangerBg
        Tone.NEUTRAL -> colors.border
    }

val Tone.foreground: Color
    @Composable get() = when (this) {
        Tone.OK -> colors.ok
        Tone.WARN -> colors.warn
        Tone.INFO -> colors.primaryText
        Tone.DANGER -> colors.danger
        Tone.NEUTRAL -> colors.text
    }

@Composable
fun AppCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    padding: Dp = 16.dp,
    spacing: Dp = 12.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.card)
            .border(1.dp, colors.border, shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(padding),
        verticalArrangement = Arrangement.spacedBy(spacing),
        content = content,
    )
}

@Composable
fun IconTile(
    icon: ImageVector,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    background: Color = colors.soft,
    tint: Color = colors.primaryText,
) {
    Box(
        modifier.size(size).background(background, RoundedCornerShape(size * 0.3f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(size * 0.5f), tint = tint)
    }
}

/** صورة الشخص، أو أول حرفين من اسمه إذا لم يضع صورة. */
@Composable
fun Avatar(name: String, modifier: Modifier = Modifier, size: Dp = 48.dp, photo: String? = null) {
    val image = rememberPhoto(photo)
    Box(modifier.size(size).clip(CircleShape).background(colors.soft), contentAlignment = Alignment.Center) {
        if (image != null) {
            Image(image, contentDescription = null, modifier = Modifier.size(size), contentScale = ContentScale.Crop)
        } else {
            Text(Fmt.initials(name), style = if (size > 50.dp) AppType.screen else AppType.heading, color = colors.primaryText)
        }
    }
}

@Composable
fun Badge(text: String, tone: Tone, modifier: Modifier = Modifier) {
    Text(
        text = text,
        modifier = modifier
            .background(tone.background, CircleShape)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        style = AppType.captionStrong,
        color = tone.foreground,
        maxLines = 1,
    )
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, action: String? = null, onAction: () -> Unit = {}) {
    Row(
        modifier.fillMaxWidth().heightIn(min = 32.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, Modifier.weight(1f).semantics { heading() }, style = AppType.heading)
        if (action != null) LinkButton(action, onAction)
    }
}

@Composable
fun LinkButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color = colors.primaryText) {
    TextButton(onClick, modifier, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)) {
        Text(text, style = AppType.noteStrong, color = color)
    }
}

@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    large: Boolean = false,
    danger: Boolean = false,
) {
    Button(
        onClick = onClick,
        modifier = modifier.heightIn(min = if (large) 54.dp else 46.dp),
        enabled = enabled,
        shape = RoundedCornerShape(if (large) 16.dp else 14.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (danger) colors.danger else colors.primary,
            contentColor = if (danger) colors.card else colors.onPrimary,
            disabledContainerColor = colors.border,
            disabledContentColor = colors.muted,
        ),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
    ) {
        ButtonContent(text, icon, large)
    }
}

@Composable
fun SecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    danger: Boolean = false,
) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = 46.dp),
        enabled = enabled,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, colors.border),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = colors.card,
            contentColor = if (danger) colors.danger else colors.text,
            disabledContentColor = colors.muted,
        ),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
    ) {
        ButtonContent(text, icon, large = false)
    }
}

@Composable
private fun ButtonContent(text: String, icon: ImageVector?, large: Boolean) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
        Text(text, style = if (large) AppType.heading else AppType.strong, textAlign = TextAlign.Center)
    }
}

@Composable
fun NoteBox(
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector = AppIcons.Info,
    tone: Tone = Tone.INFO,
    action: String? = null,
    onAction: () -> Unit = {},
) {
    Row(
        modifier
            .fillMaxWidth()
            .background(tone.background, RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp), tint = tone.foreground)
        Column(Modifier.weight(1f)) {
            Text(text, style = AppType.small, color = if (tone == Tone.INFO) colors.text else tone.foreground)
            if (action != null) {
                LinkButton(action, onAction, color = tone.foreground)
            }
        }
    }
}

@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    text: String,
    modifier: Modifier = Modifier,
    action: String? = null,
    onAction: () -> Unit = {},
) {
    Column(
        modifier.fillMaxWidth().padding(vertical = 28.dp, horizontal = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        IconTile(icon, size = 64.dp)
        Text(title, Modifier.padding(top = 6.dp), style = AppType.heading, textAlign = TextAlign.Center)
        Text(text, style = AppType.note, color = colors.muted, textAlign = TextAlign.Center)
        if (action != null) PrimaryButton(action, onAction, Modifier.padding(top = 8.dp))
    }
}

@Composable
fun IconLabel(icon: ImageVector, text: String, modifier: Modifier = Modifier, color: Color = colors.text) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp), tint = color)
        Text(text, style = AppType.note, color = color)
    }
}

@Composable
fun KeyValue(label: String, value: String, modifier: Modifier = Modifier, strong: Boolean = false) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label, Modifier.weight(1f), style = if (strong) AppType.strong else AppType.note, color = if (strong) colors.text else colors.muted)
        Text(value, style = if (strong) AppType.heading else AppType.noteStrong, textAlign = TextAlign.End)
    }
}

@Composable
fun DividerLine(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(1.dp).background(colors.border))
}

/** سطران: عنوان وتحته شرح. يتكرر في كل البطاقات والقوائم. */
@Composable
fun TwoLines(title: String, subtitle: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(title, style = AppType.heading, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (subtitle.isNotBlank()) {
            Text(subtitle, style = AppType.small, color = colors.muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun RatingLabel(rating: Double, count: Int, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (count == 0) {
            Text("جديد", style = AppType.captionStrong, color = colors.primaryText)
        } else {
            Icon(AppIcons.StarFilled, contentDescription = "التقييم", modifier = Modifier.size(14.dp), tint = colors.star)
            Text("${Fmt.rating(rating)} ($count)", style = AppType.captionStrong)
        }
    }
}

@Composable
fun ProgressBar(fraction: Float, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(colors.soft)) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).height(8.dp).clip(CircleShape).background(colors.primary))
    }
}
