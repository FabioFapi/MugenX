package com.rix.mugenx.feature.library

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rix.mugenx.core.data.LibraryCategoryRepository
import com.rix.mugenx.core.data.LibraryEntry
import com.rix.mugenx.core.data.LibraryStatus
import com.rix.mugenx.core.data.TitleUpdate
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.network.ContentLayoutOption
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.ui.component.MediaCover
import com.rix.mugenx.core.ui.component.MediaListRow
import com.rix.mugenx.core.ui.component.posterGridCells
import com.rix.mugenx.core.ui.component.withTitleArt
import com.rix.mugenx.core.ui.modifier.shimmer
import com.rix.mugenx.core.ui.platform.PlatformBackHandler
import com.rix.mugenx.core.ui.state.SkeletonLayout
import kotlin.math.abs
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/**
 * The library on phones and narrow windows: saved titles, new episodes and downloads. Nothing
 * stays fixed above the titles: the header ([LibraryHeader]), the new episodes and the status
 * filters are the first items of the list and scroll away with it. Scrolling back up brings a
 * compact bar with the current filter, search and random title. Order, categories, linked tracker
 * lists and grid or rows are in [LibraryFilterSheet]. Wide windows show DesktopLibraryScreen.
 */

internal fun LibraryStatus.labelRes(): StringResource = when (this) {
    LibraryStatus.PLAN_TO_WATCH -> Res.string.library_status_plan_to_watch
    LibraryStatus.WATCHING -> Res.string.library_status_watching
    LibraryStatus.ON_HOLD -> Res.string.library_status_on_hold
    LibraryStatus.COMPLETED -> Res.string.library_status_completed
    LibraryStatus.DROPPED -> Res.string.library_status_dropped
}

@Composable
private fun LibraryStatus.color(): Color = when (this) {
    LibraryStatus.WATCHING -> MaterialTheme.colorScheme.primary
    LibraryStatus.PLAN_TO_WATCH -> MaterialTheme.colorScheme.tertiary
    LibraryStatus.ON_HOLD -> MaterialTheme.colorScheme.secondary
    LibraryStatus.COMPLETED -> MaterialTheme.colorScheme.onSurfaceVariant
    LibraryStatus.DROPPED -> MaterialTheme.colorScheme.error
}

internal enum class LibrarySource(private val labelRes: StringResource?, private val brand: String = "") {
    LOCAL(Res.string.library_source_local),
    ANILIST(null, "AniList"),
    MYANIMELIST(null, "MyAnimeList"),
    KITSU(null, "Kitsu"),
    SIMKL(null, "Simkl");

    @Composable
    fun label(): String = labelRes?.let { stringResource(it) } ?: brand
}

@Composable
fun LibraryScreen(
    section: LibrarySection,
    onSectionChange: (LibrarySection) -> Unit,
    onNavigateToDetails: (MediaItem) -> Unit,
    onSearchTitle: (String) -> Unit,
    downloads: @Composable (header: @Composable () -> Unit) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: LibraryViewModel = koinViewModel(),
    updatesViewModel: UpdatesViewModel = koinViewModel(),
) {
    val updates by updatesViewModel.titles.collectAsStateWithLifecycle()
    val header: @Composable (LibrarySearch?) -> Unit = { search ->
        LibraryHeader(section = section, onSectionChange = onSectionChange, updatesCount = updates.orEmpty().size, search = search)
    }
    Box(modifier = modifier.fillMaxSize()) {
        when (section) {
            LibrarySection.SAVED -> SavedTitles(
                viewModel = viewModel,
                updates = updates.orEmpty(),
                header = header,
                onNavigateToDetails = onNavigateToDetails,
                onSearchTitle = onSearchTitle,
            )
            LibrarySection.UPDATES -> UpdatesScreen(
                onNavigateToDetails = onNavigateToDetails,
                viewModel = updatesViewModel,
                header = { header(null) },
            )
            LibrarySection.DOWNLOADS -> downloads { header(null) }
        }
    }
}

