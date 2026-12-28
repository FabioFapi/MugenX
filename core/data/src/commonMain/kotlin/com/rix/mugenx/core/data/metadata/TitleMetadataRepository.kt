package com.rix.mugenx.core.data.metadata

import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import com.rix.mugenx.core.common.currentLocaleTag
import com.rix.mugenx.core.common.currentTimeMillis
import com.rix.mugenx.core.common.ioDispatcher
import com.rix.mugenx.core.data.anilist.AniListApi
import com.rix.mugenx.core.data.anilist.AniListTitles
import com.rix.mugenx.core.data.tmdb.TmdbApi
import com.rix.mugenx.core.data.tmdb.TmdbImages
import com.rix.mugenx.core.data.tmdb.TmdbKind
import com.rix.mugenx.core.data.tmdb.TmdbMatching
import com.rix.mugenx.core.data.tmdb.TmdbNotFoundException
import com.rix.mugenx.core.data.tmdb.TmdbSeasonDto
import com.rix.mugenx.core.data.tmdb.TmdbCastDto
import com.rix.mugenx.core.data.tmdb.TmdbCrewDto
import com.rix.mugenx.core.data.tmdb.TmdbEpisodeDto
import com.rix.mugenx.core.data.tmdb.TmdbTitleDto
import com.rix.mugenx.core.data.tmdb.TmdbTitleMatcher
import com.rix.mugenx.core.database.TmdbMatchDao
import com.rix.mugenx.core.database.TmdbMatchEntity
import com.rix.mugenx.core.model.MediaDetails
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.model.MediaType
import com.rix.mugenx.core.model.Person
import com.rix.mugenx.core.model.PersonRole
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs

/**
 * Metadata of every title from TMDB: providers decide which titles exist and play the videos,
 * TMDB gives backgrounds, logos, titles, descriptions, genres, cast, status, seasons and episodes
 * (with their votes) in the app language, and covers only for the titles whose provider gives none: the provider's
 * own cover always comes first. TMDB never adds a title: lists keep exactly the providers'
 * titles, only their names and backgrounds change, and episodes are only the provider's.
 *
 * A title is tied to TMDB once (TMDB id, IMDb id, AniList titles, title and year, see
 * [TmdbTitleMatcher]) and the match is kept in the database ([TmdbMatchDao]) with a snapshot
 * for the cards, whose images are checked again once a month. A match whose page TMDB has deleted is
 * searched again. The user can correct it ([setManualMatch], [useSourceData]). Without a TMDB
 * key, or when nothing matches, the provider's data is shown as it is. Ratings and reviews are
 * not touched here (TitleReviewsRepository).
 */

data class CastMember(val name: String, val character: String?, val photoUrl: String?, val tmdbId: Int? = null)

data class TitleExtras(
    val tagline: String?,
    val runtimeMinutes: Int?,
    val trailerUrl: String?,
    val ageRating: String?,
    val cast: List<CastMember>,
    val tmdbUrl: String,
    val directors: List<Person> = emptyList(),
    val logoUrl: String? = null,
    val episodeScores: Map<String, Double> = emptyMap(),
)

sealed interface TmdbMatchInfo {
    data object Disabled : TmdbMatchInfo

    data class Unmatched(val manual: Boolean) : TmdbMatchInfo

    data class Matched(val kind: TmdbKind, val id: Int, val title: String, val year: Int?, val manual: Boolean) : TmdbMatchInfo
}

data class EnrichedDetails(val details: MediaDetails, val extras: TitleExtras?, val match: TmdbMatchInfo)

data class TmdbCandidate(val kind: TmdbKind, val id: Int, val title: String, val year: Int?, val posterUrl: String?, val overview: String?)

