package com.rix.mugenx.feature.settings

import com.rix.mugenx.feature.settings.advanced.AdvancedSettingsViewModel
import com.rix.mugenx.feature.settings.backup.BackupSettingsViewModel
import com.rix.mugenx.feature.settings.downloads.DownloadsSettingsViewModel
import com.rix.mugenx.feature.settings.account.CloudSyncViewModel
import com.rix.mugenx.feature.settings.account.TvConnectViewModel
import com.rix.mugenx.feature.settings.account.TvLinkRequests

import com.rix.mugenx.feature.settings.account.AccountSettingsViewModel
import com.rix.mugenx.feature.settings.extensions.ExtensionsViewModel
import com.rix.mugenx.feature.settings.extensions.RepositoryLinkRequests
import com.rix.mugenx.feature.settings.general.GeneralSettingsViewModel
import com.rix.mugenx.feature.settings.player.PlayerSettingsViewModel
import com.rix.mugenx.feature.settings.providers.ProvidersSettingsViewModel
import com.rix.mugenx.feature.settings.stats.StatsSettingsViewModel
import com.rix.mugenx.feature.settings.ui.UiSettingsViewModel
import com.rix.mugenx.feature.settings.updates.UpdatesSettingsViewModel
import com.rix.mugenx.feature.settings.importer.ImportViewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

/**
 * Koin module of the settings feature, including the pending repository link requests.
 */

val settingsFeatureModule = module {
    viewModelOf(::AccountSettingsViewModel)
    viewModelOf(::AdvancedSettingsViewModel)
    viewModelOf(::BackupSettingsViewModel)
    viewModelOf(::CloudSyncViewModel)
    viewModelOf(::ExtensionsViewModel)
    viewModelOf(::GeneralSettingsViewModel)
    viewModelOf(::DownloadsSettingsViewModel)
    viewModelOf(::ImportViewModel)
    viewModelOf(::PlayerSettingsViewModel)
    viewModelOf(::ProvidersSettingsViewModel)
    viewModelOf(::StatsSettingsViewModel)
    viewModelOf(::UiSettingsViewModel)
    viewModelOf(::UpdatesSettingsViewModel)
    viewModelOf(::TvConnectViewModel)
    single { RepositoryLinkRequests() }
    single { TvLinkRequests() }
}
