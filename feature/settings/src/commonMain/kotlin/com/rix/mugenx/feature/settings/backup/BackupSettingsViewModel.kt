package com.rix.mugenx.feature.settings.backup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rix.mugenx.core.data.backup.AutoBackupFrequency
import com.rix.mugenx.core.data.backup.AutoBackupManager
import com.rix.mugenx.core.data.backup.AutoBackupSettings
import com.rix.mugenx.core.data.BackupRepository
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.resources.UiText
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface BackupOpResult {
    data object Idle : BackupOpResult
    data class Success(val message: UiText) : BackupOpResult
    data class Error(val message: UiText) : BackupOpResult
}

/**
 * State of the Backup and restore settings: manual backup export and restore through the
 * BackupRepository, automatic backup frequency and folder, and the result of the last manual
 * operation.
 */
class BackupSettingsViewModel(
    private val backupRepository: BackupRepository,
    private val autoBackupManager: AutoBackupManager,
) : ViewModel() {

    private val _opResult = MutableStateFlow<BackupOpResult>(BackupOpResult.Idle)
    val opResult: StateFlow<BackupOpResult> = _opResult.asStateFlow()

    val autoBackup: StateFlow<AutoBackupSettings> = autoBackupManager.settings

    fun export(onContent: (String) -> Unit) {
        viewModelScope.launch {
            runCatching { backupRepository.export() }
                .onSuccess { onContent(it) }
                .onFailure { _opResult.value = BackupOpResult.Error(UiText.from(it, Res.string.settings_backup_failed)) }
        }
    }

    fun onExportWritten(success: Boolean) {
        _opResult.value = if (success) {
            BackupOpResult.Success(UiText.Res(Res.string.settings_backup_saved))
        } else {
            BackupOpResult.Error(UiText.Res(Res.string.settings_backup_failed))
        }
    }

    fun import(content: String) {
        viewModelScope.launch {
            runCatching { backupRepository.import(content) }
                .onSuccess { summary ->
                    _opResult.value = BackupOpResult.Success(
                        if (summary.pluginsFailed.isEmpty()) {
                            UiText.Res(Res.string.settings_restore_done_plugins, summary.pluginsReinstalled)
                        } else {
                            UiText.Res(
                                Res.string.settings_restore_plugins_failed,
                                summary.pluginsReinstalled,
                                summary.pluginsFailed.joinToString(", "),
                            )
                        },
                    )
                }
                .onFailure { _opResult.value = BackupOpResult.Error(UiText.from(it, Res.string.settings_backup_invalid)) }
        }
    }

    fun setAutoBackupFrequency(frequency: AutoBackupFrequency) = autoBackupManager.setFrequency(frequency)

    fun setAutoBackupFolder(folder: String) = autoBackupManager.setFolder(folder)

    fun runAutoBackupNow() {
        if (autoBackup.value.folderUri == null) {
            _opResult.value = BackupOpResult.Error(UiText.Res(Res.string.settings_auto_backup_need_folder))
            return
        }
        autoBackupManager.runNow()
        _opResult.value = BackupOpResult.Success(UiText.Res(Res.string.settings_auto_backup_started))
    }

    fun clearResult() {
        _opResult.value = BackupOpResult.Idle
    }
}
