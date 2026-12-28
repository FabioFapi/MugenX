package com.rix.mugenx.navigation

import com.rix.mugenx.feature.details.share.SharedTitleRoute
import com.rix.mugenx.core.data.ProviderRegistry
import com.rix.mugenx.core.data.open.AppOpen
import com.rix.mugenx.core.data.open.AppOpenRequests
import com.rix.mugenx.feature.person.PersonRoute
import com.rix.mugenx.core.model.Person
import androidx.compose.runtime.CompositionLocalProvider
import com.rix.mugenx.core.player.PlayerController
import com.rix.mugenx.core.ui.shortcut.LocalShortcutsEnabled
import com.rix.mugenx.core.ui.shortcut.ShortcutHandler
import com.rix.mugenx.core.ui.shortcut.AppShortcut
import com.rix.mugenx.feature.search.catalog.TvCatalogFocusKey
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.offset
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import com.rix.mugenx.core.ui.device.LocalIsTv
import com.rix.mugenx.core.ui.modifier.LocalTvFocusMemory
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Badge
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteItem
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffoldDefaults
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.vector.ImageVector
import org.jetbrains.compose.resources.stringResource
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberDecoratedNavEntries
import androidx.navigation3.runtime.rememberNavBackStack
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.player.DownloadRepository
import com.rix.mugenx.core.player.DownloadState
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.ui.component.TvSafeHorizontal
import com.rix.mugenx.core.ui.component.TvSafeVertical
import com.rix.mugenx.core.ui.device.LocalIsDesktop
import com.rix.mugenx.core.ui.navigation.AppNavDisplay
import com.rix.mugenx.core.ui.platform.BackPriority
import com.rix.mugenx.core.ui.platform.PlatformBackHandler
import com.rix.mugenx.core.ui.platform.SearchShortcut
import com.rix.mugenx.core.ui.navigation.rememberAppEntryDecorators
import com.rix.mugenx.feature.calendar.CalendarScreen
import com.rix.mugenx.feature.details.DetailsScreen
import com.rix.mugenx.feature.home.HomeScreen
import com.rix.mugenx.feature.home.layout.HomeCategoriesScreen
import com.rix.mugenx.feature.home.layout.HomeLayoutScreen
import com.rix.mugenx.feature.home.section.SectionGridScreen
import com.rix.mugenx.feature.search.SearchScreen
import com.rix.mugenx.feature.search.catalog.CatalogDestination
import com.rix.mugenx.feature.search.catalog.CatalogGridScreen
import com.rix.mugenx.feature.search.catalog.CatalogNodeScreen
import com.rix.mugenx.feature.search.catalog.CatalogScreen
import com.rix.mugenx.feature.settings.SettingsScreen
import com.rix.mugenx.feature.settings.extensions.RepositoryLinkRequests
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.koin.compose.koinInject

/**
 * Top-level navigation built on Navigation 3.
 *
 * Every main tab keeps its own back stack; entries of all stacks stay decorated (saveable state and
 * per-entry ViewModels) even while their tab is hidden, so switching tabs restores everything.
 * NavigationSuiteScaffold picks bar, rail or drawer from the window width. Screens are padded below
 * the status bar, except the title details screen, which draws its hero image underneath it.
 * A pending mugenx://repo link switches to the Settings tab, which opens Extensions.
 * A title opened from a mugenx://title link is looked for over any screen, then opened in this tab.
 * What a widget asks to open ([AppOpenRequests]) goes to its tab as soon as the sources are loaded; Home
 * and the Library take the rest from there.
 * The Library tab shows a badge while downloads are queued or running.
 * The bottom content (the mini player) is laid out under the screens inside the scaffold content,
 * so it sits right above the navigation bar and the screens end above it; next to a rail or
 * drawer it keeps clear of the system navigation bar instead.
 */

private fun iconFor(destination: TopLevelDestination): ImageVector = when (destination) {
    TopLevelDestination.HOME -> Icons.Filled.Home
    TopLevelDestination.CALENDAR -> Icons.Filled.CalendarMonth
    TopLevelDestination.SEARCH -> Icons.Filled.Search
    TopLevelDestination.LIBRARY -> Icons.Filled.VideoLibrary
    TopLevelDestination.SETTINGS -> Icons.Filled.Settings
}

