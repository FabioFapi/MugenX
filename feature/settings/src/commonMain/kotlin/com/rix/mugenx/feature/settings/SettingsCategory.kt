package com.rix.mugenx.feature.settings

import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.SettingsBackupRestore
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Tune
import androidx.compose.ui.graphics.vector.ImageVector
import com.rix.mugenx.core.resources.*
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import org.jetbrains.compose.resources.StringResource

/**
 * Settings pages shown in the settings menu, with icon, title and summary. [group] puts pages
 * that belong together in the same card group of the menu: how the app looks and plays, the
 * user's data and sources, the extras, and the technical pages.
 */
@Serializable
enum class SettingsCategory(
    val titleRes: StringResource,
    val subtitleRes: StringResource,
    val icon: ImageVector,
    val group: Int,
) {
    GENERAL(Res.string.settings_general, Res.string.settings_general_summary, Icons.Filled.Tune, 0),
    UI(Res.string.settings_ui, Res.string.settings_ui_summary, Icons.Filled.Palette, 0),
    PLAYER(Res.string.settings_player, Res.string.settings_player_summary, Icons.Filled.PlayCircle, 0),
    DOWNLOADS(Res.string.settings_downloads, Res.string.settings_downloads_summary, Icons.Filled.Download, 0),
    ACCOUNT(Res.string.settings_account, Res.string.settings_account_summary, Icons.Filled.AccountCircle, 1),
    EXTENSIONS(Res.string.settings_extensions, Res.string.settings_extensions_summary, Icons.Filled.Extension, 1),
    BACKUP(Res.string.settings_backup_page, Res.string.settings_backup_page_summary, Icons.Filled.SettingsBackupRestore, 1),
    STATS(Res.string.settings_stats, Res.string.settings_stats_summary, Icons.Filled.BarChart, 2),
    WATCH_PARTY(Res.string.settings_watchparty, Res.string.settings_watchparty_summary, Icons.Filled.Groups, 2),
    SHORTCUTS(Res.string.settings_shortcuts, Res.string.settings_shortcuts_summary, Icons.Filled.Keyboard, 3),
    ADVANCED(Res.string.settings_advanced, Res.string.settings_advanced_summary, Icons.Filled.Build, 3),

    APP_UPDATES(Res.string.settings_section_app_updates, Res.string.settings_app_updates_summary, Icons.Filled.SystemUpdate, 3),

    @SerialName("UPDATES")
    ABOUT(Res.string.settings_about, Res.string.settings_about_summary, Icons.Filled.Info, 3),
    ;

    companion object {
        fun shown(desktop: Boolean): List<SettingsCategory> = entries.filter { desktop || it != SHORTCUTS }
    }
}
