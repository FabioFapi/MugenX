package com.rix.mugenx.core.ui.modifier

import com.rix.mugenx.core.ui.device.LocalIsTv
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.LocalRippleThemeConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RippleConfiguration
import androidx.compose.material3.RippleThemeConfiguration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.rix.mugenx.core.ui.device.LocalFocusVisible

/**
 * Makes keyboard / D-pad focus visible from across the room: while the element (or one of its
 * children) holds focus it grows to [focusedScale] and gets a [borderWidth] primary border in
 * [shape]. On TV the border is left to the focus ring every clickable draws there
 * ([ProvideTvFocusIndication]): one primary outline, not a border plus a ring. Touch never
 * focuses clickable elements, so phones are unaffected.
 *
 * Place it before the clickable/focusable modifier it should observe.
 */
fun Modifier.focusHighlight(
    shape: Shape,
    focusedScale: Float = 1.05f,
    borderWidth: Dp = 3.dp,
    fill: Boolean = false,
): Modifier = composed {
    var focused by remember { mutableStateOf(false) }
    focusHighlight(focused = focused, shape = shape, focusedScale = focusedScale, borderWidth = borderWidth, fill = fill)
        .onFocusChanged { focused = it.hasFocus }
}

fun Modifier.focusHighlight(
    focused: Boolean,
    shape: Shape,
    focusedScale: Float = 1.05f,
    borderWidth: Dp = 3.dp,
    fill: Boolean = false,
): Modifier = composed {
    val shown = focused && LocalFocusVisible.current
    val scale by animateFloatAsState(if (shown) focusedScale else 1f, label = "focusScale")
    val color = MaterialTheme.colorScheme.primary
    val isTv = LocalIsTv.current
    val border = shown && !isTv
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .then(if (border) Modifier.border(borderWidth, color, shape) else Modifier)
        .then(if (border && fill) Modifier.background(color.copy(alpha = FocusFillAlpha), shape) else Modifier)
}

private const val FocusFillAlpha = 0.16f

val FocusRowShape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp)

fun Modifier.focusHighlightRow(shape: Shape = FocusRowShape): Modifier =
    focusHighlight(shape = shape, focusedScale = 1f, fill = true).clip(shape)

@Composable
fun ProvideTvFocusIndication(enabled: Boolean, content: @Composable () -> Unit) {
    if (!enabled) {
        content()
        return
    }
    val colors = MaterialTheme.colorScheme
    CompositionLocalProvider(
        LocalRippleThemeConfiguration provides TvFocusRingTheme,
        LocalRippleConfiguration provides RippleConfiguration(
            focus = RippleConfiguration.Focus.InsetRing(
                outerStrokeColor = colors.primary,
                innerStrokeColor = colors.surface,
            ),
        ),
        content = content,
    )
}

private val TvFocusRingTheme = RippleThemeConfiguration(
    RippleThemeConfiguration.Focus.InsetRing(
        outerStrokeInset = 0.dp,
        outerStrokeWidth = 3.dp,
        innerStrokeInset = 3.dp,
        innerStrokeWidth = 2.dp,
    ),
)
