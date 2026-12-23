package com.rix.mugenx.core.ui.platform

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The desktop search shortcut (Ctrl+F / Ctrl+K, ⌘ on macOS), wherever the focus is. The window
 * [request]s it; the shell opens the Search tab at its root; the search page puts the cursor in
 * its field and [consume]s the request. A request stays [pending] until a page consumes it, so it
 * works when the page is composed only after the tab switch.
 */
object SearchShortcut {
    private val state = MutableStateFlow(false)

    val pending: StateFlow<Boolean> = state.asStateFlow()

    fun request() {
        state.value = true
    }

    fun consume() {
        state.value = false
    }
}
