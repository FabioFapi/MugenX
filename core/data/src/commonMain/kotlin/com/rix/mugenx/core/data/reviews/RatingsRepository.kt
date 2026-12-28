package com.rix.mugenx.core.data.reviews

import kotlinx.coroutines.flow.getAndUpdate
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.rix.mugenx.core.common.currentLocaleTag
import com.rix.mugenx.core.common.currentTimeMillis
import com.rix.mugenx.core.common.ioDispatcher
import com.rix.mugenx.core.data.anilist.AniListApi
import com.rix.mugenx.core.data.anilist.AniListScoreCandidate
import com.rix.mugenx.core.data.myanimelist.MyAnimeListApi
import com.rix.mugenx.core.data.tmdb.TmdbKind
import com.rix.mugenx.core.data.tmdb.TmdbMatching
import com.rix.mugenx.core.data.tmdb.TmdbApi
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.model.MediaType
import com.rix.mugenx.core.network.AnimeRatingOption
import com.rix.mugenx.core.network.SettingsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The score shown for a title everywhere (Home, Search, details…): the one of the first platform
 * in [ratingOrder] that has it, or the mean of AniList and MyAnimeList when the settings ask for
 * both; the extension's own score when none knows the title.
 *
 * Titles in lists only have a name, year and type, so they are looked up by title when their
 * card is on screen: anime on AniList (several titles per request, within its rate limit), which
 * also gives the id for MyAnimeList, asked only when its score is needed; films and series on TMDB (a few
 * requests at a time). The details screen replaces that with the scores found through the
 * extension's exact ids ([putExact]). Each platform's score is kept apart, "not found" too, on
 * disk for a week, so a title is looked up once and changing the preferred platform only asks for
 * what is missing.
 */
