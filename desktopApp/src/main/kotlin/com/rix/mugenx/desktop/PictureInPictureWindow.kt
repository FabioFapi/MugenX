package com.rix.mugenx.desktop

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.window.WindowDraggableArea
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.window.ApplicationScope
import androidx.compose.ui.window.AwtWindow as ComposeAwtWindow
import androidx.compose.ui.window.FrameWindowScope
import androidx.compose.ui.window.Window
import com.rix.mugenx.core.network.SettingsRepository
import com.rix.mugenx.core.player.AppPlayer
import com.rix.mugenx.core.player.PlayerController
import com.rix.mugenx.core.ui.theme.MugenXTheme
import com.rix.mugenx.core.ui.theme.ThemePreferences
import com.rix.mugenx.feature.player.PictureInPicturePlayer
import com.rix.mugenx.feature.player.PictureInPictureState
import java.awt.Desktop
import java.awt.Dimension
import java.awt.GraphicsEnvironment
import java.awt.Rectangle
import java.awt.Toolkit
import java.awt.Window as AwtWindow
import java.nio.file.Path
import javax.swing.JFrame
import javax.swing.WindowConstants
import kotlinx.coroutines.delay

/**
 * The small always-on-top window that keeps a playing video in view when the user goes to another
 * workspace (see [PictureInPictureState]); the "Picture-in-picture" player setting turns it off.
 * On Wayland it is a [WaylandFrame]: Plasma puts it in place through
 * [KWinWorkspaces], Hyprland through [HyprlandWorkspaces].
 * On Linux it is resizable for the window manager too, which may take the drags on its border.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun ApplicationScope.PictureInPictureWindow(
    controller: PlayerController,
    settings: SettingsRepository,
    cache: Path,
    appWindow: AwtWindow?,
    appWindowShown: () -> Boolean,
    onOpenApp: () -> Unit,
) {
    val preferences by settings.preferences.collectAsState()
    val nowPlaying by controller.nowPlaying.collectAsState()
    val player by controller.player.collectAsState()
    val workspaces = remember { systemWorkspaces(cache) }
    val state = remember { PictureInPictureState() }
    var visible by remember { mutableStateOf(false) }
    val bounds = remember { LastBounds() }
    val enabled = preferences.pictureInPicture
    val hasVideo = nowPlaying != null
    val pausesApp = visible && hiddenWindowsBlockDrawing

    LaunchedEffect(appWindow, enabled, hasVideo, player) {
        val window = appWindow ?: return@LaunchedEffect
        do {
            val onCurrent = if (appWindowShown()) workspaces.isOnCurrent(window) else true
            visible = state.update(enabled, hasVideo, player.playWhenReady.value, onCurrent)
            delay(if (visible && hiddenWindowsBlockDrawing) RETURN_POLL_MS else WORKSPACE_POLL_MS)
        } while (enabled && hasVideo)
    }
    DisposableEffect(pausesApp, appWindow) {
        val resume = if (pausesApp && appWindow != null) pauseDrawing(appWindow) else null
        onDispose { resume?.invoke() }
    }
    if (!visible) return

    var opening by remember { mutableStateOf(0) }
    key(opening) {
        PictureInPictureHost(
            bounds = { bounds.value ?: defaultBounds(appWindow) },
            onClosed = { bounds.value = it },
        ) {
            LaunchedEffect(window) {
                if (isMacOs()) {
                    floatOverOtherApps()
                } else {
                    while (!workspaces.placePictureInPicture(window)) delay(PLACE_POLL_MS)
                    delay(WORKSPACE_POLL_MS)
                    while (workspaces.isOnCurrent(window) != false) delay(WORKSPACE_POLL_MS)
                    opening++
                }
            }
            MugenXTheme(ThemePreferences(useDarkTheme = true, primarySeedColor = Color(preferences.primarySeedArgb))) {
                PictureInPictureFrame(
                    player = player,
                    onOpenApp = {
                        onOpenApp()
                        appWindow?.let(workspaces::goTo)
                    },
                    onClose = {
                        state.dismiss()
                        player.pause()
                        visible = false
                    },
                )
            }
        }
    }
}

private class PictureInPictureScope(val window: AwtWindow, val frame: FrameWindowScope?)

@Composable
private fun PictureInPictureHost(
    bounds: () -> Rectangle,
    onClosed: (Rectangle) -> Unit,
    content: @Composable PictureInPictureScope.() -> Unit,
) {
    if (LinuxToolkit.isWayland) {
        ComposeAwtWindow(
            create = {
                WaylandFrame { window -> remember(window) { PictureInPictureScope(window, null) }.content() }
                    .apply { asPictureInPicture(bounds()) }
            },
            dispose = { window ->
                onClosed(window.bounds)
                window.dispose()
            },
        )
        return
    }
    Window(
        create = { ComposeWindow().apply { asPictureInPicture(bounds()) } },
        dispose = { window ->
            onClosed(window.bounds)
            window.dispose()
        },
    ) {
        val scope = this
        remember(scope) { PictureInPictureScope(scope.window, scope) }.content()
    }
}

@Composable
private fun PictureInPictureScope.PictureInPictureFrame(
    player: AppPlayer,
    onOpenApp: () -> Unit,
    onClose: () -> Unit,
) {
    val pointer = remember { MutableInteractionSource() }
    val hovered by pointer.collectIsHoveredAsState()
    Box(modifier = Modifier.fillMaxSize().hoverable(pointer)) {
        val video = @Composable {
            PictureInPicturePlayer(player = player, controlsVisible = hovered, onOpenApp = onOpenApp, onClose = onClose)
        }
        if (frame != null) {
            frame.WindowDraggableArea { video() }
            frame.WindowResizeEdges(enabled = true)
        } else {
            Box(Modifier.pointerInput(window) { detectDragGestures(onDragStart = { moveWithPointer(window) }) { _, _ -> } }) { video() }
        }
    }
}

private fun JFrame.asPictureInPicture(bounds: Rectangle) {
    type = AwtWindow.Type.UTILITY
    title = PIP_TITLE
    isUndecorated = true
    isAlwaysOnTop = true
    isResizable = isLinuxDesktop()
    focusableWindowState = false
    defaultCloseOperation = WindowConstants.DO_NOTHING_ON_CLOSE
    minimumSize = PipMinimumSize
    this.bounds = bounds
}

internal fun bringToFront(window: AwtWindow) {
    runCatching {
        val desktop = Desktop.getDesktop()
        if (desktop.isSupported(Desktop.Action.APP_REQUEST_FOREGROUND)) desktop.requestForeground(true)
    }
    window.toFront()
    window.requestFocus()
}

private fun defaultBounds(appWindow: AwtWindow?): Rectangle {
    val screen = appWindow?.graphicsConfiguration
        ?: GraphicsEnvironment.getLocalGraphicsEnvironment().defaultScreenDevice.defaultConfiguration
    val area = screen.bounds
    val insets = Toolkit.getDefaultToolkit().getScreenInsets(screen)
    return Rectangle(
        area.x + area.width - insets.right - PipSize.width - PIP_MARGIN,
        area.y + area.height - insets.bottom - PipSize.height - PIP_MARGIN,
        PipSize.width,
        PipSize.height,
    )
}

private class LastBounds {
    var value: Rectangle? = null
}

private val PipSize = Dimension(420, 236)
private val PipMinimumSize = Dimension(240, 135)
internal const val PIP_TITLE = "Picture-in-Picture"
internal const val PIP_MARGIN = 16
private const val WORKSPACE_POLL_MS = 500L
private const val RETURN_POLL_MS = 100L
private const val PLACE_POLL_MS = 50L
