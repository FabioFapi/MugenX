package com.rix.mugenx.core.sync

import com.rix.mugenx.core.data.profile.Profile
import com.rix.mugenx.core.data.profile.ProfileRepository
import com.rix.mugenx.core.database.MAIN_PROFILE_ID
import com.rix.mugenx.core.database.ProfileDatabases
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.merge
import com.rix.mugenx.core.common.AppLog
import com.rix.mugenx.core.common.currentPlatform
import com.rix.mugenx.core.common.systemFileSystem
import com.rix.mugenx.core.data.BackupExtensionRepository
import com.rix.mugenx.core.data.BackupRecentSearchItem
import com.rix.mugenx.core.data.BackupSearchQuery
import com.rix.mugenx.core.data.ExtensionRepository
import com.rix.mugenx.core.data.InstallPluginResult
import com.rix.mugenx.core.data.PluginLoader
import com.rix.mugenx.core.database.ExtensionRepositoryDao
import com.rix.mugenx.core.database.ExtensionRepositoryEntity
import com.rix.mugenx.core.database.InstalledPluginDao
import com.rix.mugenx.core.database.LibraryCategoryEntity
import com.rix.mugenx.core.database.PlaybackProgressEntity
import com.rix.mugenx.core.database.ProviderStateDao
import com.rix.mugenx.core.database.ProviderStateEntity
import com.rix.mugenx.core.database.RecentSearchItemEntity
import com.rix.mugenx.core.database.SearchHistoryEntity
import com.rix.mugenx.core.database.WatchlistCategoryEntity
import com.rix.mugenx.core.database.WatchActivityEntity
import com.rix.mugenx.core.database.WatchlistEntity
import com.rix.mugenx.core.network.SettingsBackupEntry
import com.rix.mugenx.core.network.SettingsRepository
import com.rix.mugenx.core.network.isDeviceSpecificSetting
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import okio.Path.Companion.toPath

/**
 * What is synced, one adapter per kind of record: how to read the local records (key, JSON
 * payload, own timestamp when the record has one), apply a record coming from the server and
 * delete one. Keys are stable across devices (provider id + item id, url, query…). An account holds
 * all the profiles: the personal records of each one are kinds of their own ([profileKind]).
 * Records an adapter does not sync ([SyncAdapter.syncs]) are ignored in both directions, and are not
 * reported as deleted either: another device with an older version may still send them.
 */

data class LocalRecord(val key: String, val payload: JsonElement, val timestamp: Long?)

interface SyncAdapter {
    val kind: String

    val changes: Flow<Any?>

    val clearOnSwitch: Boolean get() = true

    fun syncs(key: String): Boolean = true

    suspend fun localRecords(): List<LocalRecord>

    suspend fun apply(key: String, payload: JsonElement)

    suspend fun delete(key: String)
}

interface SyncAdapterSource {
    val changes: Flow<Any?>

    suspend fun all(): List<SyncAdapter>
}

private class EntityAdapter<T>(
    override val kind: String,
    private val serializer: KSerializer<T>,
    private val json: Json,
    override val changes: Flow<Any?>,
    private val all: suspend () -> List<T>,
    private val keyOf: (T) -> String,
    private val timeOf: (T) -> Long? = { null },
    private val upsert: suspend (T) -> Unit,
    private val remove: suspend (key: String, current: T?) -> Unit,
    override val clearOnSwitch: Boolean = true,
    private val syncedKeys: (String) -> Boolean = { true },
) : SyncAdapter {
    override fun syncs(key: String): Boolean = syncedKeys(key)

    override suspend fun localRecords(): List<LocalRecord> =
        all().map { LocalRecord(keyOf(it), json.encodeToJsonElement(serializer, it), timeOf(it)) }

    override suspend fun apply(key: String, payload: JsonElement) {
        upsert(json.decodeFromJsonElement(serializer, payload))
    }

    override suspend fun delete(key: String) {
        remove(key, all().firstOrNull { keyOf(it) == key })
    }
}

@Serializable
data class SyncedPlugin(
    val providerId: String,
    val displayName: String,
    val repositoryUrl: String,
    val downloadUrl: String,
    val entryClassName: String,
    val version: String? = null,
    val enabled: Boolean = true,
)

private fun pair(a: String, b: String) = "$a/$b"

internal const val PROFILE_KIND = "profile"

private const val PROFILE_KIND_PREFIX = "profile:"

internal fun profileKind(profileId: String, kind: String): String =
    if (profileId == MAIN_PROFILE_ID) kind else "$PROFILE_KIND_PREFIX$profileId:$kind"

internal fun profileOfKind(kind: String): String? =
    if (kind.startsWith(PROFILE_KIND_PREFIX)) kind.removePrefix(PROFILE_KIND_PREFIX).substringBefore(':') else null

