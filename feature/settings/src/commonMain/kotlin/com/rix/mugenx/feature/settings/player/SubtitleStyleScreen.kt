package com.rix.mugenx.feature.settings.player

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rix.mugenx.core.network.SubtitleBackgroundOption
import com.rix.mugenx.core.network.SubtitleColorOption
import com.rix.mugenx.core.network.SubtitleEdgeOption
import com.rix.mugenx.core.network.SubtitleStyle
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.ui.component.SettingsCard
import com.rix.mugenx.core.ui.component.SettingsGroup
import com.rix.mugenx.core.ui.component.SettingsSegmentedItem
import com.rix.mugenx.core.ui.component.SettingsSliderItem
import com.rix.mugenx.core.ui.component.SettingsSwitchItem
import com.rix.mugenx.feature.settings.SettingsResetAction
import com.rix.mugenx.feature.settings.SettingsSubScreen
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

/**
 * Subtitle style editor, a page inside Player: size, color, edge, background and bold, with a
 * preview over a two-tone backdrop (so the edge and background can be judged on light and dark
 * frames) that follows every change, the size slider while it is dragged. The built-in players
 * apply it (Media3 caption style on Android, mpv options on desktop).
 */

private const val BaseSubtitleSp = 18f

private val SubtitleEdgeColor = Color.Black

private val SwatchSize = 44.dp

@Composable
private fun SubtitleColorOption.label(): String = stringResource(
    when (this) {
        SubtitleColorOption.WHITE -> Res.string.settings_subtitle_white
        SubtitleColorOption.LIGHT_GREY -> Res.string.settings_subtitle_light_grey
        SubtitleColorOption.YELLOW -> Res.string.settings_subtitle_yellow
        SubtitleColorOption.CYAN -> Res.string.settings_subtitle_cyan
        SubtitleColorOption.GREEN -> Res.string.settings_subtitle_green
        SubtitleColorOption.PINK -> Res.string.settings_subtitle_pink
    },
)

@Composable
private fun SubtitleEdgeOption.label(): String = stringResource(
    when (this) {
        SubtitleEdgeOption.NONE -> Res.string.settings_subtitle_edge_none
        SubtitleEdgeOption.OUTLINE -> Res.string.settings_subtitle_edge_outline
        SubtitleEdgeOption.SHADOW -> Res.string.settings_subtitle_edge_shadow
    },
)

@Composable
private fun SubtitleBackgroundOption.label(): String = stringResource(
    when (this) {
        SubtitleBackgroundOption.NONE -> Res.string.settings_subtitle_background_none
        SubtitleBackgroundOption.TRANSLUCENT -> Res.string.settings_subtitle_background_translucent
        SubtitleBackgroundOption.OPAQUE -> Res.string.settings_subtitle_background_opaque
    },
)

@Composable
internal fun subtitleStyleSummary(style: SubtitleStyle): String =
    listOf(percentText(style.scalePercent), style.color.label(), style.edge.label()).joinToString(" · ")

@Composable
internal fun SubtitleStyleScreen(
    style: SubtitleStyle,
    onStyleChange: (SubtitleStyle) -> Unit,
    onReset: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var draggedScale by remember(style.scalePercent) { mutableIntStateOf(style.scalePercent) }

    SettingsSubScreen(
        title = stringResource(Res.string.settings_subtitle_style),
        onBack = onBack,
        modifier = modifier,
        showBackInTwoPane = true,
        actions = { SettingsResetAction(onReset = onReset) },
    ) {
        SettingsGroup {
            SettingsCard {
                SubtitlePreview(style.copy(scalePercent = draggedScale))
            }
        }

        SettingsGroup(title = stringResource(Res.string.settings_text)) {
            SettingsSliderItem(
                title = stringResource(Res.string.settings_text_size),
                value = style.scalePercent.toFloat(),
                onValueChange = { onStyleChange(style.copy(scalePercent = it.roundToInt())) },
                onValueChanging = { draggedScale = it.roundToInt() },
                valueRange = SubtitleStyle.MIN_SCALE.toFloat()..SubtitleStyle.MAX_SCALE.toFloat(),
                steps = (SubtitleStyle.MAX_SCALE - SubtitleStyle.MIN_SCALE) / 10 - 1,
                valueLabel = { percentText(it.roundToInt()) },
            )
            SettingsCard {
                Text(stringResource(Res.string.settings_text_color), style = MaterialTheme.typography.bodyLarge)
                ColorSwatches(
                    selected = style.color,
                    onSelect = { onStyleChange(style.copy(color = it)) },
                    modifier = Modifier.padding(top = 10.dp),
                )
            }
            SettingsSwitchItem(
                title = stringResource(Res.string.settings_subtitle_bold),
                checked = style.bold,
                onCheckedChange = { onStyleChange(style.copy(bold = it)) },
            )
        }

        SettingsGroup(title = stringResource(Res.string.settings_subtitle_readability)) {
            SettingsSegmentedItem(
                title = stringResource(Res.string.settings_subtitle_edge),
                options = SubtitleEdgeOption.entries,
                selected = style.edge,
                optionLabel = { it.label() },
                onSelect = { onStyleChange(style.copy(edge = it)) },
            )
            SettingsSegmentedItem(
                title = stringResource(Res.string.settings_subtitle_background),
                options = SubtitleBackgroundOption.entries,
                selected = style.background,
                optionLabel = { it.label() },
                onSelect = { onStyleChange(style.copy(background = it)) },
            )
        }
    }
}

