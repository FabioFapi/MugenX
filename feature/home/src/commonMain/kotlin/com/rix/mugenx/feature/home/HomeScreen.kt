package com.rix.mugenx.feature.home

import com.rix.mugenx.core.ui.shortcut.ShortcutHandler
import com.rix.mugenx.core.ui.shortcut.AppShortcut
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import com.rix.mugenx.core.ui.platform.PlatformBackHandler
import com.rix.mugenx.core.ui.component.TvSafeHorizontal
import com.rix.mugenx.core.ui.component.TvSafeVertical
import com.rix.mugenx.feature.home.components.shelfEndPadding
import com.rix.mugenx.core.ui.modifier.ShimmerProvider
import com.rix.mugenx.core.ui.modifier.tvScrollToTopOnFocus
import com.rix.mugenx.core.ui.platform.AppVerticalScrollbar
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Box
import com.rix.mugenx.core.ui.platform.LocalAppViewModelStoreOwner
import com.rix.mugenx.core.ui.platform.rememberExternalLauncher

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rix.mugenx.core.data.ContinueWatchingEntry
import com.rix.mugenx.core.data.open.AppOpen
import com.rix.mugenx.core.model.HomeSection
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.player.AppPlayerViewModel
import com.rix.mugenx.core.player.EpisodeQueue
import com.rix.mugenx.core.player.playSources
import com.rix.mugenx.core.player.toStreamSource
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import com.rix.mugenx.core.data.TitleUpdate
import com.rix.mugenx.core.model.ScheduledRelease
import com.rix.mugenx.feature.home.components.AiringTodayShelf
import com.rix.mugenx.feature.home.components.HomeSectionShelf
import com.rix.mugenx.feature.home.components.NewEpisodesShelf
import com.rix.mugenx.feature.home.components.PlanToWatchShelf
import com.rix.mugenx.feature.home.components.shelfShapes
import com.rix.mugenx.core.providerapi.PlaybackSource
import com.rix.mugenx.core.ui.component.ErrorState
import com.rix.mugenx.core.ui.state.SkeletonLayout
import com.rix.mugenx.feature.home.components.ContinueWatchingShelf
import com.rix.mugenx.feature.home.components.HeroBanner
import com.rix.mugenx.feature.home.components.HomeShelf
import com.rix.mugenx.core.ui.component.ProviderSwitcherButton
import com.rix.mugenx.core.ui.component.ProviderSwitcherInlineButton
import com.rix.mugenx.core.ui.device.LocalIsDesktop
import com.rix.mugenx.core.ui.device.LocalIsTv
import com.rix.mugenx.core.ui.component.ProviderSwitcherSheet
import com.rix.mugenx.core.ui.component.SourceOption
import com.rix.mugenx.feature.home.components.placeholderFeatured
import com.rix.mugenx.feature.home.components.placeholderRows
import com.rix.mugenx.feature.home.components.placeholderSections
import com.rix.mugenx.core.data.OwnRow
import com.rix.mugenx.core.resources.*
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

private suspend fun FocusRequester.requestFocusWhenShown() {
    repeat(10) {
        withFrameNanos { }
        if (runCatching { requestFocus() }.getOrDefault(false)) return
    }
}

/**
 * Home screen: featured banner, the user's own rows and the source's sections in the chosen order,
 * Home source switcher (which also leads to the page that arranges them) and skeleton while loading.
 * An own row with nothing in it is left out. The
 * following sections are asked for when only [SECTIONS_AHEAD] rows are left below.
 */

