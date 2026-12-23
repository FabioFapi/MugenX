package com.rix.mugenx.core.ui.shortcut

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.rememberUpdatedState
import com.rix.mugenx.core.ui.device.LocalIsDesktop

/**
 * Takes the window's shortcuts to the part of the app they are for: what is on screen registers
 * its own with [ShortcutHandler], and the most recent handler of a shortcut gets it. Used on the
 * UI thread only.
 */
object ShortcutDispatcher {
    private class Handler(val shortcut: AppShortcut, val action: () -> Unit)

    private val handlers = mutableListOf<Handler>()

    fun dispatch(shortcut: AppShortcut): Boolean {
        val handler = handlers.lastOrNull { it.shortcut == shortcut } ?: return false
        handler.action()
        return true
    }

    internal fun register(shortcut: AppShortcut, action: () -> Unit): () -> Unit {
        val handler = Handler(shortcut, action)
        handlers += handler
        return { handlers -= handler }
    }
}

val LocalShortcutsEnabled = compositionLocalOf { true }

@Composable
fun ShortcutHandler(shortcut: AppShortcut, enabled: Boolean = true, action: () -> Unit) {
    val active = enabled && LocalIsDesktop.current && LocalShortcutsEnabled.current
    val currentAction = rememberUpdatedState(action)
    DisposableEffect(shortcut, active) {
        val unregister = if (active) ShortcutDispatcher.register(shortcut) { currentAction.value() } else null
        onDispose { unregister?.invoke() }
    }
}

@Composable
fun <T> SectionShortcuts(sections: List<T>, current: T, onSelect: (T) -> Unit) {
    fun select(step: Int) = onSelect(sections[(sections.indexOf(current) + step).mod(sections.size)])
    ShortcutHandler(AppShortcut.NEXT_SECTION, enabled = sections.isNotEmpty()) { select(1) }
    ShortcutHandler(AppShortcut.PREVIOUS_SECTION, enabled = sections.isNotEmpty()) { select(-1) }
}
