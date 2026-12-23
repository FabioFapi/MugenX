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
import com.rix.mugenx.core.data.tmdb.TmdbKind
import com.rix.mugenx.core.data.tmdb.TmdbMatching
import com.rix.mugenx.core.data.tmdb.TmdbApi
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.model.MediaType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The score shown for a title everywhere (Home, Search, details…): AniList users' score for
 * anime, TMDB users' score for films and series, the extension's own score when neither knows
 * the title.
 *
 * Titles in lists only have a name, year and type, so they are looked up by title when their
 * card is on screen: anime on AniList (several titles per request, within its rate limit), the
 * rest on TMDB (a few requests at a time). The details screen replaces that with the score
 * found through the extension's exact ids ([putExact]). Results, also "not found", are kept on
 * disk for a week, so each title is looked up once.
 */
class RatingsRepository(
    private val store: DataStore<Preferences>,
    private val tmdb: TmdbApi,
    private val aniList: AniListApi,
) {
    private data class Entry(val score: Double?, val source: Char, val savedAt: Long)

    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)
    private val entries = MutableStateFlow<Map<String, Entry>>(emptyMap())
    private val loaded = CompletableDeferred<Unit>()
    private val unsaved = MutableStateFlow<Map<String, Entry>>(emptyMap())
    private val saveRequests = Channel<Unit>(Channel.CONFLATED)
    private val inFlight = mutableSetOf<String>()
    private val failedAt = mutableMapOf<String, Long>()
    private val lock = Mutex()
    private val tmdbPermits = Semaphore(TMDB_PARALLEL)

    private class AniListRequest(val query: String, val result: CompletableDeferred<List<AniListScoreCandidate>?>)

    private val aniListQueue = Channel<AniListRequest>(Channel.UNLIMITED)

    init {
        scope.launch {
            val now = currentTimeMillis()
            entries.value = runCatching { store.data.first() }.getOrNull()?.asMap().orEmpty()
                .mapNotNull { (key, value) -> decode(value as? String)?.let { key.name to it } }
                .filter { (_, e) -> now - e.savedAt < ttl(e) }
                .toMap()
            loaded.complete(Unit)
        }
        scope.launch { aniListWorker() }
        scope.launch { saveWorker() }
    }

    fun observe(item: MediaItem): Flow<Double?> {
        val key = key(item)
        return entries.map { it[key]?.score }.distinctUntilChanged()
    }

    fun cached(item: MediaItem): Double? = entries.value[key(item)]?.score

    fun request(item: MediaItem) {
        if (item.type == MediaType.EPISODE || item.title.isBlank()) return
        val key = key(item)
        scope.launch {
            loaded.await()
            val now = currentTimeMillis()
            entries.value[key]?.let { if (now - it.savedAt < ttl(it)) return@launch }
            val claimed = lock.withLock {
                val failed = failedAt[key]
                if (failed != null && now - failed < RETRY_AFTER_FAILURE_MS) false else inFlight.add(key)
            }
            if (!claimed) return@launch
            try {
                val found = lookUp(item) ?: return@launch
                save(key, found)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                lock.withLock { failedAt[key] = currentTimeMillis() }
            } finally {
                lock.withLock { inFlight.remove(key) }
            }
        }
    }

    fun putExact(item: MediaItem, score: Double?, source: ReviewSource?) {
        scope.launch {
            loaded.await()
            save(key(item), Entry(score, source?.code ?: NONE, currentTimeMillis()))
        }
    }

    private suspend fun lookUp(item: MediaItem): Entry? {
        val wanted = TmdbMatching.Wanted(
            titles = listOf(item.title, TmdbMatching.cleanTitle(item.title)).distinct(),
            year = item.year,
            animation = item.type == MediaType.ANIME,
        )
        val query = TmdbMatching.cleanTitle(item.title)
        val now = currentTimeMillis()
        if (item.type == MediaType.ANIME) {
            val candidates = enqueueAniList(query) ?: return null
            val match = AniListMatching.best(candidates, query, wanted)
            match?.averageScore?.takeIf { it > 0 }?.let { return Entry(it / 10.0, ReviewSource.ANILIST.code, now) }
        }
        if (!tmdb.enabled) return Entry(null, NONE, now)
        val kind = if (item.type == MediaType.MOVIE) TmdbKind.MOVIE else TmdbKind.TV
        val results = tmdbPermits.withPermit { tmdb.search(kind, query, currentLocaleTag()) }
        val match = TmdbMatching.best(results, wanted)?.first ?: TmdbMatching.onlyResult(results, query, wanted)
        val score = match?.takeIf { it.voteCount >= MIN_TMDB_VOTES }?.voteAverage?.takeIf { it > 0 }
        return Entry(score, if (score != null) ReviewSource.TMDB.code else NONE, now)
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

    private suspend fun save(key: String, entry: Entry) {
        entries.update { it + (key to entry) }
        unsaved.update { it + (key to entry) }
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

    private fun ttl(entry: Entry): Long = if (entry.score != null) FOUND_TTL_MS else NOT_FOUND_TTL_MS

    private fun encode(e: Entry) = "${e.source}|${e.score ?: ""}|${e.savedAt}"

    private fun decode(value: String?): Entry? {
        val parts = value?.split('|')?.takeIf { it.size == 3 } ?: return null
        return Entry(
            score = parts[1].toDoubleOrNull(),
            source = parts[0].firstOrNull() ?: NONE,
            savedAt = parts[2].toLongOrNull() ?: return null,
        )
    }

    private val ReviewSource.code: Char get() = when (this) {
        ReviewSource.ANILIST -> 'A'
        ReviewSource.MYANIMELIST -> 'M'
        ReviewSource.TMDB -> 'T'
    }

    companion object {
        const val STORE_NAME = "ratings"

        fun key(item: MediaItem): String = "${item.sourceProviderId}/${item.id}"

        private const val NONE = 'N'
        private const val TMDB_PARALLEL = 4
        private const val SAVE_GATHER_MS = 2_000L
        private const val MIN_TMDB_VOTES = 3
        private const val ANILIST_BATCH = 10
        private const val ANILIST_GATHER_MS = 300L
        private const val ANILIST_SPACING_MS = 3_000L
        private const val ANILIST_BACKOFF_MS = 60_000L
        private const val RETRY_AFTER_FAILURE_MS = 5 * 60_000L
        private const val FOUND_TTL_MS = 7L * 24 * 60 * 60 * 1000
        private const val NOT_FOUND_TTL_MS = 3L * 24 * 60 * 60 * 1000
    }
}
