package com.rix.mugenx.feature.settings.general

import androidx.lifecycle.ViewModel
import com.rix.mugenx.core.network.AppLocaleOption
import com.rix.mugenx.core.network.AppPreferences
import com.rix.mugenx.core.network.SearchResultsViewOption
import com.rix.mugenx.core.network.SettingsRepository
import com.rix.mugenx.core.network.SettingsSection
import com.rix.mugenx.feature.settings.platform.applyAppLanguage
import kotlinx.coroutines.flow.StateFlow

/**
 * General settings state backed by the SettingsRepository.
 */

class GeneralSettingsViewModel(
    private val settingsRepository: SettingsRepository,
) : ViewModel() {

    val preferences: StateFlow<AppPreferences> = settingsRepository.preferences

    fun setAppLocale(option: AppLocaleOption) {
        settingsRepository.setAppLocale(option)
        applyAppLanguage(option.languageTag)
    }

    fun setSearchSuggestions(enabled: Boolean) = settingsRepository.setSearchSuggestions(enabled)

    fun setSearchShowRecentItems(enabled: Boolean) = settingsRepository.setSearchShowRecentItems(enabled)

    fun setSearchResultsView(option: SearchResultsViewOption) = settingsRepository.setSearchResultsView(option)

    fun setEpisodeUpdateCheck(enabled: Boolean) = settingsRepository.setEpisodeUpdateCheck(enabled)

    fun setIncognito(enabled: Boolean) = settingsRepository.setIncognito(enabled)

    fun resetToDefaults() = settingsRepository.resetSection(SettingsSection.GENERAL)
}

val AppLocaleOption.languageTag: String?
    get() = when (this) {
        AppLocaleOption.SYSTEM -> null
        AppLocaleOption.ITALIAN -> "it"
        AppLocaleOption.ENGLISH -> "en"
        AppLocaleOption.GERMAN -> "de"
        AppLocaleOption.SPANISH -> "es"
        AppLocaleOption.FRENCH -> "fr"
    }