class RatingsRepository(
    private val store: DataStore<Preferences>,
    private val tmdb: TmdbApi,
    private val aniList: AniListApi,
    private val myAnimeList: MyAnimeListApi,
    settings: SettingsRepository,
) {
    private data class Entry(val scores: Map<ReviewSource, Double?>, val malId: Int?, val savedAt: Long)

    private val preferences = settings.preferences

    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)
    private val entries = MutableStateFlow<Map<String, Entry>>(emptyMap())
    private val loaded = CompletableDeferred<Unit>()
    private val unsaved = MutableStateFlow<Map<String, Entry>>(emptyMap())
    private val saveRequests = Channel<Unit>(Channel.CONFLATED)
    private val inFlight = mutableSetOf<String>()
    private val failedAt = mutableMapOf<String, Long>()
    private val lock = Mutex()
    private val tmdbPermits = Semaphore(TMDB_PARALLEL)
    private val malPermits = Semaphore(MAL_PARALLEL)

    private class AniListRequest(val query: String, val result: CompletableDeferred<List<AniListScoreCandidate>?>)

    private val aniListQueue = Channel<AniListRequest>(Channel.UNLIMITED)

    init {
        scope.launch {
            val now = currentTimeMillis()
            val saved = runCatching { store.data.first() }.getOrNull()?.asMap().orEmpty()
            entries.value = saved
                .mapNotNull { (key, value) -> decode(value as? String)?.let { key.name to it } }
                .filter { (_, e) -> now - e.savedAt < ttl(e) }
                .toMap()
            loaded.complete(Unit)
            deleteSaved(saved.filterKeys { it.name !in entries.value })
        }
        scope.launch { aniListWorker() }
        scope.launch { saveWorker() }
    }

    val animeRating: Flow<AnimeRatingOption> = preferences.map { it.animeRating }.distinctUntilChanged()

    fun observe(item: MediaItem): Flow<Double?> {
        val key = key(item)
        return combine(entries, animeRating) { all, anime -> all[key]?.pick(item.type, anime) }.distinctUntilChanged()
    }

    fun cached(item: MediaItem): Double? = entries.value[key(item)]?.pick(item.type, preferences.value.animeRating)

    fun request(item: MediaItem) {
        if (item.type == MediaType.EPISODE || item.title.isBlank()) return
        val key = key(item)
        scope.launch {
            loaded.await()
            val now = currentTimeMillis()
            val order = listOrder(item.type)
            val averaged = averagedSources(item.type, preferences.value.animeRating)
            if (fresh(key)?.let { missingSource(order, averaged, it.scores) == null } == true) return@launch
            val claimed = lock.withLock {
                val failed = failedAt[key]
                if (failed != null && now - failed < RETRY_AFTER_FAILURE_MS) false else inFlight.add(key)
            }
            if (!claimed) return@launch
            try {
                lookUp(item, order, averaged, key)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                lock.withLock { failedAt[key] = currentTimeMillis() }
            } finally {
                lock.withLock { inFlight.remove(key) }
            }
        }
    }

    fun putExact(item: MediaItem, scores: Map<ReviewSource, Double?>, malId: Int?) {
        if (scores.isEmpty()) return
        scope.launch {
            loaded.await()
            merge(key(item), scores, malId)
        }
    }

    private fun Entry.pick(type: MediaType, anime: AnimeRatingOption): Double? =
        chosenScore(type, anime, scores)

    private fun listOrder(type: MediaType): List<ReviewSource> = when (type) {
        MediaType.ANIME -> ratingOrder(type, preferences.value.animeRating)
            .filter { it != ReviewSource.MYANIMELIST || myAnimeList.enabled }
        else -> listOf(ReviewSource.TMDB)
    }

    private fun fresh(key: String): Entry? = entries.value[key]?.takeIf { currentTimeMillis() - it.savedAt < ttl(it) }

    private suspend fun lookUp(item: MediaItem, order: List<ReviewSource>, averaged: Set<ReviewSource>, key: String) {
        val known = fresh(key)
        val found = mutableMapOf<ReviewSource, Double?>()
        var malId = known?.malId
        suspend fun scoreOf(source: ReviewSource): Double? {
            if (known != null && source in known.scores) return known.scores[source]
            if (source in found) return found[source]
            val score = when (source) {
                ReviewSource.ANILIST -> {
                    val match = aniListMatch(item)
                    malId = match?.malId ?: malId
                    match?.averageScore?.takeIf { it > 0 }?.let { it / 10.0 }
                }
                ReviewSource.MYANIMELIST -> {
                    if (malId == null) scoreOf(ReviewSource.ANILIST)
                    malId?.let { id -> malPermits.withPermit { myAnimeList.score(id)?.mean } }
                }
                ReviewSource.TMDB -> tmdbScore(item)
            }
            found[source] = score
            return score
        }
        try {
            while (true) {
                val source = missingSource(order, averaged, known?.scores.orEmpty() + found) ?: break
                scoreOf(source)
            }
        } finally {
            if (found.isNotEmpty()) withContext(NonCancellable) { merge(key, found, malId) }
        }
    }

    private fun wanted(item: MediaItem) = TmdbMatching.Wanted(
        titles = listOf(item.title, TmdbMatching.cleanTitle(item.title)).distinct(),
        year = item.year,
        animation = item.type == MediaType.ANIME,
    )

    private suspend fun aniListMatch(item: MediaItem): AniListScoreCandidate? {
        val query = TmdbMatching.cleanTitle(item.title)
        val candidates = enqueueAniList(query) ?: error("AniList not available")
        return AniListMatching.best(candidates, query, wanted(item))
    }

    private suspend fun tmdbScore(item: MediaItem): Double? {
        if (!tmdb.enabled) return null
        val query = TmdbMatching.cleanTitle(item.title)
        val wanted = wanted(item)
        val kind = if (item.type == MediaType.MOVIE) TmdbKind.MOVIE else TmdbKind.TV
        val results = tmdbPermits.withPermit { tmdb.search(kind, query, currentLocaleTag()) }
        val match = TmdbMatching.best(results, wanted)?.first ?: TmdbMatching.onlyResult(results, query, wanted)
        return match?.takeIf { it.voteCount >= MIN_TMDB_VOTES }?.voteAverage?.takeIf { it > 0 }
    }

    private suspend fun enqueueAniList(query: String): List<AniListScoreCandidate>? {
        val request = AniListRequest(query, CompletableDeferred())
        aniListQueue.send(request)
        return request.result.await()
    }

    private suspend fun aniListWorker() {
        while (true) {
            val batch = mutableListOf(aniListQueue.receive())
            withTimeoutOrNull(ANILIST_GATHER_MS) {
                while (batch.size < ANILIST_BATCH) batch += aniListQueue.receive()
            }
            val result = runCatching { aniList.searchScores(batch.map { it.query }) }
                .onFailure { if (it is CancellationException) throw it }
            batch.forEachIndexed { i, request -> request.result.complete(result.getOrNull()?.getOrNull(i)) }
            delay(if (result.isSuccess) ANILIST_SPACING_MS else ANILIST_BACKOFF_MS)
        }
    }

    private suspend fun merge(key: String, scores: Map<ReviewSource, Double?>, malId: Int?) {
        val now = currentTimeMillis()
        val merged = entries.updateAndGet { all ->
            val known = all[key]?.takeIf { now - it.savedAt < ttl(it) }
            all + (key to Entry(known?.scores.orEmpty() + scores, malId ?: known?.malId, now))
        }.getValue(key)
        unsaved.update { it + (key to merged) }
        saveRequests.send(Unit)
    }

    private suspend fun saveWorker() {
        for (request in saveRequests) {
            delay(SAVE_GATHER_MS)
            val batch = unsaved.getAndUpdate { emptyMap() }
            if (batch.isEmpty()) continue
            runCatching { store.edit { prefs -> batch.forEach { (key, entry) -> prefs[stringPreferencesKey(key)] = encode(entry) } } }
                .onFailure { if (it is CancellationException) throw it }
        }
    }

    private suspend fun deleteSaved(expired: Map<Preferences.Key<*>, Any>) {
        if (expired.isEmpty()) return
        runCatching { store.edit { prefs -> expired.forEach { (key, value) -> if (prefs[key] == value) prefs.remove(key) } } }
            .onFailure { if (it is CancellationException) throw it }
    }

    private fun ttl(entry: Entry): Long = if (entry.scores.values.any { it != null }) FOUND_TTL_MS else NOT_FOUND_TTL_MS

    private fun encode(e: Entry): String {
        val scores = e.scores.entries.joinToString(",") { (source, score) -> "${source.name}=${score ?: ""}" }
        return "$FORMAT|${e.savedAt}|${e.malId ?: ""}|$scores"
    }

    private fun decode(value: String?): Entry? {
        val parts = value?.split('|')?.takeIf { it.size == 4 && it[0] == FORMAT } ?: return null
        val scores = parts[3].split(',').mapNotNull { part ->
            val source = ReviewSource.entries.find { it.name == part.substringBefore('=') } ?: return@mapNotNull null
            source to part.substringAfter('=').toDoubleOrNull()
        }.toMap()
        return Entry(scores, parts[2].toIntOrNull(), parts[1].toLongOrNull() ?: return null)
    }

    companion object {
        const val STORE_NAME = "ratings"

        fun key(item: MediaItem): String = "${item.sourceProviderId}/${item.id}"

        private const val FORMAT = "2"
        private const val TMDB_PARALLEL = 4
        private const val SAVE_GATHER_MS = 2_000L
        private const val MAL_PARALLEL = 2
        private const val ANILIST_BATCH = 10
        private const val ANILIST_GATHER_MS = 300L
        private const val ANILIST_SPACING_MS = 3_000L
        private const val ANILIST_BACKOFF_MS = 60_000L
        private const val RETRY_AFTER_FAILURE_MS = 5 * 60_000L
        private const val FOUND_TTL_MS = 7L * 24 * 60 * 60 * 1000
        private const val NOT_FOUND_TTL_MS = 3L * 24 * 60 * 60 * 1000
    }
}
