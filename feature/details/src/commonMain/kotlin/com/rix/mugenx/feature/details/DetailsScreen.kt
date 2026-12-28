package com.rix.mugenx.feature.details

import com.rix.mugenx.core.data.share.TitleLink
import com.rix.mugenx.core.model.ExternalIds
import com.rix.mugenx.core.model.Person
import com.rix.mugenx.core.ui.shortcut.ShortcutHandler
import com.rix.mugenx.core.ui.shortcut.AppShortcut
import com.rix.mugenx.core.ui.platform.AppVerticalScrollbar
import androidx.compose.ui.Alignment
import com.rix.mugenx.core.ui.platform.LocalAppViewModelStoreOwner
import com.rix.mugenx.core.ui.platform.rememberExternalLauncher
import com.rix.mugenx.core.ui.platform.rememberShareText
import com.rix.mugenx.core.ui.platform.rememberNotificationPermissionGate
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.graphicsLayer
import com.rix.mugenx.feature.details.components.MigrationDialog
import com.rix.mugenx.feature.details.components.TmdbMatchDialog
import com.rix.mugenx.core.data.metadata.CardArt
import com.rix.mugenx.core.data.metadata.TitleExtras
import com.rix.mugenx.core.data.metadata.TmdbMatchInfo
import com.rix.mugenx.core.data.metadata.withCardArt
import com.rix.mugenx.core.data.tmdb.TmdbImages
import com.rix.mugenx.feature.details.components.CategoryPickerDialog
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.tooling.preview.Devices
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rix.mugenx.core.data.LibraryStatus
import com.rix.mugenx.core.data.WatchProgress
import com.rix.mugenx.core.data.anilist.AniListCharacter
import com.rix.mugenx.core.data.anilist.AniListCharacterRole
import com.rix.mugenx.core.data.anilist.AniListStaff
import com.rix.mugenx.core.data.anilist.AniListStatus
import com.rix.mugenx.core.data.kitsu.KitsuStatus
import com.rix.mugenx.core.data.simkl.SimklStatus
import com.rix.mugenx.core.data.myanimelist.MyAnimeListStatus
import com.rix.mugenx.core.model.Episode
import com.rix.mugenx.core.model.MediaDetails
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.model.MediaType
import com.rix.mugenx.core.model.Season
import com.rix.mugenx.core.player.AppPlayerViewModel
import com.rix.mugenx.core.player.DownloadInfo
import com.rix.mugenx.core.player.DownloadMetadata
import com.rix.mugenx.core.player.EpisodeQueue
import com.rix.mugenx.core.player.playSources
import com.rix.mugenx.core.player.toStreamSource
import com.rix.mugenx.core.providerapi.PlaybackSource
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.resources.UiText
import com.rix.mugenx.core.ui.component.ErrorState
import com.rix.mugenx.core.ui.device.LocalIsDesktop
import com.rix.mugenx.core.ui.device.LocalIsTv
import com.rix.mugenx.feature.details.components.DesktopDetailsLayout
import com.rix.mugenx.feature.details.components.DesktopTitleBlock
import com.rix.mugenx.feature.details.components.TvDetails
import com.rix.mugenx.feature.details.components.TvDetailsPage
import com.rix.mugenx.feature.details.components.TvEpisodesPage
import com.rix.mugenx.feature.details.components.TvInfoPage
import com.rix.mugenx.feature.details.components.TvMoreLikeThisPage
import com.rix.mugenx.feature.details.components.TvTitlePage
import com.rix.mugenx.feature.details.components.seasonsAreNamed
import com.rix.mugenx.core.ui.text.asString
import androidx.compose.runtime.saveable.rememberSaveable
import com.rix.mugenx.feature.details.components.RatingsAndReviewsSection
import com.rix.mugenx.core.ui.state.LoadState
import com.rix.mugenx.core.ui.state.SkeletonLayout
import com.rix.mugenx.core.ui.state.dataOrNull
import com.rix.mugenx.core.ui.theme.MugenXTheme
import com.rix.mugenx.feature.details.components.formatPosition
import com.rix.mugenx.feature.details.components.DetailsHeader
import com.rix.mugenx.feature.details.components.DetailsHeroImage
import com.rix.mugenx.feature.details.components.DetailsInfo
import com.rix.mugenx.feature.details.components.DetailsTopBar
import com.rix.mugenx.feature.details.components.EpisodeCountHeader
import com.rix.mugenx.feature.details.components.EpisodeListItem
import com.rix.mugenx.feature.details.components.RecommendationsRow
import com.rix.mugenx.feature.details.components.ReviewsSection
import com.rix.mugenx.feature.details.components.SeasonSelector
import com.rix.mugenx.feature.details.components.StatusBarIconsEffect
import com.rix.mugenx.feature.details.components.DetailsTitleBlockKey
import com.rix.mugenx.feature.details.components.rememberDetailsChromeState
import com.rix.mugenx.feature.details.components.placeholderDetails
import kotlinx.coroutines.flow.collectLatest
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/**
 * Title details screen.
 *
 * The hero image is fixed at the top of the screen. The list starts with a transparent gap as
 * tall as the image, then content blocks that each paint the page color, so they slide over the
 * picture while scrolling. The first block (title and actions) has rounded top corners that
 * shrink as it reaches the top edge (DetailsChromeState reads its position from the list layout).
 * The top bar floats over the picture and fills in once the title passes under it. On wide
 * windows the image becomes a banner. On the desktop (wide window, mouse) the page is another
 * one, see DesktopDetailsLayout: a banner across the window and the episodes in a floating card.
 * On TV it is another page again, see TvDetails: no top bar, the picture behind the whole screen
 * and, over it, a title page with a vertical menu that opens the episodes, the similar titles and
 * the remaining information as pages of their own.
 * Also includes playback, sharing, the watched state of episodes, the recommended titles (opened
 * through onOpenDetails) and previews.
 */