class SyncAdapters(
    private val json: Json,
    private val profiles: ProfileRepository,
    private val databases: ProfileDatabases,
    private val providerStateDao: ProviderStateDao,
    private val extensionRepositoryDao: ExtensionRepositoryDao,
    private val installedPluginDao: InstalledPluginDao,
    private val settingsRepository: SettingsRepository,
    private val extensionRepository: ExtensionRepository,
    private val pluginLoader: PluginLoader,
) : SyncAdapterSource {
    override suspend fun all(): List<SyncAdapter> = shared + profiles.current().flatMap { personal(it.id) }

    @OptIn(ExperimentalCoroutinesApi::class)
    override val changes: Flow<Any?>
        get() = merge(
            merge(*shared.map { it.changes.drop(1) }.toTypedArray()),
            profiles.profiles.map { list -> list.map { it.id } }.distinctUntilChanged().flatMapLatest { ids ->
                merge(*ids.flatMap { personal(it) }.map { it.changes.drop(1) }.toTypedArray())
            },
        )

    private val shared: List<SyncAdapter> by lazy {
        listOf(
            ProfileAdapter(),
            EntityAdapter(
                kind = "provider_state",
                serializer = ProviderStateEntity.serializer(),
                json = json,
                changes = providerStateDao.observeAll(),
                all = { providerStateDao.observeAll().first() },
                keyOf = { it.providerId },
                upsert = { providerStateDao.upsert(it) },
                remove = { _, _ -> },
            ),
            EntityAdapter(
                kind = "extension_repository",
                serializer = BackupExtensionRepository.serializer(),
                json = json,
                changes = extensionRepositoryDao.observeAll(),
                all = { extensionRepositoryDao.observeAll().first().map { BackupExtensionRepository(it.url, it.name, it.addedAtEpochMillis) } },
                keyOf = { it.url },
                timeOf = { it.addedAtEpochMillis },
                upsert = { extensionRepositoryDao.upsert(ExtensionRepositoryEntity(it.url, it.name, it.addedAtEpochMillis)) },
                remove = { _, current ->
                    current?.let { extensionRepositoryDao.delete(ExtensionRepositoryEntity(it.url, it.name, it.addedAtEpochMillis)) }
                },
            ),
            EntityAdapter(
                kind = "setting",
                serializer = SettingsBackupEntry.serializer(),
                json = json,
                changes = settingsRepository.preferences,
                all = { settingsRepository.exportBackupEntries() },
                keyOf = { it.key },
                upsert = { settingsRepository.importBackupEntries(listOf(it)) },
                remove = { _, _ -> },
                clearOnSwitch = false,
                syncedKeys = { !isDeviceSpecificSetting(it) },
            ),
            PluginAdapter(),
        )
    }

    private suspend fun personal(profileId: String): List<SyncAdapter> {
        val db = databases.of(profileId)
        return listOf(
            EntityAdapter(
                kind = profileKind(profileId, "watchlist"),
                serializer = WatchlistEntity.serializer(),
                json = json,
                changes = db.watchlistDao().observeAll(),
                all = { db.watchlistDao().observeAll().first() },
                keyOf = { pair(it.providerId, it.itemId) },
                timeOf = { it.addedAtEpochMillis },
                upsert = { db.watchlistDao().upsert(it) },
                remove = { _, current -> current?.let { db.watchlistDao().delete(it) } },
            ),
            EntityAdapter(
                kind = profileKind(profileId, "progress"),
                serializer = PlaybackProgressEntity.serializer(),
                json = json,
                changes = db.playbackProgressDao().observeAll(),
                all = { db.playbackProgressDao().observeAll().first() },
                keyOf = { pair(it.providerId, it.itemId) },
                timeOf = { it.updatedAtEpochMillis },
                upsert = { db.playbackProgressDao().upsert(it) },
                remove = { _, current -> current?.let { db.playbackProgressDao().delete(it.providerId, it.itemId) } },
            ),
            EntityAdapter(
                kind = profileKind(profileId, "activity"),
                serializer = WatchActivityEntity.serializer(),
                json = json,
                changes = db.watchActivityDao().observeAll(),
                all = { db.watchActivityDao().observeAll().first() },
                keyOf = { "${it.day}/${it.hour}/${it.providerId}/${it.titleId}" },
                timeOf = { it.updatedAtEpochMillis },
                upsert = { db.watchActivityDao().upsert(it) },
                remove = { _, current -> current?.let { db.watchActivityDao().delete(it.day, it.hour, it.providerId, it.titleId) } },
            ),
            EntityAdapter(
                kind = profileKind(profileId, "category"),
                serializer = LibraryCategoryEntity.serializer(),
                json = json,
                changes = db.libraryCategoryDao().observeCategories(),
                all = { db.libraryCategoryDao().observeCategories().first() },
                keyOf = { it.id.toString() },
                upsert = { db.libraryCategoryDao().upsertCategories(listOf(it)) },
                remove = { key, _ -> key.toLongOrNull()?.let { db.libraryCategoryDao().delete(it) } },
            ),
            EntityAdapter(
                kind = profileKind(profileId, "category_title"),
                serializer = WatchlistCategoryEntity.serializer(),
                json = json,
                changes = db.libraryCategoryDao().observeAssignments(),
                all = { db.libraryCategoryDao().observeAssignments().first() },
                keyOf = { "${it.providerId}/${it.itemId}/${it.categoryId}" },
                upsert = { db.libraryCategoryDao().upsertAssignments(listOf(it)) },
                remove = { _, current -> current?.let { db.libraryCategoryDao().deleteAssignment(it.providerId, it.itemId, it.categoryId) } },
            ),
            EntityAdapter(
                kind = profileKind(profileId, "search_history"),
                serializer = BackupSearchQuery.serializer(),
                json = json,
                changes = db.searchHistoryDao().observeRecent(),
                all = { db.searchHistoryDao().observeRecent().first().map { BackupSearchQuery(it.query, it.searchedAtEpochMillis) } },
                keyOf = { it.query },
                timeOf = { it.searchedAtEpochMillis },
                upsert = { db.searchHistoryDao().upsert(SearchHistoryEntity(it.query, it.searchedAtEpochMillis)) },
                remove = { key, _ -> db.searchHistoryDao().delete(key) },
            ),
            EntityAdapter(
                kind = profileKind(profileId, "recent_search_item"),
                serializer = BackupRecentSearchItem.serializer(),
                json = json,
                changes = db.recentSearchItemDao().observeRecent(),
                all = {
                    db.recentSearchItemDao().observeRecent().first()
                        .map { BackupRecentSearchItem(it.providerId, it.itemId, it.itemJson, it.openedAtEpochMillis) }
                },
                keyOf = { pair(it.providerId, it.itemId) },
                timeOf = { it.openedAtEpochMillis },
                upsert = { db.recentSearchItemDao().upsert(RecentSearchItemEntity(it.providerId, it.itemId, it.itemJson, it.openedAtEpochMillis)) },
                remove = { _, current -> current?.let { db.recentSearchItemDao().delete(it.providerId, it.itemId) } },
            ),
        )
    }

    private inner class ProfileAdapter : SyncAdapter {
        override val kind: String = PROFILE_KIND
        override val changes: Flow<Any?> = profiles.profiles

        override suspend fun localRecords(): List<LocalRecord> = profiles.current().filter { !it.isMain || it.name != null }
            .map { LocalRecord(it.id, json.encodeToJsonElement(Profile.serializer(), it), null) }

        override suspend fun apply(key: String, payload: JsonElement) {
            profiles.restore(json.decodeFromJsonElement(Profile.serializer(), payload).copy(id = key))
        }

        override suspend fun delete(key: String) {
            if (key == MAIN_PROFILE_ID) profiles.resetMain() else profiles.delete(key)
        }
    }

    private inner class PluginAdapter : SyncAdapter {
        override val kind: String = "plugin_${currentPlatform.name.lowercase()}"
        override val changes: Flow<Any?> = installedPluginDao.observeAll().map { list -> list.map { it.providerId to it.version } }

        override suspend fun localRecords(): List<LocalRecord> = installedPluginDao.observeAll().first().map {
            val record = SyncedPlugin(it.providerId, it.displayName, it.repositoryUrl, it.downloadUrl, it.entryClassName, it.version, it.enabled)
            LocalRecord(it.providerId, json.encodeToJsonElement(SyncedPlugin.serializer(), record), null)
        }

        override suspend fun apply(key: String, payload: JsonElement) {
            val plugin = json.decodeFromJsonElement(SyncedPlugin.serializer(), payload)
            val local = installedPluginDao.get(plugin.providerId)
            val present = local != null && systemFileSystem.exists(local.localFilePath.toPath())
            if (present && local?.version == plugin.version) return
            val manifest = runCatching { extensionRepository.fetchManifest(plugin.repositoryUrl) }
                .onFailure { AppLog.w(TAG, "manifest ${plugin.repositoryUrl} unavailable", it) }
                .getOrNull() ?: return
            val entry = manifest.providers.firstOrNull { it.id == plugin.providerId }
                ?: manifest.providers.firstOrNull { it.downloadUrlFor(currentPlatform) == plugin.downloadUrl }
                ?: return
            val result = pluginLoader.install(plugin.repositoryUrl, entry)
            if (result !is InstallPluginResult.Success) AppLog.w(TAG, "plugin ${plugin.providerId} not installed: $result")
        }

        override suspend fun delete(key: String) {
            pluginLoader.uninstall(key)
        }
    }

    private companion object {
        const val TAG = "SyncAdapters"
    }
}
