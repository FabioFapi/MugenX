package com.rix.mugenx.core.data.apkext

import androidx.preference.EditTextPreference
import androidx.preference.ListPreference
import androidx.preference.Preference
import androidx.preference.PreferenceGroup
import androidx.preference.TwoStatePreference
import com.rix.mugenx.core.model.CatalogNode
import com.rix.mugenx.core.model.Episode
import com.rix.mugenx.core.model.HomeSectionDef
import com.rix.mugenx.core.model.MediaDetails
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.model.MediaType
import com.rix.mugenx.core.model.PagedResult
import com.rix.mugenx.core.model.ProviderCatalog
import com.rix.mugenx.core.model.SearchQuery
import com.rix.mugenx.core.model.Season
import com.rix.mugenx.core.data.DeclaresAdultContent
import com.rix.mugenx.core.providerapi.ContentProvider
import com.rix.mugenx.core.providerapi.FilterOption
import com.rix.mugenx.core.providerapi.PROVIDER_API_VERSION
import com.rix.mugenx.core.providerapi.PlaybackSource
import com.rix.mugenx.core.providerapi.ProviderCapability
import com.rix.mugenx.core.providerapi.ProviderContext
import com.rix.mugenx.core.providerapi.ProviderMetadata
import com.rix.mugenx.core.providerapi.ProviderSetting
import com.rix.mugenx.core.providerapi.SearchFilter
import com.rix.mugenx.core.providerapi.SubtitleTrack
import com.rix.mugenx.core.resources.*
import eu.kanade.tachiyomi.animesource.AnimeCatalogueSource
import eu.kanade.tachiyomi.animesource.AnimeSource
import eu.kanade.tachiyomi.animesource.ConfigurableAnimeSource
import eu.kanade.tachiyomi.animesource.model.FetchType
import eu.kanade.tachiyomi.animesource.model.Hoster
import eu.kanade.tachiyomi.animesource.model.HttpServer
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.animesource.model.SEpisode
import eu.kanade.tachiyomi.animesource.model.Video
import eu.kanade.tachiyomi.animesource.online.AnimeHttpSource
import eu.kanade.tachiyomi.animesource.online.ParsedAnimeHttpSource
import java.util.concurrent.Executors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.jetbrains.compose.resources.getString

/**
 * One source of an APK extension seen as a MugenX provider: search, popular / latest as Home
 * sections, details with episodes (or seasons, library 17), playable videos and the source's
 * settings.
 *
 * Ids: a title's MediaItem.id is the source's url of it; when the source also keeps data in the
 * title ("memo", library 17) or splits it into seasons, that data follows the url after
 * [EXTRA_SEPARATOR] as JSON, so later calls get it back. Episodes work the same way.
 *
 * Videos: library 14 sources (and newer ones that do not use hosters) list the videos of an
 * episode directly; the others list hosters, each with its videos. Videos without an address are
 * completed through getVideoUrl (library 14) or resolveVideo (16+), several at a time. Videos that
 * need the extension's local server play through it (HttpServer).
 *
 * Type: sources do not say whether a title is a film, a series or an anime (see ApkTitleType.kt).
 *
 * Versions: subtitled and dubbed are the seasons of a title with the same number and a label each
 * (see ApkVersions.kt), as in the native providers. When one episode has several, those that are
 * not subtitled carry their version in the id; when each version is a title of its own, the page
 * of one also has the episodes of the others.
 */