private val WideLayoutMinWidth = 600.dp
private val WideHeaderMaxHeight = 340.dp

private const val PhoneBannerHeightShare = 0.75f

private val TwoPaneMinWidth = 840.dp
private val TitleBlockCorner = 28.dp
private val EpisodesPaneTopPadding = 72.dp

@Composable
fun DetailsScreen(
    item: MediaItem,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenDetails: (MediaItem) -> Unit = {},
    onOpenPerson: (Person) -> Unit = {},
    viewModel: DetailsViewModel = koinViewModel { parametersOf(item) },
) {
    val watchProgress by viewModel.watchProgress.collectAsStateWithLifecycle()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val libraryEntry by viewModel.libraryEntry.collectAsStateWithLifecycle()
    val aniListState by viewModel.aniList.collectAsStateWithLifecycle()
    val myAnimeListState by viewModel.myAnimeList.collectAsStateWithLifecycle()
    val kitsuState by viewModel.kitsu.collectAsStateWithLifecycle()
    val simklState by viewModel.simkl.collectAsStateWithLifecycle()
    val characters by viewModel.characters.collectAsStateWithLifecycle()
    val reviews by viewModel.reviews.collectAsStateWithLifecycle()
    val downloads by viewModel.downloads.collectAsStateWithLifecycle()
    val downloadMessage by viewModel.downloadMessage.collectAsStateWithLifecycle()
    val notificationGate = rememberNotificationPermissionGate()
    val external = rememberExternalLauncher()
    val scope = rememberCoroutineScope()
    val shareTextAction = rememberShareText()
    val playerViewModel: AppPlayerViewModel = koinViewModel(viewModelStoreOwner = LocalAppViewModelStoreOwner.current)
    var playbackMessage by remember { mutableStateOf<UiText?>(null) }
    var selectedSeason by remember { mutableIntStateOf(0) }
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val assignedCategories by viewModel.assignedCategories.collectAsStateWithLifecycle()
    var showCategories by remember { mutableStateOf(false) }
    val migration by viewModel.migration.collectAsStateWithLifecycle()
    val extras by viewModel.extras.collectAsStateWithLifecycle()
    val animeDirectors by viewModel.animeDirectors.collectAsStateWithLifecycle()
    val cardArt by viewModel.cardArt.collectAsStateWithLifecycle()
    val tmdbMatch by viewModel.tmdbMatch.collectAsStateWithLifecycle()
    val matchDialog by viewModel.matchDialog.collectAsStateWithLifecycle()

    fun play(target: MediaItem?, season: Season?, fromStart: Boolean = false) {
        playbackMessage = null
        viewModel.resolvePlayback(target) { item, sources ->
            val source = sources.firstOrNull { it is PlaybackSource.Media3Playable }
                ?: sources.firstOrNull { it is PlaybackSource.ExternalApp }
                ?: sources.firstOrNull()
            when (source) {
                is PlaybackSource.Media3Playable -> {
                    val preferences = playerViewModel.preferences.value
                    if (preferences.useExternalPlayer) {
                        external.openVideo(source.uri, source.mimeType, item.title, source.headers, preferences.externalPlayer)
                    } else scope.launch {
                        playerViewModel.playSources(
                            item = item,
                            sources = sources.filterIsInstance<PlaybackSource.Media3Playable>().map { it.toStreamSource() },
                            queue = EpisodeQueue.build(item, uiState.dataOrNull, season),
                            fromStart = fromStart,
                        )
                    }
                }
                is PlaybackSource.ExternalApp -> {
                    external.openUri(source.intentUri)
                }
                is PlaybackSource.Unplayable -> playbackMessage = UiText.Raw(source.reason)
                null -> playbackMessage = UiText.Res(Res.string.details_no_source)
            }
        }
    }

    fun withNotificationPermission(action: () -> Unit) = notificationGate(action)

    fun share() {
        val details = uiState.dataOrNull
        shareTextAction(shareText(item, details))
    }

    DetailsScreenContent(
        item = item,
        uiState = uiState,
        aniListState = aniListState,
        characters = characters,
        libraryStatus = libraryEntry?.status,
        playbackMessage = playbackMessage ?: downloadMessage,
        downloads = downloads,
        selectedSeason = selectedSeason,
        onSelectSeason = { selectedSeason = it },
        onBack = onBack,
        onShare = ::share,
        onSetLibraryStatus = viewModel::setLibraryStatus,
        onRemoveFromLibrary = viewModel::removeFromLibrary,
        onPlay = { target, season -> play(target, season) },
        onRestart = { target, season -> play(target, season, fromStart = true) },
        onDownload = { withNotificationPermission(viewModel::download) },
        onDownloadEpisode = { episode -> withNotificationPermission { viewModel.downloadEpisode(episode) } },
        onDownloadSeason = { season -> withNotificationPermission { viewModel.downloadSeason(season) } },
        onRetry = viewModel::load,
        onSaveAniList = viewModel::saveAniList,
        onRemoveFromAniList = viewModel::removeFromAniList,
        modifier = modifier,
        watchProgress = watchProgress,
        onSetWatched = viewModel::setWatched,
        onMarkPreviousWatched = viewModel::markPreviousWatched,
        onOpenDetails = onOpenDetails,
        onEditCategories = { showCategories = true },
        onMigrate = viewModel::startMigration,
        reviews = reviews,
        onOpenUrl = external::openUri,
        myAnimeListState = myAnimeListState,
        kitsuState = kitsuState,
        simklState = simklState,
        onSaveMyAnimeList = viewModel::saveMyAnimeList,
        onSaveKitsu = viewModel::saveKitsu,
        onSaveSimkl = viewModel::saveSimkl,
        onRemoveFromMyAnimeList = viewModel::removeFromMyAnimeList,
        onRemoveFromKitsu = viewModel::removeFromKitsu,
        onRemoveFromSimkl = viewModel::removeFromSimkl,
        extras = extras,
        directors = animeDirectors.ifEmpty { extras?.directors.orEmpty() },
        onOpenPerson = onOpenPerson,
        cardArt = cardArt,
        onChangeMatch = if (tmdbMatch != TmdbMatchInfo.Disabled) viewModel::openMatchDialog else null,
    )

    matchDialog?.let { state ->
        TmdbMatchDialog(
            state = state,
            onQueryChange = viewModel::searchMatch,
            onSelect = viewModel::chooseMatch,
            onUseSourceData = viewModel::useSourceData,
            onAutomatic = viewModel::automaticMatch,
            onDismiss = viewModel::closeMatchDialog,
        )
    }

    migration?.let { state ->
        MigrationDialog(
            title = item.title,
            state = state,
            onSelect = { target -> viewModel.migrateTo(target) { migrated -> onOpenDetails(migrated) } },
            onDismiss = viewModel::cancelMigration,
        )
    }

    if (showCategories) {
        CategoryPickerDialog(
            categories = categories,
            selected = assignedCategories,
            onChange = viewModel::setCategories,
            onCreate = viewModel::createCategory,
            onDismiss = { showCategories = false },
        )
    }
}

