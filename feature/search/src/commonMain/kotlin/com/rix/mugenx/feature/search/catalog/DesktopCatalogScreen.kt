package com.rix.mugenx.feature.search.catalog

import com.rix.mugenx.core.ui.shortcut.ShortcutHandler
import com.rix.mugenx.core.ui.shortcut.AppShortcut
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import com.rix.mugenx.core.ui.component.posterGridCells
import com.rix.mugenx.core.ui.component.LocalPosterScale
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.input.clearText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rix.mugenx.core.data.catalogPath
import com.rix.mugenx.core.data.mergedFilters
import com.rix.mugenx.core.model.CatalogNode
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.model.Person
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.ui.component.ProviderSwitcherInlineButton
import com.rix.mugenx.core.ui.component.shelfCardWidth
import com.rix.mugenx.core.ui.modifier.focusHighlight
import com.rix.mugenx.core.ui.platform.PlatformBackHandler
import com.rix.mugenx.core.ui.platform.SearchShortcut
import com.rix.mugenx.feature.search.SearchUiState
import com.rix.mugenx.feature.search.SearchViewModel
import com.rix.mugenx.feature.search.components.DesktopSearchField
import com.rix.mugenx.feature.search.components.SearchActions
import com.rix.mugenx.feature.search.components.SearchResultsContent
import com.rix.mugenx.feature.search.components.SearchTypeChips
import com.rix.mugenx.feature.search.components.SeeAllScreen
import com.rix.mugenx.feature.search.SearchDialogs
import com.rix.mugenx.feature.search.rememberSearchActions
import com.rix.mugenx.feature.search.untilPeople
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/**
 * The Search tab on desktop: one page instead of a catalog that leads to other pages. The header
 * holds a real search field (Ctrl+F or Ctrl+K reach it from anywhere in the app) and the source
 * button; on the left a fixed column lists the source's categories; on the right a grid shows the
 * titles of the chosen category, with the subcategories as chips above it. A submitted search
 * takes the right side, filtered by the search's own filters, and closing it brings the category
 * back where it was. Phones keep [CatalogScreen]'s own pages; TV has [TvCatalogScreen].
 */
@Composable
internal fun DesktopCatalogScreen(
    viewModel: CatalogViewModel,
    onNavigateToDetails: (MediaItem) -> Unit,
    onOpenPerson: (Person) -> Unit,
    onOpenSourceSwitcher: () -> Unit,
    modifier: Modifier = Modifier,
    searchViewModel: SearchViewModel = koinViewModel(),
) {
    val catalogState by viewModel.uiState.collectAsStateWithLifecycle()
    val searchState by searchViewModel.uiState.collectAsStateWithLifecycle()
    val actions = rememberSearchActions(searchViewModel, onNavigateToDetails, onNavigateBack = {}, onOpenPerson = onOpenPerson)
    val fieldFocus = remember { FocusRequester() }

    var fieldFocusedOnce by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (fieldFocusedOnce) return@LaunchedEffect
        fieldFocusedOnce = true
        withFrameNanos { }
        runCatching { fieldFocus.requestFocus() }
    }

    PlatformBackHandler(enabled = searchState.handlesBack) { searchViewModel.onBack() }

    ShortcutHandler(AppShortcut.REFRESH, enabled = searchState.run != null) { searchViewModel.retry() }

    val ready = catalogState as? CatalogUiState.Ready
    val shortcutPending by SearchShortcut.pending.collectAsStateWithLifecycle()
    LaunchedEffect(shortcutPending) {
        if (!shortcutPending) return@LaunchedEffect
        withFrameNanos { }
        runCatching { fieldFocus.requestFocus() }
        SearchShortcut.consume()
    }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = PagePadding, vertical = 12.dp),
        ) {
            Box(modifier = Modifier.weight(1f)) {
                DesktopSearchField(
                    field = searchViewModel.field,
                    state = searchState,
                    actions = actions,
                    focusRequester = fieldFocus,
                    modifier = Modifier.widthIn(max = SearchFieldMaxWidth).fillMaxWidth(),
                )
            }
            if (ready != null && ready.sources.size > 1) {
                ProviderSwitcherInlineButton(label = ready.selected.displayName, onClick = onOpenSourceSwitcher)
            }
        }
        HorizontalDivider()

        Row(modifier = Modifier.fillMaxSize()) {
            var selectedPath by rememberSaveable(ready?.selected?.id) { mutableStateOf(emptyList<String>()) }
            val catalog = ready?.catalog
            val searching = searchState.run != null

            CategoryColumn(
                state = catalogState,
                selectedPath = selectedPath,
                highlightSelection = !searching,
                onSelect = { path ->
                    selectedPath = path
                    if (searching || searchState.query.isNotEmpty()) searchViewModel.field.clearText()
                },
                onRetry = viewModel::reload,
                modifier = Modifier.width(CategoryColumnWidth).fillMaxHeight(),
            )
            VerticalDivider()

            Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                when {
                    searching -> SearchSide(
                        state = searchState,
                        actions = actions,
                        onClose = { searchViewModel.field.clearText() },
                    )
                    ready != null && catalog != null && !ready.isEmpty -> CategorySide(
                        providerId = ready.selected.id,
                        sourceName = ready.selected.displayName,
                        nodes = catalog.nodes,
                        browseAll = catalog.browseAll,
                        selectedPath = selectedPath,
                        onSelect = { selectedPath = it },
                        onItemClick = onNavigateToDetails,
                    )
                }
            }
        }
    }

    SearchDialogs(state = searchState, actions = actions)
}

