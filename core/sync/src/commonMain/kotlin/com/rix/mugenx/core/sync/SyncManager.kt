package com.rix.mugenx.core.sync

import com.rix.mugenx.core.common.AppLog
import com.rix.mugenx.core.common.currentTimeMillis
import com.rix.mugenx.core.common.sha256Hex
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

/**
 * Cloud sync with the user's accounts: Supabase projects, WebDAV servers or Google Drive.
 *
 * Accounts: several can be saved (also on different projects); one is active. Activating an
 * account while another is active replaces the local data with the new account's (the previous
 * one is synced first); activating one from local-only mode merges the local data into it.
 *
 * Sync ("last write wins"): the account keeps one row per record with its timestamp and a
 * deleted flag, refuses older writes and numbers the others (see SyncRemote). A full sync pulls the rows
 * changed since the account's cursor, applies those that win against local changes, then pushes
 * the local records whose payload changed since the last exchange (and tombstones for those
 * removed). It runs when an account becomes active, every few minutes while the app is open and
 * on "Sync now"; local changes are pushed a few seconds after they happen (no network when
 * nothing changed). No persistent connection is kept open.
 */

enum class SyncPhase { IDLE, SYNCING, ERROR }

data class SyncStatus(
    val phase: SyncPhase = SyncPhase.IDLE,
    val error: SyncException.Kind? = null,
    val errorMessage: String? = null,
)

sealed interface AccountResult {
    data class Success(val account: SyncAccount) : AccountResult
    data object ConfirmationRequired : AccountResult
    data class Failure(val kind: SyncException.Kind, val message: String) : AccountResult
}

