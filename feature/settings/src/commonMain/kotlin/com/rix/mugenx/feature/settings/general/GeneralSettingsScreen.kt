package com.rix.mugenx.feature.settings.general

import com.rix.mugenx.core.ui.device.LocalIsDesktop
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rix.mugenx.core.network.AppLocaleOption
import com.rix.mugenx.core.network.SearchResultsViewOption
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.ui.component.SettingsChoiceItem
import com.rix.mugenx.core.ui.component.SettingsGroup
import com.rix.mugenx.core.ui.component.SettingsSegmentedItem
import com.rix.mugenx.core.ui.component.SettingsSwitchItem
import com.rix.mugenx.feature.settings.SettingsResetAction
import com.rix.mugenx.feature.settings.SettingsSubScreen
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/**
 * General settings: app language, staying open in the background (computers), search options (suggestions, recent items, results view), the
 * library (periodic check for new episodes), incognito mode and 18+ content. The header action puts them back
 * to their defaults (the language stays).
 */

@Composable
internal fun AppLocaleOption.label(): String = stringResource(
    when (this) {
        AppLocaleOption.SYSTEM -> Res.string.settings_locale_system
        AppLocaleOption.ITALIAN -> Res.string.settings_locale_italian
        AppLocaleOption.ENGLISH -> Res.string.settings_locale_english
        AppLocaleOption.GERMAN -> Res.string.settings_locale_german
        AppLocaleOption.SPANISH -> Res.string.settings_locale_spanish
        AppLocaleOption.FRENCH -> Res.string.settings_locale_french
    },
)

@Composable
fun GeneralSettingsScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: GeneralSettingsViewModel = koinViewModel(),
) {
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val showAdultContent by viewModel.showAdultContent.collectAsStateWithLifecycle()

    SettingsSubScreen(
        title = stringResource(Res.string.settings_general),
        onBack = onBack,
        modifier = modifier,
        actions = { SettingsResetAction(onReset = viewModel::resetToDefaults) },
    ) {
        SettingsGroup {
            SettingsChoiceItem(
                title = stringResource(Res.string.settings_app_language),
                options = AppLocaleOption.entries,
                selected = preferences.appLocale,
                optionLabel = { it.label() },
                onSelect = viewModel::setAppLocale,
            )
            if (LocalIsDesktop.current) {
                SettingsSwitchItem(
                    title = stringResource(Res.string.settings_close_to_tray),
                    subtitle = stringResource(Res.string.settings_close_to_tray_summary),
                    checked = preferences.closeToTray,
                    onCheckedChange = viewModel::setCloseToTray,
                )
            }
        }

        SettingsGroup(title = stringResource(Res.string.settings_search)) {
            SettingsSwitchItem(
                title = stringResource(Res.string.settings_search_suggestions),
                subtitle = stringResource(Res.string.settings_search_suggestions_summary),
                checked = preferences.searchSuggestions,
                onCheckedChange = viewModel::setSearchSuggestions,
            )
            SettingsSwitchItem(
                title = stringResource(Res.string.settings_search_recent_items),
                subtitle = stringResource(Res.string.settings_search_recent_items_summary),
                checked = preferences.searchShowRecentItems,
                onCheckedChange = viewModel::setSearchShowRecentItems,
            )
            SettingsSegmentedItem(
                title = stringResource(Res.string.search_filter_view),
                options = SearchResultsViewOption.entries,
                selected = preferences.searchResultsView,
                optionLabel = {
                    stringResource(
                        when (it) {
                            SearchResultsViewOption.BY_PROVIDER -> Res.string.search_view_by_provider
                            SearchResultsViewOption.GRID -> Res.string.search_view_grid
                        },
                    )
                },
                onSelect = viewModel::setSearchResultsView,
            )
        }

        SettingsGroup(title = stringResource(Res.string.nav_library)) {
            SettingsSwitchItem(
                title = stringResource(Res.string.updates_auto_check),
                subtitle = stringResource(Res.string.updates_auto_check_summary),
                checked = preferences.episodeUpdateCheck,
                onCheckedChange = viewModel::setEpisodeUpdateCheck,
            )
        }

        SettingsGroup(title = stringResource(Res.string.settings_privacy)) {
            SettingsSwitchItem(
                title = stringResource(Res.string.history_incognito),
                subtitle = stringResource(
                    if (preferences.incognito) Res.string.history_incognito_active else Res.string.history_incognito_summary,
                ),
                checked = preferences.incognito,
                onCheckedChange = viewModel::setIncognito,
            )
            SettingsSwitchItem(
                title = stringResource(Res.string.settings_adult_content),
                subtitle = stringResource(Res.string.settings_adult_content_summary),
                checked = showAdultContent,
                onCheckedChange = viewModel::setShowAdultContent,
            )
        }
    }
}
