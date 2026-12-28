package com.rix.mugenx.core.data

import com.rix.mugenx.core.common.currentTimeMillis
import com.rix.mugenx.core.common.today
import com.rix.mugenx.core.database.WatchActivityDao
import com.rix.mugenx.core.database.WatchActivityEntity
import com.rix.mugenx.core.network.DEFAULT_WATCHED_PERCENT
import com.rix.mugenx.core.network.SettingsRepository
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

import com.rix.mugenx.core.database.PlaybackProgressDao
import com.rix.mugenx.core.database.PlaybackProgressEntity
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.model.MediaType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlin.math.abs

/**
 * Playback positions per title, used to resume videos, to build the "Continue watching" row
 * and to show the watched state of episodes. A title counts as watched once the share of it
 * chosen in the settings has been played (90% by default: anime credits and next-episode preview
 * easily take more than 5%); marking it watched by hand stores a position equal to its duration and marking
 * it unwatched forgets the position. Watched titles restart from the beginning.
 *
 * Episodes are saved with their SeriesContext, so "Continue watching" keeps a single card per
 * series and version (SUB and ITA are separate cards): the most recently played episode. When
 * that episode is finished the series is up to date and leaves the row, instead of falling
 * back to an older unfinished episode. Positions saved before the series was recorded are
 * grouped by the series part of their title ("Series · Episode 3"). Removing a card hides its
 * latest episode from the row; playing anything of that series saves a new, visible position
 * and brings the card back, while the watched state of the episodes is untouched. The row, the
 * history and the stats leave out the sources hidden as 18+ content.
 */

data class SeriesContext(
    val series: MediaItem,
    val version: String? = null,
    val episodeLabel: String? = null,
)

data class ContinueWatchingEntry(
    val item: MediaItem,
    val positionMs: Long,
    val durationMs: Long,
    val series: MediaItem? = null,
    val version: String? = null,
    val episodeLabel: String? = null,
) {
    val title: String get() = series?.title ?: item.title.substringBefore(TITLE_SEPARATOR)
    val label: String? get() = episodeLabel ?: item.title.substringAfter(TITLE_SEPARATOR, "").ifEmpty { null }
    val imageUrl: String? get() = series?.backdropUrl ?: item.backdropUrl ?: series?.posterUrl ?: item.posterUrl
    val key: String get() = "${item.sourceProviderId}/${series?.id ?: title}/${version.orEmpty()}"
}

private const val TITLE_SEPARATOR = " · "

private const val TOP_TITLES = 5

private const val RECENT_DAYS = 7

private const val UNHIDE_MIN_PROGRESS_MS = 1_000L

data class WatchProgress(
    val positionMs: Long,
    val durationMs: Long,
    val updatedAtEpochMillis: Long = 0L,
    val watchedRatio: Float = WATCHED_RATIO,
) {
    val fraction: Float
        get() = if (durationMs <= 0) 0f else (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)

    val isWatched: Boolean
        get() = fraction >= watchedRatio

    companion object {
        const val WATCHED_RATIO = DEFAULT_WATCHED_PERCENT / 100f
    }
}

data class TopTitle(val title: String, val posterUrl: String?, val watchedMs: Long, val item: MediaItem)

data class WatchStats(
    val watchedMs: Long,
    val finishedCount: Int,
    val titleCount: Int,
    val topTitles: List<TopTitle>,
    val recentPlayedCount: Int = 0,
    val recentTitleCount: Int = 0,
    val playedCount: Int = 0,
    val finishedEpisodes: Int = 0,
    val finishedMovies: Int = 0,
    val activity: ActivityStats? = null,
) {
    val recentDays: Int get() = RECENT_DAYS
}

data class HistoryEntry(val entry: ContinueWatchingEntry, val watchedAtEpochMillis: Long) {
    val key: String get() = "${entry.item.sourceProviderId}/${entry.item.id}"
}

