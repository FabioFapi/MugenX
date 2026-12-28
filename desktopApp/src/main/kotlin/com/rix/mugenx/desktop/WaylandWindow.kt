package com.rix.mugenx.desktop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.awt.ComposePanel
import androidx.compose.ui.awt.RenderSettings
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.AwtWindow
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowState
import com.jetbrains.JBR
import java.awt.BorderLayout
import java.awt.Dimension
import java.awt.Frame
import java.awt.KeyEventDispatcher
import java.awt.KeyboardFocusManager
import java.awt.Window
import java.awt.event.ComponentAdapter
import java.awt.event.ComponentEvent
import java.awt.event.MouseEvent
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent
import javax.swing.JFrame
import javax.swing.SwingUtilities
import javax.swing.WindowConstants

/**
 * Windows on a Wayland compositor. Compose's own window draws on an X11 surface, which there does
 * not exist, so these are Swing frames with a [ComposePanel] that draws on Swing graphics.
 *
 * What a Wayland window cannot do shows here: it does not know or choose its position, so only
 * the size and the placement follow the [WindowState]; it is the compositor that moves it, asked
 * with [moveWithPointer], and that resizes it: the Java runtime asks it on the edges of a window
 * without a frame.
 * Hyprland tiles the windows and has no title bars: the frame has none there.
 *
 * The preview of the keys is taken from the AWT focus manager: a panel, unlike a window, has none.
 */
@Composable
internal fun WaylandWindow(
    onCloseRequest: () -> Unit,
    state: WindowState,
    visible: Boolean,
    title: String,
    icon: Painter?,
    onPreviewKeyEvent: (KeyEvent) -> Boolean,
    content: @Composable (JFrame) -> Unit,
) {
    val currentClose by rememberUpdatedState(onCloseRequest)
    val currentPreview by rememberUpdatedState(onPreviewKeyEvent)
    val currentContent by rememberUpdatedState(content)
    val applied = remember { AppliedState() }
    AwtWindow(
        visible = visible,
        create = {
            WaylandFrame({ currentPreview(it) }) { currentContent(it) }.apply {
                isUndecorated = HyprlandSocket.available
                addWindowListener(object : WindowAdapter() {
                    override fun windowClosing(e: WindowEvent) = currentClose()
                })
                addWindowStateListener {
                    applied.readPlacement(this, state)
                }
                addComponentListener(object : ComponentAdapter() {
                    override fun componentResized(e: ComponentEvent) {
                        applied.readPlacement(this@apply, state)
                        state.size = DpSize(width.dp, height.dp)
                        applied.size = state.size
                    }
                })
            }
        },
        dispose = WaylandFrame::dispose,
        update = { window ->
            if (window.title != title) window.title = title
            if (applied.icon !== icon) {
                applied.icon = icon
                window.iconImage = icon?.toAwtImage(Density(1f), LayoutDirection.Ltr, Size(ICON_SIZE, ICON_SIZE))
            }
            applied.write(window, state)
        },
    )
}

private class AppliedState {
    var icon: Painter? = null
    var size: DpSize? = null
    private var placement: WindowPlacement? = null
    private var minimized: Boolean? = null

    fun readPlacement(window: JFrame, state: WindowState) {
        val maximized = window.extendedState and Frame.MAXIMIZED_BOTH == Frame.MAXIMIZED_BOTH
        state.placement = if (maximized) WindowPlacement.Maximized else WindowPlacement.Floating
        state.isMinimized = window.extendedState and Frame.ICONIFIED != 0
        placement = state.placement
        minimized = state.isMinimized
    }

    fun write(window: JFrame, state: WindowState) {
        if (state.size != size) {
            size = state.size
            if (state.placement == WindowPlacement.Floating || !window.isDisplayable) {
                window.size = Dimension(state.size.width.value.toInt(), state.size.height.value.toInt())
            }
        }
        if (state.placement == placement && state.isMinimized == minimized) return
        placement = state.placement
        minimized = state.isMinimized
        val maximize = if (state.placement == WindowPlacement.Maximized) Frame.MAXIMIZED_BOTH else Frame.NORMAL
        window.extendedState = maximize or if (state.isMinimized) Frame.ICONIFIED else Frame.NORMAL
    }
}

@OptIn(ExperimentalComposeUiApi::class)
internal class WaylandFrame(
    private val onPreviewKeyEvent: (KeyEvent) -> Boolean = { false },
    content: @Composable (JFrame) -> Unit,
) : JFrame() {
    private val panel = ComposePanel(renderSettings = RenderSettings.SwingGraphics()).apply { isDisposeOnRemove = false }

    private val keys = KeyEventDispatcher { event ->
        val inside = event.component?.let { it === this || SwingUtilities.getWindowAncestor(it) === this } == true
        inside && onPreviewKeyEvent(event.toCompose())
    }

    init {
        defaultCloseOperation = WindowConstants.DO_NOTHING_ON_CLOSE
        contentPane.background = java.awt.Color.BLACK
        contentPane.add(panel, BorderLayout.CENTER)
        panel.setContent { content(this) }
        KeyboardFocusManager.getCurrentKeyboardFocusManager().addKeyEventDispatcher(keys)
        addWindowFocusListener(object : WindowAdapter() {
            override fun windowGainedFocus(e: WindowEvent) {
                if (mostRecentFocusOwner == null || mostRecentFocusOwner === this@WaylandFrame) panel.requestFocusInWindow()
            }
        })
    }

    override fun dispose() {
        KeyboardFocusManager.getCurrentKeyboardFocusManager().removeKeyEventDispatcher(keys)
        super.dispose()
        panel.dispose()
    }
}

internal fun moveWithPointer(window: Window) {
    if (JBR.isWindowMoveSupported()) JBR.getWindowMove().startMovingTogetherWithMouse(window, MouseEvent.BUTTON1)
}

@OptIn(InternalComposeUiApi::class)
private fun java.awt.event.KeyEvent.toCompose(): KeyEvent = KeyEvent(
    key = Key(keyCode, keyLocation),
    type = when (id) {
        java.awt.event.KeyEvent.KEY_PRESSED -> KeyEventType.KeyDown
        java.awt.event.KeyEvent.KEY_RELEASED -> KeyEventType.KeyUp
        else -> KeyEventType.Unknown
    },
    codePoint = keyChar.code,
    isCtrlPressed = isControlDown,
    isMetaPressed = isMetaDown,
    isAltPressed = isAltDown,
    isShiftPressed = isShiftDown,
    nativeEvent = this,
)

private const val ICON_SIZE = 128f
