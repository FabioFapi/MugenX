package com.rix.mugenx.core.data

import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.Flow
import com.rix.mugenx.core.model.MediaDetails
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.model.MediaType
import com.rix.mugenx.core.model.ScheduledRelease
import com.rix.mugenx.core.common.toLocalDateTime
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.datetime.TimeZone

/**
 * Calendar of a source that publishes none (or nothing for the week), so the Calendar works with
 * every source. It is built from the series the user follows on that source (library and Continue
 * watching) and the ones the source shows in its Home sections (its catalog), followed ones first:
 * - when the plugin fills them, the details give the next episode's airing time and the air
 *   dates of the episodes;
 * - otherwise the title is tied to AniList (anime with an AniList/MyAnimeList id, exact airing
 *   times) or TMDB (every series, air days), as ratings and reviews are
 *   ([ExternalScheduleRepository]);
 * - the new-episode check of saved titles adds the episodes it found, on the day it found them.
 * An anime source that can be searched also gets every anime of the week that it has, whether the user follows it or not:
 * AniList says what airs and the source is searched for it. Those have an exact time, so they take the
 * place of what was found otherwise for the same title.
 * Tapping a release opens the title on the source. Catalog and details are cached for the session;
 * the details that could not be loaded are asked again only with retryFailed.
 *
 * Every title costs a page of the source and often a TMDB search, heavy work for a TV: the followed
 * ones come first and are shown at once, then the catalog's, fewer at a time. [followed] gives only
 * the first ones, as slowly as the catalog's: Home asks for them while it is loading its own rows.
 */
