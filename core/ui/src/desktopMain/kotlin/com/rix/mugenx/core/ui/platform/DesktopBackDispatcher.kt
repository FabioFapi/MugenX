package com.rix.mugenx.core.ui.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState

/**
 * Back handling on desktop: handlers registered by PlatformBackHandler and the desktop window
 * calls [dispatch] for Escape and the mouse back button. The enabled handler with the highest
 * priority wins; among equal priorities the most recently registered one, like Android's
 * OnBackPressedDispatcher. Priorities keep overlays (the player, its panels, full screen) above
 * screens that are composed later, and the shell's back stack below every screen.
 */
object DesktopBackDispatcher {
    private class Handler(var enabled: Boolean, var priority: Int, val onBack: () -> Unit)

    private val handlers = mutableListOf<Handler>()

    fun dispatch(): Boolean {
        val handler = synchronized(handlers) {
            handlers.asReversed().filter { it.enabled }.maxByOrNull { it.priority }
        } ?: return false
        handler.onBack()
        return true
    }

    @Composable
    internal fun Register(enabled: Boolean, priority: Int, onBack: () -> Unit) {
        val currentOnBack = rememberUpdatedState(onBack)
        val handler = remember { Handler(enabled, priority) { currentOnBack.value() } }
        handler.enabled = enabled
        handler.priority = priority
        DisposableEffect(handler) {
            synchronized(handlers) { handlers += handler }
            onDispose { synchronized(handlers) { handlers -= handler } }
        }
    }
}