@Composable
private fun SavedTitles(
    viewModel: LibraryViewModel,
    updates: List<TitleUpdate>,
    header: @Composable (LibrarySearch?) -> Unit,
    onNavigateToDetails: (MediaItem) -> Unit,
    onSearchTitle: (String) -> Unit,
) {
    val state by viewModel.entries.collectAsStateWithLifecycle()
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val assignments by viewModel.assignments.collectAsStateWithLifecycle()
    val aniListUser by viewModel.aniListUser.collectAsStateWithLifecycle()
    val myAnimeListUser by viewModel.myAnimeListUser.collectAsStateWithLifecycle()
    val kitsuUser by viewModel.kitsuUser.collectAsStateWithLifecycle()
    val simklUser by viewModel.simklUser.collectAsStateWithLifecycle()
    var status by rememberSaveable { mutableStateOf<LibraryStatus?>(null) }
    var categoryId by rememberSaveable { mutableStateOf<Long?>(null) }
    var selectedSource by rememberSaveable { mutableStateOf(LibrarySource.LOCAL) }
    var query by rememberSaveable { mutableStateOf("") }
    var searching by rememberSaveable { mutableStateOf(false) }
    var filtersOpen by rememberSaveable { mutableStateOf(false) }
    var manageCategories by rememberSaveable { mutableStateOf(false) }
    val sources = listOfNotNull(
        LibrarySource.LOCAL,
        LibrarySource.ANILIST.takeIf { aniListUser != null },
        LibrarySource.MYANIMELIST.takeIf { myAnimeListUser != null },
        LibrarySource.KITSU.takeIf { kitsuUser != null },
        LibrarySource.SIMKL.takeIf { simklUser != null },
    )
    val filters = LibraryFilters(
        sort = preferences.librarySort,
        status = status,
        categories = categories,
        categoryId = categoryId?.takeIf { id -> categories.any { it.id == id } },
        sources = sources,
        source = selectedSource.takeIf { it in sources } ?: LibrarySource.LOCAL,
        layout = preferences.libraryLayout,
    )
    var shownCount by remember { mutableStateOf(0) }
    val closeSearch = {
        searching = false
        query = ""
    }
    PlatformBackHandler(enabled = searching) { closeSearch() }

    val trackerHeader: @Composable () -> Unit = {
        Column {
            header(null)
            TitlesHeading(onFilters = { filtersOpen = true }, modifier = Modifier.padding(start = 20.dp, end = 8.dp, top = 12.dp))
        }
    }
    when (filters.source) {
        LibrarySource.ANILIST -> AniListLibrary(viewModel = viewModel, onSearchTitle = onSearchTitle, header = trackerHeader)
        LibrarySource.MYANIMELIST -> MyAnimeListLibrary(viewModel = viewModel, onSearchTitle = onSearchTitle, header = trackerHeader)
        LibrarySource.KITSU -> KitsuLibrary(viewModel = viewModel, onSearchTitle = onSearchTitle, header = trackerHeader)
        LibrarySource.SIMKL -> SimklLibrary(viewModel = viewModel, onSearchTitle = onSearchTitle, header = trackerHeader)
        LibrarySource.LOCAL -> SkeletonLayout(
            state = state,
            placeholder = { placeholderLibrary },
            error = {},
            modifier = Modifier.fillMaxSize(),
        ) { entries ->
            val titles = shownTitles(entries)
            val inCategory = remember(entries, filters.categoryId, assignments) {
                entries.filter { filters.categoryId == null || filters.categoryId in assignments[LibraryCategoryRepository.key(it.item)].orEmpty() }
            }
            val filtered = remember(inCategory, titles, filters.sort, query, status) {
                inCategory.filterAndSort(sort = filters.sort, query = query, status = status, title = { titles[it.key] ?: it.item.title })
            }
            LaunchedEffect(filtered.size) { shownCount = filtered.size }
            val search = LibrarySearch(
                query = query,
                open = searching,
                onQueryChange = { query = it },
                onOpenChange = { if (it) searching = true else closeSearch() },
                onRandom = if (filtered.isEmpty()) null else ({ filtered.randomEntry()?.let { onNavigateToDetails(it.item) } }),
            )
            LibraryTitles(
                entries = filtered,
                counts = inCategory.groupingBy { it.status }.eachCount(),
                libraryEmpty = entries.isEmpty(),
                updates = updates,
                filters = filters,
                search = search,
                header = { header(search) },
                onStatus = { status = it },
                onFilters = { filtersOpen = true },
                onOpen = onNavigateToDetails,
            ) { entry, newEpisodes ->
                SavedCard(
                    entry = entry,
                    categories = categories,
                    assigned = assignments[LibraryCategoryRepository.key(entry.item)].orEmpty(),
                    onOpen = { onNavigateToDetails(entry.item) },
                    onStatus = { viewModel.setStatus(entry.item, it) },
                    onCategories = { viewModel.setCategories(entry.item, it) },
                    onRemove = { viewModel.remove(entry.item) },
                    compactStatus = { StatusLine(entry.status) },
                    newEpisodes = newEpisodes,
                )
            }
        }
    }

    if (filtersOpen) {
        LibraryFilterSheet(
            filters = filters,
            actions = LibraryFilterActions(
                onSort = viewModel::setSort,
                onStatus = { status = it },
                onCategory = { categoryId = it },
                onManageCategories = { manageCategories = true },
                onSource = { selectedSource = it },
                onLayout = viewModel::setLayout,
            ),
            count = shownCount,
            onDismiss = { filtersOpen = false },
        )
    }
    if (manageCategories) {
        ManageCategoriesDialog(
            categories = categories,
            onCreate = viewModel::createCategory,
            onRename = viewModel::renameCategory,
            onDelete = viewModel::deleteCategory,
            onDismiss = { manageCategories = false },
        )
    }
}

