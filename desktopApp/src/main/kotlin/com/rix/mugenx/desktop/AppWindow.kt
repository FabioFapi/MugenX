package com.rix.mugenx.desktop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.window.FrameWindowScope
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowState
import javax.swing.JFrame

/** What the content of the main window knows of it. [frame] is null where Compose has no window of its own (Wayland). */
internal class AppWindowScope(val window: JFrame, val frame: FrameWindowScope?)

/** The main window: Compose's own, or on Wayland, where Compose cannot draw in it, [WaylandWindow]. */
@Composable
internal fun AppWindow(
    onCloseRequest: () -> Unit,
    state: WindowState,
    visible: Boolean,
    title: String,
    icon: Painter?,
    undecorated: Boolean,
    onPreviewKeyEvent: (KeyEvent) -> Boolean,
    content: @Composable AppWindowScope.() -> Unit,
) {
    if (LinuxToolkit.isWayland) {
        WaylandWindow(onCloseRequest, state, visible, title, icon, onPreviewKeyEvent) { window ->
            remember(window) { AppWindowScope(window, null) }.content()
        }
        return
    }
    val currentContent by rememberUpdatedState(content)
    Window(
        onCloseRequest = onCloseRequest,
        visible = visible,
        state = state,
        title = title,
        icon = icon,
        undecorated = undecorated,
        resizable = true,
        onPreviewKeyEvent = onPreviewKeyEvent,
    ) {
        val scope = this
        remember(scope) { AppWindowScope(scope.window, scope) }.currentContent()
    }
}
