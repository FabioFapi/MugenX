package com.rix.mugenx.feature.library

import com.rix.mugenx.core.ui.shortcut.SectionShortcuts
import com.rix.mugenx.core.ui.shortcut.ShortcutHandler
import com.rix.mugenx.core.ui.shortcut.AppShortcut
import com.rix.mugenx.core.ui.device.LocalIsTv
import com.rix.mugenx.core.ui.component.TvSafeVertical
import com.rix.mugenx.core.ui.component.TvSafeHorizontal
import com.rix.mugenx.core.ui.component.LocalPosterScale
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.material3.Button
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.rix.mugenx.core.ui.device.LocalIsDesktop
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.background
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rix.mugenx.core.data.LibraryCategory
import com.rix.mugenx.core.data.LibraryCategoryRepository
import com.rix.mugenx.core.data.LibraryEntry
import com.rix.mugenx.core.data.LibraryStatus
import com.rix.mugenx.core.data.TitleUpdate
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.ui.component.MediaCard
import com.rix.mugenx.core.ui.component.displayScore
import com.rix.mugenx.core.ui.component.posterGridCells
import com.rix.mugenx.core.ui.component.withTitleArt
import com.rix.mugenx.core.ui.modifier.focusHighlight
import com.rix.mugenx.core.ui.platform.BackPriority
import com.rix.mugenx.core.ui.platform.PlatformBackHandler
import com.rix.mugenx.core.ui.state.LoadState
import com.rix.mugenx.core.ui.state.SkeletonLayout
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

enum class DesktopLibrarySection { SAVED, UPDATES, DOWNLOADS, ANILIST, MYANIMELIST, KITSU, SIMKL }

/**
 * The library on a wide window (desktop, tablet) and on TV, as one page: a fixed column on the left with the sections
 * (saved titles, new episodes, downloads), the status filters and the user categories, each with
 * its count, and the linked tracker lists; on the right the chosen titles in a dense grid whose
 * header (title, search, sort, random title) scrolls away with the posters. Each saved card shows
 * its status and has a context menu (long press, right click, Shift+F10 or the menu key) to change status or
 * categories or remove it. [downloads] is the downloads page, which lives in another feature.
 */