@Composable
fun HomeScreen(
    onNavigateToDetails: (MediaItem) -> Unit,
    onOpenSection: (HomeSection) -> Unit,
    onCustomize: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: HomeViewModel = koinViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val continueWatching by viewModel.continueWatching.collectAsStateWithLifecycle()
    val newEpisodes by viewModel.newEpisodes.collectAsStateWithLifecycle()
    val airingToday by viewModel.airingToday.collectAsStateWithLifecycle()
    val planToWatch by viewModel.planToWatch.collectAsStateWithLifecycle()
    val featuredSaved by viewModel.featuredSaved.collectAsStateWithLifecycle()
    val availableHomeProviders by viewModel.availableHomeProviders.collectAsStateWithLifecycle()
    val selectedHomeProviderId by viewModel.selectedHomeProviderId.collectAsStateWithLifecycle()
    LifecycleResumeEffect(viewModel) {
        viewModel.reloadIfDayChanged()
        onPauseOrDispose {}
    }
    ShortcutHandler(AppShortcut.REFRESH) { viewModel.load() }
    var showProviderSwitcher by remember { mutableStateOf(false) }
    var fabExpanded by rememberSaveable { mutableStateOf(true) }
    val fabScrollConnection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (available.y < -1f) fabExpanded = false else if (available.y > 1f) fabExpanded = true
                return Offset.Zero
            }
        }
    }
    val external = rememberExternalLauncher()
    val playerViewModel: AppPlayerViewModel = koinViewModel(viewModelStoreOwner = LocalAppViewModelStoreOwner.current)
    val preferences by playerViewModel.preferences.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    fun playItem(item: MediaItem) {
        viewModel.resolvePlayback(item) { sources ->
            when (val source = sources.firstOrNull()) {
                is PlaybackSource.Media3Playable -> {
                    if (preferences.useExternalPlayer) {
                        external.openVideo(source.uri, source.mimeType, item.title, source.headers, preferences.externalPlayer)
                    } else {
                        playerViewModel.playSources(item, sources.filterIsInstance<PlaybackSource.Media3Playable>().map { it.toStreamSource() })
                    }
                }
                is PlaybackSource.ExternalApp ->
                    external.openUri(source.intentUri)
                else -> Unit
            }
        }
    }

    fun resumeEntry(entry: ContinueWatchingEntry) {
        viewModel.resolveContinueWatching(entry) { sources, details ->
            when (val source = sources.firstOrNull()) {
                is PlaybackSource.Media3Playable -> {
                    if (preferences.useExternalPlayer) {
                        external.openVideo(source.uri, source.mimeType, entry.title, source.headers, preferences.externalPlayer)
                    } else scope.launch {
                        playerViewModel.playSources(
                            item = entry.item,
                            sources = sources.filterIsInstance<PlaybackSource.Media3Playable>().map { it.toStreamSource() },
                            queue = details?.let { EpisodeQueue.forEpisode(entry.item, it, entry.version) },
                        )
                    }
                }
                is PlaybackSource.ExternalApp ->
                    external.openUri(source.intentUri)
                else -> Unit
            }
        }
    }

    val openRequest by viewModel.openRequest.collectAsStateWithLifecycle()
    LaunchedEffect(openRequest) {
        (openRequest as? AppOpen.Resume)?.let { viewModel.findEntry(it, ::resumeEntry) }
    }

    fun openDetails(item: MediaItem) {
        onNavigateToDetails(item)
    }

    val selectedProvider = availableHomeProviders.firstOrNull { it.id == selectedHomeProviderId }
    val canSwitch = selectedProvider != null
    val inlineSwitcher = LocalIsTv.current || LocalIsDesktop.current
    val sourceButton: (@Composable (Modifier) -> Unit)? = if (inlineSwitcher && canSwitch) {
        { buttonModifier ->
            ProviderSwitcherInlineButton(
                label = selectedProvider!!.displayName,
                onClick = { showProviderSwitcher = true },
                modifier = buttonModifier,
            )
        }
    } else {
        null
    }
    val providerSwitcher: @Composable BoxScope.() -> Unit = {
        if (!inlineSwitcher && canSwitch) {
            ProviderSwitcherButton(
                label = selectedProvider!!.displayName,
                expanded = fabExpanded,
                onClick = { showProviderSwitcher = true },
                modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
            )
        }
    }

    SkeletonLayout(
        state = uiState,
        placeholder = { HomeData(featured = placeholderFeatured, rows = placeholderRows) },
        error = { message ->
            ErrorState(message = message, onRetry = viewModel::load, modifier = Modifier.fillMaxSize())
            providerSwitcher()
            sourceButton?.invoke(Modifier.align(Alignment.TopEnd).padding(16.dp))
        },
        modifier = modifier.fillMaxSize().nestedScroll(fabScrollConnection),
    ) { data ->
        HomeContent(
            data = data,
            featuredSaved = featuredSaved,
            continueWatching = continueWatching,
            newEpisodes = newEpisodes,
            airingToday = airingToday,
            planToWatch = planToWatch,
            onPlay = ::playItem,
            onResume = ::resumeEntry,
            onOpenDetails = ::openDetails,
            onRemoveFromContinueWatching = viewModel::removeFromContinueWatching,
            onToggleFeaturedSaved = viewModel::toggleFeaturedInLibrary,
            onOpenSection = onOpenSection,
            onLoadMoreSections = viewModel::loadMoreSections,
            onCustomize = onCustomize,
            sourceButton = sourceButton,
        )
        providerSwitcher()
    }

    if (showProviderSwitcher) {
        ProviderSwitcherSheet(
            providers = availableHomeProviders.map { SourceOption(it.id, it.displayName) },
            selectedProviderId = selectedHomeProviderId,
            onSelect = { providerId ->
                viewModel.selectHomeProvider(providerId)
                showProviderSwitcher = false
            },
            onDismiss = { showProviderSwitcher = false },
            onCustomizeHome = {
                showProviderSwitcher = false
                onCustomize()
            },
        )
    }
}

