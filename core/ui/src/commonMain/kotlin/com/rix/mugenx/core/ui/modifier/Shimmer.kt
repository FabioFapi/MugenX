package com.rix.mugenx.core.ui.modifier

import com.rix.mugenx.core.ui.device.LocalIsTv
import androidx.compose.animation.core.withInfiniteAnimationFrameMillis
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.LayoutAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.ObserverModifierNode
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.node.observeReads
import androidx.compose.ui.platform.InspectorInfo
import org.jetbrains.compose.resources.stringResource
import com.rix.mugenx.core.resources.*
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Skeleton loading shimmer: theme colors, a shared animation state provided by
 * ShimmerProvider, and Modifier.shimmer, which covers its content with an animated placeholder
 * while a skeleton is shown (a still one on TV).
 */

@Immutable
data class ShimmerColors(val base: Color, val highlight: Color)

val LocalShimmerColors = staticCompositionLocalOf {
    ShimmerColors(base = Color(0x1F808080), highlight = Color(0x3F808080))
}

val ShimmerTextShape = RoundedCornerShape(6.dp)

private const val ShimmerDurationMs = 1_300

private const val BandWidthFraction = 0.5f

@Stable
class ShimmerState internal constructor(enabled: Boolean) {
    var enabled by mutableStateOf(enabled)
        internal set
}

val LocalShimmerState = staticCompositionLocalOf { ShimmerState(enabled = false) }

@Composable
fun ShimmerProvider(
    enabled: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val parent = LocalShimmerState.current
    val state = remember { ShimmerState(enabled || parent.enabled) }
    SideEffect { state.enabled = enabled || parent.enabled }
    val active = enabled || parent.enabled
    val loadingDescription = stringResource(Res.string.common_loading)
    Box(
        modifier = if (active) {
            modifier
                .clearAndSetSemantics { contentDescription = loadingDescription }
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                    }
                }
        } else {
            modifier
        },
    ) {
        CompositionLocalProvider(LocalShimmerState provides state) { content() }
    }
}

fun Modifier.shimmer(shape: Shape = RectangleShape, visible: Boolean? = null): Modifier =
    this then ShimmerElement(visible, shape)

private data class ShimmerElement(
    val visible: Boolean?,
    val shape: Shape,
) : ModifierNodeElement<ShimmerNode>() {
    override fun create() = ShimmerNode(visible, shape)

    override fun update(node: ShimmerNode) = node.update(visible, shape)

    override fun InspectorInfo.inspectableProperties() {
        name = "shimmer"
        properties["visible"] = visible
        properties["shape"] = shape
    }
}

private class ShimmerNode(
    private var visibleOverride: Boolean?,
    private var shape: Shape,
) : Modifier.Node(),
    DrawModifierNode,
    LayoutAwareModifierNode,
    CompositionLocalConsumerModifierNode,
    ObserverModifierNode {

    private var visible = false

    private var progress = 0f

    private var offsetInRoot = 0f
    private var rootWidth = 0f

    private var animation: Job? = null

    private val still: Boolean get() = currentValueOf(LocalIsTv)

    override fun onAttach() {
        refresh()
    }

    override fun onObservedReadsChanged() {
        refresh()
    }

    private fun refresh() {
        var now = false
        observeReads { now = visibleOverride ?: currentValueOf(LocalShimmerState).enabled }
        if (now != visible) {
            visible = now
            invalidateDraw()
        }
        if (visible) start() else stop()
    }

    override fun onDetach() {
        animation = null
    }

    fun update(visible: Boolean?, shape: Shape) {
        visibleOverride = visible
        if (shape != this.shape) {
            this.shape = shape
            invalidateDraw()
        }
        refresh()
    }

    private fun start() {
        if (!isAttached || animation?.isActive == true || still) return
        animation = coroutineScope.launch {
            while (isActive) {
                withInfiniteAnimationFrameMillis { frameMs ->
                    progress = (frameMs % ShimmerDurationMs) / ShimmerDurationMs.toFloat()
                }
                invalidateDraw()
            }
        }
    }

    private fun stop() {
        animation?.cancel()
        animation = null
    }

    override fun onPlaced(coordinates: LayoutCoordinates) {
        if (!isAttached || !coordinates.isAttached) return
        offsetInRoot = coordinates.positionInRoot().x
        rootWidth = coordinates.findRootCoordinates().size.width.toFloat()
    }

    override fun ContentDrawScope.draw() {
        if (!visible) {
            drawContent()
            return
        }
        val colors = currentValueOf(LocalShimmerColors)
        if (still) {
            drawOutline(shape.createOutline(size, layoutDirection, this), colors.highlight)
            return
        }
        val screenWidth = rootWidth.takeIf { it > 0f } ?: size.width
        val band = screenWidth * BandWidthFraction
        val center = -band + (screenWidth + band * 2) * progress - offsetInRoot
        val brush = Brush.linearGradient(
            colors = listOf(colors.base, colors.highlight, colors.base),
            start = Offset(center - band / 2, 0f),
            end = Offset(center + band / 2, size.height),
            tileMode = TileMode.Clamp,
        )
        drawOutline(shape.createOutline(size, layoutDirection, this), brush)
    }
}
