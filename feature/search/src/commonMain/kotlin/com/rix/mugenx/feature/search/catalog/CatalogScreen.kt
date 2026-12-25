package com.rix.mugenx.feature.search.catalog

import com.rix.mugenx.core.ui.shortcut.ShortcutHandler
import com.rix.mugenx.core.ui.shortcut.AppShortcut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.model.Person
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.ui.component.ProviderSwitcherButton
import com.rix.mugenx.core.ui.component.ProviderSwitcherInlineButton
import com.rix.mugenx.core.ui.component.ProviderSwitcherSheet
import com.rix.mugenx.core.ui.component.SourceOption
import com.rix.mugenx.core.ui.device.LocalIsDesktop
import com.rix.mugenx.core.ui.device.LocalIsTv
import com.rix.mugenx.core.ui.modifier.ShimmerProvider
import com.rix.mugenx.core.ui.modifier.ShimmerTextShape
import com.rix.mugenx.core.ui.modifier.shimmer
import com.rix.mugenx.core.ui.platform.SearchShortcut
import com.rix.mugenx.core.ui.platform.windowSizeDp
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/**
 * Root of the Search tab: a search bar over the catalog of the source selected for Home (the
 * same source, switched with the same button as on Home: floating on phones, in the header on TV
 * and desktop). The catalog is "All titles" across the full width, when the source can list
 * everything, then its categories as boxes, two per row on phones. In a wide window the boxes
 * fill the height of the window ([catalogGridLayout]). A category with subcategories
 * opens [CatalogNodeScreen], one without opens its titles.
 *
 * The bar only leads into the search ([onOpenSearch]): the search is a page of the back stack,
 * so opening a title from it and going back is an ordinary push and pop. The query is what was
 * said to the microphone of the bar, or null for the page to open empty with the keyboard up.
 * The search covers every source, not only the selected one.
 *
 * On a wide desktop window the tab is [DesktopCatalogScreen] instead: search field, categories and
 * titles on one page, and [onNavigateToDetails] opens a title from it.
 */