@Composable
internal fun HomeContent(
    data: HomeData,
    featuredSaved: Boolean,
    continueWatching: List<ContinueWatchingEntry>,
    newEpisodes: List<TitleUpdate>,
    airingToday: List<ScheduledRelease>,
    planToWatch: List<MediaItem>,
    onPlay: (MediaItem) -> Unit,
    onResume: (ContinueWatchingEntry) -> Unit,
    onOpenDetails: (MediaItem) -> Unit,
    onRemoveFromContinueWatching: (ContinueWatchingEntry) -> Unit,
    onToggleFeaturedSaved: () -> Unit,
    onOpenSection: (HomeSection) -> Unit,
    onLoadMoreSections: () -> Unit,
    onCustomize: () -> Unit,
    sourceButton: (@Composable (Modifier) -> Unit)? = null,
) {
    val listState = rememberLazyListState()
    val isTv = LocalIsTv.current
    val topFocus = remember { FocusRequester() }
    var focused by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    PlatformBackHandler(enabled = isTv && focused && listState.canScrollBackward) {
        scope.launch {
            listState.animateScrollToItem(0)
            topFocus.requestFocusWhenShown()
        }
    }
    val loadMoreSections by rememberUpdatedState(onLoadMoreSections)
    if (data.hasMoreSections) {
        LaunchedEffect(listState, data.sourceId, data.sectionsAsked) {
            snapshotFlow {
                val layout = listState.layoutInfo
                val last = layout.visibleItemsInfo.lastOrNull()?.index ?: return@snapshotFlow false
                last >= layout.totalItemsCount - 1 - SECTIONS_AHEAD
            }.distinctUntilChanged().filter { it }.collect { loadMoreSections() }
        }
    }
    val shapes = remember(data.rows, isTv) { data.sections.let { it.map { section -> section.id }.zip(shelfShapes(it, isTv)).toMap() } }
    val banner = data.featured != null || data.featuredPending
    val contentPadding = if (isTv) {
        PaddingValues(top = if (banner) 0.dp else TvSafeVertical, bottom = TvSafeVertical)
    } else {
        PaddingValues()
    }
    val sourcePadding = if (isTv) {
        Modifier.padding(top = TvSafeVertical, end = TvSafeHorizontal)
    } else {
        Modifier.padding(16.dp)
    }
    Box(modifier = Modifier.fillMaxSize().onFocusChanged { focused = it.hasFocus }) {
    LazyColumn(state = listState, contentPadding = contentPadding, modifier = Modifier.fillMaxSize()) {
        val featured = data.featured
        if (featured != null) {
            item(key = "featured", contentType = "featured") {
                Box(modifier = Modifier.tvScrollToTopOnFocus(listState).focusRequester(topFocus).focusGroup()) {
                    HeroBanner(
                        item = featured,
                        isSaved = featuredSaved,
                        onPlay = { onPlay(featured) },
                        onInfo = { onOpenDetails(featured) },
                        onToggleSave = onToggleFeaturedSaved,
                    )
                    sourceButton?.invoke(Modifier.align(Alignment.TopEnd).then(sourcePadding))
                }
            }
        } else if (data.featuredPending) {
            item(key = "featured", contentType = "featured") {
                Box {
                    ShimmerProvider(enabled = true) {
                        HeroBanner(item = placeholderFeatured, isSaved = false, onPlay = {}, onInfo = {}, onToggleSave = {})
                    }
                    sourceButton?.invoke(Modifier.align(Alignment.TopEnd).then(sourcePadding))
                }
            }
        } else if (sourceButton != null) {
            item(key = "source", contentType = "source") {
                Box(modifier = Modifier.fillMaxWidth().padding(start = 16.dp, top = 16.dp, end = shelfEndPadding(), bottom = 16.dp), contentAlignment = Alignment.CenterEnd) {
                    sourceButton(Modifier)
                }
            }
        }
        val ownShown = data.rows.filterIsInstance<HomeRow.Own>().map { it.row }.filter { row ->
            when (row) {
                OwnRow.CONTINUE_WATCHING -> continueWatching.isNotEmpty()
                OwnRow.NEW_EPISODES -> newEpisodes.isNotEmpty()
                OwnRow.AIRING_TODAY -> airingToday.isNotEmpty()
                OwnRow.PLAN_TO_WATCH -> planToWatch.isNotEmpty()
            }
        }
        data.rows.forEach { row ->
            when (row) {
                is HomeRow.Own -> if (row.row in ownShown) {
                    item(key = row.row.key, contentType = row.row) {
                        when (row.row) {
                            OwnRow.CONTINUE_WATCHING -> ContinueWatchingShelf(
                                entries = continueWatching,
                                onItemClick = onResume,
                                onOpenDetails = onOpenDetails,
                                onRemove = onRemoveFromContinueWatching,
                            )
                            OwnRow.NEW_EPISODES -> NewEpisodesShelf(newEpisodes, onOpenDetails)
                            OwnRow.AIRING_TODAY -> AiringTodayShelf(airingToday, onOpenDetails)
                            OwnRow.PLAN_TO_WATCH -> PlanToWatchShelf(planToWatch, onOpenDetails)
                        }
                    }
                }
                is HomeRow.Section -> {
                    val section = row.section
                    val shape = shapes.getValue(section.id)
                    item(key = "section/${section.id}", contentType = shape) {
                        HomeSectionShelf(section, shape, onItemClick = onOpenDetails, onSeeAll = { onOpenSection(section) })
                    }
                }
            }
        }
        if (data.sections.isEmpty() && ownShown.isEmpty() && !data.hasMoreSections) {
            item(key = "nothing", contentType = "nothing") {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth().padding(32.dp)) {
                    Text(stringResource(Res.string.home_nothing_to_show), style = MaterialTheme.typography.bodyLarge)
                    TextButton(onClick = onCustomize) { Text(stringResource(Res.string.home_customize)) }
                }
            }
        }
        if (data.hasMoreSections) {
            item(key = "more-sections", contentType = "more-sections") {
                ShimmerProvider(enabled = true) {
                    HomeShelf(title = placeholderSections.last().title, mediaItems = placeholderSections.last().items, onItemClick = {}, onSeeAll = null)
                }
            }
        }
    }
    AppVerticalScrollbar(listState, Modifier.align(Alignment.CenterEnd).fillMaxHeight())
    }
}

private const val SECTIONS_AHEAD = 1
