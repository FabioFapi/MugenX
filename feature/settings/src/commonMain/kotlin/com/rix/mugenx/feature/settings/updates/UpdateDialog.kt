package com.rix.mugenx.feature.settings.updates

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rix.mugenx.core.data.update.UpdateConfig
import com.rix.mugenx.core.data.update.UpdateManager
import com.rix.mugenx.core.data.update.UpdateState
import com.rix.mugenx.core.player.PlayerController
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.ui.modifier.initialTvFocus
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

/**
 * Dialog offering the new version found when the app starts: its notes, "Update" and "Later". While
 * the package is downloaded it shows the progress and can be hidden, the download goes on; an error
 * can be retried. It waits while the full-screen player is open, and Later puts it off to the next
 * start: until then the version stays in the settings.
 */
@Composable
fun UpdateDialogHost() {
    val updateManager = koinInject<UpdateManager>()
    val playerController = koinInject<PlayerController>()
    val visible by updateManager.promptVisible.collectAsStateWithLifecycle()
    val state by updateManager.state.collectAsStateWithLifecycle()
    val playerExpanded by playerController.isExpanded.collectAsStateWithLifecycle()
    if (!visible || playerExpanded) return
    UpdateDialog(
        state = state,
        config = updateManager.config,
        onUpdate = { state.info?.let(updateManager::downloadAndInstall) },
        onDismiss = updateManager::dismissPrompt,
    )
}

@Composable
internal fun UpdateDialog(
    state: UpdateState,
    config: UpdateConfig,
    onUpdate: () -> Unit,
    onDismiss: () -> Unit,
) {
    val info = state.info ?: return
    val waiting = state is UpdateState.Available
    val canStart = waiting || state is UpdateState.Error
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Filled.SystemUpdate, contentDescription = null) },
        title = { Text(stringResource(Res.string.settings_app_updates_available, info.versionName)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (info.changelog.isNotBlank()) {
                    Text(stringResource(Res.string.settings_updates_notes), style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = info.changelog.trim(),
                        modifier = Modifier.heightIn(max = 240.dp).verticalScroll(rememberScrollState()),
                    )
                }
                if (waiting) {
                    Text(stringResource(Res.string.settings_updates_installed_version, config.currentVersionName))
                } else {
                    Text(
                        text = updateSubtitle(state, config),
                        color = if (state is UpdateState.Error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                    )
                }
                if (state is UpdateState.Downloading) {
                    LinearProgressIndicator(progress = { state.progress }, modifier = Modifier.fillMaxWidth())
                }
            }
        },
        confirmButton = {
            if (canStart) {
                TextButton(onClick = onUpdate, modifier = Modifier.initialTvFocus()) {
                    Text(stringResource(if (waiting) Res.string.update_dialog_update else Res.string.common_retry))
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(if (canStart) Res.string.update_dialog_later else Res.string.update_dialog_hide))
            }
        },
    )
}
