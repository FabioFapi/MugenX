package com.rix.mugenx.core.data

import com.rix.mugenx.core.common.AppLog
import com.rix.mugenx.core.common.toEpochMillis
import com.rix.mugenx.core.common.toLocalDate
import com.rix.mugenx.core.data.anilist.AniListApi
import com.rix.mugenx.core.data.anilist.AniListScheduled
import com.rix.mugenx.core.data.tmdb.TmdbEpisodeDto
import com.rix.mugenx.core.data.tmdb.TmdbKind
import com.rix.mugenx.core.data.tmdb.TmdbApi
import com.rix.mugenx.core.data.tmdb.TmdbTitleMatcher
import com.rix.mugenx.core.model.MediaDetails
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.model.MediaType
import com.rix.mugenx.core.model.ScheduledRelease
import com.rix.mugenx.core.model.SearchQuery
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atTime
import kotlinx.datetime.minus
import kotlinx.datetime.plus

/**
 * Release dates of titles from sources that publish no calendar, taken from the same external
 * sites as ratings and reviews:
 * - AniList, for anime whose extension gives an AniList or MyAnimeList id: the exact airing time
 *   of each episode (all the titles in a couple of requests);
 * - AniList again, for the other anime: the ones that air in the period, matched by name
 *   ([AiringAnimeRepository]), which also gives the anime of a source that the user does not follow;
 * - TMDB (with a key), for every other series: the title is tied to TMDB as reviews do
 *   ([TmdbTitleMatcher]), then the air dates of the episodes around the week are read. TMDB
 *   gives a day without a time, so those releases have hasTime = false (noon of that day).
 *
 * Matches are kept for the session and [TmdbApi] saves its answers, so moving between weeks costs little.
 */
