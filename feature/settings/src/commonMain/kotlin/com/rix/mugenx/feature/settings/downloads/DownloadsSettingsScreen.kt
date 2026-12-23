package com.rix.mugenx.feature.settings.downloads

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rix.mugenx.core.common.formatFileSize
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.ui.component.SettingsConfirmDialog
import com.rix.mugenx.core.ui.component.SettingsGroup
import com.rix.mugenx.core.ui.component.SettingsListItem
import com.rix.mugenx.core.ui.component.SettingsSliderItem
import com.rix.mugenx.core.ui.component.SettingsSwitchItem
import com.rix.mugenx.core.ui.device.LocalIsDesktop
import com.rix.mugenx.core.ui.platform.rememberPickFolderLauncher
import com.rix.mugenx.feature.settings.SettingsResetAction
import com.rix.mugenx.feature.settings.SettingsSubScreen
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import kotlin.math.roundToInt

/**
 * Downloads and storage: how many downloads run together, Wi-Fi only (Android), the folder of the
 * downloads (desktop: on Android Media3 keeps them in its own cache, which cannot move), the
 * automatic downloads of new episodes and deletion of watched ones, the space used by downloads and
 * the streaming cache (Android), which can be cleared after a confirmation.
 */

private const val MaxParallelDownloads = 5

@Composable
fun DownloadsSettingsScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: DownloadsSettingsViewModel = koinViewModel(),
) {
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val space by viewModel.downloadSpace.collectAsStateWithLifecycle()
    val cacheSizeBytes by viewModel.cacheSizeBytes.collectAsStateWithLifecycle()
    val isDesktop = LocalIsDesktop.current
    var confirmClearCache by remember { mutableStateOf(false) }
    val pickFolder = rememberPickFolderLauncher { folder -> folder?.let(viewModel::setDownloadFolder) }

    SettingsSubScreen(
        title = stringResource(Res.string.settings_downloads),
        onBack = onBack,
        modifier = modifier,
        actions = { SettingsResetAction(onReset = viewModel::resetToDefaults) },
    ) {
        SettingsGroup(title = stringResource(Res.string.settings_download_options)) {
            SettingsSliderItem(
                title = stringResource(Res.string.settings_parallel_downloads_title),
                subtitle = if (isDesktop) stringResource(Res.string.settings_applies_after_restart) else null,
                value = preferences.maxParallelDownloads.toFloat(),
                onValueChange = { viewModel.setMaxParallelDownloads(it.roundToInt()) },
                valueRange = 1f..MaxParallelDownloads.toFloat(),
                steps = MaxParallelDownloads - 2,
                valueLabel = { it.roundToInt().toString() },
            )
            if (!isDesktop) {
                SettingsSwitchItem(
                    title = stringResource(Res.string.settings_download_wifi_only),
                    subtitle = stringResource(Res.string.settings_download_wifi_only_summary),
                    checked = preferences.downloadOnlyOnWifi,
                    onCheckedChange = viewModel::setDownloadOnlyOnWifi,
                )
            } else {
                val folder = preferences.downloadFolder
                SettingsListItem(
                    title = stringResource(Res.string.settings_download_folder),
                    subtitle = folder ?: stringResource(Res.string.settings_download_folder_default),
                    onClick = pickFolder,
                    trailing = if (folder != null) {
                        {
                            IconButton(onClick = { viewModel.setDownloadFolder(null) }) {
                                Icon(Icons.Filled.Close, contentDescription = stringResource(Res.string.settings_download_folder_reset))
                            }
                        }
                    } else {
                        null
                    },
                )
            }
        }

        SettingsGroup(title = stringResource(Res.string.settings_automatic)) {
            SettingsSwitchItem(
                title = stringResource(Res.string.settings_auto_download),
                subtitle = stringResource(
                    if (preferences.episodeUpdateCheck) Res.string.settings_auto_download_summary
                    else Res.string.settings_auto_download_needs_check,
                ),
                checked = preferences.autoDownloadNewEpisodes,
                onCheckedChange = viewModel::setAutoDownloadNewEpisodes,
            )
            SettingsSwitchItem(
                title = stringResource(Res.string.settings_delete_watched),
                subtitle = stringResource(Res.string.settings_delete_watched_summary),
                checked = preferences.deleteWatchedDownloads,
                onCheckedChange = viewModel::setDeleteWatchedDownloads,
            )
        }

        SettingsGroup(title = stringResource(Res.string.settings_storage)) {
            SettingsListItem(
                title = stringResource(Res.string.settings_downloads_space),
                subtitle = stringResource(
                    Res.string.settings_downloads_space_value,
                    formatFileSize(space.usedBytes),
                    space.count,
                    formatFileSize(space.freeBytes),
                ),
            )
            if (!isDesktop) {
                SettingsListItem(
                    title = stringResource(Res.string.settings_clear_cache),
                    subtitle = stringResource(Res.string.settings_cache_used, formatFileSize(cacheSizeBytes)),
                    trailing = {
                        FilledTonalButton(onClick = { confirmClearCache = true }, enabled = cacheSizeBytes > 0) {
                            Text(stringResource(Res.string.settings_clear))
                        }
                    },
                )
            }
        }
    }

    if (confirmClearCache) {
        SettingsConfirmDialog(
            title = stringResource(Res.string.settings_clear_cache),
            text = stringResource(Res.string.settings_clear_cache_message),
            confirmLabel = stringResource(Res.string.settings_clear),
            onConfirm = viewModel::clearCache,
            onDismiss = { confirmClearCache = false },
        )
    }
}