@Composable
fun DesktopLibraryScreen(
    onNavigateToDetails: (MediaItem) -> Unit,
    onSearchTitle: (String) -> Unit,
    downloadsCount: Int,
    downloads: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    initialSection: DesktopLibrarySection = DesktopLibrarySection.SAVED,
    showUpdates: Boolean = false,
    onUpdatesShown: () -> Unit = {},
    viewModel: LibraryViewModel = koinViewModel(),
    updatesViewModel: UpdatesViewModel = koinViewModel(),
    onBrowseCatalog: (() -> Unit)? = null,
) {
    val entriesState by viewModel.entries.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val assignments by viewModel.assignments.collectAsStateWithLifecycle()
    val aniListUser by viewModel.aniListUser.collectAsStateWithLifecycle()
    val myAnimeListUser by viewModel.myAnimeListUser.collectAsStateWithLifecycle()
    val kitsuUser by viewModel.kitsuUser.collectAsStateWithLifecycle()
    val simklUser by viewModel.simklUser.collectAsStateWithLifecycle()
    val updates by updatesViewModel.titles.collectAsStateWithLifecycle()

    var section by rememberSaveable { mutableStateOf(initialSection) }
    LaunchedEffect(showUpdates) {
        if (!showUpdates) return@LaunchedEffect
        section = DesktopLibrarySection.UPDATES
        onUpdatesShown()
    }
    var status by rememberSaveable { mutableStateOf<LibraryStatus?>(null) }
    var categoryId by rememberSaveable { mutableStateOf<Long?>(null) }
    var manageCategories by rememberSaveable { mutableStateOf(false) }
    val category = categories.firstOrNull { it.id == categoryId }
    val shownSection = when (section) {
        DesktopLibrarySection.ANILIST -> section.takeIf { aniListUser != null }
        DesktopLibrarySection.MYANIMELIST -> section.takeIf { myAnimeListUser != null }
        DesktopLibrarySection.KITSU -> section.takeIf { kitsuUser != null }
        DesktopLibrarySection.SIMKL -> section.takeIf { simklUser != null }
        else -> section
    } ?: DesktopLibrarySection.SAVED
    val entries = (entriesState as? LoadState.Success)?.data.orEmpty()

    val sections = DesktopLibrarySection.entries.filter {
        when (it) {
            DesktopLibrarySection.ANILIST -> aniListUser != null
            DesktopLibrarySection.MYANIMELIST -> myAnimeListUser != null
            DesktopLibrarySection.KITSU -> kitsuUser != null
            DesktopLibrarySection.SIMKL -> simklUser != null
            else -> true
        }
    }
    SectionShortcuts(sections, shownSection) { section = it }
    ShortcutHandler(AppShortcut.REFRESH) { updatesViewModel.checkNow() }

    val isTv = LocalIsTv.current
    val isTouch = !isTv && !LocalIsDesktop.current
    val selectedFocus = remember { FocusRequester() }
    var sideFocused by remember { mutableStateOf(false) }
    val selectedKey = when {
        shownSection == DesktopLibrarySection.ANILIST -> "anilist"
        shownSection == DesktopLibrarySection.MYANIMELIST -> "mal"
        shownSection == DesktopLibrarySection.KITSU -> "kitsu"
        shownSection == DesktopLibrarySection.SIMKL -> "simkl"
        shownSection != DesktopLibrarySection.SAVED -> "section:${shownSection.name}"
        category != null -> "category:${category.id}"
        status != null -> "status:${status?.name}"
        else -> "section:${DesktopLibrarySection.SAVED.name}"
    }
    fun focusOf(key: String): Modifier = if (isTv && key == selectedKey) Modifier.focusRequester(selectedFocus) else Modifier
    PlatformBackHandler(enabled = isTv && sideFocused) { runCatching { selectedFocus.requestFocus() } }

    Row(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .padding(start = if (isTv) 20.dp else 0.dp)
                .then(if (isTouch) Modifier.padding(start = 8.dp, top = 12.dp, bottom = 12.dp) else Modifier)
                .width(if (isTv) TvColumnWidth else ColumnWidth)
                .fillMaxHeight()
                .then(if (isTouch) Modifier.background(MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.shapes.extraLarge) else Modifier)
                .padding(horizontal = if (isTv) 0.dp else 12.dp)
                .then(
                    if (isTv) {
                        Modifier.focusProperties { onEnter = { selectedFocus.requestFocus() } }.focusGroup()
                    } else {
                        Modifier
                    },
                ),
            contentPadding = PaddingValues(vertical = if (isTv) TvSafeVertical else 12.dp),
        ) {
            entry(
                DesktopLibrarySection.SAVED, Res.string.library_tab_saved, Icons.Rounded.Bookmarks, entries.size, shownSection,
                focusOf("section:${DesktopLibrarySection.SAVED.name}"),
                filtered = isTv && (status != null || category != null),
            ) {
                section = it
                if (isTv) { status = null; categoryId = null }
            }
            entry(
                DesktopLibrarySection.UPDATES, Res.string.library_tab_updates, Icons.Rounded.NewReleases, updates?.size ?: 0, shownSection,
                focusOf("section:${DesktopLibrarySection.UPDATES.name}"),
            ) { section = it }
            entry(
                DesktopLibrarySection.DOWNLOADS, Res.string.library_tab_downloads, Icons.Rounded.Download, downloadsCount, shownSection,
                focusOf("section:${DesktopLibrarySection.DOWNLOADS.name}"),
            ) { section = it }

            val saved = shownSection == DesktopLibrarySection.SAVED
            if (saved || isTv) {
                header(Res.string.library_filter_status)
                if (!isTv) item(key = "status:all", contentType = "entry") {
                    ColumnItem(
                        label = stringResource(Res.string.common_all),
                        count = entries.size,
                        selected = saved && status == null && category == null,
                        onClick = { section = DesktopLibrarySection.SAVED; status = null; categoryId = null },
                    )
                }
                items(LibraryStatus.entries, key = { "status:${it.name}" }, contentType = { "entry" }) { option ->
                    ColumnItem(
                        label = stringResource(option.labelRes()),
                        count = entries.count { it.status == option },
                        selected = saved && status == option && category == null,
                        onClick = { section = DesktopLibrarySection.SAVED; status = option; categoryId = null },
                        modifier = focusOf("status:${option.name}"),
                    )
                }
                header(Res.string.library_categories)
                items(categories, key = { "category:${it.id}" }, contentType = { "entry" }) { item ->
                    ColumnItem(
                        label = item.name,
                        count = assignments.values.count { item.id in it },
                        selected = saved && category?.id == item.id,
                        icon = { Icon(Icons.AutoMirrored.Rounded.Label, contentDescription = null) },
                        onClick = { section = DesktopLibrarySection.SAVED; categoryId = item.id; status = null },
                        modifier = focusOf("category:${item.id}"),
                    )
                }
                item(key = "categories:manage", contentType = "entry") {
                    ColumnItem(
                        label = stringResource(Res.string.library_manage_categories),
                        selected = false,
                        icon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                        onClick = { manageCategories = true },
                        showsContent = false,
                    )
                }
            }
            if (aniListUser != null || myAnimeListUser != null || kitsuUser != null || simklUser != null) {
                header(Res.string.library_linked_accounts)
                if (aniListUser != null) {
                    item(key = "anilist", contentType = "entry") {
                        ColumnItem("AniList", selected = shownSection == DesktopLibrarySection.ANILIST, onClick = { section = DesktopLibrarySection.ANILIST }, modifier = focusOf("anilist"))
                    }
                }
                if (myAnimeListUser != null) {
                    item(key = "mal", contentType = "entry") {
                        ColumnItem("MyAnimeList", selected = shownSection == DesktopLibrarySection.MYANIMELIST, onClick = { section = DesktopLibrarySection.MYANIMELIST }, modifier = focusOf("mal"))
                    }
                }
                if (kitsuUser != null) {
                    item(key = "kitsu", contentType = "entry") {
                        ColumnItem("Kitsu", selected = shownSection == DesktopLibrarySection.KITSU, onClick = { section = DesktopLibrarySection.KITSU }, modifier = focusOf("kitsu"))
                    }
                }
                if (simklUser != null) {
                    item(key = "simkl", contentType = "entry") {
                        ColumnItem("Simkl", selected = shownSection == DesktopLibrarySection.SIMKL, onClick = { section = DesktopLibrarySection.SIMKL }, modifier = focusOf("simkl"))
                    }
                }
            }
        }
        if (!isTv && !isTouch) VerticalDivider()
        val framed = if (isTv) Modifier.padding(start = 8.dp, top = TvSafeVertical, end = TvSafeHorizontal, bottom = TvSafeVertical) else Modifier
        Box(
            modifier = Modifier.weight(1f).fillMaxHeight().then(
                if (isTv) {
                    Modifier
                        .onFocusChanged { sideFocused = it.hasFocus }
                        .focusProperties { onExit = { if (requestedFocusDirection == FocusDirection.Right) cancelFocusChange() } }
                        .focusGroup()
                } else {
                    Modifier
                },
            ),
        ) {
            when (shownSection) {
                DesktopLibrarySection.SAVED -> SavedSide(
                    viewModel = viewModel,
                    status = status,
                    category = category,
                    categories = categories,
                    assignments = assignments,
                    onNavigateToDetails = onNavigateToDetails,
                    onBrowseCatalog = onBrowseCatalog,
                )
                DesktopLibrarySection.UPDATES -> UpdatesSide(
                    updates = updates,
                    viewModel = updatesViewModel,
                    onNavigateToDetails = onNavigateToDetails,
                )
                DesktopLibrarySection.DOWNLOADS -> Box(framed) { downloads() }
                DesktopLibrarySection.ANILIST -> Box(framed) { AniListLibrary(viewModel = viewModel, onSearchTitle = onSearchTitle) }
                DesktopLibrarySection.MYANIMELIST -> Box(framed) { MyAnimeListLibrary(viewModel = viewModel, onSearchTitle = onSearchTitle) }
                DesktopLibrarySection.KITSU -> Box(framed) { KitsuLibrary(viewModel = viewModel, onSearchTitle = onSearchTitle) }
                DesktopLibrarySection.SIMKL -> Box(framed) { SimklLibrary(viewModel = viewModel, onSearchTitle = onSearchTitle) }
            }
        }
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

private fun androidx.compose.foundation.lazy.LazyListScope.entry(
    target: DesktopLibrarySection,
    label: StringResource,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    count: Int,
    current: DesktopLibrarySection,
    modifier: Modifier,
    filtered: Boolean = false,
    onSelect: (DesktopLibrarySection) -> Unit,
) {
    item(key = "section:${target.name}", contentType = "entry") {
        ColumnItem(
            label = stringResource(label),
            count = count,
            selected = current == target && !filtered,
            icon = { Icon(icon, contentDescription = null) },
            onClick = { onSelect(target) },
            modifier = modifier,
        )
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.header(text: StringResource) {
    item(key = "header:${text.key}", contentType = "header") {
        Text(
            text = stringResource(text),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 16.dp, top = 20.dp, bottom = 8.dp).semantics { heading() },
        )
    }
}

@Composable
private fun ColumnItem(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    count: Int? = null,
    icon: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
    showsContent: Boolean = true,
) {
    val isTv = LocalIsTv.current
    val focusManager = LocalFocusManager.current
    val selectsOnFocus = isTv && showsContent
    NavigationDrawerItem(
        label = { Text(label, maxLines = if (isTv) 2 else 1, overflow = TextOverflow.Ellipsis) },
        selected = selected,
        onClick = {
            onClick()
            if (selectsOnFocus) focusManager.moveFocus(FocusDirection.Right)
        },
        icon = icon,
        badge = count?.let { { Text(it.toString(), style = MaterialTheme.typography.labelLarge) } },
        colors = NavigationDrawerItemDefaults.colors(unselectedContainerColor = Color.Transparent),
        modifier = modifier
            .then(if (isTv) Modifier.height(48.dp) else Modifier)
            .onFocusChanged { if (selectsOnFocus && it.isFocused) onClick() }
            .focusHighlight(shape = CircleShape, focusedScale = 1f),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SavedSide(
    viewModel: LibraryViewModel,
    status: LibraryStatus?,
    category: LibraryCategory?,
    categories: List<LibraryCategory>,
    assignments: Map<String, Set<Long>>,
    onNavigateToDetails: (MediaItem) -> Unit,
    onBrowseCatalog: (() -> Unit)?,
) {
    val state by viewModel.entries.collectAsStateWithLifecycle()
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    val sort = preferences.librarySort
    val title = category?.name ?: status?.let { stringResource(it.labelRes()) } ?: stringResource(Res.string.library_tab_saved)

    SkeletonLayout(state = state, placeholder = { placeholderLibrary }, error = {}, modifier = Modifier.fillMaxSize()) { entries ->
        val shownTitles = shownTitles(entries)
        val filtered = remember(entries, shownTitles, sort, query, status, category, assignments) {
            entries.filterAndSort(sort = sort, query = query, status = status, title = { shownTitles[it.key] ?: it.item.title })
                .filter { category == null || category.id in assignments[LibraryCategoryRepository.key(it.item)].orEmpty() }
        }
        TitlesGrid {
            item(key = "header", span = { GridItemSpan(maxLineSpan) }, contentType = "header") {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    SideTitle(stringResource(Res.string.library_title_count, title, filtered.size), modifier = Modifier.weight(1f))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        LibrarySearchField(query = query, onQueryChange = { query = it })
                        LibrarySortButton(sort = sort, onSortChange = viewModel::setSort)
                        IconButton(
                            onClick = { filtered.randomEntry()?.let { onNavigateToDetails(it.item) } },
                            enabled = filtered.isNotEmpty(),
                        ) { Icon(Icons.Rounded.Shuffle, contentDescription = stringResource(Res.string.library_random)) }
                    }
                }
            }
            if (entries.isEmpty() && onBrowseCatalog != null) {
                item(key = "empty", span = { GridItemSpan(maxLineSpan) }, contentType = "empty") {
                    EmptyLibrary(onBrowseCatalog)
                }
            } else if (filtered.isEmpty()) {
                message(
                    if (query.isBlank()) {
                        Res.string.library_empty_category
                    } else {
                        Res.string.library_no_results
                    },
                    query.trim(),
                )
            }
            items(filtered, key = { it.key }) { entry ->
                SavedCard(
                    entry = entry,
                    categories = categories,
                    assigned = assignments[LibraryCategoryRepository.key(entry.item)].orEmpty(),
                    onOpen = { onNavigateToDetails(entry.item) },
                    onStatus = { viewModel.setStatus(entry.item, it) },
                    onCategories = { viewModel.setCategories(entry.item, it) },
                    onRemove = { viewModel.remove(entry.item) },
                )
            }
        }
    }
}

@Composable
private fun EmptyLibrary(onBrowseCatalog: () -> Unit) {
    Column(
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.padding(vertical = 32.dp),
    ) {
        Text(
            text = stringResource(Res.string.library_empty_hint),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Button(onClick = onBrowseCatalog) { Text(stringResource(Res.string.library_browse_catalog)) }
    }
}

@Composable
private fun LibrarySearchField(query: String, onQueryChange: (String) -> Unit) {
    val focusManager = LocalFocusManager.current
    var focused by remember { mutableStateOf(false) }
    PlatformBackHandler(enabled = focused, priority = BackPriority.FOCUSED_FIELD) {
        if (query.isNotEmpty()) onQueryChange("") else focusManager.clearFocus()
    }
    val tvField = rememberTvFieldState(query)
    OutlinedTextField(
        value = query,
        readOnly = tvField.readOnly,
        onValueChange = onQueryChange,
        placeholder = { Text(stringResource(Res.string.library_search_hint), maxLines = 1) },
        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
        trailingIcon = if (query.isNotEmpty()) {
            {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(Icons.Rounded.Clear, contentDescription = stringResource(Res.string.library_search_clear))
                }
            }
        } else null,
        singleLine = true,
        shape = CircleShape,
        modifier = Modifier
            .width(if (LocalIsTv.current) TvSearchFieldWidth else SearchFieldWidth)
            .onFocusChanged { focused = it.hasFocus }
            .then(tvField.modifier),
    )
}

@Composable
internal fun SavedCard(
    entry: LibraryEntry,
    categories: List<LibraryCategory>,
    assigned: Set<Long>,
    onOpen: () -> Unit,
    onStatus: (LibraryStatus) -> Unit,
    onCategories: (Set<Long>) -> Unit,
    onRemove: () -> Unit,
    compactStatus: (@Composable () -> Unit)? = null,
    newEpisodes: Int = 0,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val shown = entry.item.withTitleArt()
    Box(
        modifier = Modifier
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (event.type == PointerEventType.Press && event.buttons.isSecondaryPressed) {
                            event.changes.forEach { it.consume() }
                            menuOpen = true
                        }
                    }
                }
            }
            .onPreviewKeyEvent { event ->
                val menuKey = event.key == Key.Menu || (event.key == Key.F10 && event.isShiftPressed)
                if (menuKey && event.type == KeyEventType.KeyDown) menuOpen = true
                menuKey
            },
    ) {
        MediaCard(
            title = shown.title,
            posterUrl = shown.posterUrl,
            onClick = onOpen,
            typeLabel = if (compactStatus == null) stringResource(entry.status.labelRes()) else null,
            score = entry.item.displayScore(),
            badges = if (newEpisodes > 0) listOf(stringResource(Res.string.updates_new_badge, newEpisodes)) else entry.item.badges,
            year = shown.year,
            focusKey = entry.key,
            onLongClick = if (LocalIsTv.current) null else ({ menuOpen = true }),
            caption = compactStatus,
        )
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            LibraryStatus.entries.forEach { option ->
                MenuItem(stringResource(option.labelRes()), checked = entry.status == option) {
                    menuOpen = false
                    onStatus(option)
                }
            }
            if (categories.isNotEmpty()) {
                HorizontalDivider()
                categories.forEach { item ->
                    val inIt = item.id in assigned
                    MenuItem(item.name, checked = inIt) { onCategories(if (inIt) assigned - item.id else assigned + item.id) }
                }
            }
            HorizontalDivider()
            DropdownMenuItem(text = { Text(stringResource(Res.string.search_open)) }, onClick = { menuOpen = false; onOpen() })
            DropdownMenuItem(
                text = { Text(stringResource(Res.string.library_remove), color = MaterialTheme.colorScheme.error) },
                onClick = { menuOpen = false; onRemove() },
            )
        }
    }
}

