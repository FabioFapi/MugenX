package com.rix.mugenx.core.ui.platform

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.ViewModelStoreOwner

/**
 * The app-wide ViewModelStoreOwner (the Activity on Android, the window on desktop), for
 * ViewModels shared across navigation entries such as the player's. Provided at the app root,
 * before Navigation 3 gives each entry its own store.
 */
val LocalAppViewModelStoreOwner = staticCompositionLocalOf<ViewModelStoreOwner> {
    error("LocalAppViewModelStoreOwner not provided")
}

val LocalOpenProfiles = staticCompositionLocalOf<() -> Unit> { {} }
