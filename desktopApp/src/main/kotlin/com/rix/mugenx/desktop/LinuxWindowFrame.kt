package com.rix.mugenx.desktop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.rix.mugenx.core.ui.device.WindowFullscreen
import java.awt.Frame
import java.awt.GraphicsDevice
import java.awt.Rectangle
import java.awt.event.ComponentAdapter
import java.awt.event.ComponentEvent
import javax.swing.Timer
import kotlin.math.abs

/**
 * Full screen of the main window on Linux, where it runs on X11 or XWayland.
 *
 * It is the window manager's own (_NET_WM_STATE_FULLSCREEN, which AWT asks for on
 * GraphicsDevice.setFullScreenWindow): it covers the panels of the monitor the window is on, tiled
 * or floating, and leaving it gives back the bounds from before. The state follows the window, so
 * it is also right when the window manager enters or leaves full screen by itself.
 * Moving, maximizing and minimizing belong to the system's frame.
 */
internal class LinuxWindowFrame : WindowFullscreen {
    private var window: Frame? = null

    private var fullscreenState by mutableStateOf(false)
    override val isFullscreen: Boolean get() = fullscreenState
    private var fullscreenDevice: GraphicsDevice? = null

    private var fullscreenApplied = false

    private var fullscreenAskedAt = 0L

    private val settleTimer = Timer(SETTLE_DELAY_MS) { checkBounds() }.apply { isRepeats = false }

    private val boundsListener = object : ComponentAdapter() {
        override fun componentResized(e: ComponentEvent) = settleTimer.restart()
        override fun componentMoved(e: ComponentEvent) = settleTimer.restart()
    }

    fun attach(window: Frame) {
        if (this.window === window) return
        detach()
        this.window = window
        window.addComponentListener(boundsListener)
    }

    fun detach() {
        settleTimer.stop()
        window?.removeComponentListener(boundsListener)
        window = null
    }

    override fun setFullscreen(fullscreen: Boolean) {
        val window = window ?: return
        if (fullscreen == fullscreenState) return
        if (fullscreen) {
            val device = window.graphicsConfiguration.device
            fullscreenDevice = device
            fullscreenApplied = false
            fullscreenAskedAt = System.currentTimeMillis()
            fullscreenState = true
            device.fullScreenWindow = window
        } else {
            fullscreenState = false
            leaveFullscreen(window)
        }
        settleTimer.restart()
    }

    private fun leaveFullscreen(window: Frame) {
        val device = fullscreenDevice ?: window.graphicsConfiguration.device
        fullscreenDevice = null
        if (device.fullScreenWindow !== window) device.fullScreenWindow = window
        device.fullScreenWindow = null
    }

    private fun checkBounds() {
        val window = window ?: return
        val screen = (fullscreenDevice ?: window.graphicsConfiguration.device).defaultConfiguration.bounds
        val coversScreen = window.bounds.near(screen)
        if (fullscreenState) {
            when {
                coversScreen -> fullscreenApplied = true
                fullscreenApplied -> {
                    fullscreenState = false
                    releaseDevice(window)
                }
                System.currentTimeMillis() - fullscreenAskedAt >= FULLSCREEN_TIMEOUT_MS -> {
                    fullscreenState = false
                    releaseDevice(window)
                }
                else -> settleTimer.restart()
            }
            return
        }
        val maximized = window.extendedState and Frame.MAXIMIZED_BOTH == Frame.MAXIMIZED_BOTH
        if (coversScreen && !maximized) {
            fullscreenDevice = null
            fullscreenApplied = true
            fullscreenState = true
        }
    }

    private fun releaseDevice(window: Frame) {
        val device = fullscreenDevice
        fullscreenDevice = null
        if (device?.fullScreenWindow === window) device.fullScreenWindow = null
    }

    private fun Rectangle.near(other: Rectangle): Boolean =
        abs(x - other.x) <= TOLERANCE && abs(y - other.y) <= TOLERANCE &&
            abs(width - other.width) <= TOLERANCE && abs(height - other.height) <= TOLERANCE

    private companion object {
        const val SETTLE_DELAY_MS = 500
        const val TOLERANCE = 8
        const val FULLSCREEN_TIMEOUT_MS = 2_000L
    }
}