class TitleMetadataRepository(
    private val tmdb: TmdbApi,
    private val aniList: AniListApi,
    private val dao: TmdbMatchDao,
) {
    val enabled: Boolean get() = tmdb.enabled

    private val matcher = TmdbTitleMatcher(tmdb)
    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)
    private val permits = Semaphore(MAX_PARALLEL)
    private val mutex = Mutex()
    private val inFlight = HashMap<String, Deferred<TmdbMatchEntity?>>()
    private val aniTitles = LruCache<String, AniListTitles>(128)

    fun observeCardArt(item: MediaItem): Flow<CardArt?> {
        if (!enabled || item.sourceProviderId == PLACEHOLDER_PROVIDER) return flowOf(null)
        return channelFlow {
            launch {
                val saved = dao.get(item.sourceProviderId, item.id)
                if (saved != null) publish(saved) else delay(SETTLE_MS)
                runCatching { match(item) }.onFailure { if (it is CancellationException) throw it }.getOrNull()?.let(::publish)
            }
            artOf(key(item)).collect { send(it) }
        }.distinctUntilChanged().flowOn(Dispatchers.Default)
    }

    fun cachedCardArt(item: MediaItem): CardArt? = knownArt.value[key(item)]?.value

    suspend fun loadCardArt(item: MediaItem): CardArt? = match(item)?.also(::publish)?.toCardArt()

    private val knownArt = MutableStateFlow<Map<String, MutableStateFlow<CardArt?>>>(emptyMap())

    private fun artOf(key: String): MutableStateFlow<CardArt?> {
        knownArt.value[key]?.let { return it }
        val created = MutableStateFlow<CardArt?>(null)
        return knownArt.updateAndGet { known -> if (key in known) known else known + (key to created) }.getValue(key)
    }

    private fun publish(entity: TmdbMatchEntity) {
        artOf("${entity.providerId}/${entity.itemId}").value = entity.toCardArt()
    }

    private suspend fun save(entity: TmdbMatchEntity) {
        dao.upsert(entity)
        publish(entity)
    }

    private fun key(item: MediaItem) = "${item.sourceProviderId}/${item.id}"

    private fun TmdbMatchEntity.toCardArt(): CardArt? =
        if (tmdbId == null) null else CardArt(title, posterUrl, backdropUrl, year)

    suspend fun match(item: MediaItem, details: MediaDetails? = null): TmdbMatchEntity? {
        if (!enabled || item.sourceProviderId == PLACEHOLDER_PROVIDER) return null
        val language = currentLocaleTag()
        val cached = dao.get(item.sourceProviderId, item.id)
        if (cached != null) {
            val fresh = cached.manual || cached.tmdbId != null || currentTimeMillis() - cached.checkedAtEpochMillis < RETRY_NOT_FOUND_MS
            val pageCanTell = details != null && cached.tmdbId == null && !cached.manual && details.mayNotBeAnime()
            if (fresh && !pageCanTell) {
                val unreadable = cached.title?.let { !LATIN.containsMatchIn(it) } == true && LATIN.containsMatchIn(item.title)
                val stale = cached.language != language || unreadable
                val old = details == null && currentTimeMillis() - cached.checkedAtEpochMillis > IMAGES_KEPT_MS
                return if (cached.tmdbId != null && (stale || old)) refreshSnapshot(cached, language, item, keepName = !stale) else cached
            }
        }
        val key = "${item.sourceProviderId}/${item.id}"
        val search = mutex.withLock {
            inFlight.getOrPut(key) {
                scope.async {
                    try {
                        val ani = withTimeoutOrNull(ANILIST_WAIT_MS) { animeTitles(details ?: MediaDetails(item, null, emptyList(), emptyList())) }
                        permits.withPermit { search(item, details, language, ani) }
                    } finally {
                        mutex.withLock { inFlight.remove(key) }
                    }
                }
            }
        }
        return search.await()
    }

    private suspend fun search(item: MediaItem, details: MediaDetails?, language: String, ani: AniListTitles?): TmdbMatchEntity? {
        val seasonTitle = SeasonMapper.seasonTitle(item.title)
        val aniSeasons = ani?.titles.orEmpty().map { SeasonMapper.seasonTitle(it) }
        val marker = seasonTitle.hasMarker || aniSeasons.any { it.hasMarker }
        val searchItem = item.copy(title = if (seasonTitle.hasMarker) seasonTitle.base else item.title, year = if (marker) null else item.year)
        val searchAni = ani?.let { a ->
            AniListTitles(
                titles = (aniSeasons.map { it.base } + a.titles).distinct(),
                year = if (marker) null else a.year,
                isMovie = a.isMovie,
            )
        }
        val base = details ?: MediaDetails(item, null, emptyList(), emptyList())
        val hit = try {
            matcher.match(base.copy(item = searchItem), language, searchAni)
                ?: if (seasonTitle.hasMarker) matcher.match(base.copy(item = item.copy(year = null)), language, searchAni) else null
                ?: if (details?.mayNotBeAnime() == true) liveAction(base, language) else null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return null
        }
        val entity = if (hit == null) {
            TmdbMatchEntity(item.sourceProviderId, item.id, null, null, null, false, null, null, null, null, language, currentTimeMillis())
        } else {
            val (kind, title) = hit
            val hint = seasonTitle.season ?: aniSeasons.firstNotNullOfOrNull { it.season }
            snapshot(item, kind, title, hint, manual = false, language, placed = false)
        }
        dao.get(item.sourceProviderId, item.id)?.takeIf { it.manual }?.let { return it }
        save(entity)
        return entity
    }

    private fun MediaDetails.mayNotBeAnime(): Boolean =
        item.type == MediaType.ANIME && externalIds.aniList == null && externalIds.myAnimeList == null

    private suspend fun liveAction(details: MediaDetails, language: String): Pair<TmdbKind, TmdbTitleDto>? {
        val type = if (details.seasons.sumOf { it.episodes.size } > 1) MediaType.TV_SHOW else MediaType.MOVIE
        val item = details.item.copy(type = type)
        val names = TmdbMatching.Wanted(listOf(item.title, TmdbMatching.cleanTitle(item.title)), item.year, animation = false)
        return matcher.match(details.copy(item = item), language, null)?.takeIf { (_, title) -> TmdbMatching.hasSameName(title, names) }
    }

    private fun MediaDetails.typeWith(kind: TmdbKind, title: TmdbTitleDto): MediaType = when {
        !mayNotBeAnime() -> item.type
        title.isAnimation && title.originalLanguage.let { it == null || it in ANIME_LANGUAGES } -> item.type
        kind == TmdbKind.MOVIE -> MediaType.MOVIE
        else -> MediaType.TV_SHOW
    }

    private fun snapshot(
        item: MediaItem, kind: TmdbKind, title: TmdbTitleDto, season: Int?, manual: Boolean, language: String,
        placed: Boolean = true,
    ): TmdbMatchEntity {
        val tv = kind == TmdbKind.TV
        val several = tv && title.seasons.count { it.seasonNumber >= 1 } > 1
        val s = season?.let { n -> title.seasons.firstOrNull { it.seasonNumber == n } }
            ?.takeIf { several }
        val unplaced = several && season == null && !placed && !manual
        val part = season?.takeIf { tv && s == null && it > 1 }
        val name = shownName(title, null, item.title)
        val arc = tv && !several && season == null && !placed && !manual && TmdbMatching.isArcOf(item.title, name)
        return TmdbMatchEntity(
            providerId = item.sourceProviderId,
            itemId = item.id,
            kind = kind.path,
            tmdbId = title.id,
            season = s?.seasonNumber ?: part,
            manual = manual,
            title = when {
                unplaced || arc -> null
                s != null -> withPartLabel(seasonName(name, s.name, s.seasonNumber), item.title)
                part != null -> seasonName(name, partName(title, part), part)
                else -> name
            },
            posterUrl = TmdbImages.poster(s?.posterPath ?: title.posterPath) ?: TmdbImages.poster(title.posterPath),
            backdropUrl = TmdbImages.backdrop(title.backdropPath),
            year = if (unplaced || arc) null else s?.year ?: if (part != null) item.year else title.year,
            language = language,
            checkedAtEpochMillis = currentTimeMillis(),
        )
    }

    private suspend fun refreshSnapshot(cached: TmdbMatchEntity, language: String, source: MediaItem, keepName: Boolean): TmdbMatchEntity {
        val kind = kindOf(cached.kind) ?: return cached
        val id = cached.tmdbId ?: return cached
        val title = runCatching { permits.withPermit { tmdb.details(kind, id, language) } }
            .onFailure { if (it is CancellationException) throw it }.getOrNull() ?: return cached
        val placed = cached.title != null && (cached.season != null || !SeasonMapper.seasonTitle(source.title).hasMarker)
        val updated = snapshot(source, kind, title, cached.season, cached.manual, language, placed)
            .let { if (keepName) it.copy(title = cached.title, year = cached.year) else it }
        save(updated)
        return updated
    }

    private suspend fun seasonStarts(id: Int, season: Int, language: String): List<Int>? = runCatching {
        val seasons = tmdb.episodeGroups(id).filter { it.type == SEASONS_GROUP }.maxByOrNull { it.episodeCount }
        seasons?.let { SeasonMapper.groupStarts(tmdb.episodeGroup(it.id, language), season) }
    }.onFailure { if (it is CancellationException) throw it }.getOrNull()

    private suspend fun startMonth(details: MediaDetails): Int? =
        withTimeoutOrNull(ANILIST_WAIT_MS) { animeTitles(details) }?.startMonth

    private suspend fun startDate(details: MediaDetails): String? =
        withTimeoutOrNull(ANILIST_WAIT_MS) { animeTitles(details) }?.startDate

    private suspend fun animeTitles(details: MediaDetails): AniListTitles? {
        val ids = details.externalIds
        if (ids.aniList == null && ids.myAnimeList == null) return null
        val key = "${ids.aniList}/${ids.myAnimeList}"
        aniTitles.get(key)?.let { return it }
        val titles = runCatching { aniList.reviewInfo(ids.aniList, ids.myAnimeList, perPage = 1)?.titles }
            .onFailure { if (it is CancellationException) throw it }.getOrNull()
        if (titles != null) aniTitles.put(key, titles)
        return titles
    }

    suspend fun searchCandidates(query: String): List<TmdbCandidate> = coroutineScope {
        if (!enabled || query.isBlank()) return@coroutineScope emptyList()
        val language = currentLocaleTag()
        listOf(TmdbKind.TV, TmdbKind.MOVIE).map { kind ->
            async {
                runCatching { tmdb.search(kind, query.trim(), language) }.onFailure { if (it is CancellationException) throw it }
                    .getOrDefault(emptyList()).map { kind to it }
            }
        }.awaitAll().flatten()
            .sortedByDescending { it.second.popularity }
            .map { (kind, t) ->
                TmdbCandidate(kind, t.id, t.displayTitle.orEmpty(), t.year, TmdbImages.poster(t.posterPath), t.overview?.takeIf { it.isNotBlank() })
            }
    }

    suspend fun setManualMatch(item: MediaItem, kind: TmdbKind, id: Int) {
        val language = currentLocaleTag()
        val title = tmdb.details(kind, id, language)
        val season = SeasonMapper.seasonTitle(item.title).season
        save(snapshot(item, kind, title, season, manual = true, language))
    }

    suspend fun useSourceData(item: MediaItem) {
        save(TmdbMatchEntity(item.sourceProviderId, item.id, null, null, null, true, null, null, null, null, currentLocaleTag(), currentTimeMillis()))
    }

    suspend fun resetMatch(item: MediaItem) {
        dao.delete(item.sourceProviderId, item.id)
        artOf(key(item)).value = null
    }

    suspend fun enrich(details: MediaDetails): EnrichedDetails = enrich(details, searchAgain = true)

    private suspend fun enrich(details: MediaDetails, searchAgain: Boolean): EnrichedDetails {
        if (!enabled) return EnrichedDetails(details, null, TmdbMatchInfo.Disabled)
        val match = match(details.item, details) ?: return EnrichedDetails(details, null, TmdbMatchInfo.Unmatched(false))
        val kind = kindOf(match.kind)
        val id = match.tmdbId
        if (kind == null || id == null) return EnrichedDetails(details, null, TmdbMatchInfo.Unmatched(match.manual))
        val language = currentLocaleTag()
        val page = fullDetails(kind, id, language)
        if (page.exceptionOrNull() is TmdbNotFoundException && !match.manual && searchAgain) {
            resetMatch(details.item)
            return enrich(details, searchAgain = false)
        }
        val title = page.getOrNull()
            ?: return EnrichedDetails(details, null, TmdbMatchInfo.Matched(kind, id, match.title.orEmpty(), match.year, match.manual))
        val english = if (title.overview.isNullOrBlank() && !language.startsWith("en")) {
            runCatching { tmdb.details(kind, id, ENGLISH) }.onFailure { if (it is CancellationException) throw it }.getOrNull()
        } else null

        val merged = when (kind) {
            TmdbKind.MOVIE -> mergeMovie(details, title, english)
            TmdbKind.TV -> mergeSeries(details, title, english, language)
        }
        val shown = merged.details.item
        val snap = snapshot(details.item, kind, title, merged.season, match.manual, language).copy(
            title = shown.title,
            year = shown.year,
        )
        if (snap.copy(checkedAtEpochMillis = 0) != match.copy(checkedAtEpochMillis = 0)) save(snap)

        val info = TmdbMatchInfo.Matched(kind, id, title.displayTitle.orEmpty(), title.year, match.manual)
        val typed = merged.details.copy(item = shown.copy(type = details.typeWith(kind, title)))
        return EnrichedDetails(typed, extras(kind, title, language, merged.episodeScores), info)
    }

    private class Merged(val details: MediaDetails, val season: Int?, val episodeScores: Map<String, Double> = emptyMap())

    private suspend fun mergeMovie(details: MediaDetails, title: TmdbTitleDto, english: TmdbTitleDto?): Merged {
        val item = details.item
        return Merged(details.copy(
            item = item.copy(
                title = shownName(title, english, item.title),
                posterUrl = item.posterUrl.orBlank() ?: TmdbImages.poster(title.posterPath),
                backdropUrl = TmdbImages.backdrop(title.backdropPath) ?: item.backdropUrl,
                year = title.year ?: item.year,
            ),
            synopsis = title.overview.orBlank() ?: english?.overview.orBlank() ?: details.synopsis,
            genres = title.genres.map { it.name }.filter { it.isNotBlank() }.ifEmpty { details.genres },
            cast = title.castMembers().take(MAX_CAST).map { it.name }.ifEmpty { details.cast },
            status = TmdbStatus.label(title.status) ?: details.status,
            externalIds = details.externalIds.withTmdb(TmdbKind.MOVIE, title),
        ), season = null)
    }

    private suspend fun mergeSeries(details: MediaDetails, title: TmdbTitleDto, english: TmdbTitleDto?, language: String): Merged = coroutineScope {
        val item = details.item
        val seasonTitle = SeasonMapper.seasonTitle(item.title)
        val provider = details.seasons.groupBy { it.number }
            .map { (number, same) -> SeasonMapper.ProviderSeason(number, same.flatMap { s -> s.episodes.map { it.episodeNumber } }.distinct().sorted()) }
        val variants = details.seasons.groupingBy { it.number }.eachCount().filterValues { it > 1 }.keys
        val today = currentTimeMillis() / DAY_MS
        var mapping = SeasonMapper.map(provider, title.seasons, seasonTitle.season, item.year, seasonTitle.hasMarker)
        var part: SeasonMapper.Part? = null
        var subPart: SeasonMapper.Part? = null
        val searchesParts = mapping == SeasonMapper.Mapping.None || mapping == SeasonMapper.Mapping.LaterPart
        val oneSeason = title.seasons.count { it.seasonNumber >= 1 } == 1
        if (searchesParts && provider.size == 1 && (seasonTitle.hasMarker || item.year != null)) {
            val count = provider.single().episodes.size
            val candidates = title.seasons.filter { it.seasonNumber >= 1 && it.episodeCount >= count }
                .sortedBy { s -> item.year?.let { year -> s.year?.let { abs(it - year) } } ?: 0 }
            for (s in candidates.take(MAX_PART_SEASONS)) {
                val episodes = season(title.id, s.seasonNumber, language)?.episodes.orEmpty()
                val starts = if (oneSeason) seasonStarts(title.id, s.seasonNumber, language) else null
                val first = s.seasonNumber == 1
                val hint = if (first) seasonTitle.season else SeasonMapper.partNumber(item.title)
                val found = SeasonMapper.part(episodes, provider.single(), hint, item.year, startMonth(details), starts, today)
                    ?.takeIf { first || (it.year != null && it.year == item.year) } ?: continue
                mapping = SeasonMapper.Mapping.OneSeason(s.seasonNumber, found.offset)
                if (first) part = found else subPart = found
                break
            }
        }
        var placed = true
        val whole = (mapping as? SeasonMapper.Mapping.OneSeason)?.takeIf { part == null && subPart == null && provider.size == 1 }
            ?.let { m -> title.seasons.firstOrNull { it.seasonNumber == m.tmdbSeason } }
        if (whole != null && SeasonMapper.isPartOf(provider.single().episodes.size, whole)) {
            val episodes = season(title.id, whole.seasonNumber, language)?.episodes.orEmpty()
            val partNumber = SeasonMapper.partNumber(item.title)
            val starts = if (oneSeason) seasonStarts(title.id, whole.seasonNumber, language) else null
            val splits = starts != null || SeasonMapper.splits(episodes)
            val found = if (splits) SeasonMapper.part(episodes, provider.single(), partNumber, item.year, startMonth(details), starts, today) else null
            when {
                found != null && title.seasons.count { it.seasonNumber >= 1 } > 1 -> {
                    mapping = SeasonMapper.Mapping.OneSeason(whole.seasonNumber, found.offset)
                    subPart = found
                }
                found != null -> {
                    mapping = SeasonMapper.Mapping.OneSeason(whole.seasonNumber, found.offset)
                    part = found
                }
                splits || (partNumber != null && partNumber > 1) -> placed = false
            }
        }
        val single = provider.singleOrNull()?.takeIf { it.episodes.isNotEmpty() }
        val sameName = listOfNotNull(title.name, title.originalName, english?.name)
            .any { TmdbMatching.titleSimilarity(TmdbMatching.cleanTitle(item.title), it) >= SAME_NAME }
        if (single != null && !seasonTitle.hasMarker && !sameName && part == null && subPart == null) {
            val season = (mapping as? SeasonMapper.Mapping.OneSeason)?.tmdbSeason
            val extra = when {
                season != null -> season(title.id, season, language)
                    ?.let { SeasonMapper.isExtra(single.episodes.size, SeasonMapper.aired(it.episodes, today)) } == true
                mapping == SeasonMapper.Mapping.None -> item.year != null && item.year != title.year &&
                    title.seasons.firstOrNull { it.seasonNumber == 1 }?.let { SeasonMapper.isExtra(single.episodes.size, it.episodeCount) } == true
                else -> mapping == SeasonMapper.Mapping.LaterPart
            }
            if (extra) {
                val specials = if (title.seasons.any { it.seasonNumber == 0 }) season(title.id, 0, language)?.episodes.orEmpty() else emptyList()
                mapping = SeasonMapper.specials(specials, single, startDate(details)) ?: SeasonMapper.Mapping.LaterPart
                placed = true
            }
        }
        val episodeMapping = if (placed) mapping else SeasonMapper.Mapping.None
        val needed = SeasonMapper.neededSeasons(episodeMapping, provider, title.seasons).take(MAX_SEASONS)
        val fetched = needed.map { n -> async { n to season(title.id, n, language) } }.awaitAll().toMap()
        val untranslated = fetched.filterValues { s -> s != null && s.episodes.any { it.overview.isNullOrBlank() } }.keys
        val englishSeasons = if (language.startsWith("en")) emptyMap() else
            untranslated.map { n -> async { n to season(title.id, n, ENGLISH) } }.awaitAll().toMap()

        val one = (mapping as? SeasonMapper.Mapping.OneSeason)?.tmdbSeason
        val split = one != null && title.seasons.count { it.seasonNumber >= 1 } > 1 && (one != 1 || seasonTitle.hasMarker)
        val splitSeason = if (split) title.seasons.firstOrNull { it.seasonNumber == one } else null
        val name = shownName(title, english, item.title)

        val scores = HashMap<String, Double>()
        val seasons = details.seasons.map { season ->
            val label = if (mapping == SeasonMapper.Mapping.SameNumbers && season.number !in variants) {
                title.seasons.firstOrNull { it.seasonNumber == season.number }?.name ?: season.label
            } else season.label
            season.copy(
                label = label,
                episodes = season.episodes.map { episode ->
                    val at = SeasonMapper.locate(episodeMapping, season.number, episode.episodeNumber, title.seasons)
                    val local = at?.let { (s, e) -> fetched[s]?.episodeAt(e) }
                    val en = at?.let { (s, e) -> englishSeasons[s]?.episodeAt(e) }
                    if (local == null && en == null) return@map episode
                    local?.voteAverage?.takeIf { it > 0.0 }?.let { scores[episode.item.id] = it }
                    episode.copy(
                        title = EpisodeText.title(local?.name, episode.title, en?.name, episode.episodeNumber),
                        thumbnailUrl = TmdbImages.still(local?.stillPath ?: en?.stillPath) ?: episode.thumbnailUrl,
                        synopsis = local?.overview.orBlank() ?: episode.synopsis.orBlank() ?: en?.overview.orBlank(),
                        runtimeMinutes = local?.runtime ?: episode.runtimeMinutes,
                    )
                },
            )
        }
        val ownHeader = mapping == SeasonMapper.Mapping.LaterPart || mapping is SeasonMapper.Mapping.SeasonRun ||
            mapping is SeasonMapper.Mapping.Specials ||
            (mapping == SeasonMapper.Mapping.None && seasonTitle.hasMarker)
        val shownTitle = when {
            splitSeason != null -> withPartLabel(seasonName(name, splitSeason.name, splitSeason.seasonNumber), item.title)
            part != null && part.number > 1 -> seasonName(name, partName(title, part.number), part.number)
            ownHeader -> item.title
            else -> name
        }
        Merged(details.copy(
            item = item.copy(
                title = shownTitle,
                posterUrl = item.posterUrl.orBlank() ?: TmdbImages.poster(splitSeason?.posterPath ?: title.posterPath),
                backdropUrl = TmdbImages.backdrop(title.backdropPath) ?: item.backdropUrl,
                year = subPart?.year ?: splitSeason?.year ?: part?.year ?: (if (ownHeader) item.year else null) ?: title.year ?: item.year,
            ),
            synopsis = splitSeason?.overview.orBlank()
                ?: (if (ownHeader) details.synopsis.orBlank() else null)
                ?: title.overview.orBlank() ?: english?.overview.orBlank() ?: details.synopsis,
            genres = title.genres.map { it.name }.filter { it.isNotBlank() }.ifEmpty { details.genres },
            cast = title.castMembers().take(MAX_CAST).map { it.name }.ifEmpty { details.cast },
            status = if (ownHeader || part != null) details.status ?: TmdbStatus.label(title.status) else TmdbStatus.label(title.status) ?: details.status,
            seasons = seasons,
            externalIds = details.externalIds.withTmdb(TmdbKind.TV, title),
        ), season = splitSeason?.seasonNumber ?: part?.number, episodeScores = scores)
    }

    private fun extras(kind: TmdbKind, title: TmdbTitleDto, language: String, episodeScores: Map<String, Double>): TitleExtras {
        val lang = language.substringBefore('-').lowercase()
        val region = language.substringAfter('-', "").uppercase().ifEmpty { lang.uppercase() }
        val trailer = title.videos?.results.orEmpty()
            .filter { it.site.equals("YouTube", true) && it.key.isNotBlank() && (it.type == "Trailer" || it.type == "Teaser") }
            .sortedWith(compareBy({ it.language != lang }, { it.type != "Trailer" }, { !it.official }))
            .firstOrNull()
        val age = when (kind) {
            TmdbKind.TV -> title.contentRatings?.results.orEmpty().let { r ->
                (r.firstOrNull { it.country == region } ?: r.firstOrNull { it.country == "US" })?.rating
            }
            TmdbKind.MOVIE -> title.releaseDates?.results.orEmpty().let { r ->
                (r.firstOrNull { it.country == region } ?: r.firstOrNull { it.country == "US" })
                    ?.releaseDates?.firstOrNull { it.certification.isNotBlank() }?.certification
            }
        }
        return TitleExtras(
            tagline = title.tagline.orBlank(),
            runtimeMinutes = title.runtime?.takeIf { it > 0 } ?: title.episodeRunTime.firstOrNull { it > 0 },
            trailerUrl = trailer?.let { "https://www.youtube.com/watch?v=${it.key}" },
            ageRating = age?.takeIf { it.isNotBlank() },
            cast = title.castMembers().take(MAX_CAST)
                .map { CastMember(it.name, it.character.orBlank(), TmdbImages.profile(it.profilePath), it.id.takeIf { id -> id > 0 }) },
            directors = title.directors(),
            tmdbUrl = "https://www.themoviedb.org/${kind.path}/${title.id}",
            logoUrl = TitleLogo.pick(title.images?.logos.orEmpty(), language, title.originalLanguage),
            episodeScores = episodeScores,
        )
    }

    private suspend fun fullDetails(kind: TmdbKind, id: Int, language: String): Result<TmdbTitleDto> =
        runCatching { permits.withPermit { tmdb.fullDetails(kind, id, language) } }
            .onFailure { if (it is CancellationException) throw it }

    private suspend fun season(id: Int, number: Int, language: String): TmdbSeasonDto? =
        runCatching { permits.withPermit { tmdb.season(id, number, language) } }
            .onFailure { if (it is CancellationException) throw it }.getOrNull()

    private fun kindOf(path: String?): TmdbKind? = TmdbKind.entries.firstOrNull { it.path == path }

    private fun com.rix.mugenx.core.model.ExternalIds.withTmdb(kind: TmdbKind, title: TmdbTitleDto) = copy(
        tmdb = tmdb ?: "${kind.path}/${title.id}",
        imdb = imdb ?: (title.externalIds?.imdbId ?: title.imdbId)?.takeIf { it.isNotBlank() },
    )

    private companion object {
        const val MAX_PARALLEL = 4
        const val SETTLE_MS = 300L
        const val DAY_MS = 24L * 60 * 60 * 1000
        const val SAME_NAME = 0.98
        const val MAX_CAST = 20
        const val MAX_SEASONS = 40
        const val MAX_PART_SEASONS = 3
        const val SEASONS_GROUP = 6
        val ANIME_LANGUAGES = setOf("ja", "zh", "ko")
        const val ANILIST_WAIT_MS = 4_000L
        const val PLACEHOLDER_PROVIDER = "placeholder"
        const val ENGLISH = "en-US"
        const val RETRY_NOT_FOUND_MS = 24L * 60 * 60 * 1000
        const val IMAGES_KEPT_MS = 30L * 24 * 60 * 60 * 1000
    }
}

