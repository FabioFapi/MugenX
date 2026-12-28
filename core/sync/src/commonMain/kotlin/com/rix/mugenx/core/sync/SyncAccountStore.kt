package com.rix.mugenx.core.sync

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.rix.mugenx.core.common.AppPaths
import com.rix.mugenx.core.common.ioDispatcher
import com.rix.mugenx.core.common.sha256Hex
import com.rix.mugenx.core.common.systemFileSystem
import kotlin.random.Random
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import okio.Path
import okio.buffer
import okio.use

/**
 * The cloud accounts saved on this device and which one is active, in a DataStore of their own
 * (device-specific, never part of backups or of the sync itself). Each account keeps its session
 * tokens or, for a WebDAV server, its password; without them the user must sign in again. The
 * per-account sync state (what was last exchanged) and, for WebDAV and Google Drive, the merged records of all the
 * devices live in JSON files under AppPaths.files/sync.
 */

const val SYNC_STORE_NAME = "cloud_sync"

private const val GOOGLE_DRIVE_URL = "https://drive.google.com"

@Serializable
data class SyncAccount(
    val project: SupabaseProject? = null,
    val userId: String,
    val email: String,
    val session: SupabaseSession? = null,
    val lastSyncAtEpochMillis: Long? = null,
    val lastError: String? = null,
    val webDav: WebDavServer? = null,
    val googleDrive: GoogleDriveLogin? = null,
) {
    val address: String get() = project?.url ?: webDav?.url ?: GOOGLE_DRIVE_URL
    val id: String get() = accountId(address, userId)
    val needsSignIn: Boolean
        get() = when {
            webDav != null -> webDav.password == null
            googleDrive != null -> googleDrive.refreshToken == null
            else -> session == null
        }

    fun signedOut(): SyncAccount =
        copy(session = null, webDav = webDav?.copy(password = null), googleDrive = googleDrive?.let { GoogleDriveLogin() })
}

fun accountId(projectUrl: String, userId: String) = "$projectUrl#$userId"

class SyncAccountStore(
    private val store: DataStore<Preferences>,
    private val paths: AppPaths,
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val accountsSerializer = ListSerializer(SyncAccount.serializer())

    val accounts: Flow<List<SyncAccount>> = store.data.map { prefs ->
        prefs[ACCOUNTS]?.let { runCatching { json.decodeFromString(accountsSerializer, it) }.getOrNull() }.orEmpty()
    }

    val activeAccountId: Flow<String?> = store.data.map { it[ACTIVE] }

    val lastProject: Flow<SupabaseProject?> = store.data.map { prefs ->
        prefs[LAST_PROJECT]?.let { runCatching { json.decodeFromString(SupabaseProject.serializer(), it) }.getOrNull() }
    }

    suspend fun account(id: String): SyncAccount? = accounts.first().firstOrNull { it.id == id }

    suspend fun activeAccount(): SyncAccount? {
        val id = activeAccountId.first() ?: return null
        return account(id)
    }

    suspend fun save(account: SyncAccount) = update { list -> list.filterNot { it.id == account.id } + account }

    suspend fun update(id: String, change: (SyncAccount) -> SyncAccount) = update { list ->
        list.map { if (it.id == id) change(it) else it }
    }

    suspend fun remove(id: String) {
        update { list -> list.filterNot { it.id == id } }
        store.edit { if (it[ACTIVE] == id) it.remove(ACTIVE) }
        deleteState(id)
        withContext(ioDispatcher) { runCatching { systemFileSystem.delete(snapshotFile(id)) } }
    }

    suspend fun setActive(id: String?) {
        store.edit { if (id == null) it.remove(ACTIVE) else it[ACTIVE] = id }
    }

    suspend fun setLastProject(project: SupabaseProject) {
        store.edit { it[LAST_PROJECT] = json.encodeToString(SupabaseProject.serializer(), project) }
    }

    suspend fun deviceId(): String {
        store.data.first()[DEVICE_ID]?.let { return it }
        val id = Random.nextBytes(8).joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }
        store.edit { it[DEVICE_ID] = id }
        return id
    }

    private suspend fun update(change: (List<SyncAccount>) -> List<SyncAccount>) {
        store.edit { prefs ->
            val current = prefs[ACCOUNTS]?.let { runCatching { json.decodeFromString(accountsSerializer, it) }.getOrNull() }.orEmpty()
            prefs[ACCOUNTS] = json.encodeToString(accountsSerializer, change(current))
        }
    }

    private fun stateFile(id: String) = paths.files / "sync" / "${sha256Hex(id.encodeToByteArray()).take(24)}.json"

    private fun snapshotFile(id: String) = stateFile(id).let { it.parent!! / it.name.replace(".json", ".records.json") }

    suspend fun loadState(id: String): SyncState = load(stateFile(id), SyncState.serializer()) ?: SyncState()

    suspend fun saveState(id: String, state: SyncState) = save(stateFile(id), SyncState.serializer(), state)

    suspend fun loadSnapshot(id: String): SyncSnapshot = load(snapshotFile(id), SyncSnapshot.serializer()) ?: SyncSnapshot()

    suspend fun saveSnapshot(id: String, snapshot: SyncSnapshot) = save(snapshotFile(id), SyncSnapshot.serializer(), snapshot)

    private suspend fun <T : Any> load(file: Path, serializer: KSerializer<T>): T? = withContext(ioDispatcher) {
        if (!systemFileSystem.exists(file)) return@withContext null
        runCatching {
            val text = systemFileSystem.source(file).buffer().use { it.readUtf8() }
            json.decodeFromString(serializer, text)
        }.getOrNull()
    }

    private suspend fun <T> save(file: Path, serializer: KSerializer<T>, value: T) = withContext(ioDispatcher) {
        file.parent?.let { systemFileSystem.createDirectories(it) }
        val tmp = file.parent!! / "${file.name}.tmp"
        systemFileSystem.sink(tmp).buffer().use { it.writeUtf8(json.encodeToString(serializer, value)) }
        systemFileSystem.atomicMove(tmp, file)
    }

    suspend fun deleteState(id: String) = withContext(ioDispatcher) {
        runCatching { systemFileSystem.delete(stateFile(id)) }
        Unit
    }

    private companion object {
        val ACCOUNTS = stringPreferencesKey("accounts")
        val ACTIVE = stringPreferencesKey("active_account")
        val LAST_PROJECT = stringPreferencesKey("last_project")
        val DEVICE_ID = stringPreferencesKey("device_id")
    }
}
