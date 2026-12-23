package com.rix.mugenx.core.ui.modifier

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import kotlinx.coroutines.delay

/**
 * TV: remembers which element had the remote's focus, so coming back from a title or from the
 * player puts the focus on the card that was opened instead of the first element of the screen.
 * Elements take part with [rememberTvFocus]; the navigation shell calls [pushScreen] when it
 * opens a screen and [popScreen] when it goes back.
 */
class TvFocusMemory {
    private var last: String? = null
    private val stack = ArrayDeque<String?>()

    var pending by mutableStateOf<String?>(null)
        private set

    fun onFocused(key: String) {
        last = key
        if (pending != key) pending = null
    }

    fun pushScreen() = stack.addLast(last)

    fun popScreen() {
        pending = stack.removeLastOrNull()
    }

    fun restoreLast() {
        pending = last
    }

    fun request(key: String) {
        pending = key
    }

    fun consume(key: String) {
        if (pending == key) pending = null
    }
}

val LocalTvFocusMemory = staticCompositionLocalOf<TvFocusMemory?> { null }

@Composable
fun Modifier.rememberTvFocus(key: String): Modifier {
    val memory = LocalTvFocusMemory.current ?: return this
    val requester = remember { FocusRequester() }
    var focused by remember { mutableStateOf(false) }
    val restore = memory.pending == key
    LaunchedEffect(restore) {
        if (!restore) return@LaunchedEffect
        repeat(RestoreAttempts) {
            withFrameNanos { }
            runCatching { requester.requestFocus() }
            if (focused) {
                memory.consume(key)
                return@LaunchedEffect
            }
            delay(RestoreRetryMs)
        }
        memory.consume(key)
    }
    return focusRequester(requester).onFocusChanged {
        focused = it.hasFocus
        if (it.hasFocus) memory.onFocused(key)
    }
}

private const val RestoreAttempts = 12
private const val RestoreRetryMs = 50L
