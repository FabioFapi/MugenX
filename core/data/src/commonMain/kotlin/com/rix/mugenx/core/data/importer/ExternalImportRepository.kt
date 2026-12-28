package com.rix.mugenx.core.data.importer

import com.rix.mugenx.core.common.ioDispatcher
import com.rix.mugenx.core.data.LibraryCategoryRepository
import com.rix.mugenx.core.data.LibraryRepository
import com.rix.mugenx.core.data.LibraryStatus
import com.rix.mugenx.core.data.PlaybackProgressRepository
import com.rix.mugenx.core.data.ProviderAggregator
import com.rix.mugenx.core.data.SeriesContext
import com.rix.mugenx.core.data.anilist.AniListRepository
import com.rix.mugenx.core.data.anilist.AniListStatus
import com.rix.mugenx.core.data.kitsu.KitsuRepository
import com.rix.mugenx.core.data.kitsu.KitsuStatus
import com.rix.mugenx.core.data.myanimelist.MyAnimeListRepository
import com.rix.mugenx.core.data.myanimelist.MyAnimeListStatus
import com.rix.mugenx.core.data.simkl.SimklKind
import com.rix.mugenx.core.data.simkl.SimklRef
import com.rix.mugenx.core.data.simkl.SimklRepository
import com.rix.mugenx.core.data.simkl.SimklStatus
import com.rix.mugenx.core.data.tmdb.TmdbMatching
import com.rix.mugenx.core.model.Episode
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.model.MediaType
import com.rix.mugenx.core.model.SearchQuery
import com.rix.mugenx.core.resources.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import org.jetbrains.compose.resources.getString

/**
 * Import of another app's backup (ExternalBackups) into MugenX:
 *
 * 1. [match]: each title is searched on the enabled providers and the results are scored like
 *    the TMDB matching (title similarity, year, animation). A clear winner is chosen by itself;
 *    the others are left to the user, with the best candidates.
 * 2. [apply]: for every title tied to a provider title, the library status, the categories
 *    (created by name when missing) and the progress (watched episodes and resume position,
 *    found by episode number in the provider's details). Optionally, the AniList, MyAnimeList, Kitsu and Simkl
 *    lists of the linked accounts are updated through the ids in the backup, even for titles
 *    that were not found on any provider; entries already further on there are left alone.
 */

data class ImportCandidate(val item: MediaItem, val providerName: String, val score: Double)

data class ImportMatch(
    val title: ExternalTitle,
    val candidates: List<ImportCandidate>,
    val chosen: ImportCandidate?,
    val failed: Boolean = false,
)

data class ImportOptions(val updateTrackers: Boolean)

data class ImportProgress(val done: Int, val total: Int)

data class ImportSummary(
    val imported: Int,
    val withProgress: Int,
    val trackersUpdated: Int,
    val failed: List<String>,
)