private val PagePadding = 24.dp
private val TvPosterMinWidth = 130.dp
private val SearchFieldMaxWidth = 640.dp
private val CategoryColumnWidth = 260.dp

@Composable
private fun CategoryColumn(
    state: CatalogUiState,
    selectedPath: List<String>,
    highlightSelection: Boolean,
    onSelect: (List<String>) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ready = state as? CatalogUiState.Ready
    val catalog = ready?.catalog
    when {
        state is CatalogUiState.NoSources -> ColumnMessage(Res.string.catalog_no_sources, modifier = modifier)
        ready != null && ready.isEmpty -> ColumnMessage(Res.string.catalog_empty, onRetry = onRetry, modifier = modifier)
        catalog == null -> Box(modifier)
        else -> {
            val top = selectedPath.firstOrNull() ?: if (catalog.browseAll) null else catalog.nodes.firstOrNull()?.id
            LazyColumn(modifier = modifier.padding(horizontal = 12.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 12.dp)) {
                item(key = "header", contentType = "header") {
                    Text(
                        text = stringResource(Res.string.catalog_browse),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 16.dp, top = 4.dp, bottom = 8.dp).semantics { heading() },
                    )
                }
                if (catalog.browseAll) {
                    item(key = "all", contentType = "entry") {
                        NavigationDrawerItem(
                            label = { Text(stringResource(Res.string.catalog_all)) },
                            icon = { Icon(Icons.Rounded.GridView, contentDescription = null) },
                            selected = highlightSelection && top == null,
                            onClick = { onSelect(emptyList()) },
                            colors = NavigationDrawerItemDefaults.colors(unselectedContainerColor = MaterialTheme.colorScheme.surface),
                            modifier = Modifier.focusHighlight(shape = CircleShape, focusedScale = 1f),
                        )
                    }
                }
                items(catalog.nodes, key = { "node:${it.id}" }, contentType = { "entry" }) { node ->
                    NavigationDrawerItem(
                        label = { Text(node.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        selected = highlightSelection && top == node.id,
                        onClick = { onSelect(listOf(node.id)) },
                        colors = NavigationDrawerItemDefaults.colors(unselectedContainerColor = MaterialTheme.colorScheme.surface),
                        modifier = Modifier.focusHighlight(shape = CircleShape, focusedScale = 1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun ColumnMessage(text: org.jetbrains.compose.resources.StringResource, modifier: Modifier = Modifier, onRetry: (() -> Unit)? = null) {
    Column(modifier = modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(stringResource(text), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (onRetry != null) {
            OutlinedButton(onClick = onRetry) { Text(stringResource(Res.string.common_retry)) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CategorySide(
    providerId: String,
    sourceName: String,
    nodes: List<CatalogNode>,
    browseAll: Boolean,
    selectedPath: List<String>,
    onSelect: (List<String>) -> Unit,
    onItemClick: (MediaItem) -> Unit,
    contentPadding: PaddingValues = PaddingValues(start = PagePadding, end = PagePadding, top = 20.dp, bottom = PagePadding),
    compact: Boolean = false,
) {
    val effective = selectedPath.ifEmpty { if (browseAll) emptyList() else listOfNotNull(nodes.firstOrNull()?.id) }
    val path = catalogPath(nodes, effective) ?: emptyList()
    val title = path.lastOrNull()?.label ?: stringResource(Res.string.catalog_all)
    val breadcrumb = (listOf(sourceName) + path.dropLast(1).map { it.label }).joinToString(" › ")

    val filters = path.mergedFilters()
    val columns = if (compact) GridCells.Adaptive(TvPosterMinWidth * LocalPosterScale.current) else posterGridCells()

    if (compact) {
        val start = contentPadding.calculateLeftPadding(LayoutDirection.Ltr)
        Column(modifier = Modifier.fillMaxSize()) {
            SubcategoryChips(
                path = path,
                onSelect = onSelect,
                singleRow = true,
                modifier = Modifier.padding(start = start, end = contentPadding.calculateRightPadding(LayoutDirection.Ltr)),
            )
            key(providerId, filters) {
                CatalogTitlesGrid(
                    providerId = providerId,
                    filters = filters,
                    onItemClick = onItemClick,
                    contentPadding = contentPadding,
                    columns = columns,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                )
            }
        }
        return
    }

    key(providerId, filters) {
        CatalogTitlesGrid(
            providerId = providerId,
            filters = filters,
            onItemClick = onItemClick,
            contentPadding = contentPadding,
            columns = columns,
            modifier = Modifier.fillMaxSize(),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.weight(1f)) {
                        Text(breadcrumb, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = title,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.semantics { heading() },
                        )
                    }
                    if (filters.isNotEmpty()) AddToHomeButton(providerId, path.map { it.id }, labelled = true)
                }
                SubcategoryChips(path = path, onSelect = onSelect, singleRow = false)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SubcategoryChips(
    path: List<CatalogNode>,
    onSelect: (List<String>) -> Unit,
    singleRow: Boolean,
    modifier: Modifier = Modifier,
) {
    Column(verticalArrangement = Arrangement.spacedBy(if (singleRow) 4.dp else 12.dp), modifier = modifier) {
        path.forEachIndexed { level, node ->
            if (node.children.isEmpty()) return@forEachIndexed
            val chosen = path.getOrNull(level + 1)?.id
            val upToHere = path.take(level + 1).map { it.id }
            val chips: @Composable () -> Unit = {
                FilterChip(
                    selected = chosen == null,
                    onClick = { onSelect(upToHere) },
                    label = { Text(stringResource(Res.string.common_all)) },
                )
                node.children.forEach { child ->
                    FilterChip(
                        selected = chosen == child.id,
                        onClick = { onSelect(if (chosen == child.id) upToHere else upToHere + child.id) },
                        label = { Text(child.label) },
                    )
                }
            }
            if (singleRow) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                ) { chips() }
            } else {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    chips()
                }
            }
        }
    }
}

@Composable
private fun SearchSide(state: SearchUiState, actions: SearchActions, onClose: () -> Unit) {
    val seeAll = state.seeAllProvider
    if (seeAll != null) {
        SeeAllScreen(provider = seeAll, actions = actions)
        return
    }
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(start = PagePadding, end = PagePadding, top = 20.dp, bottom = 8.dp),
        ) {
            Text(
                text = stringResource(Res.string.catalog_search_results, state.query),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            Spacer(Modifier.width(16.dp))
            OutlinedButton(onClick = onClose) {
                Icon(Icons.Filled.Close, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(Res.string.catalog_close_search))
            }
        }
        if (!state.showNoProviders) {
            SearchTypeChips(
                types = state.availableTypes,
                selected = state.filters.type,
                onSelect = actions.onSelectType,
                modifier = Modifier.padding(start = PagePadding - 16.dp, bottom = 8.dp),
            )
        }
        SearchResultsContent(
            state = remember(state) { state.untilPeople() },
            posterWidth = shelfCardWidth(),
            actions = actions,
            modifier = Modifier.weight(1f).padding(horizontal = PagePadding - 16.dp),
        )
    }
}