@Composable
fun MugenXNavShell(
    bottomContent: @Composable () -> Unit = {},
    screenFocus: FocusRequester? = null,
    onRequestExit: () -> Unit = {},
) {
    var current by rememberSaveable { mutableStateOf(TopLevelDestination.HOME) }
    val tabSwitch = remember { mutableStateOf(false) }
    val repositoryLinks = koinInject<RepositoryLinkRequests>()
    val pendingRepositoryLink by repositoryLinks.pending.collectAsStateWithLifecycle()
    val downloads by koinInject<DownloadRepository>().downloads.collectAsStateWithLifecycle()
    val playerController = koinInject<PlayerController>()
    val playerExpanded by playerController.isExpanded.collectAsStateWithLifecycle()
    val activeDownloads = downloads.count { it.state == DownloadState.DOWNLOADING || it.state == DownloadState.QUEUED }

    LaunchedEffect(pendingRepositoryLink) {
        if (pendingRepositoryLink != null && current != TopLevelDestination.SETTINGS) {
            tabSwitch.value = true
            current = TopLevelDestination.SETTINGS
        }
    }

    val stacks: Map<TopLevelDestination, NavBackStack<NavKey>> =
        TopLevelDestination.entries.associateWith { rememberNavBackStack(NavKeySavedStateConfiguration, it.key) }

    val isTv = LocalIsTv.current
    val focusMemory = LocalTvFocusMemory.current
    val railFocus = remember { TopLevelDestination.entries.associateWith { FocusRequester() } }
    var railFocused by remember { mutableStateOf<TopLevelDestination?>(null) }

    fun push(key: NavKey) {
        focusMemory?.pushScreen()
        tabSwitch.value = false
        stacks.getValue(current).add(key)
    }

    fun openDetails(item: MediaItem) = push(DetailsKey(item))

    fun openPerson(person: Person) = push(PersonKey(person))

    fun back() {
        tabSwitch.value = false
        val stack = stacks.getValue(current)
        if (stack.size > 1) {
            focusMemory?.popScreen()
            stack.removeAt(stack.lastIndex)
        } else {
            current = TopLevelDestination.HOME
        }
    }

    if (isTv) {
        val onHomeRoot = current == TopLevelDestination.HOME && stacks.getValue(current).size == 1
        PlatformBackHandler(enabled = onHomeRoot) {
            if (railFocused != null) onRequestExit() else runCatching { railFocus.getValue(current).requestFocus() }
        }
        LaunchedEffect(current) {
            if (railFocused != null && railFocused != current) runCatching { railFocus.getValue(current).requestFocus() }
        }
    }

    if (LocalIsDesktop.current) {
        val canGoBack = stacks.getValue(current).size > 1 || current != TopLevelDestination.HOME
        PlatformBackHandler(enabled = canGoBack, priority = BackPriority.NAVIGATION) { back() }

        fun openTab(tab: TopLevelDestination) {
            playerController.collapse()
            if (tab == current) return
            tabSwitch.value = true
            current = tab
        }
        fun openTabBeside(step: Int) {
            val tabs = TopLevelDestination.entries
            openTab(tabs[(current.ordinal + step).mod(tabs.size)])
        }
        TopLevelDestination.entries.forEach { tab -> ShortcutHandler(tab.shortcut) { openTab(tab) } }
        ShortcutHandler(AppShortcut.NEXT_TAB) { openTabBeside(1) }
        ShortcutHandler(AppShortcut.PREVIOUS_TAB) { openTabBeside(-1) }

        val searchRequested by SearchShortcut.pending.collectAsStateWithLifecycle()
        LaunchedEffect(searchRequested) {
            if (!searchRequested) return@LaunchedEffect
            val stack = stacks.getValue(TopLevelDestination.SEARCH)
            while (stack.size > 1) stack.removeAt(stack.lastIndex)
            openTab(TopLevelDestination.SEARCH)
        }
    }

    val provider = entryProvider<NavKey> {
        entry<HomeKey> {
            BelowStatusBar(edgeToEdge = true) {
                HomeScreen(
                    onNavigateToDetails = ::openDetails,
                    onOpenSection = { section -> push(HomeSectionKey(section.providerId, section.id, section.title)) },
                    onCustomize = { push(HomeLayoutKey) },
                )
            }
        }
        entry<HomeLayoutKey> {
            BelowStatusBar { HomeLayoutScreen(onBack = ::back, onAddSection = { push(HomeCategoriesKey(it)) }) }
        }
        entry<HomeCategoriesKey> { key ->
            BelowStatusBar { HomeCategoriesScreen(providerId = key.providerId, onBack = ::back) }
        }
        entry<CalendarKey> {
            BelowStatusBar(edgeToEdge = true) {
                CalendarScreen(onNavigateToDetails = ::openDetails)
            }
        }
        entry<HomeSectionKey> { key ->
            BelowStatusBar {
                SectionGridScreen(
                    providerId = key.providerId,
                    sectionId = key.sectionId,
                    title = key.title,
                    onNavigateToDetails = ::openDetails,
                    onBack = ::back,
                )
            }
        }
        entry<SearchKey> {
            BelowStatusBar(edgeToEdge = true) {
                CatalogScreen(
                    onOpenSearch = { query -> push(SearchQueryKey(query.orEmpty())) },
                    onOpen = { push(it.toNavKey()) },
                    onNavigateToDetails = ::openDetails,
                    onOpenPerson = ::openPerson,
                )
            }
        }
        entry<CatalogNodeKey> { key ->
            BelowStatusBar {
                CatalogNodeScreen(
                    destination = CatalogDestination.Node(key.providerId, key.sourceName, key.path, key.title),
                    onOpen = { push(it.toNavKey()) },
                    onBack = ::back,
                )
            }
        }
        entry<CatalogGridKey> { key ->
            BelowStatusBar {
                CatalogGridScreen(
                    destination = CatalogDestination.Grid(
                        providerId = key.providerId,
                        filters = key.filters.associate { it.filterId to it.optionIds.toSet() },
                        title = key.title,
                        subtitle = key.subtitle,
                        path = key.path,
                    ),
                    onNavigateToDetails = ::openDetails,
                    onBack = ::back,
                )
            }
        }
        entry<LibraryKey> {
            BelowStatusBar(edgeToEdge = true) {
                LibraryTab(
                    onNavigateToDetails = ::openDetails,
                    onSearchTitle = { title -> push(SearchQueryKey(title)) },
                    onBrowseCatalog = {
                        focusMemory?.request(TvCatalogFocusKey)
                        current = TopLevelDestination.SEARCH
                    },
                )
            }
        }
        entry<SearchQueryKey> { key ->
            BelowStatusBar(edgeToEdge = true) {
                SearchScreen(
                    onNavigateToDetails = ::openDetails,
                    initialQuery = key.query.takeIf { it.isNotBlank() },
                    autoFocus = key.query.isBlank(),
                    onOpenPerson = ::openPerson,
                    onNavigateBack = ::back,
                )
            }
        }
        entry<SettingsKey> { BelowStatusBar { SettingsScreen(onNavigateToDetails = ::openDetails, onCustomizeHome = { push(HomeLayoutKey) }) } }
        entry<DetailsKey> { key -> DetailsScreen(item = key.item, onBack = ::back, onOpenDetails = ::openDetails, onOpenPerson = ::openPerson) }
        entry<PersonKey> { key ->
            BelowStatusBar {
                PersonRoute(
                    person = key.person,
                    onNavigateToDetails = ::openDetails,
                    onSearchTitle = { title -> push(SearchQueryKey(title)) },
                    onBack = ::back,
                )
            }
        }
    }

    val entriesByTab = stacks.mapValues { (_, stack) ->
        rememberDecoratedNavEntries(
            backStack = stack,
            entryDecorators = rememberAppEntryDecorators(),
            entryProvider = provider,
        )
    }

    val openRequests = koinInject<AppOpenRequests>()
    val openRequest by openRequests.pending.collectAsStateWithLifecycle()
    val sourcesLoaded by koinInject<ProviderRegistry>().installedLoaded.collectAsStateWithLifecycle()
    LaunchedEffect(openRequest, sourcesLoaded) {
        val request = openRequest?.takeIf { sourcesLoaded } ?: return@LaunchedEffect
        fun openRoot(tab: TopLevelDestination) {
            playerController.collapse()
            tabSwitch.value = current != tab
            val stack = stacks.getValue(tab)
            while (stack.size > 1) stack.removeAt(stack.lastIndex)
            current = tab
        }
        when (request) {
            is AppOpen.Title -> {
                playerController.collapse()
                if ((stacks.getValue(current).lastOrNull() as? DetailsKey)?.item?.let { it.id to it.sourceProviderId } !=
                    request.item.id to request.item.sourceProviderId
                ) {
                    openDetails(request.item)
                }
                openRequests.consume(request)
            }
            AppOpen.Calendar -> {
                openRoot(TopLevelDestination.CALENDAR)
                openRequests.consume(request)
            }
            AppOpen.Home -> {
                openRoot(TopLevelDestination.HOME)
                openRequests.consume(request)
            }
            is AppOpen.Resume -> openRoot(TopLevelDestination.HOME)
            AppOpen.NewEpisodes -> openRoot(TopLevelDestination.LIBRARY)
        }
    }

    SharedTitleRoute(
        onOpen = { item ->
            playerController.collapse()
            openDetails(item)
        },
        onSearchTitle = { title ->
            playerController.collapse()
            push(SearchQueryKey(title))
        },
    )

    val homeEntries = entriesByTab.getValue(TopLevelDestination.HOME)
    val shownEntries = if (current == TopLevelDestination.HOME) {
        homeEntries
    } else {
        val tabEntries = entriesByTab.getValue(current)
        val home = homeEntries.last().takeIf { top -> tabEntries.none { it.contentKey == top.contentKey } }
        listOfNotNull(home) + tabEntries
    }

    val fullScreenPage = isTv && stacks.getValue(current).lastOrNull() is DetailsKey
    val navigationSuiteType = if (fullScreenPage) {
        NavigationSuiteType.None
    } else {
        NavigationSuiteScaffoldDefaults.calculateFromAdaptiveInfo(currentWindowAdaptiveInfo())
    }

    NavigationSuiteScaffold(
        modifier = if (isTv && !fullScreenPage) Modifier.padding(start = TvSafeHorizontal - RailItemInset) else Modifier,
        navigationSuiteType = navigationSuiteType,
        navigationItemVerticalArrangement = Arrangement.Center,
        navigationItems = {
            TopLevelDestination.entries.forEach { destination ->
                NavigationSuiteItem(
                    navigationSuiteType = navigationSuiteType,
                    modifier = (
                        if (navigationSuiteType == NavigationSuiteType.NavigationBar) {
                            Modifier
                        } else {
                            Modifier.padding(vertical = 8.dp)
                        }
                        ).then(
                        if (isTv) {
                            Modifier
                                .focusRequester(railFocus.getValue(destination))
                                .onFocusChanged { state ->
                                    if (state.hasFocus) {
                                        railFocused = destination
                                    } else if (railFocused == destination) {
                                        railFocused = null
                                    }
                                }
                                .focusProperties { if (screenFocus != null) right = screenFocus }
                        } else {
                            Modifier
                        },
                    ),
                    selected = current == destination,
                    onClick = {
                        if (current == destination) {
                            tabSwitch.value = false
                            val stack = stacks.getValue(destination)
                            while (stack.size > 1) stack.removeAt(stack.lastIndex)
                        } else {
                            tabSwitch.value = true
                            current = destination
                        }
                    },
                    icon = { Icon(iconFor(destination), contentDescription = null) },
                    badge = if (destination == TopLevelDestination.LIBRARY && activeDownloads > 0) {
                        { Badge { Text(activeDownloads.toString()) } }
                    } else {
                        null
                    },
                    label = { Text(stringResource(destination.labelRes)) },
                )
            }
        },
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .then(
                        if (screenFocus != null) {
                            Modifier
                                .focusProperties {
                                    onExit = {
                                        if (isTv && !fullScreenPage && requestedFocusDirection == FocusDirection.Left) {
                                            railFocus.getValue(current).requestFocus()
                                        }
                                    }
                                }
                                .focusGroup()
                                .focusRequester(screenFocus)
                                .focusRestorer()
                                .focusGroup()
                        } else {
                            Modifier
                        },
                    ),
            ) {
                CompositionLocalProvider(LocalShortcutsEnabled provides !playerExpanded) {
                    AppNavDisplay(
                        entries = shownEntries,
                        onBack = ::back,
                        isTabSwitch = { tabSwitch.value },
                    )
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (isTv && !fullScreenPage) Modifier.tvSafeWhenShown() else Modifier)
                    .then(
                        if (navigationSuiteType == NavigationSuiteType.NavigationBar) Modifier else Modifier.navigationBarsPadding(),
                    ),
            ) {
                bottomContent()
            }
        }
    }
}