@Composable
private fun SubtitlePreview(style: SubtitleStyle, modifier: Modifier = Modifier) {
    val spatial = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    val fontSp by animateFloatAsState(BaseSubtitleSp * style.scalePercent / 100f, spatial, label = "subtitle-size")
    val density = LocalDensity.current
    val textStyle = TextStyle(
        fontSize = fontSp.sp,
        lineHeight = (fontSp * 1.25f).sp,
        fontWeight = if (style.bold) FontWeight.Bold else FontWeight.Normal,
        textAlign = TextAlign.Center,
        shadow = if (style.edge == SubtitleEdgeOption.SHADOW) {
            with(density) { Shadow(SubtitleEdgeColor, Offset(2.dp.toPx(), 2.dp.toPx()), blurRadius = 4.dp.toPx()) }
        } else {
            null
        },
    )
    val sample = stringResource(Res.string.settings_subtitle_preview_text)
    Box(
        contentAlignment = Alignment.BottomCenter,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 150.dp)
            .clip(MaterialTheme.shapes.medium)
            .background(
                Brush.horizontalGradient(
                    listOf(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.scrim),
                ),
            )
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Box(
            modifier = Modifier
                .background(SubtitleEdgeColor.copy(alpha = style.background.alpha), MaterialTheme.shapes.extraSmall)
                .padding(horizontal = 6.dp, vertical = 2.dp),
        ) {
            if (style.edge == SubtitleEdgeOption.OUTLINE) {
                Text(
                    text = sample,
                    color = SubtitleEdgeColor,
                    style = textStyle.copy(drawStyle = Stroke(width = with(density) { 3.dp.toPx() }, join = StrokeJoin.Round)),
                )
            }
            Text(text = sample, color = Color(style.color.argb), style = textStyle)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColorSwatches(
    selected: SubtitleColorOption,
    onSelect: (SubtitleColorOption) -> Unit,
    modifier: Modifier = Modifier,
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        SubtitleColorOption.entries.forEach { option ->
            ColorSwatch(
                color = Color(option.argb),
                label = option.label(),
                selected = option == selected,
                onClick = { onSelect(option) },
            )
        }
    }
}

@Composable
private fun ColorSwatch(color: Color, label: String, selected: Boolean, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val ring = when {
        selected -> MaterialTheme.colorScheme.primary
        focused -> MaterialTheme.colorScheme.onSurface
        else -> MaterialTheme.colorScheme.outlineVariant
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(SwatchSize)
            .border(if (selected || focused) 3.dp else 1.dp, ring, CircleShape)
            .padding(5.dp)
            .clip(CircleShape)
            .background(color)
            .selectable(
                selected = selected,
                interactionSource = interaction,
                indication = ripple(),
                role = Role.RadioButton,
                onClick = onClick,
            )
            .semantics { contentDescription = label },
    ) {
        if (selected) {
            Icon(Icons.Filled.Check, contentDescription = null, tint = if (color.luminance() > 0.5f) Color.Black else Color.White)
        }
    }
}
