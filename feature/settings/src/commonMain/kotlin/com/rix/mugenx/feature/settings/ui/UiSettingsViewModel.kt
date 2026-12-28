package com.rix.mugenx.feature.settings.ui

import androidx.lifecycle.ViewModel
import com.rix.mugenx.core.network.AnimeRatingOption
import com.rix.mugenx.core.network.AppPreferences
import com.rix.mugenx.core.network.ContentLayoutOption
import com.rix.mugenx.core.network.DarkModeOption
import com.rix.mugenx.core.network.PosterSizeOption
import com.rix.mugenx.core.network.PrimaryColorOption
import com.rix.mugenx.core.network.SettingsRepository
import com.rix.mugenx.core.network.SettingsSection
import kotlinx.coroutines.flow.StateFlow

/**
 * Appearance settings state. Choosing a seed color turns off dynamic color from the
 * wallpaper.
 */

class UiSettingsViewModel(
    private val settingsRepository: SettingsRepository,
) : ViewModel() {

    val preferences: StateFlow<AppPreferences> = settingsRepository.preferences

    fun setDynamicColor(enabled: Boolean) = settingsRepository.setDynamicColor(enabled)
    fun setDarkMode(option: DarkModeOption) = settingsRepository.setDarkMode(option)
    fun setPureBlack(enabled: Boolean) = settingsRepository.setPureBlack(enabled)
    fun setExpressiveAvatars(enabled: Boolean) = settingsRepository.setExpressiveAvatars(enabled)
    fun setAnimeRating(option: AnimeRatingOption) = settingsRepository.setAnimeRating(option)
    fun setContentLayout(option: ContentLayoutOption) = settingsRepository.setContentLayout(option)
    fun setConfirmExit(enabled: Boolean) = settingsRepository.setConfirmExit(enabled)
    fun setPosterSize(option: PosterSizeOption) = settingsRepository.setPosterSize(option)
    fun setPrimaryColor(option: PrimaryColorOption) {
        settingsRepository.setPrimaryColor(option)
        settingsRepository.setDynamicColor(false)
    }

    fun resetToDefaults() = settingsRepository.resetSection(SettingsSection.APPEARANCE)

    fun setCustomPrimaryColor(argb: Long) {
        settingsRepository.setCustomPrimaryColor(argb)
        settingsRepository.setDynamicColor(false)
    }
}
