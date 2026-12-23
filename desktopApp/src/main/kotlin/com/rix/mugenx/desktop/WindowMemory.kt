package com.rix.mugenx.desktop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.WindowState
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.delay
import java.awt.GraphicsEnvironment
import java.awt.Rectangle
import java.util.prefs.Preferences

/**
 * Remembers the main window between launches: size and position of the normal (floating) window,
 * and whether it was maximized. Full screen is not restored (it is a player choice), the window
 * comes back maximized or floating as it was before. Stored in the Java user preferences (registry
 * on Windows, ~/.java on Linux, plist on macOS), so nothing is written next to the app.
 */
internal object WindowMemory {
    private val prefs: Preferences = Preferences.userRoot().node("com/rix/mugenx/window")

    private val DefaultSize = DpSize(1280.dp, 800.dp)
    private val MinSize = DpSize(480.dp, 360.dp)

    data class Saved(val size: DpSize, val position: WindowPosition, val maximized: Boolean)

    fun load(): Saved {
        val width = prefs.getFloat(KEY_WIDTH, -1f)
        val height = prefs.getFloat(KEY_HEIGHT, -1f)
        val maximized = prefs.getBoolean(KEY_MAXIMIZED, false)
        if (width < MinSize.width.value || height < MinSize.height.value) {
            return Saved(DefaultSize, WindowPosition.PlatformDefault, maximized)
        }
        val size = DpSize(width.dp, height.dp)
        val x = prefs.getFloat(KEY_X, Float.NaN)
        val y = prefs.getFloat(KEY_Y, Float.NaN)
        val position = if (!x.isNaN() && !y.isNaN() && isVisible(x, y, width, height)) {
            WindowPosition(x.dp, y.dp)
        } else {
            WindowPosition.PlatformDefault
        }
        return Saved(size, position, maximized)
    }

    fun save(state: WindowState) {
        when (state.placement) {
            WindowPlacement.Floating -> {
                prefs.putBoolean(KEY_MAXIMIZED, false)
                prefs.putFloat(KEY_WIDTH, state.size.width.value)
                prefs.putFloat(KEY_HEIGHT, state.size.height.value)
                val position = state.position
                if (position.isSpecified) {
                    prefs.putFloat(KEY_X, position.x.value)
                    prefs.putFloat(KEY_Y, position.y.value)
                }
            }
            WindowPlacement.Maximized -> prefs.putBoolean(KEY_MAXIMIZED, true)
            WindowPlacement.Fullscreen -> Unit
        }
    }

    fun flush() {
        runCatching { prefs.flush() }
    }

    private fun isVisible(x: Float, y: Float, width: Float, height: Float): Boolean = runCatching {
        val title = Rectangle(x.toInt(), y.toInt(), width.toInt().coerceAtMost(200), 40)
        GraphicsEnvironment.getLocalGraphicsEnvironment().screenDevices.any { device ->
            device.defaultConfiguration.bounds.intersects(title)
        }
    }.getOrDefault(false)

    private const val KEY_WIDTH = "width"
    private const val KEY_HEIGHT = "height"
    private const val KEY_X = "x"
    private const val KEY_Y = "y"
    private const val KEY_MAXIMIZED = "maximized"
}

@Composable
internal fun RememberWindowBounds(
    state: WindowState,
    paused: () -> Boolean = { false },
) {
    LaunchedEffect(state) {
        snapshotFlow { listOf(state.placement, state.size, state.position) }.collectLatest {
            delay(SAVE_DEBOUNCE_MS)
            if (paused()) return@collectLatest
            WindowMemory.save(state)
        }
    }
}

private const val SAVE_DEBOUNCE_MS = 500L
