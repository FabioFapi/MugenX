package com.rix.mugenx.core.ui.modifier

import androidx.compose.foundation.focusable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import com.rix.mugenx.core.common.currentTimeMillis
import com.rix.mugenx.core.ui.device.LocalIsTv

/**
 * TV: the remote can move onto a text field without the on-screen keyboard popping up and
 * taking over the screen (a text field opens the keyboard as soon as it gets focus). The field is
 * first a plain focus stop with the focus ring; OK starts editing (focus goes into the field, the
 * keyboard opens); moving away with the D-pad ends it. In a form, the keyboard's Next key
 * ([tvFormKeyboardActions]) goes straight into the next field, keyboard still up. Does nothing off TV.
 *
 * Put it last in the text field's modifier, after any `focusRequester` of the caller (that one
 * then focuses the stop, without the keyboard). Works with text fields that pass their modifier
 * to the inner BasicTextField (OutlinedTextField, TextField, SearchBar input fields).
 */
fun Modifier.tvTextInput(): Modifier = composed {
    if (!LocalIsTv.current) return@composed Modifier
    var editing by remember { mutableStateOf(false) }
    var enterRequested by remember { mutableStateOf(false) }
    val field = remember { FocusRequester() }
    val interactions = remember { MutableInteractionSource() }

    fun startEditing(): Boolean {
        editing = true
        if (!runCatching { field.requestFocus() }.getOrDefault(false)) editing = false
        return editing
    }

    LaunchedEffect(enterRequested) {
        if (enterRequested) {
            enterRequested = false
            startEditing()
        }
    }
    Modifier
        .onKeyEvent { event ->
            val ok = event.key == Key.DirectionCenter || event.key == Key.Enter || event.key == Key.NumPadEnter
            if (editing || !ok || event.type != KeyEventType.KeyUp) return@onKeyEvent false
            startEditing()
            true
        }
        .onFocusChanged { state ->
            if (state.isFocused && !editing && TvTextInputChain.consume()) enterRequested = true
        }
        .indication(interactions, ripple())
        .focusable(enabled = !editing, interactionSource = interactions)
        .onFocusChanged { if (editing && !it.hasFocus) editing = false }
        .focusProperties { canFocus = editing }
        .focusRequester(field)
}

@Composable
fun tvFormKeyboardActions(onDone: (() -> Unit)? = null): KeyboardActions {
    val focusManager = LocalFocusManager.current
    val isTv = LocalIsTv.current
    return KeyboardActions(
        onNext = {
            if (isTv) TvTextInputChain.request()
            focusManager.moveFocus(FocusDirection.Next)
        },
        onDone = onDone?.let { done -> { done() } },
    )
}

internal object TvTextInputChain {
    private const val WINDOW_MS = 1_000L
    private var requestedAt = 0L

    fun request() {
        requestedAt = currentTimeMillis()
    }

    fun consume(): Boolean {
        val pending = requestedAt != 0L && currentTimeMillis() - requestedAt <= WINDOW_MS
        requestedAt = 0L
        return pending
    }
}