private val RailItemInset = 12.dp

@Composable
private fun BelowStatusBar(edgeToEdge: Boolean = false, content: @Composable () -> Unit) {
    val safe = if (LocalIsTv.current && !edgeToEdge) {
        Modifier.padding(top = TvSafeVertical, end = TvSafeHorizontal, bottom = TvSafeVertical)
    } else {
        Modifier
    }
    Box(modifier = Modifier.fillMaxSize().statusBarsPadding().then(safe)) { content() }
}

private fun Modifier.tvSafeWhenShown(): Modifier = layout { measurable, constraints ->
    val end = TvSafeHorizontal.roundToPx()
    val bottom = TvSafeVertical.roundToPx()
    val placeable = measurable.measure(constraints.offset(horizontal = -end, vertical = -bottom))
    val shown = placeable.height > 0
    layout(constraints.maxWidth, if (shown) placeable.height + bottom else 0) { placeable.place(0, 0) }
}

private fun CatalogDestination.toNavKey(): NavKey = when (this) {
    is CatalogDestination.Node -> CatalogNodeKey(providerId, sourceName, path, title)
    is CatalogDestination.Grid -> CatalogGridKey(
        providerId = providerId,
        filters = filters.map { (id, options) -> CatalogFilterArg(id, options.toList()) },
        title = title,
        subtitle = subtitle,
        path = path,
    )
}