class ExternalImportRepository(
    private val aggregator: ProviderAggregator,
    private val library: LibraryRepository,
    private val categories: LibraryCategoryRepository,
    private val progress: PlaybackProgressRepository,
    private val aniList: AniListRepository,
    private val myAnimeList: MyAnimeListRepository,
    private val kitsu: KitsuRepository,
    private val simkl: SimklRepository,
) {
    fun match(titles: List<ExternalTitle>): Flow<ImportMatch> = channelFlow {
        val permits = Semaphore(PARALLEL_SEARCHES)
        titles.forEach { title ->
            launch { permits.withPermit { send(matchOne(title)) } }
        }
    }.flowOn(ioDispatcher)

    suspend fun search(title: ExternalTitle, query: String): ImportMatch =
        matchOne(title, query.trim().ifEmpty { title.title }).copy(chosen = null)

    private suspend fun matchOne(title: ExternalTitle, text: String = title.title): ImportMatch {
        val query = TmdbMatching.cleanTitle(text)
        val wanted = TmdbMatching.Wanted(
            titles = listOf(title.title, text, query).distinct(),
            year = title.year,
            animation = title.type == MediaType.ANIME,
        )
        val results = withTimeoutOrNull(SEARCH_TIMEOUT_MS) { aggregator.searchAll(SearchQuery(query)).toList() }
            ?: return ImportMatch(title, emptyList(), null, failed = true)
        val candidates = results.flatMap { result ->
            result.result.getOrNull()?.items.orEmpty().map { item ->
                val score = TmdbMatching.score(listOf(item.title), item.year, item.type == MediaType.ANIME, wanted) +
                    typeBonus(title.type, item.type)
                ImportCandidate(item, result.providerName, score)
            }
        }
            .filter { it.score > 0 }
            .distinctBy { it.item.sourceProviderId to it.item.id }
            .sortedByDescending { it.score }
            .take(MAX_CANDIDATES)
        val best = candidates.firstOrNull()
        val chosen = best?.takeIf { it.score >= TmdbMatching.ACCEPT }
        return ImportMatch(title, candidates, chosen, failed = results.all { it.result.isFailure })
    }

    private fun typeBonus(wanted: MediaType?, found: MediaType): Double = when {
        wanted == null -> 0.0
        wanted == found -> 0.05
        wanted == MediaType.ANIME && found == MediaType.TV_SHOW -> 0.0
        else -> -0.2
    }

    suspend fun apply(
        matches: List<ImportMatch>,
        options: ImportOptions,
        onProgress: (ImportProgress) -> Unit,
    ): ImportSummary {
        val chosen = matches.filter { it.chosen != null }
        val trackerTitles = if (options.updateTrackers) matches.filter { it.title.aniListId != null || it.title.malId != null } else emptyList()
        val total = chosen.size + trackerTitles.size
        var done = 0
        var imported = 0
        var withProgress = 0
        var trackersUpdated = 0
        val failed = mutableListOf<String>()
        val categoryIds = ensureCategories(chosen.flatMap { it.title.categories }.distinct())

        chosen.forEach { match ->
            val item = match.chosen!!.item
            val ok = runCatching {
                library.setStatus(item, match.title.status)
                val ids = match.title.categories.mapNotNull { categoryIds[it] }.toSet()
                if (ids.isNotEmpty()) {
                    val current = categories.observeAssignments().first()[LibraryCategoryRepository.key(item)].orEmpty()
                    categories.setCategories(item, current + ids)
                }
                if (importProgress(item, match.title)) withProgress++
            }.onFailure { if (it is CancellationException) throw it }.isSuccess
            if (ok) imported++ else failed += match.title.title
            onProgress(ImportProgress(++done, total))
        }

        trackerTitles.forEach { match ->
            if (updateTrackers(match.title)) trackersUpdated++
            onProgress(ImportProgress(++done, total))
        }
        return ImportSummary(imported, withProgress, trackersUpdated, failed)
    }

    private suspend fun ensureCategories(names: List<String>): Map<String, Long> {
        if (names.isEmpty()) return emptyMap()
        val existing = categories.observeCategories().first()
        return names.associateWith { name ->
            val shown = displayName(name)
            existing.firstOrNull { it.name.equals(shown, ignoreCase = true) }?.id ?: categories.create(shown)
        }
    }

    private suspend fun displayName(category: String): String = when (category) {
        JsonBackupParser.FAVORITES_CATEGORY -> getString(Res.string.import_category_favorites)
        JsonBackupParser.SUBSCRIBED_CATEGORY -> getString(Res.string.import_category_subscribed)
        else -> category
    }

    private suspend fun importProgress(item: MediaItem, title: ExternalTitle): Boolean {
        val resume = title.resume
        if (title.watchedEpisodes.isEmpty() && resume == null && title.status != LibraryStatus.COMPLETED) return false
        val details = runCatching { aggregator.loadDetails(item) }.getOrElse {
            if (it is CancellationException) throw it
            return false
        }
        val seasons = details.seasons.filter { it.episodes.isNotEmpty() }
        if (seasons.isEmpty()) {
            return when {
                title.status == LibraryStatus.COMPLETED -> progress.markWatched(listOf(details.item)).let { true }
                resume != null && resume.durationMs > 0 -> progress.save(details.item, resume.positionMs, resume.durationMs).let { true }
                else -> false
            }
        }
        fun episode(number: Int, season: Int?): Episode? {
            val inSeason = season?.let { s -> seasons.firstOrNull { it.number == s } }
            return (inSeason ?: seasons.first()).episodes.firstOrNull { it.episodeNumber == number }
                ?: seasons.asSequence().flatMap { it.episodes }.firstOrNull { it.episodeNumber == number }
        }
        val watchedNumbers = if (title.status == LibraryStatus.COMPLETED && title.watchedEpisodes.isEmpty()) {
            seasons.flatMap { s -> s.episodes.map { it.episodeNumber } }.toSet()
        } else {
            title.watchedEpisodes
        }
        val watched = watchedNumbers.mapNotNull { episode(it, title.season)?.item }
        if (watched.isNotEmpty()) progress.markWatched(watched)
        val resumed = resume?.takeIf { it.durationMs > 0 && it.episode != null }?.let { r ->
            episode(r.episode!!, r.season)?.let { ep ->
                progress.save(ep.item, r.positionMs, r.durationMs, SeriesContext(details.item))
                true
            }
        } == true
        return watched.isNotEmpty() || resumed
    }

    private suspend fun updateTrackers(title: ExternalTitle): Boolean {
        var changed = false
        val episode = title.lastWatchedEpisode
        title.aniListId?.takeIf { aniList.user.value != null }?.let { id ->
            changed = runTracker {
                val entry = aniList.media(id)?.entry
                if (entry?.status != null && entry.progress >= (episode ?: 0)) return@runTracker false
                aniList.save(id, status = title.status.toAniList(), progress = episode)
                true
            } || changed
            delay(ANILIST_SPACING_MS)
        }
        title.malId?.takeIf { myAnimeList.enabled && myAnimeList.user.value != null }?.let { id ->
            changed = runTracker {
                val entry = myAnimeList.media(id).entry
                if (entry?.status != null && entry.progress >= (episode ?: 0)) return@runTracker false
                myAnimeList.save(id, status = title.status.toMyAnimeList(), progress = episode)
                true
            } || changed
            delay(MAL_SPACING_MS)
        }
        if (kitsu.user.value != null && (title.malId != null || title.aniListId != null)) {
            changed = runTracker {
                val media = kitsu.media(title.malId, title.aniListId) ?: return@runTracker false
                val entry = media.entry
                if (entry?.status != null && entry.progress >= (episode ?: 0)) return@runTracker false
                kitsu.save(media, status = title.status.toKitsu(), progress = episode)
                true
            } || changed
            delay(KITSU_SPACING_MS)
        }
        if (simkl.enabled && simkl.user.value != null && (title.malId != null || title.aniListId != null)) {
            changed = runTracker {
                simkl.import(SimklRef(SimklKind.ANIME, mal = title.malId, aniList = title.aniListId), title.status.toSimkl(), episode)
            } || changed
        }
        return changed
    }

    private suspend fun runTracker(block: suspend () -> Boolean): Boolean =
        runCatching { block() }.getOrElse { if (it is CancellationException) throw it else false }

    private fun LibraryStatus.toAniList(): AniListStatus = when (this) {
        LibraryStatus.PLAN_TO_WATCH -> AniListStatus.PLANNING
        LibraryStatus.WATCHING -> AniListStatus.CURRENT
        LibraryStatus.ON_HOLD -> AniListStatus.PAUSED
        LibraryStatus.COMPLETED -> AniListStatus.COMPLETED
        LibraryStatus.DROPPED -> AniListStatus.DROPPED
    }

    private fun LibraryStatus.toMyAnimeList(): MyAnimeListStatus = when (this) {
        LibraryStatus.PLAN_TO_WATCH -> MyAnimeListStatus.PLAN_TO_WATCH
        LibraryStatus.WATCHING -> MyAnimeListStatus.WATCHING
        LibraryStatus.ON_HOLD -> MyAnimeListStatus.ON_HOLD
        LibraryStatus.COMPLETED -> MyAnimeListStatus.COMPLETED
        LibraryStatus.DROPPED -> MyAnimeListStatus.DROPPED
    }

    private fun LibraryStatus.toKitsu(): KitsuStatus = when (this) {
        LibraryStatus.PLAN_TO_WATCH -> KitsuStatus.PLAN_TO_WATCH
        LibraryStatus.WATCHING -> KitsuStatus.WATCHING
        LibraryStatus.ON_HOLD -> KitsuStatus.ON_HOLD
        LibraryStatus.COMPLETED -> KitsuStatus.COMPLETED
        LibraryStatus.DROPPED -> KitsuStatus.DROPPED
    }

    private fun LibraryStatus.toSimkl(): SimklStatus = when (this) {
        LibraryStatus.PLAN_TO_WATCH -> SimklStatus.PLAN_TO_WATCH
        LibraryStatus.WATCHING -> SimklStatus.WATCHING
        LibraryStatus.ON_HOLD -> SimklStatus.ON_HOLD
        LibraryStatus.COMPLETED -> SimklStatus.COMPLETED
        LibraryStatus.DROPPED -> SimklStatus.DROPPED
    }

    companion object {
        const val MAX_CANDIDATES = 8
        private const val PARALLEL_SEARCHES = 3
        private const val SEARCH_TIMEOUT_MS = 30_000L
        private const val ANILIST_SPACING_MS = 2_500L
        private const val MAL_SPACING_MS = 500L
        private const val KITSU_SPACING_MS = 500L
    }
}