@Composable
internal fun LibraryTitles(
    entries: List<LibraryEntry>,
    counts: Map<LibraryStatus, Int>,
    libraryEmpty: Boolean,
    updates: List<TitleUpdate>,
    filters: LibraryFilters,
    search: LibrarySearch,
    header: @Composable () -> Unit,
    onStatus: (LibraryStatus?) -> Unit,
    onFilters: () -> Unit,
    onOpen: (MediaItem) -> Unit,
    modifier: Modifier = Modifier,
    card: @Composable (LibraryEntry, newEpisodes: Int) -> Unit,
) {
    val grid = rememberLazyGridState()
    val scope = rememberCoroutineScope()
    val showUpdates = updates.isNotEmpty() && search.query.isBlank()
    val newEpisodes = remember(updates) { updates.associate { LibraryCategoryRepository.key(it.item) to it.newEpisodes } }
    val barVisible = rememberBarVisible(grid, headerItems = if (showUpdates) 3 else 2)

    Box(modifier = modifier.fillMaxSize()) {
        LazyVerticalGrid(
            state = grid,
            columns = posterGridCells(),
            contentPadding = PaddingValues(start = PagePadding, end = PagePadding, bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(if (filters.layout == ContentLayoutOption.LIST) 0.dp else 16.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            fullWidth("header") { Box(Modifier.edgeToEdge(PagePadding)) { header() } }
            if (showUpdates) {
                fullWidth("updates") { NewEpisodes(updates, onOpen, Modifier.edgeToEdge(PagePadding).padding(top = 8.dp)) }
            }
            fullWidth("filters") {
                Column(Modifier.edgeToEdge(PagePadding)) {
                    TitlesHeading(onFilters = onFilters, modifier = Modifier.padding(start = 20.dp, end = 8.dp))
                    StatusChips(selected = filters.status, counts = counts, onSelect = onStatus)
                }
            }
            when {
                entries.isEmpty() -> fullWidth("empty") {
                    Text(
                        text = when {
                            libraryEmpty -> stringResource(Res.string.library_empty_hint)
                            search.query.isBlank() -> stringResource(Res.string.library_empty_category)
                            else -> stringResource(Res.string.library_no_results, search.query.trim())
                        },
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 48.dp),
                    )
                }
                filters.layout == ContentLayoutOption.LIST -> items(
                    entries,
                    key = { it.key },
                    span = { GridItemSpan(maxLineSpan) },
                    contentType = { "row" },
                ) { entry ->
                    val art = entry.item.withTitleArt()
                    MediaListRow(
                        title = art.title,
                        posterUrl = art.posterUrl,
                        supportingText = stringResource(entry.status.labelRes()),
                        onClick = { onOpen(entry.item) },
                        modifier = Modifier.edgeToEdge(PagePadding),
                    )
                }
                else -> items(entries, key = { it.key }, contentType = { "card" }) { entry ->
                    card(entry, newEpisodes[LibraryCategoryRepository.key(entry.item)] ?: 0)
                }
            }
        }
        AnimatedVisibility(
            visible = barVisible,
            enter = slideInVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) { -it } + fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()),
            exit = slideOutVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) { -it } + fadeOut(MaterialTheme.motionScheme.defaultEffectsSpec()),
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            val label = filters.categories.firstOrNull { it.id == filters.categoryId }?.name
                ?: filters.status?.let { stringResource(it.labelRes()) }
                ?: stringResource(Res.string.common_all)
            CompactBar(
                label = stringResource(Res.string.library_title_count, label, entries.size),
                onFilters = onFilters,
                search = LibrarySearch(
                    query = search.query,
                    open = search.open,
                    onQueryChange = search.onQueryChange,
                    onOpenChange = {
                        search.onOpenChange(it)
                        scope.launch { grid.scrollToItem(0) }
                    },
                    onRandom = search.onRandom,
                ),
            )
        }
    }
}

