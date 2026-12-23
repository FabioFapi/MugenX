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
import androidx.compose.foundation.lazy.items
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
import com.rix.mugenx.core.model.HomeSection
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.player.AppPlayerViewModel
import com.rix.mugenx.core.player.EpisodeQueue
import com.rix.mugenx.core.player.playSources
import com.rix.mugenx.core.player.toStreamSource
import kotlinx.coroutines.launch
import com.rix.mugenx.core.providerapi.PlaybackSource
import com.rix.mugenx.core.ui.component.ErrorState
import com.rix.mugenx.core.ui.state.SkeletonLayout
import com.rix.mugenx.feature.home.components.ContinueWatchingShelf
import com.rix.mugenx.feature.home.components.HeroBanner
import com.rix.mugenx.feature.home.components.HomeCarouselShelf
import com.rix.mugenx.feature.home.components.HomeShelf
import com.rix.mugenx.feature.home.components.MAX_CAROUSEL_ITEMS
import com.rix.mugenx.core.ui.component.ProviderSwitcherButton
import com.rix.mugenx.core.ui.component.ProviderSwitcherInlineButton
import com.rix.mugenx.core.ui.device.LocalIsDesktop
import com.rix.mugenx.core.ui.device.LocalIsTv
import com.rix.mugenx.core.ui.component.ProviderSwitcherSheet
import com.rix.mugenx.core.ui.component.SourceOption
import com.rix.mugenx.feature.home.components.placeholderFeatured
import com.rix.mugenx.feature.home.components.placeholderSections
import org.koin.compose.viewmodel.koinViewModel

private suspend fun FocusRequester.requestFocusWhenShown() {
    repeat(10) {
        withFrameNanos { }
        if (runCatching { requestFocus() }.getOrDefault(false)) return
    }
}

/**
 * Home screen: featured banner, "Continue watching", provider sections as carousels or
 * rows, Home source switcher and skeleton while loading.
 */

@Composable
fun HomeScreen(
    onNavigateToDetails: (MediaItem) -> Unit,
    onOpenSection: (HomeSection) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: HomeViewModel = koinViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val continueWatching by viewModel.continueWatching.collectAsStateWithLifecycle()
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

    fun openDetails(item: MediaItem) {
        onNavigateToDetails(item)
    }

    val selectedProvider = availableHomeProviders.firstOrNull { it.id == selectedHomeProviderId }
    val canSwitch = availableHomeProviders.size > 1 && selectedProvider != null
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
        placeholder = { HomeData(featured = placeholderFeatured, sections = placeholderSections) },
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
            onPlay = ::playItem,
            onResume = ::resumeEntry,
            onOpenDetails = ::openDetails,
            onRemoveFromContinueWatching = viewModel::removeFromContinueWatching,
            onToggleFeaturedSaved = viewModel::toggleFeaturedInLibrary,
            onOpenSection = onOpenSection,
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
        )
    }
}

@Composable
private fun HomeContent(
    data: HomeData,
    featuredSaved: Boolean,
    continueWatching: List<ContinueWatchingEntry>,
    onPlay: (MediaItem) -> Unit,
    onResume: (ContinueWatchingEntry) -> Unit,
    onOpenDetails: (MediaItem) -> Unit,
    onRemoveFromContinueWatching: (ContinueWatchingEntry) -> Unit,
    onToggleFeaturedSaved: () -> Unit,
    onOpenSection: (HomeSection) -> Unit,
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
        if (continueWatching.isNotEmpty()) {
            item(key = "continue-watching", contentType = "continue-watching") {
                ContinueWatchingShelf(
                    entries = continueWatching,
                    onItemClick = onResume,
                    onOpenDetails = onOpenDetails,
                    onRemove = onRemoveFromContinueWatching,
                )
            }
        }
        items(data.sections, key = { it.id }, contentType = { it.items.size <= MAX_CAROUSEL_ITEMS }) { section ->
            if (section.items.size <= MAX_CAROUSEL_ITEMS) {
                HomeCarouselShelf(title = section.title, mediaItems = section.items, onItemClick = onOpenDetails)
            } else {
                HomeShelf(
                    title = section.title,
                    mediaItems = section.items,
                    onItemClick = onOpenDetails,
                    onSeeAll = { onOpenSection(section) },
                )
            }
        }
    }
    AppVerticalScrollbar(listState, Modifier.align(Alignment.CenterEnd).fillMaxHeight())
    }
}