internal class ApkSourceProvider(
    private val source: AnimeSource,
    providerId: String,
    displayName: String,
    private val libVersion: Double,
    override val adultContent: Boolean = false,
) : ContentProvider, DeclaresAdultContent {
    override val metadata = ProviderMetadata(
        id = providerId,
        displayName = displayName,
        capabilities = setOf(
            ProviderCapability.METADATA_SEARCH,
            ProviderCapability.DETAILS,
            ProviderCapability.STREAMING_LINKS,
            ProviderCapability.HOME_SECTIONS,
        ),
        apiVersion = PROVIDER_API_VERSION,
    )

    private var context: ProviderContext? = null

    val language: String get() = (source as? AnimeCatalogueSource)?.lang.orEmpty()

    override fun attach(context: ProviderContext) {
        this.context = context
    }

    override suspend fun search(query: SearchQuery): PagedResult<MediaItem> = io {
        val page = when (query.filters[APK_BROWSE_FILTER]?.firstOrNull()) {
            APK_BROWSE_POPULAR -> source.getPopularAnime(query.page)
            APK_BROWSE_LATEST -> source.getLatestUpdates(query.page)
            else -> source.getSearchAnime(query.page, query.text, source.getFilterList().applying(query.filters))
        }
        PagedResult(page.animes.toItems(), query.page, page.hasNextPage)
    }

    override fun searchFilters(): List<SearchFilter> =
        runCatching { source.getFilterList().toSearchFilters() }.getOrDefault(emptyList())

    override suspend fun catalog(): ProviderCatalog = ProviderCatalog(
        nodes = buildList {
            add(CatalogNode(APK_BROWSE_POPULAR, getString(Res.string.catalog_popular), mapOf(APK_BROWSE_FILTER to setOf(APK_BROWSE_POPULAR))))
            if (source.supportsLatest) {
                add(CatalogNode(APK_BROWSE_LATEST, getString(Res.string.catalog_latest), mapOf(APK_BROWSE_FILTER to setOf(APK_BROWSE_LATEST))))
            }
            addAll(runCatching { source.getFilterList().toCatalogNodes() }.getOrDefault(emptyList()))
        },
    )

    override suspend fun homeSections(): List<HomeSectionDef> = buildList {
        add(HomeSectionDef(SECTION_POPULAR, getString(Res.string.catalog_popular)))
        if (source.supportsLatest) add(HomeSectionDef(SECTION_LATEST, getString(Res.string.catalog_latest)))
        val shelves = io { runCatching { source.getFilterList().toHomeShelves() }.getOrDefault(emptyList()) }
        io { runCatching { source.getFilterList().toDubShelf(language) }.getOrNull() }
            ?.let { add(HomeSectionDef(it.sectionId, getString(Res.string.apk_section_dubbed))) }
        shelves.forEach { shelf -> add(HomeSectionDef(shelf.sectionId, shelf.label)) }
    }

    private val shelfPermits = Semaphore(SHELF_REQUESTS)

    override suspend fun loadHomeSection(sectionId: String, page: Int): PagedResult<MediaItem> = io {
        val shelf = filtersOfSection(sectionId)
        val result = when {
            shelf != null -> shelfPermits.withPermit { source.getSearchAnime(page, "", source.getFilterList().applying(shelf)) }
            sectionId == SECTION_LATEST -> source.getLatestUpdates(page)
            else -> source.getPopularAnime(page)
        }
        val items = result.animes.toItems()
        val dub = if (shelf == null) null else source.getFilterList().toDubShelf(language)?.takeIf { it.filters == shelf }
        PagedResult(
            if (dub == null) items else items.map { it.copy(badges = (it.badges + listOfNotNull(dub.version)).distinct()) },
            page,
            result.hasNextPage,
        )
    }

    override suspend fun loadDetails(item: MediaItem): MediaDetails = io {
        val anime = item.toSAnime()
        val seasons: List<Season>
        val details: SAnime
        if (anime.fetch_type == FetchType.Seasons) {
            val update = source.getAnimeSeasonUpdate(anime, emptyList(), fetchDetails = true, fetchSeasons = true)
            details = update.anime
            val permits = Semaphore(PARALLEL_REQUESTS)
            seasons = coroutineScope {
                update.seasons.sortedBy { it.season_number }.mapIndexed { index, season ->
                    async {
                        permits.withPermit {
                            val episodes = runCatching {
                                source.getAnimeEpisodeUpdate(season, emptyList(), fetchDetails = false, fetchEpisodes = true).episodes
                            }.getOrElse { if (it is CancellationException) throw it else emptyList() }
                            val number = season.season_number.takeIf { it > 0 && it % 1.0 == 0.0 }?.toInt() ?: (index + 1)
                            Season(number, episodes(episodes, season, number), label = season.title.takeIf { it.isNotBlank() })
                        }
                    }
                }.awaitAll()
            }.filter { it.episodes.isNotEmpty() }
        } else {
            coroutineScope {
                val name = versionedTitle(item.title).name
                val sameNamed = if (isKnown(TITLE_VERSIONS)) async { titlesNamed(name) } else null
                val update = source.getAnimeEpisodeUpdate(anime, emptyList(), fetchDetails = true, fetchEpisodes = true)
                details = update.anime
                seasons = versions(anime, update.anime, update.episodes) { sameNamed?.await() ?: titlesNamed(name) }
            }
        }
        val related = if (source.supportsRelatedAnime) {
            runCatching { source.getRelatedAnimeList(anime).flatMap { it.animes }.toItems() }
                .getOrElse { if (it is CancellationException) throw it else emptyList() }
        } else {
            emptyList()
        }
        val description = readDescription(details.description)
        val makers = listOfNotNull(details.author, details.artist).filter { it.isNotBlank() }.distinct()
        MediaDetails(
            item = item.copy(
                type = typeOf(anime.url, genresOf(details)),
                title = details.titleOrNull()?.let { versionedTitle(it).name } ?: item.title,
                year = item.year ?: description.year,
                posterUrl = details.thumbnail_url ?: item.posterUrl,
                backdropUrl = details.background_url ?: item.backdropUrl,
            ),
            synopsis = description.synopsis,
            genres = genresOf(details).filter { versionOf(it) == null } + makers,
            cast = emptyList(),
            seasons = seasons,
            status = statusLabel(details.status),
            score = description.score,
            recommendations = related.distinctBy { it.id }.take(MAX_RELATED),
        )
    }

    private fun genresOf(anime: SAnime): List<String> =
        anime.genre?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()

    private suspend fun versions(
        opened: SAnime,
        details: SAnime,
        list: List<SEpisode>,
        sameNamed: suspend () -> List<Pair<SAnime, VersionedTitle>>,
    ): List<Season> {
        val byEpisode = list.associateWith { versionsOfEpisode(it.scanlator) }
        val inEpisodes = byEpisode.values.flatten().distinct().sortedWith(VersionOrder)
        if (inEpisodes.size > 1) {
            remember(EPISODE_VERSIONS)
            return inEpisodes.map { version ->
                Season(1, episodes(list.filter { version in byEpisode.getValue(it) }, details, 1, version), version)
            }
        }
        val title = versionedTitle(details.titleOrNull() ?: opened.titleOrNull().orEmpty())
        if (title.version != null) remember(TITLE_VERSIONS)
        val others = if (isKnown(TITLE_VERSIONS)) otherVersions(opened, title, sameNamed()) else emptyList()
        val own = title.version
            ?: VERSION_SUB.takeIf { others.isNotEmpty() }
            ?: inEpisodes.singleOrNull()
            ?: readDescription(details.description).version
            ?: genresOf(details).mapNotNull(::versionOf).distinct().singleOrNull()
        return (listOf(Season(1, episodes(list, details, 1), own)) + others).filter { it.episodes.isNotEmpty() }
    }

    private suspend fun titlesNamed(name: String): List<Pair<SAnime, VersionedTitle>> =
        withTimeoutOrNull(VERSIONS_TIMEOUT_MS) {
            runCatching { source.getSearchAnime(1, name, source.getFilterList()).animes }
                .getOrElse { if (it is CancellationException) throw it else null }
        }.orEmpty()
            .mapNotNull { anime -> anime.titleOrNull()?.let { anime to versionedTitle(it) } }
            .filter { (_, title) -> sameName(title.name, name) }

    private suspend fun otherVersions(opened: SAnime, title: VersionedTitle, found: List<Pair<SAnime, VersionedTitle>>): List<Season> {
        val own = title.version ?: VERSION_SUB
        return found
            .filter { (anime, _) -> anime.url != opened.url }
            .map { (anime, other) -> anime to (other.version ?: VERSION_SUB) }
            .filter { (_, version) -> version != own }
            .distinctBy { (_, version) -> version }
            .sortedWith(compareBy(VersionOrder) { (_, version) -> version })
            .mapNotNull { (anime, version) ->
                withTimeoutOrNull(VERSIONS_TIMEOUT_MS) {
                    runCatching {
                        val update = source.getAnimeEpisodeUpdate(anime, emptyList(), fetchDetails = false, fetchEpisodes = true)
                        Season(1, episodes(update.episodes, anime, 1), version)
                    }.getOrElse { if (it is CancellationException) throw it else null }
                }
            }
    }

    private fun remember(fact: String) {
        if (!isKnown(fact)) context?.storage?.putString(fact, "true")
    }

    private fun isKnown(fact: String): Boolean = context?.storage?.getString(fact) == "true"

    private fun episodes(list: List<SEpisode>, anime: SAnime, season: Int, version: String? = null): List<Episode> {
        val series = anime.titleOrNull()?.let { versionedTitle(it).name.replace(TITLE_SEPARATOR, " - ") }
        list.forEach { (source as? AnimeHttpSource)?.prepareNewEpisode(it, anime) }
        val numbers = list.map { it.episode_number }
        val usable = numbers.all { it > 0 && it % 1f == 0f } && numbers.toSet().size == numbers.size
        val ordered = if (numbers.all { it >= 0 }) list.sortedBy { it.episode_number } else list.reversed()
        return ordered.mapIndexed { index, episode ->
            val number = if (usable) episode.episode_number.toInt() else index + 1
            Episode(
                item = MediaItem(
                    id = encode(episode.url, Extra(memo = episode.memo.takeIf { it.isNotEmpty() }, version = version.takeIf { it != VERSION_SUB })),
                    sourceProviderId = metadata.id,
                    type = MediaType.EPISODE,
                    title = listOfNotNull(series, episode.name).joinToString(TITLE_SEPARATOR),
                    posterUrl = episode.preview_url ?: anime.thumbnail_url,
                    backdropUrl = null,
                    year = null,
                ),
                seasonNumber = season,
                episodeNumber = number,
                title = episodeName(episode.name, number),
                thumbnailUrl = episode.preview_url,
                synopsis = episode.summary,
                isFiller = episode.fillermark,
            )
        }
    }

    override suspend fun loadLinks(item: MediaItem): List<PlaybackSource> = io {
        val episode = if (item.type == MediaType.EPISODE) {
            item.toSEpisode()
        } else {
            loadDetails(item).seasons.firstOrNull()?.episodes?.firstOrNull()?.item?.toSEpisode()
                ?: return@io emptyList()
        }
        val headers = (source as? AnimeHttpSource)?.headers
        val chosen = decode(item.id).second?.version ?: VERSION_SUB.takeIf { isKnown(EPISODE_VERSIONS) }
        val found = videos(episode).ifEmpty { videos(episode) }
        val videos = inVersion(chosen, found)
            .mapNotNull(::servedLocally)
            .filterNot { it.videoUrl.isBlank() || it.videoUrl == "null" }
            .sortedWith(compareBy({ !it.preferred }, { LOCAL_ADDRESS.containsMatchIn(it.videoUrl) }))
        val permits = Semaphore(PARALLEL_REQUESTS)
        val mimeTypes = coroutineScope {
            videos.map { video ->
                async { mimeTypeOf(video.videoUrl) ?: permits.withPermit { probeMimeType(video.videoUrl, video.headers ?: headers) } }
            }.awaitAll()
        }
        videos.mapIndexed { index, video ->
                PlaybackSource.Media3Playable(
                    uri = video.videoUrl,
                    mimeType = mimeTypes[index],
                    headers = (video.headers ?: headers)?.associate { it.first to it.second }.orEmpty(),
                    subtitles = video.subtitleTracks.filter { it.url.isNotBlank() }.map { track ->
                        SubtitleTrack(uri = track.url, mimeType = subtitleMimeOf(track.url), language = track.lang, label = track.lang)
                    },
                    label = videoLabel(video.videoTitle, chosen),
                    quality = video.resolution ?: QUALITY.find(video.videoTitle)?.groupValues?.get(1)?.toIntOrNull(),
                )
            }
    }

    private fun inVersion(chosen: String?, videos: List<Video>): List<Video> {
        if (chosen != null) return videos.filter { versionOfVideo(it.videoTitle) == chosen }.ifEmpty { videos }
        val first = videos.firstOrNull()?.let { versionOfVideo(it.videoTitle) } ?: return videos
        return videos.sortedBy { versionOfVideo(it.videoTitle) != first }
    }

    private suspend fun videos(episode: SEpisode): List<Video> {
        val http = source as? AnimeHttpSource
        val list = if (!usesHosters()) {
            @Suppress("DEPRECATION")
            source.getVideoList(episode)
        } else {
            val hosters = source.getHosterList(episode).let { list -> http?.run { list.sortHosters() } ?: list }
            gather(hosters) { videosOf(it) }.flatten()
        }
        val completed = complete(list)
        return http?.run { completed.sortVideos() } ?: completed
    }

    private suspend fun gather(hosters: List<Hoster>, load: suspend (Hoster) -> List<Video>): List<List<Video>> {
        val scope = CoroutineScope(SourceThreads + SupervisorJob())
        try {
            val permits = Semaphore(PARALLEL_HOSTERS)
            val firstFound = CompletableDeferred<Unit>()
            val loads = hosters.map { hoster ->
                scope.async { permits.withPermit { load(hoster) }.also { if (it.isNotEmpty()) firstFound.complete(Unit) } }
            }
            val all = scope.async { loads.joinAll() }
            withTimeoutOrNull(HOSTERS_TIMEOUT_MS) {
                select {
                    all.onAwait { }
                    firstFound.onAwait { }
                }
                withTimeoutOrNull(HOSTER_GRACE_MS) { all.await() }
            }
            @OptIn(ExperimentalCoroutinesApi::class)
            return loads.map { if (it.isCompleted && it.getCompletionExceptionOrNull() == null) it.getCompleted() else emptyList() }
        } finally {
            scope.cancel()
        }
    }

    private val httpServerLock = Any()
    private var httpServer: HttpServer? = null

    private fun localServer(): HttpServer? = synchronized(httpServerLock) {
        httpServer?.takeIf { it.isAlive } ?: runCatching {
            (source as? AnimeHttpSource)?.createHttpServer()?.also { if (!it.isAlive) it.start(SERVER_READ_TIMEOUT_MS, true) }
        }.getOrNull().also { httpServer = it }
    }

    private fun servedLocally(video: Video): Video? {
        if (!video.usesHttpServer()) return video
        val address = localServer()?.url ?: return null
        fun String.served() = if (startsWith(HttpServer.PLACEHOLDER_URL + "/")) address + removePrefix(HttpServer.PLACEHOLDER_URL) else this
        return video.copy(
            videoUrl = video.videoUrl.served(),
            subtitleTracks = video.subtitleTracks.map { it.copy(url = it.url.served()) },
        )
    }

    private suspend fun videosOf(hoster: Hoster): List<Video> =
        runCatching { hoster.videoList ?: source.getVideoList(hoster) }
            .getOrElse { if (it is CancellationException) throw it else emptyList() }

    private suspend fun complete(videos: List<Video>): List<Video> {
        val http = source as? AnimeHttpSource ?: return videos
        val permits = Semaphore(PARALLEL_REQUESTS)
        return coroutineScope {
            videos.map { video ->
                async {
                    permits.withPermit {
                        withTimeoutOrNull(RESOLVE_TIMEOUT_MS) {
                            runCatching {
                                var current = video
                                if ((current.videoUrl.isBlank() || current.videoUrl == "null") && current.url.isNotBlank()) {
                                    current = current.copy(videoUrl = http.getVideoUrl(current))
                                }
                                if (!current.initialized && libVersion >= 16) http.resolveVideo(current) else current
                            }.getOrElse { if (it is CancellationException) throw it else null }
                        }
                    }
                }
            }.awaitAll().filterNotNull()
        }
    }

    private fun usesHosters(): Boolean {
        if (libVersion < 16) return false
        if (source !is AnimeHttpSource) return true
        var current: Class<*>? = source.javaClass
        while (current != null && current != AnimeHttpSource::class.java && current != ParsedAnimeHttpSource::class.java) {
            if (current.declaredMethods.any { it.name in HOSTER_METHODS }) return true
            current = current.superclass
        }
        return false
    }

    private var preferences: List<Preference> = emptyList()

    override fun settings(): List<ProviderSetting> {
        val configurable = source as? ConfigurableAnimeSource ?: return emptyList()
        val built = runCatching {
            val screen = newPreferenceScreen(source.id)
            configurable.setupPreferenceScreen(screen)
            flatten(screen)
        }.getOrDefault(emptyList())
        preferences = built
        val prefs = configurable.getSourcePreferences()
        val storage = context?.storage
        return built.mapNotNull { pref ->
            val key = pref.key ?: return@mapNotNull null
            val title = pref.title?.toString() ?: key
            val summary = pref.summary?.toString()?.takeIf { it.isNotBlank() && "%s" !in it }
            when (pref) {
                is TwoStatePreference -> ProviderSetting.Toggle(key, title, summary, default = runCatching { prefs.getBoolean(key, pref.isChecked) }.getOrDefault(pref.isChecked))
                is ListPreference -> {
                    val values = pref.entryValues ?: return@mapNotNull null
                    val labels = pref.entries ?: values
                    ProviderSetting.Choice(
                        key = key,
                        title = title,
                        options = values.indices.map { FilterOption(values[it].toString(), labels.getOrNull(it)?.toString() ?: values[it].toString()) },
                        default = runCatching { prefs.getString(key, pref.value) }.getOrNull() ?: pref.value,
                        summary = summary,
                    )
                }
                is EditTextPreference -> ProviderSetting.Text(key, title, summary, default = runCatching { prefs.getString(key, pref.text) }.getOrNull() ?: pref.text.orEmpty())
                else -> null
            }
        }.onEach { setting ->
            if (storage != null && storage.getString(setting.key) == null) {
                storage.putString(setting.key, setting.currentValue())
            }
        }
    }

    override fun onSettingsChanged() {
        val configurable = source as? ConfigurableAnimeSource ?: return
        val storage = context?.storage ?: return
        val prefs = configurable.getSourcePreferences()
        val editor = prefs.edit()
        preferences.forEach { pref ->
            val key = pref.key ?: return@forEach
            val value = storage.getString(key) ?: return@forEach
            val newValue: Any = if (pref is TwoStatePreference) value.toBoolean() else value
            runCatching { pref.onPreferenceChangeListener?.onPreferenceChange(pref, newValue) }
            if (newValue is Boolean) editor.putBoolean(key, newValue) else editor.putString(key, value)
        }
        editor.apply()
    }

    private fun flatten(group: PreferenceGroup): List<Preference> = (0 until group.preferenceCount).flatMap { i ->
        when (val pref = group.getPreference(i)) {
            is PreferenceGroup -> flatten(pref)
            else -> listOf(pref)
        }
    }

    private fun ProviderSetting.currentValue(): String = when (this) {
        is ProviderSetting.Toggle -> default.toString()
        is ProviderSetting.Choice -> default.orEmpty()
        is ProviderSetting.Text -> default
    }

    @Serializable
    private data class Extra(val memo: JsonObject? = null, val seasons: Boolean = false, val version: String? = null)

    private fun List<SAnime>.toItems(): List<MediaItem> {
        val versions = mapNotNull { anime -> anime.titleOrNull()?.let { versionedTitle(it).version } }
        if (versions.any { it != VERSION_SUB }) remember(TITLE_VERSIONS)
        if (VERSION_SUB in versions) remember(TITLE_SUB_NAMED)
        return mergeVersions(map { it.toItem() }, onlyDubsNamed = isKnown(TITLE_VERSIONS) && !isKnown(TITLE_SUB_NAMED))
    }

    private fun SAnime.toItem(): MediaItem = MediaItem(
        id = encode(url, Extra(memo = memo.takeIf { it.isNotEmpty() }, seasons = fetch_type == FetchType.Seasons)),
        sourceProviderId = metadata.id,
        type = typeOf(url, genresOf(this)),
        title = titleOrNull() ?: url,
        posterUrl = thumbnail_url,
        backdropUrl = background_url,
        year = null,
    )

    private fun typeOf(url: String, genres: List<String>): MediaType = titleType(source.name, url, genres)

    private fun SAnime.titleOrNull(): String? = runCatching { title }.getOrNull()?.takeIf { it.isNotBlank() }

    private fun MediaItem.toSAnime(): SAnime {
        val (url, extra) = decode(id)
        return SAnime.create().also {
            it.url = url
            it.title = title
            it.thumbnail_url = posterUrl
            extra?.memo?.let { memo -> it.memo = memo }
            if (extra?.seasons == true) it.fetch_type = FetchType.Seasons
        }
    }

    private fun MediaItem.toSEpisode(): SEpisode {
        val (url, extra) = decode(id)
        return SEpisode.create().also {
            it.url = url
            it.name = title.substringAfter(TITLE_SEPARATOR)
            extra?.memo?.let { memo -> it.memo = memo }
        }
    }

    private fun encode(url: String, extra: Extra): String =
        if (extra == Extra()) url else url + EXTRA_SEPARATOR + json.encodeToString(Extra.serializer(), extra)

    private fun decode(id: String): Pair<String, Extra?> {
        val url = id.substringBefore(EXTRA_SEPARATOR)
        val extra = id.substringAfter(EXTRA_SEPARATOR, "").takeIf { it.isNotEmpty() }
            ?.let { runCatching { json.decodeFromString(Extra.serializer(), it) }.getOrNull() }
        return url to extra
    }

    private suspend fun statusLabel(status: Int): String? = when (status) {
        SAnime.ONGOING -> getString(Res.string.tmdb_status_ongoing)
        SAnime.COMPLETED, SAnime.PUBLISHING_FINISHED -> getString(Res.string.tmdb_status_ended)
        SAnime.ON_HIATUS -> getString(Res.string.apk_status_hiatus)
        SAnime.CANCELLED -> getString(Res.string.tmdb_status_canceled)
        SAnime.UPCOMING -> getString(Res.string.tmdb_status_upcoming)
        else -> null
    }

    private fun mimeTypeOf(url: String): String? {
        val path = url.substringBefore('?').lowercase()
        return when {
            path.endsWith(".m3u8") || "m3u8" in path -> "application/x-mpegURL"
            path.endsWith(".mpd") -> "application/dash+xml"
            path.endsWith(".mp4") -> "video/mp4"
            path.endsWith(".mkv") -> "video/x-matroska"
            path.endsWith(".webm") -> "video/webm"
            else -> null
        }
    }

    private suspend fun probeMimeType(url: String, headers: okhttp3.Headers?): String? = withTimeoutOrNull(PROBE_TIMEOUT_MS) {
        runCatching {
            val client = (source as? AnimeHttpSource)?.client ?: return@runCatching null
            val request = okhttp3.Request.Builder().url(url)
                .apply { headers?.let { headers(it) } }
                .header("Range", "bytes=0-1023")
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use null
                val type = response.header("Content-Type").orEmpty().lowercase()
                val head = response.body.source().let { src ->
                    src.request(PROBE_BYTES)
                    src.buffer.snapshot(minOf(src.buffer.size, PROBE_BYTES).toInt()).utf8()
                }.trimStart('\uFEFF', ' ', '\n', '\r', '\t')
                when {
                    head.startsWith("#EXTM3U") || "mpegurl" in type -> "application/x-mpegURL"
                    head.startsWith("<?xml") && "<MPD" in head || head.startsWith("<MPD") || "dash+xml" in type -> "application/dash+xml"
                    else -> null
                }
            }
        }.getOrNull()
    }

    private fun subtitleMimeOf(url: String): String {
        val path = url.substringBefore('?').lowercase()
        return when {
            path.endsWith(".srt") -> "application/x-subrip"
            path.endsWith(".ass") || path.endsWith(".ssa") -> "text/x-ssa"
            path.endsWith(".ttml") || path.endsWith(".xml") -> "application/ttml+xml"
            else -> "text/vtt"
        }
    }

    private suspend fun <T> io(block: suspend () -> T): T = withContext(SourceThreads) { block() }

    override fun toString(): String = "${metadata.displayName} (${(source as? AnimeCatalogueSource)?.lang.orEmpty()})"

    private companion object {
        val SourceThreads = Executors.newCachedThreadPool { task ->
            Thread(null, task, "apk-source", SOURCE_STACK_BYTES).apply { isDaemon = true }
        }.asCoroutineDispatcher().limitedParallelism(64)
        const val SOURCE_STACK_BYTES = 16L * 1024 * 1024
        const val SECTION_POPULAR = "popular"
        const val SECTION_LATEST = "latest"
        const val EXTRA_SEPARATOR = "\u001F"
        const val TITLE_SEPARATOR = " · "

        const val EPISODE_VERSIONS = "_episodeVersions"
        const val TITLE_VERSIONS = "_titleVersions"
        const val TITLE_SUB_NAMED = "_titleSubNamed"
        const val VERSIONS_TIMEOUT_MS = 12_000L
        const val PARALLEL_REQUESTS = 4
        val LOCAL_ADDRESS = Regex("""^http://(127\.0\.0\.1|localhost)[:/]""")
        const val PARALLEL_HOSTERS = 6
        const val HOSTERS_TIMEOUT_MS = 25_000L
        const val HOSTER_GRACE_MS = 5_000L
        const val SERVER_READ_TIMEOUT_MS = 30_000
        const val SHELF_REQUESTS = 2
        const val RESOLVE_TIMEOUT_MS = 20_000L
        const val PROBE_TIMEOUT_MS = 8_000L
        const val PROBE_BYTES = 512L
        const val MAX_RELATED = 30
        val HOSTER_METHODS = setOf("getHosterList", "hosterListRequest", "hosterListParse")
        val QUALITY = Regex("""(\d{3,4})[pP]""")
        val json = Json { ignoreUnknownKeys = true }
    }
}