class DerivedCalendar(
    private val aggregator: ProviderAggregator,
    private val externalSchedule: ExternalScheduleRepository,
) {
    private val catalogCache = mutableMapOf<String, List<MediaItem>>()
    private val detailsCache = mutableMapOf<String, MediaDetails?>()

    fun build(
        providerId: String,
        followedTitles: List<MediaItem>,
        updates: List<TitleUpdate>,
        fromEpochMillis: Long,
        toEpochMillis: Long,
        zone: TimeZone,
        language: String,
        retryFailed: Boolean = false,
    ): Flow<List<ScheduledRelease>> = flow {
        if (retryFailed) detailsCache.values.removeAll { it == null }
        val window = fromEpochMillis until toEpochMillis
        val series = followedTitles.filter { it.type != MediaType.MOVIE }.distinctBy { it.id }.take(MAX_TITLES)
        val followed = releases(series, FOLLOWED_PARALLEL, window, zone, language)
        val first = withUpdates(followed, updates, window)
        if (first.isNotEmpty()) emit(first)

        val catalog = catalog(providerId)
        var airing = emptyList<ScheduledRelease>()
        val searchable = aggregator.searchableProviders().first().any { it.id == providerId }
        if (searchable && catalog.count { it.type == MediaType.ANIME } * 2 > catalog.size) {
            externalSchedule.airingInSource(providerId, series + catalog, fromEpochMillis, toEpochMillis) { aggregator.searchProvider(providerId, it).items }
                .collect { found ->
                    airing = found
                    emit(withUpdates(airing.andOthersOf(followed), updates, window))
                }
        }

        val known = (series + airing.map { it.item }).mapTo(mutableSetOf()) { it.id }
        val others = catalog.take(MAX_CATALOG_TITLES)
            .filter { it.type != MediaType.MOVIE && known.add(it.id) }
            .take(MAX_TITLES - series.size)
        emit(withUpdates(airing.andOthersOf(followed + releases(others, CATALOG_PARALLEL, window, zone, language)), updates, window))
    }

    private fun List<ScheduledRelease>.andOthersOf(more: List<ScheduledRelease>): List<ScheduledRelease> {
        val ids = mapTo(mutableSetOf()) { it.item.id }
        return this + more.filter { it.item.id !in ids }
    }

    suspend fun followed(
        titles: List<MediaItem>,
        fromEpochMillis: Long,
        toEpochMillis: Long,
        zone: TimeZone,
        language: String,
    ): List<ScheduledRelease> =
        releases(titles.filter { it.type != MediaType.MOVIE }.distinctBy { it.id }, CATALOG_PARALLEL, fromEpochMillis until toEpochMillis, zone, language)

    fun unanswered(titles: List<MediaItem>): List<MediaItem> = titles.filter { title ->
        val key = "${title.sourceProviderId}/${title.id}"
        detailsCache.containsKey(key) && detailsCache[key] == null
    }

    private suspend fun catalog(providerId: String): List<MediaItem> = catalogCache[providerId] ?: run {
        val found = withTimeoutOrNull(CATALOG_TIMEOUT_MS) { runCatching { aggregator.homeCatalogOf(providerId) }.getOrNull() }.orEmpty()
        currentCoroutineContext().ensureActive()
        if (found.isNotEmpty()) catalogCache[providerId] = found
        found
    }

    private suspend fun releases(titles: List<MediaItem>, parallel: Int, window: LongRange, zone: TimeZone, language: String): List<ScheduledRelease> = coroutineScope {
        if (titles.isEmpty()) return@coroutineScope emptyList()
        val permits = Semaphore(parallel)
        val allDetails = titles.map { title -> async { permits.withPermit { details(title) } } }.awaitAll().filterNotNull()
        val own = allDetails.associateWith { releasesOf(it, window, zone) }
        val external = externalSchedule.releases(
            titles = own.filterValues { it.isEmpty() }.keys.toList(),
            fromEpochMillis = window.first,
            toEpochMillis = window.last + 1,
            zone = zone,
            language = language,
        )
        own.values.flatten() + external
    }

    private fun withUpdates(fromDetails: List<ScheduledRelease>, updates: List<TitleUpdate>, window: LongRange): List<ScheduledRelease> {
        val fromUpdates = updates
            .filter { it.foundAtEpochMillis in window }
            .map { update ->
                ScheduledRelease(
                    item = update.item,
                    airingAtEpochMillis = update.foundAtEpochMillis,
                    hasTime = false,
                    note = update.lastEpisodeLabel,
                )
            }
        val known = fromDetails.map { it.item.id }.toSet()
        return fromDetails + fromUpdates.filter { it.item.id !in known }
    }

    private fun releasesOf(details: MediaDetails, window: LongRange, zone: TimeZone): List<ScheduledRelease> {
        val episodes = details.seasons.flatMap { it.episodes }
        val lastNumber = episodes.maxOfOrNull { it.episodeNumber }
        val dated = episodes
            .filter { episode -> episode.airDateEpochMillis?.let { it in window } == true }
            .map { episode ->
                val at = episode.airDateEpochMillis!!
                val time = at.toLocalDateTime(zone).time
                ScheduledRelease(
                    item = details.item,
                    airingAtEpochMillis = at,
                    hasTime = time.hour != 0 || time.minute != 0,
                    episodeNumber = episode.episodeNumber,
                    note = episode.title,
                )
            }
        val next = details.nextEpisodeAtEpochMillis
            ?.takeIf { it in window && dated.none { release -> release.airingAtEpochMillis == it } }
            ?.let { at -> ScheduledRelease(item = details.item, airingAtEpochMillis = at, episodeNumber = lastNumber?.plus(1)) }
        return dated + listOfNotNull(next)
    }

    private suspend fun details(title: MediaItem): MediaDetails? {
        val key = "${title.sourceProviderId}/${title.id}"
        if (detailsCache.containsKey(key)) return detailsCache[key]
        val details = withTimeoutOrNull(DETAILS_TIMEOUT_MS) { runCatching { aggregator.loadDetails(title) }.getOrNull() }
        currentCoroutineContext().ensureActive()
        detailsCache[key] = details
        return details
    }

    private companion object {
        const val MAX_TITLES = 60
        const val MAX_CATALOG_TITLES = 40
        const val CATALOG_TIMEOUT_MS = 30_000L
        const val FOLLOWED_PARALLEL = 4
        const val CATALOG_PARALLEL = 2
        const val DETAILS_TIMEOUT_MS = 15_000L
    }
}