@Composable
fun DetailsScreenContent(
    item: MediaItem,
    uiState: LoadState<MediaDetails>,
    aniListState: AniListPanelState,
    characters: LoadState<List<AniListCharacter>>,
    libraryStatus: LibraryStatus?,
    playbackMessage: UiText?,
    downloads: Map<String, DownloadInfo>,
    selectedSeason: Int,
    onSelectSeason: (Int) -> Unit,
    onBack: () -> Unit,
    onShare: () -> Unit,
    onSetLibraryStatus: (LibraryStatus) -> Unit,
    onRemoveFromLibrary: () -> Unit,
    onPlay: (MediaItem?, Season?) -> Unit,
    onDownload: () -> Unit,
    onDownloadEpisode: (Episode) -> Unit,
    onDownloadSeason: (Season) -> Unit,
    onRetry: () -> Unit,
    onSaveAniList: (status: AniListStatus?, progress: Int?, score: Double?) -> Unit,
    onRemoveFromAniList: () -> Unit,
    modifier: Modifier = Modifier,
    watchProgress: Map<String, WatchProgress> = emptyMap(),
    onSetWatched: (Episode, Boolean) -> Unit = { _, _ -> },
    onMarkPreviousWatched: (Episode, Season) -> Unit = { _, _ -> },
    onOpenDetails: (MediaItem) -> Unit = {},
    onEditCategories: () -> Unit = {},
    onMigrate: () -> Unit = {},
    reviews: ReviewsState = ReviewsState.Hidden,
    onOpenUrl: (String) -> Unit = {},
    myAnimeListState: MyAnimeListPanelState = TrackerPanelState.Hidden,
    kitsuState: KitsuPanelState = TrackerPanelState.Hidden,
    simklState: SimklPanelState = TrackerPanelState.Hidden,
    onSaveMyAnimeList: (status: MyAnimeListStatus?, progress: Int?, score: Int?) -> Unit = { _, _, _ -> },
    onSaveKitsu: (status: KitsuStatus?, progress: Int?, score: Double?) -> Unit = { _, _, _ -> },
    onSaveSimkl: (status: SimklStatus?, progress: Int?, score: Int?) -> Unit = { _, _, _ -> },
    onRemoveFromMyAnimeList: () -> Unit = {},
    onRemoveFromKitsu: () -> Unit = {},
    onRemoveFromSimkl: () -> Unit = {},
    extras: TitleExtras? = null,
    directors: List<Person> = emptyList(),
    onOpenPerson: (Person) -> Unit = {},
    cardArt: CardArt? = null,
    onChangeMatch: (() -> Unit)? = null,
    onRestart: (MediaItem?, Season?) -> Unit = { _, _ -> },
) {
    val cardItem = cardArt?.let(item::withCardArt) ?: item
    val surface = MaterialTheme.colorScheme.surface
    val isDesktop = LocalIsDesktop.current
    val isTv = LocalIsTv.current
    val listState = rememberLazyListState()
    ShortcutHandler(AppShortcut.REFRESH) { onRetry() }
    ShortcutHandler(AppShortcut.SAVE_TITLE, enabled = uiState is LoadState.Success && libraryStatus == null) {
        onSetLibraryStatus(LibraryStatus.PLAN_TO_WATCH)
    }
    var tvPage by rememberSaveable { mutableStateOf(TvDetailsPage.Title) }
    val onTvPageChange: (TvDetailsPage) -> Unit = { tvPage = it }

    var versionPicked by remember { mutableStateOf(false) }

    val chrome = rememberDetailsChromeState(listState)
    val barProgress = remember { Animatable(0f) }
    LaunchedEffect(barProgress) {
        var first = true
        snapshotFlow { chrome.titleUnderBar }.collectLatest { show ->
            val target = if (show) 1f else 0f
            if (first) barProgress.snapTo(target) else barProgress.animateTo(target, tween(durationMillis = 200))
            first = false
        }
    }
    StatusBarIconsEffect(barVisible = { barProgress.value > 0.5f })

    BoxWithConstraints(modifier = modifier.fillMaxSize().background(surface)) {
        val wide = maxWidth >= WideLayoutMinWidth
        val expanded = !isTv && maxWidth >= TwoPaneMinWidth
        val desktopLayout = isDesktop && expanded
        val headerImageHeight = if (wide) {
            (maxHeight * 0.45f).coerceAtMost(WideHeaderMaxHeight)
        } else {
            maxWidth.coerceAtMost(maxHeight * 0.58f)
        }
        val body: @Composable (details: MediaDetails?, errorMessage: String?) -> Unit = { details, errorMessage ->
            val seasons = remember(details) { details?.seasons.orEmpty().filter { it.episodes.isNotEmpty() } }
            val single = remember(seasons, watchProgress, selectedSeason, versionPicked, isTv) {
                if (isTv) null else singleEpisodeTarget(seasons, watchProgress, selectedSeason.takeIf { versionPicked })
            }
            val showEpisodes = seasons.isNotEmpty() && single == null
            val season = single?.season ?: seasons.getOrNull(selectedSeason.coerceIn(0, (seasons.size - 1).coerceAtLeast(0)))
            val resume = remember(seasons, watchProgress, selectedSeason, single) {
                single ?: resumeTarget(seasons, watchProgress, selectedSeason.coerceIn(0, (seasons.size - 1).coerceAtLeast(0)))
            }
            val shown = if (extras != null && details != null) details.item else (details?.item ?: item).let { d ->
                if (cardArt != null) d.copy(title = cardItem.title, year = cardItem.year) else d
            }
            val first = if (extras != null && details != null) details.item else cardItem
            val tmdbBackdrop = listOf(first.backdropUrl, shown.backdropUrl).firstOrNull(TmdbImages::isTmdb)
            val imageUrl = if (wide) {
                first.backdropUrl ?: first.posterUrl ?: shown.backdropUrl ?: shown.posterUrl
            } else {
                tmdbBackdrop ?: first.posterUrl ?: first.backdropUrl ?: shown.posterUrl ?: shown.backdropUrl
            }
            val heroHeight = if (!wide && tmdbBackdrop != null) {
                (maxWidth * PhoneBannerHeightShare).coerceAtMost(maxHeight * 0.58f)
            } else {
                headerImageHeight
            }

            val playLabel = resume?.takeIf { it.resuming }?.let { target ->
                val position = watchProgress[target.episode.item.id]
                    ?.takeIf { !it.isWatched && it.positionMs > 0 }?.positionMs
                if (single != null && position != null) {
                    stringResource(Res.string.details_episode_resume, formatPosition(position))
                } else if (position != null) {
                    stringResource(Res.string.details_continue_episode_at, target.episode.episodeNumber, formatPosition(position))
                } else {
                    stringResource(Res.string.details_continue_episode, target.episode.episodeNumber)
                }
            }
            val playMain = { if (resume != null) onPlay(resume.episode.item, resume.season) else onPlay(null, null) }
            ShortcutHandler(AppShortcut.PLAY_TITLE, enabled = details != null) { playMain() }
            val loading = uiState is LoadState.Loading
            val charactersShown = if (loading) LoadState.Loading else characters
            val reviewsShown = if (loading) ReviewsState.Loading else reviews

            val downloadTarget = single?.episode?.item ?: item
            val mainDownload = downloads[DownloadMetadata.idFor(downloadTarget.sourceProviderId, downloadTarget.id)]
            val showMainDownload = details != null && !showEpisodes
            val downloadMain = { if (single != null) onDownloadEpisode(single.episode) else onDownload() }
            val versionsContent: LazyListScope.() -> Unit = {
                if (single != null && seasons.size > 1) {
                    item(key = "versions", contentType = "seasons") {
                        SeasonSelector(
                            seasons = seasons,
                            selected = season,
                            onSelect = { index ->
                                versionPicked = true
                                onSelectSeason(index)
                            },
                            modifier = Modifier.fillMaxWidth().then(if (desktopLayout) Modifier else Modifier.background(surface)),
                        )
                    }
                }
            }

            val episodesContent: LazyListScope.() -> Unit = {
                if (seasons.size > 1) {
                    item(key = "seasons", contentType = "seasons") {
                        SeasonSelector(
                            seasons = seasons,
                            selected = season,
                            onSelect = onSelectSeason,
                            modifier = Modifier.fillMaxWidth().background(surface),
                        )
                    }
                }
                if (season != null) {
                    item(key = "episodes-count", contentType = "episodes-count") {
                        EpisodeCountHeader(
                            count = season.episodes.size,
                            onDownloadAll = { onDownloadSeason(season) },
                            modifier = Modifier.background(surface),
                        )
                    }
                    itemsIndexed(season.episodes, key = { _, episode -> episode.item.id }, contentType = { _, _ -> "episode" }) { index, episode ->
                        EpisodeListItem(
                            modifier = Modifier.background(surface),
                            episode = episode,
                            download = downloads[DownloadMetadata.idFor(episode.item.sourceProviderId, episode.item.id)],
                            progress = watchProgress[episode.item.id],
                            onClick = { onPlay(episode.item, season) },
                            onDownload = { onDownloadEpisode(episode) },
                            onSetWatched = { watched -> onSetWatched(episode, watched) },
                            onMarkPreviousWatched = if (index > 0) {
                                { onMarkPreviousWatched(episode, season) }
                            } else null,
                            score = extras?.episodeScores?.get(episode.item.id),
                            compact = true,
                        )
                    }
                }
            }
            val twoPane = expanded && details != null && showEpisodes

            val tvPages: @Composable (TvDetailsPage, TvDetailsPage?) -> Unit = { requested, returnedFrom ->
                val page = if (details == null) TvDetailsPage.Title else requested
                val logoUrl = extras?.logoUrl
                val recommendations = details?.recommendations.orEmpty().distinctBy { it.sourceProviderId to it.id }
                when (page) {
                    TvDetailsPage.Title -> {
                        val resumeProgress = resume?.takeIf { it.resuming }
                            ?.let { watchProgress[it.episode.item.id] }
                            ?.takeIf { !it.isWatched && it.positionMs > 0 }
                        val filmProgress = if (details != null && seasons.isEmpty()) {
                            watchProgress[details.item.id]?.takeIf { !it.isWatched && it.positionMs > 0 }
                        } else null
                        val onlyEpisode = seasons.singleOrNull()?.episodes?.singleOrNull()
                        TvTitlePage(
                            item = shown,
                            details = details,
                            extras = extras,
                            playEnabled = uiState is LoadState.Success,
                            onPlay = playMain,
                            libraryStatus = libraryStatus,
                            onSetLibraryStatus = onSetLibraryStatus,
                            onRemoveFromLibrary = onRemoveFromLibrary,
                            returnedFrom = returnedFrom,
                            playLabel = playLabel,
                            playSupporting = resume?.takeIf { seasons.size > 1 }?.season?.let { s ->
                                s.label?.takeIf { seasonsAreNamed(seasons) } ?: stringResource(Res.string.details_season, s.number)
                            },
                            playProgress = (resumeProgress ?: filmProgress)?.fraction,
                            message = errorMessage ?: playbackMessage?.asString(),
                            onRetry = if (errorMessage != null) onRetry else null,
                            onEpisodes = if (seasons.isNotEmpty() && onlyEpisode == null) {
                                {
                                    resume?.let { target -> seasons.indexOf(target.season).takeIf { it >= 0 }?.let(onSelectSeason) }
                                    onTvPageChange(TvDetailsPage.Episodes)
                                }
                            } else null,
                            onRestart = when {
                                resumeProgress != null -> {
                                    { onRestart(resume.episode.item, resume.season) }
                                }
                                filmProgress != null -> {
                                    { onRestart(null, null) }
                                }
                                else -> null
                            },
                            onTrailer = extras?.trailerUrl?.let { url -> { onOpenUrl(url) } },
                            download = downloads[
                                DownloadMetadata.idFor(
                                    onlyEpisode?.item?.sourceProviderId ?: item.sourceProviderId,
                                    onlyEpisode?.item?.id ?: item.id,
                                ),
                            ],
                            onDownload = when {
                                onlyEpisode != null -> {
                                    { onDownloadEpisode(onlyEpisode) }
                                }
                                details != null && seasons.isEmpty() -> onDownload
                                else -> null
                            },
                            onMoreLikeThis = if (recommendations.isNotEmpty()) {
                                { onTvPageChange(TvDetailsPage.MoreLikeThis) }
                            } else null,
                            onInfo = if (details != null) {
                                { onTvPageChange(TvDetailsPage.Info) }
                            } else null,
                            onEditCategories = onEditCategories,
                            onMigrate = onMigrate,
                        )
                    }
                    TvDetailsPage.Episodes -> TvEpisodesPage(
                        title = shown.title,
                        logoUrl = logoUrl,
                        seasons = seasons,
                        selected = selectedSeason,
                        onSelectSeason = onSelectSeason,
                        downloads = downloads,
                        watchProgress = watchProgress,
                        onPlayEpisode = { episode, s -> onPlay(episode.item, s) },
                        onDownloadEpisode = onDownloadEpisode,
                        onDownloadSeason = onDownloadSeason,
                        onSetWatched = onSetWatched,
                        onMarkPreviousWatched = onMarkPreviousWatched,
                        resumeEpisodeId = resume?.episode?.item?.id,
                        episodeScores = extras?.episodeScores,
                        imageUrl = imageUrl,
                        message = playbackMessage?.asString(),
                    )
                    TvDetailsPage.MoreLikeThis -> TvMoreLikeThisPage(items = recommendations, onOpen = onOpenDetails)
                    TvDetailsPage.Info -> if (details != null) TvInfoPage(
                        title = shown.title,
                        logoUrl = logoUrl,
                        details = details,
                        extras = extras,
                        onChangeMatch = onChangeMatch,
                    ) {
                        DetailsInfo(
                            details = details,
                            characters = charactersShown,
                            aniListState = aniListState,
                            playbackMessage = null,
                            onSaveAniList = onSaveAniList,
                            onRemoveFromAniList = onRemoveFromAniList,
                            myAnimeListState = myAnimeListState,
                            kitsuState = kitsuState,
                            simklState = simklState,
                            onSaveMyAnimeList = onSaveMyAnimeList,
                            onSaveKitsu = onSaveKitsu,
                            onSaveSimkl = onSaveSimkl,
                            onRemoveFromMyAnimeList = onRemoveFromMyAnimeList,
                            onRemoveFromKitsu = onRemoveFromKitsu,
                            onRemoveFromSimkl = onRemoveFromSimkl,
                            reviews = reviewsShown,
                            onOpenUrl = onOpenUrl,
                            extras = extras,
                            directors = directors,
                            onOpenPerson = onOpenPerson,
                            showSummary = false,
                        )
                        if (reviewsShown == ReviewsState.Loading || (reviewsShown as? ReviewsState.Ready)?.reviews != null) {
                            ReviewsSection(
                                state = reviewsShown,
                                onOpenUrl = onOpenUrl,
                                modifier = Modifier.padding(bottom = 8.dp),
                            )
                        }
                    }
                }
            }

            val mainPane: @Composable (Modifier) -> Unit = { paneModifier ->
                Box(modifier = paneModifier) {
                    DetailsHeroImage(imageUrl = imageUrl, height = heroHeight, wide = wide || tmdbBackdrop != null)

                    LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                        item(key = "image-gap", contentType = "gap") {
                            Spacer(modifier = Modifier.fillMaxWidth().height(heroHeight))
                        }
                        item(key = DetailsTitleBlockKey, contentType = "header") {
                            DetailsHeader(
                                modifier = Modifier
                                    .graphicsLayer {
                                        val corner = chrome.blockCorner(TitleBlockCorner.toPx())
                                        shape = RoundedCornerShape(topStart = corner, topEnd = corner)
                                        clip = true
                                    }
                                    .background(surface),
                                item = shown,
                                details = details,
                                playEnabled = uiState is LoadState.Success,
                                showDownload = showMainDownload,
                                playLabel = playLabel,
                                onPlay = playMain,
                                onDownload = downloadMain,
                                download = mainDownload,
                                onTitleEnd = { chrome.titleEndInBlock = it },
                                extras = extras,
                                onTrailer = onOpenUrl,
                            )
                        }

                        if (errorMessage != null) {
                            item(key = "error", contentType = "state") {
                                ErrorState(
                                    message = errorMessage,
                                    onRetry = onRetry,
                                    modifier = Modifier.fillMaxWidth().background(surface).heightIn(min = 240.dp),
                                )
                            }
                        }
                        if (details != null) {
                            versionsContent()
                            item(key = "info", contentType = "info") {
                                DetailsInfo(
                                    modifier = Modifier.background(surface),
                                    details = details,
                                    characters = charactersShown,
                                    aniListState = aniListState,
                                    playbackMessage = playbackMessage,
                                    onSaveAniList = onSaveAniList,
                                    onRemoveFromAniList = onRemoveFromAniList,
                                    myAnimeListState = myAnimeListState,
                                    kitsuState = kitsuState,
                                    simklState = simklState,
                                    onSaveMyAnimeList = onSaveMyAnimeList,
                                    onSaveKitsu = onSaveKitsu,
                                    onSaveSimkl = onSaveSimkl,
                                    onRemoveFromMyAnimeList = onRemoveFromMyAnimeList,
                                    onRemoveFromKitsu = onRemoveFromKitsu,
                                    onRemoveFromSimkl = onRemoveFromSimkl,
                                    reviews = reviewsShown,
                                    onOpenUrl = onOpenUrl,
                                    extras = extras,
                                    directors = directors,
                                    onOpenPerson = onOpenPerson,
                                )
                            }
                            if (reviewsShown == ReviewsState.Loading || (reviewsShown as? ReviewsState.Ready)?.reviews != null) {
                                item(key = "reviews", contentType = "reviews") {
                                    ReviewsSection(
                                        state = reviewsShown,
                                        onOpenUrl = onOpenUrl,
                                        modifier = Modifier.background(surface).padding(bottom = 8.dp),
                                    )
                                }
                            }
                            if (!twoPane && showEpisodes) episodesContent()
                            val recommendations = details.recommendations.distinctBy { it.sourceProviderId to it.id }
                            if (recommendations.isNotEmpty()) {
                                item(key = "recommendations", contentType = "recommendations") {
                                    RecommendationsRow(
                                        items = recommendations,
                                        onOpen = onOpenDetails,
                                        modifier = Modifier.fillMaxWidth().background(surface),
                                    )
                                }
                            }
                        }

                        item(key = "bottom-space", contentType = "space") {
                            Spacer(modifier = Modifier.fillMaxWidth().height(24.dp).background(surface))
                        }
                    }
                    AppVerticalScrollbar(listState, Modifier.align(Alignment.CenterEnd).fillMaxHeight())
                }
            }

            if (desktopLayout) {
                val cardHeader: @Composable () -> Unit = {
                    Column {
                        if (seasons.size > 1) {
                            SeasonSelector(seasons = seasons, selected = season, onSelect = onSelectSeason, fullWidth = true)
                        }
                        if (season != null) {
                            EpisodeCountHeader(count = season.episodes.size, onDownloadAll = { onDownloadSeason(season) })
                        }
                    }
                }
                val cardEpisodes: LazyListScope.() -> Unit = {
                    if (season != null) {
                        itemsIndexed(season.episodes, key = { _, episode -> episode.item.id }, contentType = { _, _ -> "episode" }) { index, episode ->
                            EpisodeListItem(
                                episode = episode,
                                download = downloads[DownloadMetadata.idFor(episode.item.sourceProviderId, episode.item.id)],
                                progress = watchProgress[episode.item.id],
                                onClick = { onPlay(episode.item, season) },
                                onDownload = { onDownloadEpisode(episode) },
                                onSetWatched = { watched -> onSetWatched(episode, watched) },
                                onMarkPreviousWatched = if (index > 0) {
                                    { onMarkPreviousWatched(episode, season) }
                                } else null,
                                score = extras?.episodeScores?.get(episode.item.id),
                                compact = true,
                            )
                        }
                    }
                }
                val mainContent: LazyListScope.() -> Unit = {
                    if (errorMessage != null) {
                        item(key = "error", contentType = "state") {
                            ErrorState(
                                message = errorMessage,
                                onRetry = onRetry,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 240.dp),
                            )
                        }
                    }
                    if (details != null) {
                        versionsContent()
                        item(key = "info", contentType = "info") {
                            DetailsInfo(
                                details = details,
                                characters = charactersShown,
                                aniListState = aniListState,
                                playbackMessage = playbackMessage,
                                onSaveAniList = onSaveAniList,
                                onRemoveFromAniList = onRemoveFromAniList,
                                myAnimeListState = myAnimeListState,
                                kitsuState = kitsuState,
                                simklState = simklState,
                                onSaveMyAnimeList = onSaveMyAnimeList,
                                onSaveKitsu = onSaveKitsu,
                                onSaveSimkl = onSaveSimkl,
                                onRemoveFromMyAnimeList = onRemoveFromMyAnimeList,
                                onRemoveFromKitsu = onRemoveFromKitsu,
                                onRemoveFromSimkl = onRemoveFromSimkl,
                                reviews = reviewsShown,
                                onOpenUrl = onOpenUrl,
                                extras = extras,
                                directors = directors,
                                onOpenPerson = onOpenPerson,
                                showRatings = false,
                            )
                        }
                        if (reviewsShown != ReviewsState.Hidden) {
                            item(key = "ratings-reviews", contentType = "reviews") {
                                RatingsAndReviewsSection(state = reviewsShown, onOpenUrl = onOpenUrl)
                            }
                        }
                        val recommendations = details.recommendations.distinctBy { it.sourceProviderId to it.id }
                        if (recommendations.isNotEmpty()) {
                            item(key = "recommendations", contentType = "recommendations") {
                                RecommendationsRow(
                                    items = recommendations,
                                    onOpen = onOpenDetails,
                                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                                )
                            }
                        }
                    }
                    item(key = "bottom-space", contentType = "space") {
                        Spacer(modifier = Modifier.fillMaxWidth().height(24.dp))
                    }
                }
                DesktopDetailsLayout(
                    imageUrl = imageUrl,
                    listState = listState,
                    topBarHeightPx = { chrome.topBarHeight },
                    showEpisodes = details != null && showEpisodes,
                    titleBlock = { height ->
                        DesktopTitleBlock(
                            item = shown,
                            details = details,
                            playEnabled = uiState is LoadState.Success,
                            showDownload = showMainDownload,
                            onPlay = playMain,
                            onDownload = downloadMain,
                            download = mainDownload,
                            onTitleEnd = { chrome.titleEndInBlock = it },
                            height = height,
                            playLabel = playLabel,
                            extras = extras,
                            onTrailer = onOpenUrl,
                        )
                    },
                    content = mainContent,
                    episodesHeader = cardHeader,
                    episodes = cardEpisodes,
                )
            } else if (isTv) {
                TvDetails(
                    page = if (details == null) TvDetailsPage.Title else tvPage,
                    onPageChange = onTvPageChange,
                    imageUrl = imageUrl,
                    content = tvPages,
                )
            } else if (twoPane) {
                Row(modifier = Modifier.fillMaxSize()) {
                    mainPane(Modifier.weight(0.45f).fillMaxHeight())
                    val episodesState = rememberLazyListState()
                    Box(modifier = Modifier.weight(0.55f).fillMaxHeight().background(surface)) {
                        LazyColumn(
                            state = episodesState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(
                                top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + EpisodesPaneTopPadding,
                                bottom = 24.dp,
                            ),
                        ) {
                            episodesContent()
                        }
                        AppVerticalScrollbar(episodesState, Modifier.align(Alignment.CenterEnd).fillMaxHeight())
                    }
                }
            } else {
                mainPane(Modifier.fillMaxSize())
            }
        }

        SkeletonLayout(
            state = uiState,
            placeholder = { placeholderDetails(item) },
            error = { message -> body(null, message) },
            modifier = Modifier.fillMaxSize(),
        ) { details ->
            body(details, null)
        }

        if (!isTv) {
            DetailsTopBar(
                title = (uiState.dataOrNull?.item?.takeIf { extras != null }?.title ?: cardItem.title),
                libraryStatus = libraryStatus,
                filled = barProgress.value,
                onBack = onBack,
                onShare = onShare,
                onSetLibraryStatus = onSetLibraryStatus,
                onRemoveFromLibrary = onRemoveFromLibrary,
                onHeightChanged = { chrome.topBarHeight = it },
                onEditCategories = onEditCategories,
                onMigrate = onMigrate,
                onChangeMatch = onChangeMatch,
            )
        }
    }
}