class SyncManager(
    private val api: SupabaseApi,
    private val webDav: WebDavApi,
    private val googleDrive: GoogleDriveApi,
    private val store: SyncAccountStore,
    private val adapters: SyncAdapterSource,
    config: SyncConfig = SyncConfig(),
) {
    val buildProject: SupabaseProject? = config.buildProject
    val googleDriveEnabled: Boolean get() = googleDrive.enabled

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val mutex = Mutex()
    private val json = Json { ignoreUnknownKeys = true }

    val accounts: StateFlow<List<SyncAccount>> = store.accounts.stateIn(scope, SharingStarted.Eagerly, emptyList())
    val activeAccountId: StateFlow<String?> = store.activeAccountId.stateIn(scope, SharingStarted.Eagerly, null)
    val lastProject: StateFlow<SupabaseProject?> = store.lastProject
        .map { it ?: buildProject }
        .stateIn(scope, SharingStarted.Eagerly, buildProject)

    private val _status = MutableStateFlow(SyncStatus())
    val status: StateFlow<SyncStatus> = _status.asStateFlow()

    private var loopJob: Job? = null
    private var started = false

    fun start() {
        if (started) return
        started = true
        scope.launch {
            activeAccountId.collect { id -> launchLoop(id) }
        }
    }

    @OptIn(FlowPreview::class)
    private fun launchLoop(id: String?) {
        loopJob?.cancel()
        if (id == null) return
        loopJob = scope.launch {
            launch {
                while (isActive) {
                    sync(full = true)
                    delay(PERIODIC_SYNC_MS)
                }
            }
            adapters.changes
                .debounce(LOCAL_CHANGE_DEBOUNCE_MS)
                .collect { sync(full = false) }
        }
    }

    fun syncNow() {
        scope.launch { sync(full = true) }
    }

    suspend fun checkProject(project: SupabaseProject): AccountResult.Failure? = runCatching { api.checkProject(project) }
        .exceptionOrNull()?.let { it.toFailure() }

    suspend fun signIn(project: SupabaseProject, email: String, password: String): AccountResult =
        runCatching { api.signIn(project, email.trim(), password) }
            .fold(onSuccess = { addAndActivate(project, it) }, onFailure = { it.toFailure() })

    suspend fun signUp(project: SupabaseProject, email: String, password: String): AccountResult =
        runCatching { api.signUp(project, email.trim(), password) }.fold(
            onSuccess = { result ->
                when (result) {
                    is SignUpResult.SignedIn -> addAndActivate(project, result.session)
                    SignUpResult.ConfirmationRequired -> {
                        store.setLastProject(project)
                        AccountResult.ConfirmationRequired
                    }
                }
            },
            onFailure = { it.toFailure() },
        )

    suspend fun signInWebDav(server: WebDavServer): AccountResult = runCatching { webDav.signIn(server) }.fold(
        onSuccess = { found ->
            val account = SyncAccount(userId = found.username, email = found.username, webDav = found)
            activated(store.account(account.id)?.copy(webDav = found, lastError = null) ?: account)
        },
        onFailure = { it.toFailure() },
    )

    suspend fun requestGoogleDriveCode(): GoogleDriveCode = googleDrive.requestCode()

    suspend fun signInGoogleDrive(code: GoogleDriveCode): AccountResult = try {
        val login = googleDrive.awaitApproval(code)
        withContext(NonCancellable) {
            val user = googleDrive.user(login)
            val account = SyncAccount(userId = user.id, email = user.email, googleDrive = login)
            activated(store.account(account.id)?.copy(email = user.email, googleDrive = login, lastError = null) ?: account)
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        e.toFailure()
    }

    private suspend fun addAndActivate(project: SupabaseProject, session: SupabaseSession): AccountResult {
        val existing = store.account(accountId(project.url, session.userId))
        val account = (existing ?: SyncAccount(project, session.userId, session.email))
            .copy(session = session, email = session.email.ifBlank { existing?.email.orEmpty() }, lastError = null)
        store.setLastProject(project)
        return activated(account)
    }

    private suspend fun activated(account: SyncAccount): AccountResult {
        store.save(account)
        activate(account.id)?.let { return AccountResult.Failure(it, _status.value.errorMessage.orEmpty()) }
        return AccountResult.Success(account)
    }

    suspend fun activate(id: String): SyncException.Kind? {
        val previous = activeAccountId.value
        if (previous == id) {
            syncNow()
            return null
        }
        loopJob?.cancel()
        return mutex.withLock {
            if (previous != null && store.account(previous)?.needsSignIn == false) {
                syncLocked(previous, full = true)
                val failure = _status.value.takeIf { it.phase == SyncPhase.ERROR }?.error
                if (failure != null) {
                    restartLoop()
                    return@withLock failure
                }
            }
            if (previous != null) clearLocalData()
            store.deleteState(id)
            store.setActive(id)
            null
        }
    }

    private fun restartLoop() = launchLoop(activeAccountId.value)

    suspend fun useLocalOnly() {
        val previous = activeAccountId.value ?: return
        loopJob?.cancel()
        mutex.withLock {
            runCatching { syncLocked(previous, full = true) }
            store.setActive(null)
        }
    }

    suspend fun remove(id: String) {
        val account = store.account(id) ?: return
        if (activeAccountId.value == id) useLocalOnly()
        if (account.project != null && account.session != null) api.signOut(account.project, account.session.accessToken)
        store.remove(id)
    }

    private suspend fun sync(full: Boolean) {
        val id = activeAccountId.value ?: return
        mutex.withLock {
            if (activeAccountId.value != id) return
            runCatching { syncLocked(id, full) }
        }
    }

    private suspend fun syncLocked(id: String, full: Boolean) {
        val account = store.account(id) ?: return
        if (account.needsSignIn) return
        _status.value = SyncStatus(SyncPhase.SYNCING)
        try {
            val changed = exchange(account, remote(account), full)
            store.update(id) { it.copy(lastSyncAtEpochMillis = if (full || changed) currentTimeMillis() else it.lastSyncAtEpochMillis, lastError = null) }
            _status.value = SyncStatus()
        } catch (e: SyncException) {
            AppLog.w(TAG, "sync failed: ${e.kind}", e)
            if (e.kind == SyncException.Kind.SESSION_EXPIRED) store.update(id) { it.signedOut() }
            store.update(id) { it.copy(lastError = e.message) }
            _status.value = SyncStatus(SyncPhase.ERROR, e.kind, e.message)
        } catch (e: Exception) {
            AppLog.w(TAG, "sync failed", e)
            store.update(id) { it.copy(lastError = e.message ?: e::class.simpleName) }
            _status.value = SyncStatus(SyncPhase.ERROR, SyncException.Kind.OTHER, e.message)
        }
    }

    private suspend fun remote(account: SyncAccount): SyncRemote {
        if (account.webDav != null) {
            return FileRemote(
                files = webDav.files(account.webDav),
                device = store.deviceId(),
                load = { store.loadSnapshot(account.id) },
                save = { store.saveSnapshot(account.id, it) },
            )
        }
        if (account.googleDrive != null) {
            return FileRemote(
                files = googleDrive.files { rejected -> googleDriveToken(account, rejected) },
                device = store.deviceId(),
                load = { store.loadSnapshot(account.id) },
                save = { store.saveSnapshot(account.id, it) },
            )
        }
        val project = account.project ?: throw SyncException(SyncException.Kind.INVALID_PROJECT, "no project")
        return SupabaseRemote(api, project, freshSession(account, project))
    }

    private suspend fun googleDriveToken(account: SyncAccount, rejected: String?): String {
        val login = store.account(account.id)?.googleDrive ?: throw SyncException(SyncException.Kind.SESSION_EXPIRED, "signed out")
        val current = login.accessToken?.takeIf { it != rejected && login.expiresAtEpochMillis - currentTimeMillis() > REFRESH_MARGIN_MS }
        if (current != null) return current
        val fresh = googleDrive.refresh(login)
        store.update(account.id) { it.copy(googleDrive = fresh) }
        return fresh.accessToken.orEmpty()
    }

    private suspend fun freshSession(account: SyncAccount, project: SupabaseProject): SupabaseSession {
        val session = account.session ?: throw SyncException(SyncException.Kind.SESSION_EXPIRED, "signed out")
        if (session.expiresAtEpochMillis - currentTimeMillis() > REFRESH_MARGIN_MS) return session
        val refreshed = api.refresh(project, session.refreshToken)
        val merged = refreshed.copy(userId = refreshed.userId.ifBlank { session.userId }, email = refreshed.email.ifBlank { session.email })
        store.update(account.id) { it.copy(session = merged) }
        return merged
    }

    private suspend fun exchange(account: SyncAccount, remote: SyncRemote, full: Boolean): Boolean {
        var state = store.loadState(account.id)
        val entries = state.entries.toMutableMap()
        var byKind = adapters.all().associateBy { it.kind }
        entries.keys.removeAll { byKind[it.substringBefore(SEPARATOR)]?.syncs(it.substringAfter(SEPARATOR)) == false }
        val local = mutableMapOf<String, LocalRecord>()
        byKind.values.forEach { adapter -> adapter.localRecords().forEach { local[id(adapter.kind, it.key)] = it } }
        var changed = false

        if (full) {
            var cursor = state.cursorServerMs
            val rows = mutableListOf<SyncRow>()
            while (true) {
                val page = remote.pull(cursor, PAGE_SIZE)
                rows += page
                page.mapNotNull { it.serverMs }.maxOrNull()?.let { cursor = maxOf(cursor, it) }
                if (page.size < PAGE_SIZE) break
            }
            val (profileRows, otherRows) = rows.partition { it.kind == PROFILE_KIND }
            listOf(profileRows, otherRows).forEach { group ->
                group.forEach { row ->
                    val adapter = byKind[row.kind]?.takeIf { it.syncs(row.key) } ?: return@forEach
                    val recordId = id(row.kind, row.key)
                    val synced = entries[recordId]
                    val current = local[recordId]
                    val currentHash = current?.let { hash(it.payload) }
                    if (synced != null && synced.hash == hash(row.payload) && synced.updatedAt == row.updatedAt && !row.deleted) {
                        return@forEach
                    }
                    if (!remoteWins(synced, currentHash, current?.timestamp, row.updatedAt)) return@forEach
                    if (row.deleted || row.payload == null) {
                        if (current != null) runCatching { adapter.delete(row.key) }.onFailure { AppLog.w(TAG, "delete ${row.kind}", it) }
                        entries.remove(recordId)
                        local.remove(recordId)
                    } else {
                        runCatching { adapter.apply(row.key, row.payload) }
                            .onSuccess {
                                entries[recordId] = SyncedEntry(hash(row.payload), row.updatedAt)
                                local[recordId] = LocalRecord(row.key, row.payload, current?.timestamp)
                            }
                            .onFailure { AppLog.w(TAG, "apply ${row.kind}/${row.key}", it) }
                    }
                    changed = true
                }
                byKind = adapters.all().associateBy { it.kind }
                local.keys.removeAll { it.substringBefore(SEPARATOR) !in byKind }
            }
            state = state.copy(cursorServerMs = cursor)
            byKind.values.forEach { adapter -> adapter.localRecords().forEach { record ->
                val recordId = id(adapter.kind, record.key)
                val entry = entries[recordId]
                if (entry != null && local[recordId]?.payload != null && hash(local[recordId]!!.payload) == entry.hash) {
                    entries[recordId] = entry.copy(hash = hash(record.payload))
                }
                local[recordId] = record
            } }
        }

        val now = currentTimeMillis()
        val device = store.deviceId()
        val upserts = mutableListOf<SyncRow>()
        local.forEach { (recordId, record) ->
            val hash = hash(record.payload)
            if (entries[recordId]?.hash == hash) return@forEach
            val kind = recordId.substringBefore(SEPARATOR)
            upserts += SyncRow(kind = kind, key = record.key, payload = record.payload, updatedAt = record.timestamp ?: now, device = device)
            entries[recordId] = SyncedEntry(hash, record.timestamp ?: now)
        }
        entries.keys.filter { recordId ->
            val kind = recordId.substringBefore(SEPARATOR)
            recordId !in local && (kind in byKind || profileOfKind(kind) != null)
        }.forEach { recordId ->
            upserts += SyncRow(kind = recordId.substringBefore(SEPARATOR), key = recordId.substringAfter(SEPARATOR), payload = null, updatedAt = now, deleted = true, device = device)
            entries.remove(recordId)
        }
        remote.push(upserts)
        store.saveState(account.id, state.copy(entries = entries))
        return changed || upserts.isNotEmpty()
    }

    private suspend fun clearLocalData() {
        adapters.all().filter { it.clearOnSwitch }.sortedBy { it.kind == PROFILE_KIND }.forEach { adapter ->
            adapter.localRecords().forEach { record ->
                runCatching { adapter.delete(record.key) }.onFailure { AppLog.w(TAG, "clear ${adapter.kind}", it) }
            }
        }
    }

    private fun id(kind: String, key: String) = "$kind$SEPARATOR$key"

    private fun hash(payload: JsonElement?): String =
        sha256Hex(json.encodeToString(JsonElement.serializer(), payload ?: kotlinx.serialization.json.JsonNull).encodeToByteArray())

    private fun Throwable.toFailure(): AccountResult.Failure = when (this) {
        is SyncException -> AccountResult.Failure(kind, message.orEmpty())
        else -> AccountResult.Failure(SyncException.Kind.OTHER, message ?: this::class.simpleName.orEmpty())
    }

    private companion object {
        const val TAG = "SyncManager"
        const val SEPARATOR = "|"
        const val PAGE_SIZE = 500
        const val PERIODIC_SYNC_MS = 5 * 60_000L
        const val LOCAL_CHANGE_DEBOUNCE_MS = 10_000L
        const val REFRESH_MARGIN_MS = 60_000L
    }
}