class ExternalScheduleRepository(
    private val tmdb: TmdbApi,
    private val aniList: AniListApi,
    private val airingAnime: AiringAnimeRepository = AiringAnimeRepository(aniList),
) {
    private val matcher = TmdbTitleMatcher(tmdb)
    private val mutex = Mutex()
    private val tmdbIds = mutableMapOf<String, Int?>()
    private val semaphore = Semaphore(MAX_PARALLEL)

    suspend fun releases(
        titles: List<MediaDetails>,
        fromEpochMillis: Long,
        toEpochMillis: Long,
        zone: TimeZone,
        language: String,
    ): List<ScheduledRelease> = coroutineScope {
        val shows = titles.filter { it.item.type != MediaType.MOVIE }.distinctBy { key(it) }
        val (anime, others) = shows.partition { it.externalIds.aniList != null || it.externalIds.myAnimeList != null }
        val fromAniList = runCatching { aniListReleases(anime, fromEpochMillis, toEpochMillis) }
            .onFailure { if (it is CancellationException) throw it }
            .onFailure { AppLog.w(TAG, "AniList airing times not available", it) }
        val byName = byName(others.filter { it.item.type == MediaType.ANIME }, fromEpochMillis, toEpochMillis)
        val named = byName.mapTo(mutableSetOf()) { it.item.id to it.item.sourceProviderId }
        val viaTmdb = (if (fromAniList.isSuccess) others else shows).filter { (it.item.id to it.item.sourceProviderId) !in named }
        val fromTmdb = if (tmdb.enabled) {
            viaTmdb.map { details ->
                async {
                    semaphore.withPermit {
                        runCatching { tmdbReleases(details, fromEpochMillis, toEpochMillis, zone, language) }
                            .onFailure { if (it is CancellationException) throw it }
                            .getOrDefault(emptyList())
                    }
                }
            }.awaitAll().flatten()
        } else {
            emptyList()
        }
        fromAniList.getOrDefault(emptyList()) + byName + fromTmdb
    }

    fun airingInSource(
        providerId: String,
        known: List<MediaItem>,
        fromEpochMillis: Long,
        toEpochMillis: Long,
        search: suspend (SearchQuery) -> List<MediaItem>,
    ): Flow<List<ScheduledRelease>> = flow {
        val anime = airing(fromEpochMillis, toEpochMillis)
        emitAll(airingAnime.inSource(providerId, anime, known, search).map { found -> found.map { (airing, item) -> airing.release(item) } })
    }

    private suspend fun airing(from: Long, to: Long): List<AniListScheduled> =
        try {
            airingAnime.airing(from, to).filter { it.airingAtSeconds * 1000 in from until to }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.w(TAG, "AniList schedule not available", e)
            emptyList()
        }

    private suspend fun byName(anime: List<MediaDetails>, from: Long, to: Long): List<ScheduledRelease> {
        if (anime.isEmpty()) return emptyList()
        val airing = airing(from, to)
        return anime.flatMap { details -> airing.filter { AiringAnimeMatching.same(it, details.item) }.map { it.release(details.item) } }
    }

    private fun AniListScheduled.release(item: MediaItem) =
        ScheduledRelease(item = item, airingAtEpochMillis = airingAtSeconds * 1000, hasTime = true, episodeNumber = episode)

    private suspend fun aniListReleases(anime: List<MediaDetails>, from: Long, to: Long): List<ScheduledRelease> {
        if (anime.isEmpty()) return emptyList()
        val byAniList = anime.mapNotNull { d -> d.externalIds.aniList?.let { it to d } }.toMap()
        val byMal = anime.filter { it.externalIds.aniList == null }.mapNotNull { d -> d.externalIds.myAnimeList?.let { it to d } }.toMap()
        val airings = aniList.airingSchedules(byAniList.keys.toList(), byMal.keys.toList(), from / 1000, to / 1000)
        return airings.mapNotNull { airing ->
            val details = byAniList[airing.mediaId] ?: airing.malId?.let(byMal::get) ?: return@mapNotNull null
            val at = airing.airingAtSeconds * 1000
            if (at !in from until to) return@mapNotNull null
            ScheduledRelease(item = details.item, airingAtEpochMillis = at, hasTime = true, episodeNumber = airing.episode)
        }
    }

    private suspend fun tmdbReleases(details: MediaDetails, from: Long, to: Long, zone: TimeZone, language: String): List<ScheduledRelease> {
        val id = tmdbId(details, language) ?: return emptyList()
        val show = orNull { tmdb.tvAiring(id, language) } ?: return emptyList()
        val near = listOfNotNull(show.nextEpisode, show.lastEpisode)
        val firstDay = dayOf(from, zone).minus(NEAR_DAYS, DateTimeUnit.DAY)
        val lastDay = dayOf(to, zone).plus(NEAR_DAYS, DateTimeUnit.DAY)
        val seasonNumbers = near.filter { ep -> ep.date()?.let { it in firstDay..lastDay } == true }.map { it.seasonNumber }.distinct()
        val episodes = seasonNumbers.flatMap { season ->
            orNull { tmdb.season(id, season, language).episodes }.orEmpty()
                .map { it.copy(seasonNumber = season) }
        }.ifEmpty { near }
        return episodes.distinctBy { it.seasonNumber to it.episodeNumber }.mapNotNull { episode ->
            val day = episode.date() ?: return@mapNotNull null
            val at = day.atTime(LocalTime(12, 0)).toEpochMillis(zone)
            if (at !in from until to) return@mapNotNull null
            ScheduledRelease(
                item = details.item,
                airingAtEpochMillis = at,
                hasTime = false,
                episodeNumber = episode.episodeNumber,
                note = listOfNotNull("S${episode.seasonNumber}", episode.name?.takeUnless { it.isBlank() || it.isOnlyTheNumber(episode.episodeNumber) }).joinToString(" · "),
            )
        }
    }

    private fun String.isOnlyTheNumber(number: Int): Boolean =
        trim().split(' ').let { words -> words.size == 2 && words[1] == number.toString() && words[0].all { it.isLetter() } }

    private suspend fun tmdbId(details: MediaDetails, language: String): Int? {
        val key = key(details)
        mutex.withLock { if (tmdbIds.containsKey(key)) return tmdbIds[key] }
        val match = matcher.match(details, language, aniTitles = null)
        val id = match?.takeIf { it.first == TmdbKind.TV }?.second?.id
        mutex.withLock {
            tmdbIds[key] = id
            if (tmdbIds.size > CACHE_SIZE) tmdbIds.remove(tmdbIds.keys.first())
        }
        return id
    }

    private suspend fun <T> orNull(load: suspend () -> T): T? =
        runCatching { load() }.onFailure { if (it is CancellationException) throw it }.getOrNull()

    private fun TmdbEpisodeDto.date(): LocalDate? = airDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

    private fun dayOf(epochMillis: Long, zone: TimeZone): LocalDate = epochMillis.toLocalDate(zone)

    private fun key(details: MediaDetails) = "${details.item.sourceProviderId}/${details.item.id}"

    private companion object {
        const val TAG = "ExternalSchedule"
        const val MAX_PARALLEL = 4
        const val CACHE_SIZE = 400
        const val NEAR_DAYS = 45
    }
}