@Composable
private fun MenuItem(text: String, checked: Boolean, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(text) },
        onClick = onClick,
        trailingIcon = if (checked) {
            { Icon(Icons.Rounded.Check, contentDescription = null) }
        } else null,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UpdatesSide(
    updates: List<TitleUpdate>?,
    viewModel: UpdatesViewModel,
    onNavigateToDetails: (MediaItem) -> Unit,
) {
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    TitlesGrid {
        item(key = "header", span = { GridItemSpan(maxLineSpan) }, contentType = "header") {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                SideTitle(
                    stringResource(Res.string.library_title_count, stringResource(Res.string.library_tab_updates), updates?.size ?: 0),
                    modifier = Modifier.weight(1f),
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(Res.string.updates_auto_check), style = MaterialTheme.typography.labelLarge)
                    Switch(checked = preferences.episodeUpdateCheck, onCheckedChange = viewModel::setAutoCheck)
                    TextButton(onClick = viewModel::checkNow) { Text(stringResource(Res.string.updates_check_now)) }
                    if (!updates.isNullOrEmpty()) {
                        FilledTonalButton(onClick = viewModel::markAllSeen) { Text(stringResource(Res.string.updates_mark_all_seen)) }
                    }
                }
            }
        }
        when {
            updates == null -> Unit
            updates.isEmpty() -> message(Res.string.updates_empty)
            else -> items(updates, key = { "${it.item.sourceProviderId}/${it.item.id}" }) { update ->
                val shown = update.item.withTitleArt()
                MediaCard(
                    title = shown.title,
                    posterUrl = shown.posterUrl,
                    onClick = { onNavigateToDetails(update.item) },
                    typeLabel = stringResource(Res.string.updates_new_badge, update.newEpisodes),
                    badges = listOfNotNull(update.lastEpisodeLabel),
                    year = shown.year,
                )
            }
        }
    }
}

@Composable
private fun TitlesGrid(content: LazyGridScope.() -> Unit) {
    val isTv = LocalIsTv.current
    LazyVerticalGrid(
        columns = if (isTv) GridCells.Adaptive(TvPosterMinWidth * LocalPosterScale.current) else posterGridCells(),
        contentPadding = if (isTv) {
            PaddingValues(start = 16.dp, end = TvSafeHorizontal, top = TvSafeVertical, bottom = TvSafeVertical)
        } else {
            PaddingValues(start = PagePadding, end = PagePadding, top = 20.dp, bottom = PagePadding)
        },
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxSize(),
        content = content,
    )
}

@Composable
private fun SideTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier.semantics { heading() },
    )
}

private fun LazyGridScope.message(text: StringResource, vararg args: Any) {
    item(key = "message", span = { GridItemSpan(maxLineSpan) }, contentType = "message") {
        Text(
            text = stringResource(text, *args),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = 48.dp),
        )
    }
}

private val ColumnWidth = 260.dp
private val TvColumnWidth = 192.dp
private val TvSearchFieldWidth = 240.dp
private val TvPosterMinWidth = 150.dp
private val PagePadding = 24.dp
private val SearchFieldWidth = 300.dp