@Composable
fun CatalogScreen(
    onOpenSearch: (query: String?) -> Unit,
    onOpen: (CatalogDestination) -> Unit,
    onNavigateToDetails: (MediaItem) -> Unit,
    onOpenPerson: (Person) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: CatalogViewModel = koinViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    ShortcutHandler(AppShortcut.REFRESH) { viewModel.reload() }

    var showSourceSwitcher by remember { mutableStateOf(false) }
    val ready = state as? CatalogUiState.Ready
    val canSwitch = ready != null && ready.sources.size > 1
    val inlineSwitcher = LocalIsTv.current || LocalIsDesktop.current
    val gridState = rememberLazyGridState()

    val sourceId = ready?.selected?.id
    var shownSource by rememberSaveable { mutableStateOf(sourceId) }
    LaunchedEffect(sourceId) {
        if (sourceId == null) return@LaunchedEffect
        if (shownSource != null && shownSource != sourceId) gridState.scrollToItem(0)
        shownSource = sourceId
    }

    val metrics = catalogMetrics()
    if (LocalIsDesktop.current && windowSizeDp().width >= DesktopLayoutMinWidth) {
        DesktopCatalogScreen(
            viewModel = viewModel,
            onNavigateToDetails = onNavigateToDetails,
            onOpenPerson = onOpenPerson,
            onOpenSourceSwitcher = { showSourceSwitcher = true },
            modifier = modifier,
        )
    } else if (LocalIsTv.current) {
        TvCatalogScreen(
            state = state,
            onOpenSearch = onOpenSearch,
            onOpenSourceSwitcher = { showSourceSwitcher = true },
            onNavigateToDetails = onNavigateToDetails,
            onRetry = viewModel::reload,
            modifier = modifier,
        )
    } else Box(modifier = modifier.fillMaxSize()) {
        if (LocalIsDesktop.current) {
            val shortcutPending by SearchShortcut.pending.collectAsStateWithLifecycle()
            LaunchedEffect(shortcutPending) {
                if (!shortcutPending) return@LaunchedEffect
                SearchShortcut.consume()
                onOpenSearch(null)
            }
        }
        Column(modifier = Modifier.fillMaxSize()) {
            CatalogHeader(
                metrics = metrics,
                searchBar = { barModifier ->
                    CatalogSearchPill(
                        onClick = { onOpenSearch(null) },
                        onVoiceResult = { text -> onOpenSearch(text) },
                        modifier = barModifier,
                    )
                },
                sourceButton = if (inlineSwitcher && canSwitch) {
                    { ProviderSwitcherInlineButton(label = ready.selected.displayName, onClick = { showSourceSwitcher = true }) }
                } else {
                    null
                },
            )
            when (val current = state) {
                CatalogUiState.Loading -> CatalogSkeleton(metrics = metrics)
                CatalogUiState.NoSources -> CatalogMessage(Res.string.catalog_no_sources)
                is CatalogUiState.Ready -> when {
                    current.catalog == null -> CatalogSkeleton(metrics = metrics)
                    current.isEmpty -> CatalogMessage(Res.string.catalog_empty, onRetry = viewModel::reload)
                    else -> CatalogContent(state = current, gridState = gridState, metrics = metrics, onOpen = onOpen)
                }
            }
        }
        if (!inlineSwitcher && canSwitch) {
            ProviderSwitcherButton(
                label = ready.selected.displayName,
                expanded = !gridState.canScrollBackward,
                onClick = { showSourceSwitcher = true },
                modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
            )
        }
    }

    if (showSourceSwitcher && ready != null) {
        ProviderSwitcherSheet(
            providers = ready.sources.map { SourceOption(it.id, it.displayName) },
            selectedProviderId = ready.selected.id,
            onSelect = { providerId ->
                viewModel.selectSource(providerId)
                showSourceSwitcher = false
            },
            onDismiss = { showSourceSwitcher = false },
        )
    }
}

private val DesktopLayoutMinWidth = 840.dp

@Composable
internal fun CatalogHeader(
    metrics: CatalogMetrics,
    searchBar: @Composable (Modifier) -> Unit,
    sourceButton: (@Composable () -> Unit)?,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (metrics.wide) 24.dp else 12.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = metrics.horizontalPadding, vertical = metrics.headerVerticalPadding),
    ) {
        searchBar(Modifier.weight(1f))
        sourceButton?.invoke()
    }
}

private fun catalogContentPadding(metrics: CatalogMetrics) = PaddingValues(
    start = metrics.horizontalPadding,
    end = metrics.horizontalPadding,
    top = 8.dp,
    bottom = if (metrics.wide) 32.dp else 96.dp,
)

private fun catalogChromeHeight(metrics: CatalogMetrics, hasHero: Boolean, titleHeight: Dp): Dp {
    val padding = catalogContentPadding(metrics)
    val hero = if (hasHero) metrics.heroHeight + metrics.spacing else 0.dp
    return padding.calculateTopPadding() + padding.calculateBottomPadding() + hero + metrics.spacing + titleHeight + metrics.spacing
}

