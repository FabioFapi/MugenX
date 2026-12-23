package com.rix.mugenx.desktop

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CropSquare
import androidx.compose.material.icons.rounded.FilterNone
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.window.WindowDraggableArea
import androidx.compose.ui.window.FrameWindowScope
import java.awt.Cursor
import java.awt.GraphicsEnvironment
import java.awt.MouseInfo
import java.awt.Rectangle

/**
 * The window has no system frame (undecorated): this is its title bar, in the app's colors.
 * Dragging it moves the window, a double click maximizes or restores it, and the buttons on the
 * right minimize, maximize/restore and close (red under the pointer, as in Windows). Hidden in
 * full screen. Only on Windows: macOS and Linux keep the system's frame (see Main).
 */
@Composable
fun FrameWindowScope.WindowTitleBar(
    maximized: Boolean,
    onToggleMaximized: () -> Unit,
    onMinimize: () -> Unit,
    icon: Painter?,
    onClose: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val toggleMaximized by rememberUpdatedState(onToggleMaximized)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().height(TitleBarHeight).background(colors.surfaceContainer),
    ) {
        WindowDraggableArea(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .pointerInput(Unit) { detectTapGestures(onDoubleTap = { toggleMaximized() }) },
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxSize().padding(start = 12.dp)) {
                if (icon != null) {
                    Image(icon, contentDescription = null, modifier = Modifier.size(16.dp))
                }
                Text(
                    text = "MugenX",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 10.dp),
                )
            }
        }
        CaptionButton(Icons.Rounded.Remove, onClick = onMinimize)
        CaptionButton(if (maximized) Icons.Rounded.FilterNone else Icons.Rounded.CropSquare, onClick = onToggleMaximized)
        CaptionButton(Icons.Rounded.Close, onClick = onClose, danger = true)
    }
}

@Composable
private fun CaptionButton(icon: ImageVector, onClick: () -> Unit, danger: Boolean = false) {
    val interactions = remember { MutableInteractionSource() }
    val hovered by interactions.collectIsHoveredAsState()
    val colors = MaterialTheme.colorScheme
    val background = when {
        hovered && danger -> CloseRed
        hovered -> colors.onSurface.copy(alpha = 0.08f)
        else -> Color.Transparent
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .width(46.dp)
            .fillMaxHeight()
            .background(background)
            .hoverable(interactions)
            .clickable(interactionSource = interactions, indication = null, onClick = onClick),
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = if (hovered && danger) Color.White else colors.onSurfaceVariant,
            modifier = Modifier.size(16.dp),
        )
    }
}

@Composable
fun FrameWindowScope.WindowResizeEdges(enabled: Boolean, modifier: Modifier = Modifier) {
    if (!enabled) return
    Box(modifier = modifier.fillMaxSize()) {
        Edge.entries.forEach { edge -> ResizeHandle(edge, window) }
    }
}

private enum class Edge(val cursor: Int, val left: Boolean, val top: Boolean, val right: Boolean, val bottom: Boolean) {
    N(Cursor.N_RESIZE_CURSOR, false, true, false, false),
    S(Cursor.S_RESIZE_CURSOR, false, false, false, true),
    W(Cursor.W_RESIZE_CURSOR, true, false, false, false),
    E(Cursor.E_RESIZE_CURSOR, false, false, true, false),
    NW(Cursor.NW_RESIZE_CURSOR, true, true, false, false),
    NE(Cursor.NE_RESIZE_CURSOR, false, true, true, false),
    SW(Cursor.SW_RESIZE_CURSOR, true, false, false, true),
    SE(Cursor.SE_RESIZE_CURSOR, false, false, true, true),
}

private fun Edge.pointerCursor(): Cursor {
    val diagonal = when {
        !isMacOs() -> null
        this == Edge.NW || this == Edge.SE -> MacResizeCursors.northWestSouthEast
        this == Edge.NE || this == Edge.SW -> MacResizeCursors.northEastSouthWest
        else -> null
    }
    return diagonal ?: Cursor(cursor)
}

@Composable
private fun BoxScope.ResizeHandle(edge: Edge, window: java.awt.Window) {
    val corner = (edge.left || edge.right) && (edge.top || edge.bottom)
    val alignment = when (edge) {
        Edge.N -> Alignment.TopCenter
        Edge.S -> Alignment.BottomCenter
        Edge.W -> Alignment.CenterStart
        Edge.E -> Alignment.CenterEnd
        Edge.NW -> Alignment.TopStart
        Edge.NE -> Alignment.TopEnd
        Edge.SW -> Alignment.BottomStart
        Edge.SE -> Alignment.BottomEnd
    }
    val size = when {
        corner -> Modifier.size(EdgeSize * 2)
        edge.top || edge.bottom -> Modifier.fillMaxWidth().height(EdgeSize)
        else -> Modifier.fillMaxHeight().width(EdgeSize)
    }
    Box(
        modifier = Modifier
            .align(alignment)
            .then(size)
            .pointerHoverIcon(PointerIcon(edge.pointerCursor()))
            .pointerInput(edge) {
                awaitEachGesture {
                    awaitFirstDown()
                    val start = MouseInfo.getPointerInfo().location
                    val bounds = Rectangle(window.bounds)
                    val min = window.minimumSize
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull() ?: break
                        if (!change.pressed) break
                        val now = MouseInfo.getPointerInfo()?.location ?: continue
                        val dx = now.x - start.x
                        val dy = now.y - start.y
                        var x = bounds.x
                        var y = bounds.y
                        var w = bounds.width
                        var h = bounds.height
                        if (edge.right) w = maxOf(min.width, bounds.width + dx)
                        if (edge.bottom) h = maxOf(min.height, bounds.height + dy)
                        if (edge.left) {
                            w = maxOf(min.width, bounds.width - dx)
                            x = bounds.x + bounds.width - w
                        }
                        if (edge.top) {
                            h = maxOf(min.height, bounds.height - dy)
                            y = bounds.y + bounds.height - h
                        }
                        window.setBounds(x, y, w, h)
                        change.consume()
                    }
                }
            },
    )
}

fun usableScreenBounds(): Rectangle = GraphicsEnvironment.getLocalGraphicsEnvironment().maximumWindowBounds

val TitleBarHeight = 36.dp
private val EdgeSize = 6.dp
private val CloseRed = Color(0xFFC42B1C)
