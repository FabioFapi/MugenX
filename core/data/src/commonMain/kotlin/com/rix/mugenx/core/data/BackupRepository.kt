package com.rix.mugenx.core.data

import com.rix.mugenx.core.common.currentTimeMillis

import com.rix.mugenx.core.database.WatchlistCategoryEntity
import com.rix.mugenx.core.database.LibraryCategoryEntity
import com.rix.mugenx.core.common.AppLog
import com.rix.mugenx.core.common.systemFileSystem
import okio.Path.Companion.toPath
import com.rix.mugenx.core.database.ExtensionRepositoryDao
import com.rix.mugenx.core.database.ExtensionRepositoryEntity
import com.rix.mugenx.core.database.InstalledPluginDao
import com.rix.mugenx.core.database.InstalledPluginEntity
import com.rix.mugenx.core.data.profile.Profile
import com.rix.mugenx.core.data.profile.ProfileRepository
import com.rix.mugenx.core.database.PlaybackProgressEntity
import com.rix.mugenx.core.database.ProfileDatabases
import com.rix.mugenx.core.database.TmdbMatchDao
import com.rix.mugenx.core.database.TmdbMatchEntity
import com.rix.mugenx.core.database.WatchActivityEntity
import com.rix.mugenx.core.database.ProviderStateDao
import com.rix.mugenx.core.database.ProviderStateEntity
import com.rix.mugenx.core.database.RecentSearchItemEntity
import com.rix.mugenx.core.database.SearchHistoryEntity
import com.rix.mugenx.core.database.WatchlistEntity
import com.rix.mugenx.core.network.SettingsBackupEntry
import com.rix.mugenx.core.network.SettingsRepository
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Exports and imports a full JSON backup of the local data: watchlist, playback progress,
 * provider enabled states, settings (DataStore preferences), extension repositories, the
 * installed plugins list, search history, the titles recently opened from search, the
 * library categories, the watch activity (time watched per day, for the stats) and the TMDB
 * matches the user chose by hand.
 * Every field added after the first format has a default, so backups made by older versions
 * (version 1: watchlist, progress and provider states only) still import. Restoring
 * reinstalls the plugins that are missing on this device by downloading them again from
 * their repository manifest; plugins that cannot be found are reported in the summary.
 */

const val BACKUP_FORMAT_VERSION = 6

@Serializable
data class BackupPayload(
    val version: Int = 1,
    val createdAtEpochMillis: Long? = null,
    val watchlist: List<WatchlistEntity> = emptyList(),
    val playbackProgress: List<PlaybackProgressEntity> = emptyList(),
    val providerStates: List<ProviderStateEntity> = emptyList(),
    val settings: List<SettingsBackupEntry>? = null,
    val extensionRepositories: List<BackupExtensionRepository> = emptyList(),
    val installedPlugins: List<InstalledPluginEntity> = emptyList(),
    val searchHistory: List<BackupSearchQuery> = emptyList(),
    val recentSearchItems: List<BackupRecentSearchItem> = emptyList(),
    val libraryCategories: List<LibraryCategoryEntity> = emptyList(),
    val libraryCategoryAssignments: List<WatchlistCategoryEntity> = emptyList(),
    val watchActivity: List<WatchActivityEntity> = emptyList(),
    val tmdbMatches: List<TmdbMatchEntity> = emptyList(),
    val mainProfile: Profile? = null,
    val otherProfiles: List<BackupProfile> = emptyList(),
)

@Serializable
data class BackupProfile(
    val profile: Profile,
    val watchlist: List<WatchlistEntity> = emptyList(),
    val playbackProgress: List<PlaybackProgressEntity> = emptyList(),
    val searchHistory: List<BackupSearchQuery> = emptyList(),
    val recentSearchItems: List<BackupRecentSearchItem> = emptyList(),
    val libraryCategories: List<LibraryCategoryEntity> = emptyList(),
    val libraryCategoryAssignments: List<WatchlistCategoryEntity> = emptyList(),
    val watchActivity: List<WatchActivityEntity> = emptyList(),
)

@Serializable
data class BackupExtensionRepository(val url: String, val name: String, val addedAtEpochMillis: Long)

@Serializable
data class BackupSearchQuery(val query: String, val searchedAtEpochMillis: Long)

@Serializable
data class BackupRecentSearchItem(
    val providerId: String,
    val itemId: String,
    val itemJson: String,
    val openedAtEpochMillis: Long,
)

data class BackupImportSummary(
    val pluginsReinstalled: Int,
    val pluginsFailed: List<String>,
)