@Composable
internal fun CatalogContent(
    state: CatalogUiState.Ready,
    gridState: LazyGridState,
    metrics: CatalogMetrics,
    onOpen: (CatalogDestination) -> Unit,
    modifier: Modifier = Modifier,
) {
    val source = state.selected
    val catalog = state.catalog ?: return
    val palette = MaterialTheme.colorScheme.tilePalette()
    val allTitles = stringResource(Res.string.catalog_all)
    val titleStyle = if (metrics.wide) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleLarge
    val titleHeight = with(LocalDensity.current) { titleStyle.lineHeight.takeIf { it.isSpecified }?.toDp() ?: 32.dp }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val layout = catalogGridLayout(
            metrics = metrics,
            width = maxWidth - metrics.horizontalPadding * 2,
            height = maxHeight - catalogChromeHeight(metrics, hasHero = catalog.browseAll, titleHeight = titleHeight),
            count = catalog.nodes.size,
        )
        LazyVerticalGrid(
            state = gridState,
            columns = layout.columns?.let { GridCells.Fixed(it) } ?: GridCells.Adaptive(minSize = metrics.tileMinWidth),
            contentPadding = catalogContentPadding(metrics),
            horizontalArrangement = Arrangement.spacedBy(metrics.spacing),
            verticalArrangement = Arrangement.spacedBy(metrics.spacing),
            modifier = Modifier.fillMaxSize(),
        ) {
            if (catalog.browseAll) {
                item(key = "all:${source.id}", span = { GridItemSpan(maxLineSpan) }, contentType = "hero") {
                    CatalogTile(
                        label = allTitles,
                        supportingText = source.displayName,
                        colors = MaterialTheme.colorScheme.heroTileColors(),
                        height = metrics.heroHeight,
                        icon = Icons.Rounded.GridView,
                        onClick = {
                            onOpen(CatalogDestination.Grid(source.id, filters = emptyMap(), title = allTitles, subtitle = source.displayName))
                        },
                    )
                }
            }
            item(key = "categories", span = { GridItemSpan(maxLineSpan) }, contentType = "title") {
                Text(
                    text = stringResource(Res.string.catalog_categories),
                    style = titleStyle,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = metrics.spacing).semantics { heading() },
                )
            }
            itemsIndexed(
                items = catalog.nodes,
                key = { _, node -> "node:${source.id}:${node.id}" },
                contentType = { _, _ -> "tile" },
            ) { index, node ->
                CatalogTile(
                    label = node.label,
                    colors = palette[index % palette.size],
                    height = layout.tileHeight,
                    onClick = { onOpen(node.destination(source.id, source.displayName, parents = emptyList())) },
                )
            }
        }
    }
}

@Composable
internal fun CatalogSkeleton(metrics: CatalogMetrics, modifier: Modifier = Modifier) {
    val shape = MaterialTheme.shapes.large
    ShimmerProvider(enabled = true, modifier = modifier.fillMaxSize()) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val layout = catalogGridLayout(
                metrics = metrics,
                width = maxWidth - metrics.horizontalPadding * 2,
                height = maxHeight - catalogChromeHeight(metrics, hasHero = true, titleHeight = SkeletonTitleHeight),
                count = SkeletonTileCount,
            )
            LazyVerticalGrid(
                columns = layout.columns?.let { GridCells.Fixed(it) } ?: GridCells.Adaptive(minSize = metrics.tileMinWidth),
                contentPadding = catalogContentPadding(metrics),
                horizontalArrangement = Arrangement.spacedBy(metrics.spacing),
                verticalArrangement = Arrangement.spacedBy(metrics.spacing),
                userScrollEnabled = false,
                modifier = Modifier.fillMaxSize(),
            ) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Box(Modifier.fillMaxWidth().height(metrics.heroHeight).shimmer(shape))
                }
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Box(Modifier.padding(top = metrics.spacing).width(SkeletonTitleWidth).height(SkeletonTitleHeight).shimmer(ShimmerTextShape))
                }
                items(SkeletonTileCount) {
                    Box(Modifier.fillMaxWidth().height(layout.tileHeight).shimmer(shape))
                }
            }
        }
    }
}

private const val SkeletonTileCount = 8
private val SkeletonTitleWidth = 140.dp
private val SkeletonTitleHeight = 28.dp

@Composable
internal fun CatalogMessage(text: StringResource, onRetry: (() -> Unit)? = null) {
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = stringResource(text),
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (onRetry != null) {
            FilledTonalButton(onClick = onRetry, modifier = Modifier.padding(top = 16.dp)) {
                Text(stringResource(Res.string.common_retry))
            }
        }
    }
}