class PlaybackProgressRepository(
    private val dao: PlaybackProgressDao,
    private val activityDao: WatchActivityDao? = null,
    private val settings: SettingsRepository? = null,
    private val adultContent: AdultContentRepository? = null,
) {
    private val hiddenSources: Flow<HiddenSources> get() = adultContent?.hiddenSources ?: flowOf(HiddenSources())

    private val watchedRatio: Float
        get() = (settings?.preferences?.value?.watchedPercent ?: DEFAULT_WATCHED_PERCENT) / 100f

    private val watchedRatios: Flow<Float> =
        settings?.preferences?.map { it.watchedPercent / 100f }?.distinctUntilChanged() ?: flowOf(WatchProgress.WATCHED_RATIO)

    private fun PlaybackProgressEntity.progress(ratio: Float = watchedRatio) =
        WatchProgress(positionMs, durationMs, updatedAtEpochMillis, ratio)

    private val seedLock = Mutex()
    private var seedChecked = false

    private suspend fun seedActivityIfNeeded() {
        val activity = activityDao ?: return
        if (seedChecked) return
        seedLock.withLock {
            if (seedChecked) return
            if (activity.count() == 0) {
                val estimate = WatchActivity.estimateFrom(dao.observeAll().first())
                if (estimate.isNotEmpty()) activity.upsertAll(estimate)
            }
            seedChecked = true
        }
    }

    private suspend fun recordActivity(previous: PlaybackProgressEntity, entity: PlaybackProgressEntity, now: Long) {
        val activity = activityDao ?: return
        val watched = WatchActivity.watchedBetween(previous.positionMs, previous.updatedAtEpochMillis, entity.positionMs, now)
        if (watched <= 0) return
        val (day, hour) = WatchActivity.dayAndHour(now)
        val titleId = WatchActivity.titleId(entity)
        val current = activity.get(day, hour, entity.providerId, titleId)
        activity.upsert(
            WatchActivityEntity(
                day = day,
                hour = hour,
                providerId = entity.providerId,
                titleId = titleId,
                title = WatchActivity.titleName(entity),
                watchedMs = (current?.watchedMs ?: 0L) + watched,
                updatedAtEpochMillis = now,
            ),
        )
    }

    fun observeHistory(): Flow<List<HistoryEntry>> =
        combine(dao.observeHistory(), hiddenSources) { entities, hidden ->
            entities.filterNot { it.providerId in hidden }.map { HistoryEntry(it.toEntry(), it.updatedAtEpochMillis) }
        }

    fun observeStats(): Flow<WatchStats> {
        val activity = activityDao?.observeAll()?.onStart { seedActivityIfNeeded() } ?: flowOf(emptyList())
        return combine(dao.observeAll(), activity, watchedRatios, hiddenSources) { entities, activityRows, ratio, hidden ->
            statsOf(entities.filterNot { it.providerId in hidden }, activityRows.filterNot { it.providerId in hidden }, ratio)
        }
    }

    private fun statsOf(entities: List<PlaybackProgressEntity>, activityRows: List<WatchActivityEntity>, ratio: Float): WatchStats {
        val played = entities.filter { it.durationMs > 0 }
        val titleOf = { row: PlaybackProgressEntity -> row.seriesTitle ?: row.title.substringBefore(TITLE_SEPARATOR) }
        val rowsByTitle = played.groupBy(titleOf)
        val byTitle = rowsByTitle.mapValues { (_, rows) -> rows.sumOf { it.positionMs.coerceAtMost(it.durationMs) } }
        val recentFrom = currentTimeMillis() - RECENT_DAYS * 86_400_000L
        val recent = played.filter { it.updatedAtEpochMillis >= recentFrom }
        val finished = played.filter { it.progress(ratio).isWatched }
        val finishedMovies = finished.count { mediaType(it.type) == MediaType.MOVIE }
        return WatchStats(
            watchedMs = byTitle.values.sum(),
            finishedCount = finished.size,
            titleCount = byTitle.size,
            topTitles = byTitle.entries.sortedByDescending { it.value }.take(TOP_TITLES).map { (title, ms) ->
                val entry = rowsByTitle.getValue(title).maxBy { it.updatedAtEpochMillis }.toEntry()
                TopTitle(
                    title = title,
                    posterUrl = entry.series?.posterUrl ?: entry.item.posterUrl,
                    watchedMs = ms,
                    item = entry.series ?: entry.item,
                )
            },
            recentPlayedCount = recent.size,
            recentTitleCount = recent.map(titleOf).distinct().size,
            playedCount = played.size,
            finishedEpisodes = finished.size - finishedMovies,
            finishedMovies = finishedMovies,
        ).withActivity(activityRows, entities)
    }

    private fun WatchStats.withActivity(rows: List<WatchActivityEntity>, entities: List<PlaybackProgressEntity>): WatchStats {
        if (rows.isEmpty()) return this
        val latestByTitle = entities.filter { it.durationMs > 0 }
            .groupBy { it.providerId to WatchActivity.titleId(it) }
            .mapValues { (_, titleRows) -> titleRows.maxBy { it.updatedAtEpochMillis }.toEntry() }
        val top = rows.groupBy { it.providerId to it.titleId }
            .mapValues { (_, titleRows) -> titleRows.sumOf { it.watchedMs } }
            .entries.sortedByDescending { it.value }
            .mapNotNull { (key, ms) ->
                val entry = latestByTitle[key] ?: return@mapNotNull null
                TopTitle(entry.title, entry.series?.posterUrl ?: entry.item.posterUrl, ms, entry.series ?: entry.item)
            }
            .take(TOP_TITLES)
        val activity = WatchActivity.stats(rows, today())
        return copy(watchedMs = activity.totalMs, topTitles = top.ifEmpty { topTitles }, activity = activity)
    }

    suspend fun hideFromHistory(entry: HistoryEntry) {
        dao.hideFromHistory(entry.entry.item.sourceProviderId, entry.entry.item.id)
    }

    suspend fun hideFromHistory(entries: List<HistoryEntry>) {
        entries.forEach { hideFromHistory(it) }
    }

    suspend fun restoreToHistory(entries: List<HistoryEntry>) {
        entries.forEach { dao.showInHistory(it.entry.item.sourceProviderId, it.entry.item.id) }
    }

    suspend fun clearHistory() = dao.hideAllFromHistory()

    fun observeContinueWatching(): Flow<List<ContinueWatchingEntry>> =
        combine(dao.observeRecent(), watchedRatios, hiddenSources) { entities, ratio, hidden ->
            entities
                .filterNot { it.providerId in hidden }
                .distinctBy { Triple(it.providerId, it.seriesId ?: it.title.substringBefore(TITLE_SEPARATOR), it.version) }
                .filterNot { it.hiddenFromContinueWatching || it.progress(ratio).isWatched }
                .map { it.toEntry() }
        }

    suspend fun resumePositionMs(item: MediaItem): Long {
        val entity = dao.get(item.sourceProviderId, item.id) ?: return 0L
        return if (entity.progress().isWatched) 0L else entity.positionMs
    }

    suspend fun save(item: MediaItem, positionMs: Long, durationMs: Long, context: SeriesContext? = null) {
        if (durationMs <= 0) return
        seedActivityIfNeeded()
        val previous = dao.get(item.sourceProviderId, item.id)
        val played = previous == null || abs(positionMs - previous.positionMs) >= UNHIDE_MIN_PROGRESS_MS ||
            previous.durationMs != durationMs
        val entity = PlaybackProgressEntity(
            providerId = item.sourceProviderId,
            itemId = item.id,
            title = item.title,
            posterUrl = item.posterUrl,
            type = item.type.name,
            positionMs = positionMs,
            durationMs = durationMs,
            updatedAtEpochMillis = currentTimeMillis(),
            seriesId = context?.series?.id ?: previous?.seriesId,
            seriesTitle = context?.series?.title ?: previous?.seriesTitle,
            seriesPosterUrl = context?.series?.posterUrl ?: previous?.seriesPosterUrl,
            seriesBackdropUrl = context?.series?.backdropUrl ?: previous?.seriesBackdropUrl,
            seriesType = context?.series?.type?.name ?: previous?.seriesType,
            version = if (context != null) context.version else previous?.version,
            episodeLabel = context?.episodeLabel ?: previous?.episodeLabel,
            hiddenFromContinueWatching = !played && previous?.hiddenFromContinueWatching == true,
            hiddenFromHistory = !played && previous?.hiddenFromHistory == true,
        )
        if (previous != null && entity.copy(updatedAtEpochMillis = previous.updatedAtEpochMillis) == previous) return
        dao.upsert(entity)
        if (previous != null) recordActivity(previous, entity, entity.updatedAtEpochMillis)
    }

    suspend fun isWatched(providerId: String, itemId: String): Boolean =
        dao.get(providerId, itemId)?.progress()?.isWatched == true

    fun observeProgress(providerId: String): Flow<Map<String, WatchProgress>> =
        combine(dao.observeByProvider(providerId), watchedRatios) { entities, ratio ->
            entities.associate { it.itemId to it.progress(ratio) }
        }

    suspend fun markWatched(items: List<MediaItem>) {
        items.forEach { item ->
            val duration = dao.get(item.sourceProviderId, item.id)?.durationMs?.takeIf { it > 0 } ?: 1L
            save(item, positionMs = duration, durationMs = duration)
        }
    }

    suspend fun hideFromContinueWatching(entry: ContinueWatchingEntry) {
        dao.hideFromContinueWatching(entry.item.sourceProviderId, entry.item.id)
    }

    suspend fun markUnwatched(item: MediaItem) {
        dao.delete(item.sourceProviderId, item.id)
    }

    private fun PlaybackProgressEntity.toEntry() = ContinueWatchingEntry(
        item = MediaItem(
            id = itemId,
            sourceProviderId = providerId,
            type = mediaType(type),
            title = title,
            posterUrl = posterUrl,
            backdropUrl = null,
            year = null,
        ),
        positionMs = positionMs,
        durationMs = durationMs,
        series = seriesId?.let { id ->
            MediaItem(
                id = id,
                sourceProviderId = providerId,
                type = mediaType(seriesType ?: type),
                title = seriesTitle ?: title,
                posterUrl = seriesPosterUrl,
                backdropUrl = seriesBackdropUrl,
                year = null,
            )
        },
        version = version,
        episodeLabel = episodeLabel,
    )

    private fun mediaType(name: String) = runCatching { MediaType.valueOf(name) }.getOrDefault(MediaType.MOVIE)
}