private fun shareText(item: MediaItem, details: MediaDetails?): String {
    val shown = details?.item ?: item
    val title = shown.year?.let { "${shown.title} ($it)" } ?: shown.title
    return title + "\n" + TitleLink.of(shown, details?.externalIds ?: ExternalIds(), otherName = item.title)
}

private val PreviewItem = MediaItem(
    id = "preview",
    sourceProviderId = "preview",
    type = MediaType.ANIME,
    title = "Titolo di esempio",
    posterUrl = null,
    backdropUrl = null,
    year = 2024,
)

private val PreviewDetails = MediaDetails(
    item = PreviewItem,
    synopsis = "Una trama di esempio, abbastanza lunga da occupare qualche riga sotto il titolo e i pulsanti. ".repeat(4).trim(),
    genres = listOf("Azione", "Avventura", "Fantasy"),
    cast = emptyList(),
    status = "In corso",
    score = 8.4,
    seasons = listOf(
        Season(
            number = 1,
            episodes = (1..12).map { n ->
                Episode(item = PreviewItem.copy(id = "ep$n"), seasonNumber = 1, episodeNumber = n, title = "Episodio di esempio $n")
            },
        ),
    ),
)

private val PreviewCharacters = listOf(
    AniListCharacter(1, "Protagonista", null, AniListCharacterRole.MAIN, AniListStaff(1, "Doppiatore Uno", null)),
    AniListCharacter(2, "Spalla", null, AniListCharacterRole.MAIN, AniListStaff(2, "Doppiatrice Due", null)),
    AniListCharacter(3, "Antagonista", null, AniListCharacterRole.SUPPORTING, AniListStaff(3, "Doppiatore Tre", null)),
    AniListCharacter(4, "Mentore", null, AniListCharacterRole.SUPPORTING, null),
)

