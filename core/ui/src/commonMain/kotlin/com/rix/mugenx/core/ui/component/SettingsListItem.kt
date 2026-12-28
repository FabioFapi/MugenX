package com.rix.mugenx.core.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.ui.modifier.FocusRowShape
import com.rix.mugenx.core.ui.modifier.focusHighlightRow
import org.jetbrains.compose.resources.stringResource

/**
 * Building blocks of the settings pages. A [SettingsGroup] stacks its rows as touching cards
 * (Material 3 Expressive grouped list: large corners outside, small ones at the joints) under a
 * title; outside a group the rows are drawn flat, as plain list rows. Rows:
 * - [SettingsListItem]: title, summary, optional leading icon and trailing content; an action or a
 *   page when it has `onClick`.
 * - [SettingsSwitchItem]: the whole row toggles the switch.
 * - [SettingsChoiceItem]: shows the current value and opens a dialog with one radio per option
 *   (long or open-ended lists).
 * - [SettingsSegmentedItem]: two to four options side by side.
 * - [SettingsSliderItem]: a value in a range, saved when the thumb is released.
 * - [SettingsCard]: any other content drawn as one card of the group.
 * [SettingsConfirmDialog] asks before a destructive action.
 */

private const val DisabledTextAlpha = 0.38f

private val GroupOuterCorner = 20.dp
private val GroupInnerCorner = 4.dp
private val GroupGap = 2.dp
private val ItemShape = RoundedCornerShape(GroupInnerCorner)

private val LocalInSettingsGroup = staticCompositionLocalOf { false }

@Composable
fun SettingsGroup(
    modifier: Modifier = Modifier,
    title: String? = null,
    footer: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
        if (title != null) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 8.dp).semantics { heading() },
            )
        }
        CompositionLocalProvider(LocalInSettingsGroup provides true) {
            Column(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(GroupOuterCorner)),
                verticalArrangement = Arrangement.spacedBy(GroupGap),
                content = content,
            )
        }
        if (footer != null) {
            Text(
                text = footer,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp),
            )
        }
    }
}

@Composable
private fun cardColor(selected: Boolean): Color = when {
    selected -> MaterialTheme.colorScheme.secondaryContainer
    LocalInSettingsGroup.current -> MaterialTheme.colorScheme.surfaceContainer
    else -> Color.Transparent
}

@Composable
fun SettingsCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(cardColor(selected = false), ItemShape)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        content = content,
    )
}

@Composable
private fun SettingsRow(
    title: String,
    modifier: Modifier,
    subtitle: String?,
    leading: (@Composable () -> Unit)?,
    trailing: (@Composable () -> Unit)?,
    enabled: Boolean,
    selected: Boolean,
    action: Modifier?,
) {
    val inGroup = LocalInSettingsGroup.current
    val shape = if (inGroup) ItemShape else FocusRowShape
    val contentColor = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface
    val titleColor = if (enabled) contentColor else contentColor.copy(alpha = DisabledTextAlpha)
    val summaryBase = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
    val subtitleColor = if (enabled) summaryBase else summaryBase.copy(alpha = DisabledTextAlpha)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(cardColor(selected), shape)
            .then(if (action != null) Modifier.focusHighlightRow(shape).then(action) else Modifier)
            .heightIn(min = if (inGroup) 64.dp else 0.dp)
            .padding(horizontal = 16.dp, vertical = if (inGroup) 14.dp else 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leading?.let {
            it()
            Spacer(modifier = Modifier.width(16.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge, color = titleColor)
            subtitle?.let {
                Text(text = it, style = MaterialTheme.typography.bodyMedium, color = subtitleColor)
            }
        }
        trailing?.let {
            Spacer(modifier = Modifier.width(16.dp))
            it()
        }
    }
}

@Composable
fun SettingsListItem(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onClick: (() -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
    selected: Boolean = false,
) {
    SettingsRow(
        title = title,
        modifier = modifier,
        subtitle = subtitle,
        leading = leading,
        trailing = trailing,
        enabled = enabled,
        selected = selected,
        action = if (onClick != null && enabled) Modifier.clickable(onClick = onClick) else null,
    )
}

@Composable
fun SettingsSwitchItem(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    leading: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
) {
    SettingsRow(
        title = title,
        modifier = modifier,
        subtitle = subtitle,
        leading = leading,
        trailing = { Switch(checked = checked, onCheckedChange = null, enabled = enabled) },
        enabled = enabled,
        selected = false,
        action = Modifier.toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange),
    )
}

@Composable
fun <T> SettingsChoiceItem(
    title: String,
    options: List<T>,
    selected: T,
    optionLabel: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    description: String? = null,
    leading: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
    optionSummary: (@Composable (T) -> String?)? = null,
) {
    var open by remember { mutableStateOf(false) }
    SettingsListItem(
        title = title,
        subtitle = optionLabel(selected),
        onClick = { open = true },
        leading = leading,
        enabled = enabled,
        modifier = modifier,
    )
    if (open) {
        SettingsChoiceDialog(
            title = title,
            options = options,
            selected = selected,
            optionLabel = optionLabel,
            onSelect = {
                onSelect(it)
                open = false
            },
            onDismiss = { open = false },
            description = description,
            optionSummary = optionSummary,
        )
    }
}

@Composable
fun <T> SettingsChoiceDialog(
    title: String,
    options: List<T>,
    selected: T,
    optionLabel: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit,
    description: String? = null,
    optionSummary: (@Composable (T) -> String?)? = null,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()).selectableGroup()) {
                description?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                }
                options.forEach { option ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusHighlightRow()
                            .selectable(selected = option == selected, role = Role.RadioButton, onClick = { onSelect(option) })
                            .padding(vertical = 4.dp),
                    ) {
                        RadioButton(selected = option == selected, onClick = null, modifier = Modifier.padding(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(optionLabel(option), style = MaterialTheme.typography.bodyLarge)
                            optionSummary?.invoke(option)?.let {
                                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(Res.string.common_cancel)) }
        },
    )
}