class BackupRepository(
    private val profiles: ProfileRepository,
    private val databases: ProfileDatabases,
    private val providerStateDao: ProviderStateDao,
    private val extensionRepositoryDao: ExtensionRepositoryDao,
    private val installedPluginDao: InstalledPluginDao,
    private val tmdbMatchDao: TmdbMatchDao,
    private val settingsRepository: SettingsRepository,
    private val extensionRepository: ExtensionRepository,
    private val pluginLoader: PluginLoader,
    private val json: Json,
) {
    suspend fun export(): String {
        val saved = profiles.current().map { personalData(it) }
        val main = saved.first { it.profile.isMain }
        val payload = BackupPayload(
            version = BACKUP_FORMAT_VERSION,
            createdAtEpochMillis = currentTimeMillis(),
            watchlist = main.watchlist,
            playbackProgress = main.playbackProgress,
            providerStates = providerStateDao.observeAll().first(),
            settings = settingsRepository.exportBackupEntries(),
            extensionRepositories = extensionRepositoryDao.observeAll().first().map {
                BackupExtensionRepository(it.url, it.name, it.addedAtEpochMillis)
            },
            installedPlugins = installedPluginDao.observeAll().first(),
            searchHistory = main.searchHistory,
            recentSearchItems = main.recentSearchItems,
            libraryCategories = main.libraryCategories,
            libraryCategoryAssignments = main.libraryCategoryAssignments,
            watchActivity = main.watchActivity,
            tmdbMatches = tmdbMatchDao.manual(),
            mainProfile = main.profile,
            otherProfiles = saved - main,
        )
        return json.encodeToString(payload)
    }

    private suspend fun personalData(profile: Profile): BackupProfile {
        val db = databases.of(profile.id)
        return BackupProfile(
            profile = profile,
            watchlist = db.watchlistDao().observeAll().first(),
            playbackProgress = db.playbackProgressDao().observeAll().first(),
            searchHistory = db.searchHistoryDao().observeRecent().first().map { BackupSearchQuery(it.query, it.searchedAtEpochMillis) },
            recentSearchItems = db.recentSearchItemDao().observeRecent().first().map {
                BackupRecentSearchItem(it.providerId, it.itemId, it.itemJson, it.openedAtEpochMillis)
            },
            libraryCategories = db.libraryCategoryDao().observeCategories().first(),
            libraryCategoryAssignments = db.libraryCategoryDao().observeAssignments().first(),
            watchActivity = db.watchActivityDao().observeAll().first(),
        )
    }

    suspend fun import(content: String): BackupImportSummary {
        val payload = json.decodeFromString<BackupPayload>(content)
        val main = payload.mainProfile
        if (main?.isCustomized == true) profiles.restore(main)
        restorePersonalData(
            BackupProfile(
                profile = main ?: profiles.activeProfile.first(),
                watchlist = payload.watchlist,
                playbackProgress = payload.playbackProgress,
                searchHistory = payload.searchHistory,
                recentSearchItems = payload.recentSearchItems,
                libraryCategories = payload.libraryCategories,
                libraryCategoryAssignments = payload.libraryCategoryAssignments,
                watchActivity = payload.watchActivity,
            ),
        )
        payload.otherProfiles.filter { ProfileDatabases.PROFILE_ID.matches(it.profile.id) }.forEach {
            profiles.restore(it.profile)
            restorePersonalData(it)
        }
        payload.providerStates.forEach { providerStateDao.upsert(it) }
        payload.settings?.let { settingsRepository.importBackupEntries(it) }
        payload.extensionRepositories.forEach {
            extensionRepositoryDao.upsert(ExtensionRepositoryEntity(it.url, it.name, it.addedAtEpochMillis))
        }
        payload.tmdbMatches.forEach { tmdbMatchDao.upsert(it) }
        return restorePlugins(payload.installedPlugins)
    }

    private suspend fun restorePersonalData(data: BackupProfile) {
        val db = databases.of(data.profile.id)
        data.watchlist.forEach { db.watchlistDao().upsert(it) }
        data.playbackProgress.forEach { db.playbackProgressDao().upsert(it) }
        if (data.watchActivity.isNotEmpty()) db.watchActivityDao().upsertAll(data.watchActivity)
        data.searchHistory.forEach { db.searchHistoryDao().upsert(SearchHistoryEntity(it.query, it.searchedAtEpochMillis)) }
        data.recentSearchItems.forEach {
            db.recentSearchItemDao().upsert(RecentSearchItemEntity(it.providerId, it.itemId, it.itemJson, it.openedAtEpochMillis))
        }
        db.libraryCategoryDao().upsertCategories(data.libraryCategories)
        db.libraryCategoryDao().upsertAssignments(data.libraryCategoryAssignments)
    }

    private suspend fun restorePlugins(plugins: List<InstalledPluginEntity>): BackupImportSummary {
        val missing = plugins.filter { plugin ->
            val local = installedPluginDao.get(plugin.providerId)
            local == null || !systemFileSystem.exists(local.localFilePath.toPath())
        }
        if (missing.isEmpty()) return BackupImportSummary(0, emptyList())

        val manifests = mutableMapOf<String, RepositoryManifest?>()
        var reinstalled = 0
        val failed = mutableListOf<String>()
        missing.forEach { plugin ->
            val manifest = manifests.getOrPut(plugin.repositoryUrl) {
                runCatching { extensionRepository.fetchManifest(plugin.repositoryUrl) }
                    .onFailure { AppLog.w(TAG, "manifest ${plugin.repositoryUrl} unavailable", it) }
                    .getOrNull()
            }
            val entry = manifest?.providers?.firstOrNull { it.id == plugin.providerId }
                ?: manifest?.providers?.firstOrNull { plugin.downloadUrl == it.downloadUrl || plugin.downloadUrl == it.desktopDownloadUrl }
                ?: manifest?.providers?.firstOrNull { it.displayName == plugin.displayName }
            val result = entry?.let { pluginLoader.install(plugin.repositoryUrl, it) }
            if (result is InstallPluginResult.Success) reinstalled++ else failed += plugin.displayName
        }
        return BackupImportSummary(reinstalled, failed)
    }

    private companion object {
        const val TAG = "BackupRepository"
    }
}