@Composable
private fun DetailsScreenPreviewContent(uiState: LoadState<MediaDetails>) {
    MugenXTheme {
        DetailsScreenContent(
            item = PreviewItem,
            uiState = uiState,
            aniListState = TrackerPanelState.Hidden,
            characters = if (uiState is LoadState.Success) LoadState.Success(PreviewCharacters) else LoadState.Success(emptyList()),
            libraryStatus = LibraryStatus.WATCHING,
            playbackMessage = null,
            downloads = emptyMap(),
            selectedSeason = 0,
            onSelectSeason = {},
            onBack = {},
            onShare = {},
            onSetLibraryStatus = {},
            onRemoveFromLibrary = {},
            onPlay = { _, _ -> },
            onDownload = {},
            onDownloadEpisode = {},
            onDownloadSeason = {},
            onRetry = {},
            onSaveAniList = { _, _, _ -> },
            onRemoveFromAniList = {},
        )
    }
}

@Preview(name = "Telefono", showSystemUi = true, device = Devices.PIXEL_7)
@Composable
private fun DetailsScreenPhonePreview() {
    DetailsScreenPreviewContent(LoadState.Success(PreviewDetails))
}

@Preview(name = "Tablet", showSystemUi = true, device = Devices.TABLET)
@Composable
private fun DetailsScreenTabletPreview() {
    DetailsScreenPreviewContent(LoadState.Success(PreviewDetails))
}

@Preview(name = "TV", showSystemUi = true, device = Devices.TV_1080p)
@Composable
private fun DetailsScreenTvPreview() {
    CompositionLocalProvider(LocalIsTv provides true) {
        DetailsScreenPreviewContent(LoadState.Success(PreviewDetails))
    }
}

@Preview(name = "Caricamento", showSystemUi = true, device = Devices.PIXEL_7)
@Composable
private fun DetailsScreenLoadingPreview() {
    DetailsScreenPreviewContent(LoadState.Loading)
}
