package com.rix.mugenx.desktop

import com.rix.mugenx.core.common.AppLog
import com.sun.jna.Library
import com.sun.jna.Native
import java.awt.Window
import java.io.File
import javax.swing.JFrame

/**
 * Keeps the wait for the vertical sync from freezing the app under XWayland. The app's own Wayland
 * windows are drawn off screen and never wait.
 *
 * The windows run on XWayland and are drawn together, on the event thread, with one wait for all.
 * Compositors send no frames to a window on a hidden workspace, so that wait lasts about a second:
 * with the main window hidden, picture-in-picture went down to one frame per second and no longer
 * answered to the pointer. Turning vsync off in Skiko would also remove its limit to the refresh
 * rate of the screen, so it depends on the driver:
 *  - Mesa (Intel, AMD) is told not to wait ([disableDriverVsyncOnWayland]): it reads vblank_mode
 *    when the first window is drawn, which must come later. A value set by the user is kept.
 *    Tearing is not a risk, since the compositor syncs what it shows.
 *  - NVIDIA has no such setting (it ignores __GL_SYNC_TO_VBLANK here): the main window is not drawn
 *    while picture-in-picture replaces it ([hiddenWindowsBlockDrawing], [pauseDrawing]).
 */
internal fun disableDriverVsyncOnWayland() {
    if (!isXWayland()) return
    setNativeEnvironment("vblank_mode", "0")
}

internal fun setNativeEnvironment(name: String, value: String) {
    runCatching {
        Native.load("c", CEnvironment::class.java).setenv(name, value, 0)
    }.onFailure { AppLog.w("LinuxVsync", "$name not set", it) }
}

internal val hiddenWindowsBlockDrawing: Boolean by lazy {
    isXWayland() && runCatching {
        File("/proc/self/maps").useLines { lines -> lines.any { "libGLX_nvidia" in it } }
    }.getOrDefault(false)
}

internal fun pauseDrawing(window: Window): () -> Unit {
    val content = (window as? JFrame)?.contentPane ?: return {}
    val focused = window.mostRecentFocusOwner
    content.isVisible = false
    return {
        content.isVisible = true
        focused?.requestFocusInWindow()
    }
}

private fun isXWayland(): Boolean = isLinuxDesktop() && !LinuxToolkit.isWayland &&
    (!System.getenv("WAYLAND_DISPLAY").isNullOrEmpty() || System.getenv("XDG_SESSION_TYPE") == "wayland")

private interface CEnvironment : Library {
    fun setenv(name: String, value: String, overwrite: Int): Int
}
