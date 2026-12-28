package com.rix.mugenx.core.data

import com.rix.mugenx.core.common.currentTimeMillis
import com.rix.mugenx.core.database.TitleUpdateDao
import com.rix.mugenx.core.database.TitleUpdateEntity
import com.rix.mugenx.core.common.AppLog
import com.rix.mugenx.core.model.Episode
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.model.MediaType
import com.rix.mugenx.core.model.Season
import com.rix.mugenx.core.network.SettingsRepository
import com.rix.mugenx.core.resources.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString

/**
 * New episodes of saved titles (the "Updates" feed). TitleUpdatesRepository reloads the details of
 * every saved series that is being watched, planned or on hold and compares its episode count with
 * the previous check: the first check only records a baseline, later ones count the episodes that
 * appeared. Opening a title marks its new episodes as seen. TitleUpdateScheduler keeps a periodic
 * background job (network required) following the "check for new episodes" setting; TitleUpdateJob runs the
 * check, posts one notification listing the titles with new episodes and, with "download new
 * episodes" on, downloads the new episodes of the titles being watched ([EpisodeDownloader]).
 */

data class TitleUpdate(
    val item: MediaItem,
    val newEpisodes: Int,
    val lastEpisodeLabel: String?,
    val foundAtEpochMillis: Long,
    val addedEpisodes: List<Episode> = emptyList(),
    val watching: Boolean = false,
)

fun interface EpisodeDownloader {
    suspend fun download(series: MediaItem, episode: Episode): Boolean
}

class TitleUpdatesRepository(
    private val dao: TitleUpdateDao,
    private val library: LibraryRepository,
    private val aggregator: ProviderAggregator,
) {
    fun observeUpdates(): Flow<List<TitleUpdate>> =
        combine(dao.observeWithNewEpisodes(), library.observeWatchlist()) { updates, saved ->
            val items = saved.associateBy({ it.item.sourceProviderId to it.item.id }, { it.item })
            updates.mapNotNull { update ->
                val item = items[update.providerId to update.itemId] ?: return@mapNotNull null
                TitleUpdate(item, update.newEpisodeCount, update.lastNewEpisodeLabel, update.foundAtEpochMillis)
            }
        }

    suspend fun markSeen(item: MediaItem) = dao.markSeen(item.sourceProviderId, item.id)

    suspend fun markAllSeen() = dao.markAllSeen()

    suspend fun checkAll(): List<TitleUpdate> = coroutineScope {
        aggregator.awaitInstalled()
        val eligible = library.observeWatchlist().first().filter {
            it.item.type != MediaType.MOVIE && it.status in FollowedStatuses
        }
        val semaphore = Semaphore(PARALLEL_CHECKS)
        eligible.map { entry -> async { semaphore.withPermit { check(entry.item, entry.status == LibraryStatus.WATCHING) } } }
            .awaitAll()
            .filterNotNull()
    }

    private suspend fun check(item: MediaItem, watching: Boolean): TitleUpdate? {
        val details = runCatching { aggregator.loadDetails(item) }.getOrNull() ?: return null
        val seasons = countedSeasons(item, details.seasons)
        val count = seasons.sumOf { it.episodes.size }
        if (count == 0) return null
        val now = currentTimeMillis()
        val previous = dao.get(item.sourceProviderId, item.id)
        if (previous == null) {
            dao.upsert(TitleUpdateEntity(item.sourceProviderId, item.id, count, 0, null, now, 0L))
            return null
        }
        if (count <= previous.knownEpisodeCount) {
            dao.upsert(previous.copy(knownEpisodeCount = count, checkedAtEpochMillis = now))
            return null
        }
        val latest = seasons.maxByOrNull { it.number }?.episodes?.maxByOrNull { it.episodeNumber }
        val label = latest?.let { getString(Res.string.details_episode, it.episodeNumber) }
        val added = count - previous.knownEpisodeCount
        val updated = previous.copy(
            knownEpisodeCount = count,
            newEpisodeCount = previous.newEpisodeCount + added,
            lastNewEpisodeLabel = label,
            checkedAtEpochMillis = now,
            foundAtEpochMillis = now,
        )
        dao.upsert(updated)
        val addedEpisodes = seasons
            .flatMap { it.episodes }
            .sortedWith(compareBy({ it.seasonNumber }, { it.episodeNumber }))
            .takeLast(added)
        return TitleUpdate(item, added, label, now, addedEpisodes, watching)
    }

    private companion object {
        const val PARALLEL_CHECKS = 3
    }
}

internal val FollowedStatuses = setOf(LibraryStatus.WATCHING, LibraryStatus.PLAN_TO_WATCH, LibraryStatus.ON_HOLD)

internal val APK_VERSION_LABELS = setOf("SUB", "SUB ENG", "DUB", "ITA", "GER", "VF", "LAT", "ESP", "ENG")

internal fun countedSeasons(item: MediaItem, seasons: List<Season>): List<Season> {
    val versions = item.sourceProviderId.startsWith("apk:") && seasons.all { it.label in APK_VERSION_LABELS }
    return if (versions) seasons.take(1) else seasons
}

class TitleUpdateScheduler(
    private val scheduler: BackgroundScheduler,
    private val settings: SettingsRepository,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    fun start() {
        scope.launch {
            settings.preferences.map { it.episodeUpdateCheck }.distinctUntilChanged().collect { enabled ->
                if (enabled) {
                    scheduler.schedulePeriodic(BackgroundJob.TITLE_UPDATE, INTERVAL_HOURS, NETWORK)
                } else {
                    scheduler.cancel(BackgroundJob.TITLE_UPDATE)
                }
            }
        }
    }

    fun checkNow() {
        scheduler.runOnce(BackgroundJob.TITLE_UPDATE, NETWORK)
    }

    private companion object {
        const val INTERVAL_HOURS = 6L
        val NETWORK = JobConstraints(requiresNetwork = true)
    }
}

class TitleUpdateJob(
    private val repository: TitleUpdatesRepository,
    private val notifier: AppNotifier,
    private val settings: SettingsRepository? = null,
    private val downloader: EpisodeDownloader? = null,
) {
    suspend fun run() {
        val updates = repository.checkAll()
        if (updates.isEmpty()) return
        downloadNewEpisodes(updates)
        val lines = updates.map { update ->
            listOfNotNull(update.item.title, update.lastEpisodeLabel).joinToString(" · ")
        }
        notifier.notify(
            channel = NotificationChannelKind.TITLE_UPDATES,
            id = NOTIFICATION_ID,
            title = getPluralString(Res.plurals.updates_notification_title, updates.size, updates.size),
            text = lines.first(),
            bigText = lines.joinToString("\n"),
        )
    }

    private suspend fun downloadNewEpisodes(updates: List<TitleUpdate>) {
        val downloader = downloader ?: return
        if (settings?.preferences?.value?.autoDownloadNewEpisodes != true) return
        updates.filter { it.watching }.forEach { update ->
            update.addedEpisodes.takeLast(MAX_AUTO_DOWNLOADS).forEach { episode ->
                runCatching { downloader.download(update.item, episode) }
                    .onFailure { AppLog.w(TAG, "new episode of ${update.item.title} not downloaded", it) }
            }
        }
    }

    private companion object {
        const val NOTIFICATION_ID = 4400
        const val TAG = "TitleUpdateJob"
        const val MAX_AUTO_DOWNLOADS = 3
    }
}