@Composable
private fun rememberBarVisible(grid: LazyGridState, headerItems: Int): Boolean {
    var visible by remember { mutableStateOf(false) }
    val firstTitle by rememberUpdatedState(headerItems)
    LaunchedEffect(grid) {
        var lastIndex = grid.firstVisibleItemIndex
        var lastOffset = grid.firstVisibleItemScrollOffset
        snapshotFlow { grid.firstVisibleItemIndex to grid.firstVisibleItemScrollOffset }.collect { (index, offset) ->
            if (index < firstTitle) {
                visible = false
            } else if (index == lastIndex && abs(offset - lastOffset) < SCROLL_SLOP_PX) {
                return@collect
            } else {
                visible = index < lastIndex || (index == lastIndex && offset < lastOffset)
            }
            lastIndex = index
            lastOffset = offset
        }
    }
    return visible
}

@Composable
private fun CompactBar(label: String, onFilters: () -> Unit, search: LibrarySearch) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shadowElevation = 6.dp,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.height(56.dp).padding(horizontal = 4.dp)) {
            Box(Modifier.weight(1f)) {
                TextButton(onClick = onFilters) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Icon(
                        Icons.Rounded.KeyboardArrowDown,
                        contentDescription = stringResource(Res.string.library_filters),
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
            SearchActions(search)
        }
    }
}

@Composable
private fun TitlesHeading(onFilters: () -> Unit, modifier: Modifier = Modifier) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = modifier.fillMaxWidth()) {
        Text(
            text = stringResource(Res.string.library_your_titles),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        IconButton(onClick = onFilters) {
            Icon(Icons.Rounded.Tune, contentDescription = stringResource(Res.string.library_filters))
        }
    }
}

@Composable
private fun StatusChips(selected: LibraryStatus?, counts: Map<LibraryStatus, Int>, onSelect: (LibraryStatus?) -> Unit) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = PagePadding),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        items(listOf(null) + LibraryStatus.entries) { status ->
            val label = stringResource(status?.labelRes() ?: Res.string.common_all)
            val count = if (status == null) counts.values.sum() else counts[status] ?: 0
            FilterChip(
                selected = selected == status,
                onClick = { onSelect(if (selected == status) null else status) },
                label = { Text(stringResource(Res.string.library_title_count, label, count)) },
                shape = CircleShape,
                modifier = Modifier.shimmer(CircleShape),
            )
        }
    }
}

@Composable
private fun NewEpisodes(updates: List<TitleUpdate>, onOpen: (MediaItem) -> Unit, modifier: Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = stringResource(Res.string.library_new_episodes),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(horizontal = 20.dp).semantics { heading() },
        )
        LazyRow(contentPadding = PaddingValues(horizontal = PagePadding), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(updates, key = { LibraryCategoryRepository.key(it.item) }) { update ->
                val art = update.item.withTitleArt()
                Surface(
                    onClick = { onOpen(update.item) },
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.width(240.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(8.dp)) {
                        MediaCover(title = art.title, posterUrl = art.posterUrl, modifier = Modifier.width(56.dp))
                        Column(modifier = Modifier.padding(start = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(art.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(
                                text = pluralStringResource(Res.plurals.updates_new_episodes, update.newEpisodes, update.newEpisodes),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun StatusLine(status: LibraryStatus) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
        Box(Modifier.size(8.dp).background(status.color(), CircleShape))
        Text(
            text = stringResource(status.labelRes()),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 6.dp),
        )
    }
}

private fun LazyGridScope.fullWidth(key: String, content: @Composable () -> Unit) {
    item(key = key, span = { GridItemSpan(maxLineSpan) }, contentType = key) { content() }
}

private fun Modifier.edgeToEdge(padding: Dp): Modifier = layout { measurable, constraints ->
    val extra = padding.roundToPx()
    val width = constraints.maxWidth + extra * 2
    val placeable = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
    layout(constraints.maxWidth, placeable.height) { placeable.place(-extra, 0) }
}

@Composable
internal fun shownTitles(entries: List<LibraryEntry>): Map<String, String> {
    val titles = HashMap<String, String>(entries.size)
    entries.forEach { entry -> key(entry.key) { titles[entry.key] = entry.item.withTitleArt().title } }
    return titles
}

private val PagePadding = 16.dp
private const val SCROLL_SLOP_PX = 12
