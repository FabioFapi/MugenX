package com.rix.mugenx.feature.search.catalog

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.ui.component.ProviderSwitcherInlineButton
import com.rix.mugenx.core.ui.component.TvSafeHorizontal
import com.rix.mugenx.core.ui.component.TvSafeVertical
import com.rix.mugenx.core.ui.modifier.rememberTvFocus
import com.rix.mugenx.core.ui.modifier.shimmer
import com.rix.mugenx.core.ui.platform.PlatformBackHandler
import com.rix.mugenx.core.ui.modifier.ShimmerProvider
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource

/**
 * The Search tab on TV: the source's categories in a column and, beside it, the titles of the one
 * the remote is on, so browsing never leaves the page. The search bar on top opens the search.
 */
@Composable
internal fun TvCatalogScreen(
    state: CatalogUiState,
    onOpenSearch: (query: String?) -> Unit,
    onOpenSourceSwitcher: () -> Unit,
    onNavigateToDetails: (MediaItem) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ready = state as? CatalogUiState.Ready
    Column(modifier = modifier.fillMaxSize().padding(top = TvSafeVertical)) {
        CatalogHeader(
            metrics = catalogMetrics().copy(headerVerticalPadding = 0.dp),
            searchBar = { barModifier ->
                CatalogSearchPill(
                    onClick = { onOpenSearch(null) },
                    onVoiceResult = { text -> onOpenSearch(text) },
                    modifier = barModifier,
                )
            },
            sourceButton = if (ready != null && ready.sources.size > 1) {
                { ProviderSwitcherInlineButton(label = ready.selected.displayName, onClick = onOpenSourceSwitcher) }
            } else {
                null
            },
        )
        val catalog = ready?.catalog
        when {
            state is CatalogUiState.NoSources -> CatalogMessage(Res.string.catalog_no_sources)
            ready != null && ready.isEmpty -> CatalogMessage(Res.string.catalog_empty, onRetry = onRetry)
            ready == null || catalog == null -> ColumnSkeleton()
            else -> Browser(ready, onNavigateToDetails)
        }
    }
}

const val TvCatalogFocusKey = "catalog/category"

private data class Category(val path: List<String>, val label: String)

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun Browser(state: CatalogUiState.Ready, onNavigateToDetails: (MediaItem) -> Unit) {
    val catalog = state.catalog ?: return
    val allTitles = stringResource(Res.string.catalog_all)
    val categories = remember(catalog, allTitles) {
        val all = if (catalog.browseAll) listOf(Category(emptyList(), allTitles)) else emptyList()
        all + catalog.nodes.map { Category(listOf(it.id), it.label) }
    }

    var selectedPath by rememberSaveable(state.selected.id) { mutableStateOf(categories.first().path) }
    val selected = categories.indexOfFirst { it.path.firstOrNull() == selectedPath.firstOrNull() }.coerceAtLeast(0)
    var focusedPath by remember { mutableStateOf<List<String>?>(null) }
    LaunchedEffect(focusedPath) {
        val path = focusedPath ?: return@LaunchedEffect
        if (path.firstOrNull() == selectedPath.firstOrNull()) return@LaunchedEffect
        delay(SelectDelayMs)
        selectedPath = path
    }

    val focusManager = LocalFocusManager.current
    val selectedFocus = remember { FocusRequester() }
    val columnState = rememberLazyListState()
    var gridFocused by remember { mutableStateOf(false) }
    PlatformBackHandler(enabled = gridFocused) { runCatching { selectedFocus.requestFocus() } }

    Row(modifier = Modifier.fillMaxSize().padding(top = 8.dp)) {
        LazyColumn(
            state = columnState,
            contentPadding = PaddingValues(bottom = TvSafeVertical),
            modifier = Modifier
                .padding(start = 20.dp)
                .width(ColumnWidth)
                .fillMaxHeight()
                .focusProperties { onEnter = { selectedFocus.requestFocus() } }
                .focusGroup(),
        ) {
            itemsIndexed(categories, key = { _, category -> category.path.firstOrNull().orEmpty() }) { index, category ->
                NavigationDrawerItem(
                    label = { Text(category.label, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                    selected = index == selected,
                    onClick = {
                        selectedPath = category.path
                        focusManager.moveFocus(FocusDirection.Right)
                    },
                    colors = NavigationDrawerItemDefaults.colors(unselectedContainerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier
                        .height(48.dp)
                        .then(
                            if (index == selected) {
                                Modifier.rememberTvFocus(TvCatalogFocusKey).focusRequester(selectedFocus)
                            } else {
                                Modifier
                            },
                        )
                        .onFocusChanged { if (it.hasFocus) focusedPath = category.path },
                )
            }
        }
        Box(modifier = Modifier.weight(1f).fillMaxHeight().onFocusChanged { gridFocused = it.hasFocus }.focusGroup()) {
            CategorySide(
                providerId = state.selected.id,
                sourceName = state.selected.displayName,
                nodes = catalog.nodes,
                browseAll = catalog.browseAll,
                selectedPath = selectedPath,
                onSelect = { selectedPath = it },
                onItemClick = onNavigateToDetails,
                contentPadding = PaddingValues(start = 16.dp, end = TvSafeHorizontal, top = 4.dp, bottom = TvSafeVertical),
                compact = true,
            )
        }
    }
}

@Composable
private fun ColumnSkeleton() {
    ShimmerProvider(enabled = true) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(start = 20.dp, top = 8.dp).width(ColumnWidth),
        ) {
            repeat(SkeletonEntries) {
                Box(Modifier.fillMaxWidth().height(40.dp).shimmer(CircleShape))
            }
        }
    }
}

private val ColumnWidth = 184.dp
private const val SkeletonEntries = 7
private const val SelectDelayMs = 350L
