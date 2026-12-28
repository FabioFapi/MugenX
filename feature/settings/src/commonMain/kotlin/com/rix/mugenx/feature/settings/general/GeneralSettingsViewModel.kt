package com.rix.mugenx.feature.settings.general

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rix.mugenx.core.data.AdultContentRepository
import com.rix.mugenx.core.network.AppLocaleOption
import com.rix.mugenx.core.network.AppPreferences
import com.rix.mugenx.core.network.SearchResultsViewOption
import com.rix.mugenx.core.network.SettingsRepository
import com.rix.mugenx.core.network.SettingsSection
import com.rix.mugenx.feature.settings.platform.applyAppLanguage
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * General settings state backed by the SettingsRepository, and the 18+ content switch of the
 * active profile.
 */

class GeneralSettingsViewModel(
    private val settingsRepository: SettingsRepository,
    private val adultContent: AdultContentRepository,
) : ViewModel() {

    val preferences: StateFlow<AppPreferences> = settingsRepository.preferences

    val showAdultContent: StateFlow<Boolean> = adultContent.shown
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    fun setAppLocale(option: AppLocaleOption) {
        settingsRepository.setAppLocale(option)
        applyAppLanguage(option.languageTag)
    }

    fun setSearchSuggestions(enabled: Boolean) = settingsRepository.setSearchSuggestions(enabled)

    fun setSearchShowRecentItems(enabled: Boolean) = settingsRepository.setSearchShowRecentItems(enabled)

    fun setSearchResultsView(option: SearchResultsViewOption) = settingsRepository.setSearchResultsView(option)

    fun setEpisodeUpdateCheck(enabled: Boolean) = settingsRepository.setEpisodeUpdateCheck(enabled)

    fun setCloseToTray(enabled: Boolean) = settingsRepository.setCloseToTray(enabled)

    fun setIncognito(enabled: Boolean) = settingsRepository.setIncognito(enabled)

    fun setShowAdultContent(enabled: Boolean) {
        viewModelScope.launch { adultContent.setShown(enabled) }
    }

    fun resetToDefaults() {
        settingsRepository.resetSection(SettingsSection.GENERAL)
        setShowAdultContent(false)
    }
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
