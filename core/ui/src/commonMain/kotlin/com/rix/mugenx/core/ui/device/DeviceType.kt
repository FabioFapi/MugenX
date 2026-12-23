package com.rix.mugenx.core.ui.device

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * True when the app runs on a television (Android TV / Google TV): the UI is driven by a D-pad
 * remote, so touch-only gestures are turned off and layouts favour the 10-foot experience.
 * Provided once by the Android activity; always false on desktop.
 */
val LocalIsTv = staticCompositionLocalOf { false }

val LocalIsDesktop = staticCompositionLocalOf { false }

val LocalFocusVisible = compositionLocalOf { true }

interface WindowFullscreen {
    val isFullscreen: Boolean
    fun setFullscreen(fullscreen: Boolean)
    fun toggle() = setFullscreen(!isFullscreen)
}

val LocalWindowFullscreen = staticCompositionLocalOf<WindowFullscreen?> { null }
