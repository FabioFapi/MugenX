package com.rix.mugenx.core.ui.modifier

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import com.rix.mugenx.core.ui.device.LocalIsTv

/**
 * TV only: gives the focus to this element the first time it can take it ([ready], e.g. the
 * button becomes enabled once the content has loaded), so a screen opens with the remote on its
 * main action rather than on whatever sits top left. Happens once per screen: the flag is saved,
 * so coming back to the screen or scrolling the element away and back does not steal the focus
 * again. Place it before the focusable / clickable element it targets. A [requester] of the
 * caller's lets other elements send the focus here (for example `focusProperties { down = … }`).
 */
@Composable
fun Modifier.initialTvFocus(ready: Boolean = true, requester: FocusRequester? = null): Modifier {
    if (!LocalIsTv.current) return this
    val own = remember { FocusRequester() }
    val target = requester ?: own
    var done by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(ready) {
        if (ready && !done) {
            done = true
            withFrameNanos { }
            runCatching { target.requestFocus() }
        }
    }
    return focusRequester(target)
}
