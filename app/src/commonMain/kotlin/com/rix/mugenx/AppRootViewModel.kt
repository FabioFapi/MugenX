package com.rix.mugenx

import androidx.lifecycle.ViewModel
import com.rix.mugenx.core.network.AppPreferences
import com.rix.mugenx.core.network.SettingsRepository
import kotlinx.coroutines.flow.StateFlow

/**
 * Activity-level ViewModel exposing the app preferences (theme, locale)
 * that the root composable needs before any screen is shown.
 */

class AppRootViewModel(
    settingsRepository: SettingsRepository,
) : ViewModel() {
    val preferences: StateFlow<AppPreferences> = settingsRepository.preferences
}