internal fun seasonName(series: String, season: String?, number: Int): String {
    val own = season?.trim().orEmpty()
    val generic = own.isEmpty() || Regex("""^(season|stagione|saison|temporada|staffel)\s*\d+$""", RegexOption.IGNORE_CASE).matches(own)
    return if (generic) "$series – ${own.ifEmpty { "S$number" }}" else if (own.contains(series, ignoreCase = true)) own else "$series – $own"
}

private fun withPartLabel(name: String, sourceTitle: String): String =
    SeasonMapper.partLabel(sourceTitle)?.takeIf { !name.contains(it, ignoreCase = true) }?.let { "$name, $it" } ?: name

private fun String?.orBlank(): String? = this?.trim()?.takeIf { it.isNotEmpty() }

internal object EpisodeText {
    fun title(local: String?, source: String?, english: String?, number: Int): String? =
        listOf(local, source, english)
            .map { it?.trim() }
            .firstOrNull { !it.isNullOrEmpty() && !com.rix.mugenx.core.model.isGenericEpisodeTitle(it, number) }
            ?: source
}

internal class LruCache<K, V : Any>(private val size: Int) {
    private val map = LinkedHashMap<K, V>()
    private val lock = Mutex()

    suspend fun get(key: K): V? = lock.withLock { map.remove(key)?.also { map[key] = it } }

