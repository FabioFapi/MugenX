package com.rix.mugenx.feature.settings.updates

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rix.mugenx.core.data.update.UpdateConfig
import com.rix.mugenx.core.data.update.UpdateState
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.ui.component.SettingsCard
import com.rix.mugenx.core.ui.component.SettingsGroup
import com.rix.mugenx.core.ui.component.SettingsListItem
import com.rix.mugenx.core.ui.component.SettingsSwitchItem
import com.rix.mugenx.core.ui.device.LocalIsTv
import com.rix.mugenx.core.ui.text.asString
import com.rix.mugenx.feature.settings.SettingsSubScreen
import com.rix.mugenx.feature.settings.platform.rememberShareApp
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/**
 * App updates: looks for a newer version among the published ones, shows its notes, downloads and
 * installs it. On Android phones and tablets it also shares the installed app as an APK file; a TV
 * has nothing to share it with.
 */
@Composable
fun UpdatesSettingsScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: UpdatesSettingsViewModel = koinViewModel(),
) {
    val state by viewModel.updateState.collectAsStateWithLifecycle()
    val autoCheck by viewModel.autoCheck.collectAsStateWithLifecycle()
    val shareApp = rememberShareApp(viewModel.updateConfig.currentVersionName)
    UpdatesSettingsContent(
        state = state,
        config = viewModel.updateConfig,
        autoCheck = autoCheck,
        onUpdateClick = viewModel::onUpdateClick,
        onAutoCheckChange = viewModel::setAutoCheck,
        shareApp = shareApp.takeUnless { LocalIsTv.current },
        onBack = onBack,
        modifier = modifier,
    )
}

@Composable
internal fun UpdatesSettingsContent(
    state: UpdateState,
    config: UpdateConfig,
    autoCheck: Boolean,
    onUpdateClick: () -> Unit,
    onAutoCheckChange: (Boolean) -> Unit,
    shareApp: (suspend () -> Boolean)?,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SettingsSubScreen(title = stringResource(Res.string.settings_section_app_updates), onBack = onBack, modifier = modifier) {
        SettingsGroup {
            SettingsListItem(
                title = stringResource(if (state is UpdateState.Available) Res.string.settings_updates_install else Res.string.settings_check_updates),
                subtitle = updateSubtitle(state, config),
                leading = { Icon(Icons.Filled.SystemUpdate, contentDescription = null) },
                onClick = onUpdateClick,
                enabled = state != UpdateState.Disabled,
            )
            if (state is UpdateState.Downloading) {
                SettingsCard {
                    LinearProgressIndicator(progress = { state.progress }, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp))
                }
            }
            if (state != UpdateState.Disabled) {
                SettingsSwitchItem(
                    title = stringResource(Res.string.settings_auto_check_updates),
                    subtitle = stringResource(Res.string.settings_auto_check_updates_summary),
                    checked = autoCheck,
                    onCheckedChange = onAutoCheckChange,
                )
            }
        }

        val notes = state.info?.changelog.orEmpty()
        if (notes.isNotBlank()) {
            SettingsGroup(title = stringResource(Res.string.settings_updates_notes)) {
                SettingsCard { Text(notes, style = MaterialTheme.typography.bodyMedium) }
            }
        }

        if (shareApp != null) ShareAppGroup(shareApp)
    }
}

@Composable
private fun ShareAppGroup(shareApp: suspend () -> Boolean) {
    val scope = rememberCoroutineScope()
    var preparing by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    SettingsGroup(title = stringResource(Res.string.common_share)) {
        SettingsListItem(
            title = stringResource(Res.string.settings_share_apk),
            subtitle = stringResource(
                when {
                    preparing -> Res.string.settings_share_apk_preparing
                    failed -> Res.string.settings_share_apk_failed
                    else -> Res.string.settings_share_apk_summary
                },
            ),
            leading = { Icon(Icons.Filled.Share, contentDescription = null) },
            onClick = {
                if (!preparing) {
                    preparing = true
                    scope.launch {
                        try {
                            failed = !shareApp()
                        } finally {
                            preparing = false
                        }
                    }
                }
            },
        )
    }
}

internal val UpdateState.info get() = when (this) {
    is UpdateState.Available -> info
    is UpdateState.Downloading -> info
    is UpdateState.NeedsConfirmation -> info
    is UpdateState.Installing -> info
    is UpdateState.Error -> info
    else -> null
}

@Composable
internal fun updateSubtitle(state: UpdateState, config: UpdateConfig): String = when (state) {
    UpdateState.Disabled -> if (config.isDebugBuild) {
        stringResource(Res.string.settings_updates_disabled_debug, config.currentVersionName)
    } else {
        stringResource(Res.string.settings_updates_disabled_url, config.currentVersionName)
    }
    UpdateState.Idle -> stringResource(Res.string.settings_updates_installed_version, config.currentVersionName)
    UpdateState.Checking -> stringResource(Res.string.settings_updates_checking)
    UpdateState.UpToDate -> stringResource(Res.string.settings_updates_up_to_date, config.currentVersionName)
    is UpdateState.Available -> stringResource(Res.string.settings_updates_available, state.info.versionName)
    is UpdateState.Downloading -> stringResource(Res.string.settings_updates_downloading, (state.progress * 100).toInt())
    is UpdateState.NeedsConfirmation, is UpdateState.Installing -> stringResource(Res.string.settings_updates_installing)
    is UpdateState.Error -> state.message.asString()
}
