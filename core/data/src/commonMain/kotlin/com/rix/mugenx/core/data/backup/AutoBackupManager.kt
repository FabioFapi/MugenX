package com.rix.mugenx.core.data.backup

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.rix.mugenx.core.common.currentTimeMillis
import com.rix.mugenx.core.common.ioDispatcher
import com.rix.mugenx.core.data.BackgroundJob
import com.rix.mugenx.core.data.BackgroundScheduler
import com.rix.mugenx.core.data.BackupRepository
import com.rix.mugenx.core.data.JobConstraints
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.rix.mugenx.core.common.formatFileTimestamp
import okio.IOException

/**
 * Automatic backup: the user picks a frequency (off, daily, weekly) and a folder (on Android a
 * Storage Access Framework tree uri with a persisted permission, on desktop a directory path). A
 * unique periodic background job writes a timestamped JSON backup into the folder and keeps only
 * the newest MAX_AUTO_BACKUPS files. The choices and the outcome of the last run live in a
 * dedicated DataStore, separate from the app settings: they are device-specific and are not
 * part of the backup itself.
 */

enum class AutoBackupFrequency(val days: Long) { OFF(0), DAILY(1), WEEKLY(7) }

data class AutoBackupSettings(
    val frequency: AutoBackupFrequency = AutoBackupFrequency.OFF,
    val folderUri: String? = null,
    val lastBackupAtEpochMillis: Long? = null,
    val lastError: String? = null,
)

data class BackupFolderEntry(val id: String, val name: String)

interface BackupFolderAccess {
    fun takePermission(folder: String)

    fun releasePermission(folder: String)

    fun write(folder: String, name: String, content: ByteArray)

    fun list(folder: String): List<BackupFolderEntry>

    fun delete(folder: String, entry: BackupFolderEntry)
}

private object AutoBackupKeys {
    val FREQUENCY = stringPreferencesKey("frequency")
    val FOLDER_URI = stringPreferencesKey("folder_uri")
    val LAST_BACKUP_AT = longPreferencesKey("last_backup_at")
    val LAST_ERROR = stringPreferencesKey("last_error")
}

const val AUTO_BACKUP_FILE_PREFIX = "mugenx-auto-"

const val LEGACY_AUTO_BACKUP_FILE_PREFIX = "composestream-auto-"
const val AUTO_BACKUP_STORE_NAME = "auto_backup"
private const val MAX_AUTO_BACKUPS = 10

class AutoBackupManager(
    private val store: DataStore<Preferences>,
    private val backupRepository: BackupRepository,
    private val folders: BackupFolderAccess,
    private val scheduler: BackgroundScheduler,
) {
    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)

    val settings: StateFlow<AutoBackupSettings> = store.data
        .map { it.toSettings() }
        .stateIn(scope, SharingStarted.Eagerly, AutoBackupSettings())

    fun setFrequency(frequency: AutoBackupFrequency) {
        scope.launch {
            store.edit { it[AutoBackupKeys.FREQUENCY] = frequency.name }
            reschedule()
        }
    }

    fun setFolder(folder: String) {
        runCatching { folders.takePermission(folder) }
        scope.launch {
            val previous = store.data.first()[AutoBackupKeys.FOLDER_URI]
            if (previous != null && previous != folder) {
                runCatching { folders.releasePermission(previous) }
            }
            store.edit {
                it[AutoBackupKeys.FOLDER_URI] = folder
                it.remove(AutoBackupKeys.LAST_ERROR)
            }
            reschedule()
        }
    }

    fun runNow() {
        scheduler.runOnce(BackgroundJob.AUTO_BACKUP, JobConstraints())
    }

    suspend fun reschedule() {
        val current = store.data.first().toSettings()
        if (current.frequency == AutoBackupFrequency.OFF || current.folderUri == null) {
            scheduler.cancel(BackgroundJob.AUTO_BACKUP)
            return
        }
        scheduler.schedulePeriodic(
            BackgroundJob.AUTO_BACKUP,
            current.frequency.days * 24,
            JobConstraints(requiresBatteryNotLow = true),
            replace = true,
        )
    }

    suspend fun performBackup(): Result<String> = withContext(ioDispatcher) {
        val result = runCatching {
            val folder = store.data.first()[AutoBackupKeys.FOLDER_URI] ?: throw IOException("no folder")
            val content = backupRepository.export()
            val name = AUTO_BACKUP_FILE_PREFIX + formatFileTimestamp(currentTimeMillis()) + ".json"
            folders.write(folder, name, content.encodeToByteArray())
            pruneOldBackups(folder)
            name
        }
        store.edit { prefs ->
            result.onSuccess {
                prefs[AutoBackupKeys.LAST_BACKUP_AT] = currentTimeMillis()
                prefs.remove(AutoBackupKeys.LAST_ERROR)
            }.onFailure {
                prefs[AutoBackupKeys.LAST_ERROR] = it.message?.takeIf { m -> m.isNotBlank() } ?: it::class.simpleName.orEmpty()
            }
        }
        result
    }

    private fun pruneOldBackups(folder: String) {
        folders.list(folder)
            .filter { (it.name.startsWith(AUTO_BACKUP_FILE_PREFIX) || it.name.startsWith(LEGACY_AUTO_BACKUP_FILE_PREFIX)) && it.name.endsWith(".json") }
            .sortedByDescending { it.name.substringAfter("-auto-") }
            .drop(MAX_AUTO_BACKUPS)
            .forEach { runCatching { folders.delete(folder, it) } }
    }

    private fun Preferences.toSettings() = AutoBackupSettings(
        frequency = this[AutoBackupKeys.FREQUENCY]
            ?.let { runCatching { AutoBackupFrequency.valueOf(it) }.getOrNull() }
            ?: AutoBackupFrequency.OFF,
        folderUri = this[AutoBackupKeys.FOLDER_URI],
        lastBackupAtEpochMillis = this[AutoBackupKeys.LAST_BACKUP_AT],
        lastError = this[AutoBackupKeys.LAST_ERROR],
    )
}
