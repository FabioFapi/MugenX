package com.rix.mugenx.core.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.rix.mugenx.core.common.currentTimeMillis
import com.rix.mugenx.core.data.anilist.AniListApi
import com.rix.mugenx.core.data.anilist.AniListScheduled
import com.rix.mugenx.core.data.metadata.SeasonMapper
import com.rix.mugenx.core.data.tmdb.TmdbMatching
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.model.SearchQuery
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.math.abs
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

/**
 * Every anime that airs in a period, from AniList, and where it is in a source that has no calendar.
 * It starts from what airs instead of from the titles the source shows, so a week costs a few
 * requests to AniList and a search in the source for each anime, the best known first.
 *
 * What a search finds is saved for a month, and that nothing was found for a day, so the searches
 * are done once; one that fails is not saved, and the ones a slow source leaves no time for are done
 * the next time. A title is the same anime only with the same name,
 * season and part, and a year that fits: an anime left out is better than the wrong one.
 */
class AiringAnimeRepository(
    private val aniList: AniListApi,
    private val store: DataStore<Preferences>? = null,
    private val now: () -> Long = ::currentTimeMillis,
) {
    @Serializable
    private data class Place(val item: MediaItem?, val savedAt: Long)

    private class Period(val anime: List<AniListScheduled>, val askedAt: Long)

    private val lock = Mutex()
    private val periods = mutableMapOf<Pair<Long, Long>, Period>()
    private val places = mutableMapOf<String, MutableMap<Int, Place>>()

    suspend fun airing(fromEpochMillis: Long, toEpochMillis: Long): List<AniListScheduled> = lock.withLock {
        val key = fromEpochMillis to toEpochMillis
        periods[key]?.takeIf { now() - it.askedAt in 0 until PERIOD_KEPT_MS }?.let { return it.anime }
        val anime = aniList.airingAnime(fromEpochMillis / 1000, toEpochMillis / 1000)
        periods[key] = Period(anime, now())
        anime
    }

    fun inSource(
        providerId: String,
        anime: List<AniListScheduled>,
        known: List<MediaItem>,
        search: suspend (SearchQuery) -> List<MediaItem>,
    ): Flow<List<Pair<AniListScheduled, MediaItem>>> = flow {
        val saved = placesOf(providerId)
        val wanted = anime.groupBy { it.mediaId }.values.sortedByDescending { it.first().popularity }.take(MAX_ANIME)
        val found = mutableListOf<Pair<AniListScheduled, MediaItem>>()
        val missing = mutableListOf<List<AniListScheduled>>()
        wanted.forEach { episodes ->
            val place = saved[episodes.first().mediaId]?.takeIf { it.isFresh() }
            val item = AiringAnimeMatching.best(episodes.first(), known) ?: place?.item
            if (item != null) found += episodes.map { it to item } else if (place == null) missing += episodes
        }
        if (found.isNotEmpty()) emit(found.toList())
        val deadline = TimeSource.Monotonic.markNow() + SEARCH_BUDGET
        for (group in missing.chunked(PARALLEL_SEARCHES)) {
            if (deadline.hasPassedNow()) break
            val answers = coroutineScope { group.map { episodes -> async { episodes to look(episodes.first(), search) } }.awaitAll() }
            answers.forEach { (episodes, place) ->
                if (place != null) saved[episodes.first().mediaId] = place
                place?.item?.let { item -> found += episodes.map { it to item } }
            }
            save(providerId, saved)
            if (answers.any { it.second?.item != null }) emit(found.toList())
        }
    }

    private suspend fun look(anime: AniListScheduled, search: suspend (SearchQuery) -> List<MediaItem>): Place? {
        var failed = false
        for (name in AiringAnimeMatching.namesToSearch(anime)) {
            val items = try {
                withTimeout(SEARCH_TIMEOUT) { search(SearchQuery(name)) }
            } catch (_: TimeoutCancellationException) {
                return null
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                failed = true
                continue
            }
            AiringAnimeMatching.best(anime, items)?.let { return Place(it, now()) }
        }
        return if (failed) null else Place(null, now())
    }

    private fun Place.isFresh() = now() - savedAt in 0 until if (item != null) FOUND_KEPT_MS else NOT_FOUND_KEPT_MS

    private suspend fun placesOf(providerId: String): MutableMap<Int, Place> = lock.withLock {
        places.getOrPut(providerId) {
            val text = store?.data?.first()?.get(stringPreferencesKey(providerId))
            text?.let { runCatching { json.decodeFromString<Map<Int, Place>>(it) }.getOrNull() }.orEmpty().toMutableMap()
        }
    }

    private suspend fun save(providerId: String, saved: Map<Int, Place>) {
        val text = json.encodeToString(saved.filterValues { it.isFresh() })
        store?.edit { it[stringPreferencesKey(providerId)] = text }
    }

    companion object {
        const val STORE_NAME = "airing_anime"
        private const val MAX_ANIME = 120
        private const val PARALLEL_SEARCHES = 4
        private const val HOUR_MS = 3_600_000L
        private const val PERIOD_KEPT_MS = 3 * HOUR_MS
        private const val FOUND_KEPT_MS = 30 * 24 * HOUR_MS
        private const val NOT_FOUND_KEPT_MS = 24 * HOUR_MS
        private val SEARCH_TIMEOUT = 12.seconds
        private val SEARCH_BUDGET = 25.seconds
        private val json = Json { ignoreUnknownKeys = true }
    }
}

internal object AiringAnimeMatching {
    private data class Key(val name: String, val season: Int, val part: Int)

    private val YEAR = Regex("""\((\d{4})\)""")
    private const val FINAL_SEASON = -1
    private const val MAX_SEARCHES = 3

    fun best(anime: AniListScheduled, items: List<MediaItem>): MediaItem? {
        val main = anime.titles.mapNotNull(::keyOf)
        val synonyms = anime.synonyms.mapNotNull(::keyOf).filter { key -> main.any { it.season == key.season && it.part == key.part } }
        val keys = (main + synonyms).toSet()
        return items
            .filter { keyOf(it.title) in keys }
            .map { it to yearOf(it) }
            .filter { (_, year) -> year == null || anime.year == null || abs(year - anime.year) <= 1 }
            .maxByOrNull { (_, year) -> if (year != null) 1 else 0 }?.first
    }

    fun same(anime: AniListScheduled, item: MediaItem): Boolean = best(anime, listOf(item)) != null

    fun namesToSearch(anime: AniListScheduled): List<String> {
        val names = anime.titles.filter { title -> title.any { it in 'a'..'z' || it in 'A'..'Z' } }.ifEmpty { anime.titles }
        return (names.take(2) + names.take(1).map { SeasonMapper.seasonTitle(withoutYear(it)).base })
            .distinctBy { TmdbMatching.normalize(it) }.take(MAX_SEARCHES)
    }

    private fun keyOf(title: String): Key? {
        val named = SeasonMapper.seasonTitle(withoutYear(title))
        val part = SeasonMapper.partNumber(title)
        val name = TmdbMatching.normalize(named.base).replace(" ", "").ifEmpty { return null }
        return Key(name, named.season ?: if (named.hasMarker && part == null) FINAL_SEASON else 1, part ?: 1)
    }

    private fun withoutYear(title: String) = title.replace(YEAR, " ").trim()

    private fun yearOf(item: MediaItem): Int? = YEAR.find(item.title)?.groupValues?.get(1)?.toInt() ?: item.year
}
