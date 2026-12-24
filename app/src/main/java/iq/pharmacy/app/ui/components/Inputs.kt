package iq.pharmacy.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import iq.pharmacy.app.core.toAsciiDigits
import iq.pharmacy.app.ui.icons.AppIcons
import iq.pharmacy.app.ui.theme.AppType
import iq.pharmacy.app.ui.theme.colors

/** أربع خانات لرمز التحقق أو رمز الحضور. */
@Composable
fun CodeInput(value: String, onValueChange: (String) -> Unit, label: String, modifier: Modifier = Modifier, error: Boolean = false) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    // الرمز يُكتب ويُقرأ من اليسار حتى في الواجهة العربية
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        BasicTextField(
            value = value,
            onValueChange = { typed -> onValueChange(typed.toAsciiDigits().filter { it.isDigit() }.take(CODE_LENGTH)) },
            modifier = modifier.focusRequester(focus).semantics { contentDescription = label },
            singleLine = true,
            cursorBrush = SolidColor(colors.card),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Done),
            decorationBox = {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                ) {
                    repeat(CODE_LENGTH) { index ->
                        val shape = RoundedCornerShape(16.dp)
                        val active = index == value.length
                        val border = when {
                            error -> colors.danger
                            active -> colors.primary
                            else -> colors.border
                        }
                        Box(
                            Modifier
                                .size(width = 60.dp, height = 68.dp)
                                .background(colors.card, shape)
                                .border(if (active || error) 2.dp else 1.dp, border, shape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(value.getOrNull(index)?.toString().orEmpty(), style = AppType.hero)
                        }
                    }
                }
            },
        )
    }
}

const val CODE_LENGTH = 4

/** دائرة تمتلئ بعلامة صح: للجرعة المأخوذة، وللدواء المصروف. */
@Composable
fun CheckCircle(checked: Boolean, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(28.dp)
            .background(if (checked) colors.primary else colors.card, CircleShape)
            .border(1.5.dp, if (checked) colors.primary else colors.muted, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (checked) Icon(AppIcons.Check, contentDescription = null, modifier = Modifier.size(17.dp), tint = colors.onPrimary)
    }
}

/** تبديل بين خيارين أو ثلاثة، مثل «الحجوزات | الطلبات». */
@Composable
fun <T> Segmented(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    Row(
        modifier
            .background(colors.soft, RoundedCornerShape(if (compact) 12.dp else 16.dp))
            .padding(if (compact) 3.dp else 4.dp)
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(if (compact) 2.dp else 4.dp),
    ) {
        options.forEach { (value, label) -> SegmentedItem(label, value == selected, compact) { onSelect(value) } }
    }
}

@Composable
private fun RowScope.SegmentedItem(label: String, selected: Boolean, compact: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(if (compact) 9.dp else 12.dp)
    Box(
        Modifier
            .then(if (compact) Modifier else Modifier.weight(1f))
            .heightIn(min = if (compact) 36.dp else 42.dp)
            .clip(shape)
            .background(if (selected) colors.primary else colors.soft)
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = if (compact) AppType.smallStrong else AppType.strong,
            color = if (selected) colors.onPrimary else colors.text,
            maxLines = 1,
        )
    }
}

@Composable
fun ChoiceChip(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val shape = RoundedCornerShape(20.dp)
    Box(
        modifier
            .heightIn(min = 40.dp)
            .widthIn(min = 48.dp)
            .clip(shape)
            .background(if (selected) colors.primary else colors.card)
            .border(1.dp, if (selected) colors.primary else colors.border, shape)
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = AppType.noteStrong, color = if (selected) colors.onPrimary else colors.text, maxLines = 1)
    }
}

/** صف خيارات يتحرك أفقياً إذا زاد عن عرض الشاشة. */
@Composable
fun <T> ChipRow(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { (value, label) -> ChoiceChip(label, value == selected, { onSelect(value) }) }
    }
}

@Composable
fun StarInput(stars: Int, onRate: (Int) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Row(modifier) {
        for (star in 1..5) {
            Box(
                Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(enabled = enabled, role = Role.Button) { onRate(star) }
                    .semantics { contentDescription = "تقييم $star من 5" },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (star <= stars) AppIcons.StarFilled else AppIcons.Star,
                    contentDescription = null,
                    modifier = Modifier.size(24.dp),
                    tint = colors.star,
                )
            }
        }
    }
}

@Composable
fun QuantityStepper(
    quantity: Int,
    onChange: (Int) -> Unit,
    name: String,
    modifier: Modifier = Modifier,
    /** عند الواحد يتحول زر التقليل إلى حذف، كما في السلة. */
    removable: Boolean = true,
) {
    val removes = removable && quantity == 1
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        StepButton(AppIcons.Plus, "زيادة $name") { onChange(quantity + 1) }
        Text(quantity.toString(), Modifier.widthIn(min = 28.dp), style = AppType.strong, textAlign = TextAlign.Center)
        StepButton(if (removes) AppIcons.Trash else AppIcons.Minus, if (removes) "حذف $name" else "تقليل $name") {
            onChange(quantity - 1)
        }
    }
}

@Composable
private fun StepButton(icon: ImageVector, description: String, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        Modifier
            .size(40.dp)
            .clip(shape)
            .background(colors.soft)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp), tint = colors.primaryText)
    }
}

@Composable
fun SwitchLine(label: String, checked: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier, helper: String? = null) {
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = AppType.body)
            if (helper != null) Text(helper, style = AppType.caption, color = colors.muted)
        }
        AppSwitch(checked)
    }
}

@Composable
fun AppSwitch(checked: Boolean) {
    Switch(
        checked = checked,
        onCheckedChange = null,
        colors = SwitchDefaults.colors(
            checkedThumbColor = colors.onPrimary,
            checkedTrackColor = colors.primary,
            uncheckedThumbColor = colors.muted,
            uncheckedTrackColor = colors.soft,
            uncheckedBorderColor = colors.border,
        ),
    )
}

/** حقل يفتح قائمة اختيار، مثل المحافظة والتخصص. */
@Composable
fun PickerField(label: String, value: String, onClick: () -> Unit, modifier: Modifier = Modifier, placeholder: String = "اختر") {
    val shape = RoundedCornerShape(14.dp)
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = AppType.smallStrong)
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 50.dp)
                .clip(shape)
                .background(colors.card)
                .border(1.dp, colors.border, shape)
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                value.ifBlank { placeholder },
                Modifier.weight(1f),
                style = AppType.body,
                color = if (value.isBlank()) colors.muted else colors.text,
            )
            Icon(AppIcons.Down, contentDescription = null, modifier = Modifier.size(18.dp), tint = colors.muted)
        }
    }
}