    suspend fun put(key: K, value: V) = lock.withLock {
        map.remove(key)
        map[key] = value
        if (map.size > size) map.remove(map.keys.first())
    }
}

private fun TmdbTitleDto.directors(): List<Person> {
    val directing = credits?.crew.orEmpty().filter { it.job == "Director" }.map { it.toPerson(PersonRole.DIRECTING) }
    return createdBy.map { it.toPerson(PersonRole.CREATING) }.ifEmpty { directing }
        .filter { it.name.isNotBlank() }.distinctBy { it.tmdbId }.take(MAX_DIRECTORS)
}

private const val MAX_DIRECTORS = 4

private fun TmdbCrewDto.toPerson(role: PersonRole) =
    Person(name = name, photoUrl = TmdbImages.profile(profilePath), tmdbId = id.takeIf { it > 0 }, role = role)

private fun TmdbTitleDto.castMembers(): List<TmdbCastDto> {
    val all = aggregateCredits?.cast.orEmpty().map { a ->
        TmdbCastDto(a.id, a.name, a.roles.maxByOrNull { it.episodeCount }?.character, a.profilePath, a.order)
    }.ifEmpty { credits?.cast.orEmpty() }
    return all.filter { it.name.isNotBlank() }.sortedBy { it.order }
}

private fun TmdbSeasonDto.episodeAt(number: Int): TmdbEpisodeDto? {
    val sorted = episodes.sortedBy { it.episodeNumber }
    val first = sorted.firstOrNull()?.episodeNumber ?: return null
    return if (first <= 1) sorted.firstOrNull { it.episodeNumber == number } else sorted.getOrNull(number - 1)
}

private fun partName(title: TmdbTitleDto, number: Int): String? =
    title.seasons.firstOrNull { it.seasonNumber == 1 }?.name
        ?.takeIf { Regex("""\D*\d+\D*""").matches(it) }
        ?.replace(Regex("""\d+"""), number.toString())

internal fun shownName(title: TmdbTitleDto, english: TmdbTitleDto?, source: String): String {
    val local = title.displayTitle?.trim().orEmpty()
    if (local.isNotEmpty() && LATIN.containsMatchIn(local)) return local
    english?.displayTitle?.trim()?.takeIf { LATIN.containsMatchIn(it) }?.let { return it }
    val own = SeasonMapper.seasonTitle(source).base.trim()
    return own.ifEmpty { local.ifEmpty { source } }
}

private val LATIN = Regex("""[A-Za-z\u00C0-\u024F]""")
