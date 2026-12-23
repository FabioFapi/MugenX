package com.rix.mugenx.feature.settings.backup

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rix.mugenx.core.common.formatDateTime
import com.rix.mugenx.core.data.backup.AutoBackupFrequency
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.ui.component.SettingsChoiceItem
import com.rix.mugenx.core.ui.component.SettingsGroup
import com.rix.mugenx.core.ui.component.SettingsListItem
import com.rix.mugenx.core.ui.platform.rememberOpenFileLauncher
import com.rix.mugenx.core.ui.platform.rememberPickFolderLauncher
import com.rix.mugenx.core.ui.platform.rememberSaveFileLauncher
import com.rix.mugenx.core.ui.text.asString
import com.rix.mugenx.feature.settings.SettingsSubScreen
import com.rix.mugenx.feature.settings.importer.ImportRoute
import com.rix.mugenx.feature.settings.platform.backupFolderLabel
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

private const val ImportFromOtherAppsEnabled = false

/**
 * Backup and restore: manual backup to a file and restore from one, import from other apps, and
 * the automatic backup (frequency, destination folder chosen through the Storage Access Framework
 * on Android, run now with the outcome of the last one).
 */

@Composable
fun BackupSettingsScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: BackupSettingsViewModel = koinViewModel(),
) {
    val opResult by viewModel.opResult.collectAsStateWithLifecycle()
    val autoBackup by viewModel.autoBackup.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var pendingBackupContent by remember { mutableStateOf<String?>(null) }
    var showImport by remember { mutableStateOf(false) }

    val createBackupLauncher = rememberSaveFileLauncher("application/json") { target ->
        val content = pendingBackupContent
        pendingBackupContent = null
        if (target != null && content != null) {
            scope.launch {
                val written = runCatching { target.writeBytes(content.encodeToByteArray()) }.isSuccess
                viewModel.onExportWritten(written)
            }
        }
    }
    val openBackupLauncher = rememberOpenFileLauncher(
        listOf("application/json", "application/octet-stream", "text/plain"),
        listOf("json"),
    ) { file ->
        if (file != null) {
            scope.launch {
                runCatching { file.readBytes().decodeToString() }.getOrNull()?.let(viewModel::import)
            }
        }
    }
    val folderLauncher = rememberPickFolderLauncher { folder ->
        if (folder != null) viewModel.setAutoBackupFolder(folder)
    }

    SettingsSubScreen(title = stringResource(Res.string.settings_backup_page), onBack = onBack, modifier = modifier) {
        SettingsGroup(title = stringResource(Res.string.settings_section_manual_backup)) {
            SettingsListItem(
                title = stringResource(Res.string.settings_backup),
                subtitle = stringResource(Res.string.settings_backup_full_summary),
                onClick = {
                    viewModel.export { content ->
                        pendingBackupContent = content
                        createBackupLauncher("mugenx-backup.json")
                    }
                },
            )
            SettingsListItem(
                title = stringResource(Res.string.settings_restore),
                subtitle = stringResource(Res.string.settings_restore_full_summary),
                onClick = openBackupLauncher,
            )
            if (ImportFromOtherAppsEnabled) {
                SettingsListItem(
                    title = stringResource(Res.string.import_title),
                    subtitle = stringResource(Res.string.import_summary),
                    onClick = { showImport = true },
                )
            }
        }

        SettingsGroup(
            title = stringResource(Res.string.settings_section_auto_backup),
            footer = when {
                autoBackup.lastError != null ->
                    stringResource(Res.string.settings_auto_backup_last_error, autoBackup.lastError.orEmpty())
                autoBackup.lastBackupAtEpochMillis != null -> stringResource(
                    Res.string.settings_auto_backup_last,
                    formatDateTime(autoBackup.lastBackupAtEpochMillis ?: 0L),
                )
                else -> stringResource(Res.string.settings_auto_backup_never)
            },
        ) {
            SettingsChoiceItem(
                title = stringResource(Res.string.settings_auto_backup_frequency),
                options = AutoBackupFrequency.entries,
                selected = autoBackup.frequency,
                optionLabel = { stringResource(it.labelRes()) },
                onSelect = viewModel::setAutoBackupFrequency,
            )
            SettingsListItem(
                title = stringResource(Res.string.settings_auto_backup_folder),
                subtitle = autoBackup.folderUri?.let(::backupFolderLabel)
                    ?: stringResource(Res.string.settings_auto_backup_folder_none),
                onClick = folderLauncher,
            )
            SettingsListItem(
                title = stringResource(Res.string.settings_auto_backup_run_now),
                onClick = viewModel::runAutoBackupNow,
                enabled = autoBackup.folderUri != null,
            )
        }
    }

    if (showImport) ImportRoute(onDismiss = { showImport = false })

    when (val result = opResult) {
        is BackupOpResult.Success -> AlertDialog(
            onDismissRequest = viewModel::clearResult,
            title = { Text(stringResource(Res.string.settings_backup)) },
            text = { Text(result.message.asString()) },
            confirmButton = { TextButton(onClick = viewModel::clearResult) { Text(stringResource(Res.string.common_ok)) } },
        )
        is BackupOpResult.Error -> AlertDialog(
            onDismissRequest = viewModel::clearResult,
            title = { Text(stringResource(Res.string.common_error)) },
            text = { Text(result.message.asString()) },
            confirmButton = { TextButton(onClick = viewModel::clearResult) { Text(stringResource(Res.string.common_ok)) } },
        )
        BackupOpResult.Idle -> Unit
    }
}

private fun AutoBackupFrequency.labelRes(): StringResource = when (this) {
    AutoBackupFrequency.OFF -> Res.string.auto_backup_off
    AutoBackupFrequency.DAILY -> Res.string.auto_backup_daily
    AutoBackupFrequency.WEEKLY -> Res.string.auto_backup_weekly
}