@Composable
fun <T> SettingsSegmentedItem(
    title: String,
    options: List<T>,
    selected: T,
    optionLabel: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    enabled: Boolean = true,
    longLabels: Boolean = false,
) {
    SettingsCard(modifier = modifier) {
        SettingTitle(title, subtitle, enabled)
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) {
            options.forEachIndexed { index, option ->
                SegmentedButton(
                    selected = option == selected,
                    onClick = { onSelect(option) },
                    shape = SegmentedButtonDefaults.itemShape(index, options.size),
                    enabled = enabled,
                    icon = { if (!longLabels) SegmentedButtonDefaults.Icon(active = option == selected) },
                ) {
                    Text(
                        text = optionLabel(option),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        autoSize = if (longLabels) TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = 14.sp) else null,
                    )
                }
            }
        }
    }
}

@Composable
fun SettingsSliderItem(
    title: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int,
    valueLabel: @Composable (Float) -> String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    enabled: Boolean = true,
    onValueChanging: (Float) -> Unit = {},
) {
    var current by remember(value) { mutableFloatStateOf(value) }
    SettingsCard(modifier = modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(modifier = Modifier.weight(1f)) { SettingTitle(title, subtitle, enabled) }
            Spacer(modifier = Modifier.width(16.dp))
            Text(
                text = valueLabel(current),
                style = MaterialTheme.typography.titleMedium,
                color = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = DisabledTextAlpha),
            )
        }
        Slider(
            value = current,
            onValueChange = {
                current = it
                onValueChanging(it)
            },
            onValueChangeFinished = { if (current != value) onValueChange(current) },
            valueRange = valueRange,
            steps = steps,
            enabled = enabled,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun SettingTitle(title: String, subtitle: String?, enabled: Boolean) {
    val alpha = if (enabled) 1f else DisabledTextAlpha
    Column {
        Text(title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface.copy(alpha = alpha))
        subtitle?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = alpha))
        }
    }
}

@Composable
fun SettingsIcon(icon: ImageVector, modifier: Modifier = Modifier) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(40.dp)
            .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(22.dp))
    }
}

@Composable
fun SettingsConfirmDialog(
    title: String,
    text: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = {
            TextButton(onClick = {
                onConfirm()
                onDismiss()
            }) { Text(confirmLabel, color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(Res.string.common_cancel)) }
        },
    )
}

@Composable
fun SettingsSectionHeader(title: String, modifier: Modifier = Modifier) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier.padding(horizontal = 16.dp, vertical = 8.dp).semantics { heading() },
    )
}
