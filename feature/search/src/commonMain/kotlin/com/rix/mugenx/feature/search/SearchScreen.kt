package com.rix.mugenx.feature.search

import com.rix.mugenx.core.model.Person
import com.rix.mugenx.core.ui.shortcut.ShortcutHandler
import com.rix.mugenx.core.ui.shortcut.AppShortcut
import com.rix.mugenx.core.network.SearchResultsViewOption
import com.rix.mugenx.core.ui.component.TvSafeVertical
import com.rix.mugenx.core.ui.component.TvSafeHorizontal
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import com.rix.mugenx.core.ui.device.LocalIsTv
import com.rix.mugenx.core.ui.platform.PlatformBackHandler

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.feature.search.components.ConfirmClearDialog
import com.rix.mugenx.feature.search.components.SearchActions
import com.rix.mugenx.feature.search.components.SearchBar
import com.rix.mugenx.feature.search.components.SearchFiltersSheet
import com.rix.mugenx.feature.search.components.SearchIdleContent
import com.rix.mugenx.feature.search.components.SearchResultsContent
import com.rix.mugenx.feature.search.components.SearchSuggestionsContent
import com.rix.mugenx.feature.search.components.SearchTypeChips
import com.rix.mugenx.feature.search.components.SeeAllScreen
import com.rix.mugenx.core.ui.component.shelfCardWidth
import org.koin.compose.viewmodel.koinViewModel

/**
 * Search screen: search bar with filters and the idle, suggestions or results content,
 * centered on wide windows with larger posters.
 *
 * It is a page of the back stack (opened from the catalog's bar or from the Library), so opening a
 * title and coming back is an ordinary push and pop: the search is found as it was left. With
 * [autoFocus] the field takes the focus when the page is first opened (not when it comes back
 * from a title), and the keyboard opens.
 */

private val MaxContentWidth = 1200.dp

@Composable
fun SearchScreen(
    onNavigateToDetails: (MediaItem) -> Unit,
    onOpenPerson: (Person) -> Unit,
    modifier: Modifier = Modifier,
    initialQuery: String? = null,
    autoFocus: Boolean = false,
    onNavigateBack: () -> Unit = {},
    viewModel: SearchViewModel = koinViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(initialQuery) { initialQuery?.let(viewModel::searchInitial) }

    val actions = rememberSearchActions(viewModel, onNavigateToDetails, onNavigateBack, onOpenPerson)
    val focusOnOpen = remember(viewModel) { autoFocus && viewModel.takeOpenFocus() }

    PlatformBackHandler(enabled = state.handlesBack) { viewModel.onBack() }
    ShortcutHandler(AppShortcut.REFRESH, enabled = state.run != null) { viewModel.retry() }

    SearchContent(
        state = state,
        actions = actions,
        field = viewModel.field,
        modifier = modifier,
        focusOnOpen = focusOnOpen,
        initialSearch = initialQuery != null,
    )
}

@Composable
internal fun rememberSearchActions(
    viewModel: SearchViewModel,
    onNavigateToDetails: (MediaItem) -> Unit,
    onNavigateBack: () -> Unit,
    onOpenPerson: (Person) -> Unit,
): SearchActions {
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val isTv = LocalIsTv.current
    val navigateToDetails by rememberUpdatedState(onNavigateToDetails)
    val navigateBack by rememberUpdatedState(onNavigateBack)
    val openPerson by rememberUpdatedState(onOpenPerson)

    return remember(viewModel, keyboard, focusManager, isTv) {
        fun hideKeyboard() {
            keyboard?.hide()
            if (!isTv) focusManager.clearFocus()
        }
        SearchActions(
            onQueryChange = viewModel::onQueryChange,
            onSubmit = { hideKeyboard(); viewModel.submit(it) },
            onSearchFromHistory = { hideKeyboard(); viewModel.searchAgain(it) },
            onInsert = viewModel::insertQuery,
            onBack = { if (!viewModel.onBack()) navigateBack() },
            onVoiceResult = { hideKeyboard(); viewModel.submit(it) },
            onOpenItem = {
                hideKeyboard()
                viewModel.onItemOpened(it)
                navigateToDetails(it)
            },
            onRemoveHistory = viewModel::removeHistory,
            onRemoveRecentItem = viewModel::removeRecentItem,
            onRequestClear = viewModel::requestClear,
            onConfirmClear = viewModel::confirmClear,
            onDismissClear = viewModel::dismissClear,
            onSelectType = viewModel::selectType,
            onOpenFilters = { hideKeyboard(); viewModel.openFilters() },
            onToggleDraftProvider = viewModel::toggleDraftProvider,
            onUpdateDraft = viewModel::updateDraft,
            onCloseFilters = viewModel::closeFilters,
            onRetry = viewModel::retry,
            onRetryProvider = viewModel::retryProvider,
            onLoadMore = viewModel::loadMore,
            onLoadMoreAll = viewModel::loadMoreAll,
            onRetryLoadMore = viewModel::retryLoadMore,
            onOpenSeeAll = viewModel::openSeeAll,
            onCloseSeeAll = viewModel::closeSeeAll,
            onOpenPerson = { hideKeyboard(); openPerson(it) },
        )
    }
}

@Composable
internal fun SearchContent(
    state: SearchUiState,
    actions: SearchActions,
    field: TextFieldState,
    modifier: Modifier = Modifier,
    focusOnOpen: Boolean = false,
    initialSearch: Boolean = false,
) {
    val isTv = LocalIsTv.current
    var focusResults by rememberSaveable { mutableStateOf(isTv && initialSearch) }
    var openedSeeAll by rememberSaveable { mutableStateOf<String?>(null) }
    val searchActions = remember(actions, isTv) {
        if (!isTv) {
            actions
        } else {
            actions.copy(
                onSubmit = { focusResults = true; actions.onSubmit(it) },
                onSearchFromHistory = { focusResults = true; actions.onSearchFromHistory(it) },
                onVoiceResult = { focusResults = true; actions.onVoiceResult(it) },
                onOpenSeeAll = { openedSeeAll = it; actions.onOpenSeeAll(it) },
            )
        }
    }
    val stateHolder = rememberSaveableStateHolder()
    val seeAll = state.seeAllProvider
    if (seeAll != null) {
        val safe = if (isTv) Modifier.padding(top = TvSafeVertical, end = TvSafeHorizontal, bottom = TvSafeVertical) else Modifier
        SeeAllScreen(provider = seeAll, actions = actions, modifier = modifier.then(safe))
    } else {
        stateHolder.SaveableStateProvider("search") {
            SearchMainContent(
                state = state,
                actions = searchActions,
                field = field,
                modifier = modifier,
                focusOnOpen = focusOnOpen,
                focusResults = focusResults,
                onResultsFocused = { focusResults = false },
                returnToSeeAll = openedSeeAll,
                onReturnedToSeeAll = { openedSeeAll = null },
            )
        }
    }

    SearchDialogs(state = state, actions = actions)
}

@Composable
internal fun SearchDialogs(state: SearchUiState, actions: SearchActions) {
    state.filterDraft?.let { SearchFiltersSheet(draft = it, providers = state.searchableProviders, actions = actions) }
    state.pendingClear?.let { ConfirmClearDialog(target = it, actions = actions) }
}

@Composable
private fun SearchMainContent(
    state: SearchUiState,
    actions: SearchActions,
    field: TextFieldState,
    modifier: Modifier,
    focusOnOpen: Boolean,
    focusResults: Boolean,
    onResultsFocused: () -> Unit,
    returnToSeeAll: String?,
    onReturnedToSeeAll: () -> Unit,
) {
    val isTv = LocalIsTv.current
    BoxWithConstraints(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        val posterWidth = shelfCardWidth()

        val top = if (isTv) TvSafeVertical else 0.dp
        Column(modifier = Modifier.widthIn(max = MaxContentWidth).fillMaxSize().padding(top = top)) {
            SearchBar(
                field = field,
                isSubmitted = state.run != null,
                showProgress = state.showBarProgress,
                refocusTick = state.refocusTick,
                onSearch = actions.onSubmit,
                onBack = actions.onBack,
                onVoiceResult = actions.onVoiceResult,
                onOpenFilters = actions.onOpenFilters,
                focusOnOpen = focusOnOpen,
                modifier = Modifier.padding(end = if (isTv) TvSafeHorizontal else 0.dp),
            )
            SearchBody(
                state = state,
                actions = actions,
                posterWidth = posterWidth,
                focusResults = focusResults,
                onResultsFocused = onResultsFocused,
                returnToSeeAll = returnToSeeAll,
                onReturnedToSeeAll = onReturnedToSeeAll,
            )
        }
    }
}

@Composable
private fun ColumnScope.SearchBody(
    state: SearchUiState,
    actions: SearchActions,
    posterWidth: Dp,
    focusResults: Boolean,
    onResultsFocused: () -> Unit,
    returnToSeeAll: String?,
    onReturnedToSeeAll: () -> Unit,
) {
    val endMargin = if (LocalIsTv.current) TvSafeHorizontal else 0.dp
    AnimatedVisibility(
        visible = state.stage == SearchStage.RESULTS && !state.showNoProviders,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically(),
    ) {
        SearchTypeChips(
            types = state.availableTypes,
            selected = state.filters.type,
            onSelect = actions.onSelectType,
            modifier = Modifier.padding(end = endMargin, bottom = 8.dp),
        )
    }
    AnimatedContent(
        targetState = state.stage,
        modifier = Modifier.fillMaxWidth().weight(1f).imePadding(),
        transitionSpec = {
            (fadeIn(tween(220, delayMillis = 90)) + scaleIn(tween(220, delayMillis = 90), initialScale = 0.96f))
                .togetherWith(fadeOut(tween(90)))
        },
        label = "search-stage",
    ) { stage ->
        val settled = transition.currentState == transition.targetState
        val rows = stage == SearchStage.RESULTS && state.filters.view == SearchResultsViewOption.BY_PROVIDER
        Box(modifier = Modifier.fillMaxSize().padding(end = if (rows) 0.dp else endMargin).blockInput(!settled)) {
            when (stage) {
                SearchStage.LANDING -> SearchIdleContent(
                    history = state.history,
                    recentItems = state.visibleRecentItems,
                    actions = actions,
                )
                SearchStage.TYPING -> SearchSuggestionsContent(
                    texts = state.suggestionTexts,
                    items = state.suggestionItems,
                    isLoading = state.suggesting,
                    actions = actions,
                )
                SearchStage.RESULTS -> SearchResultsContent(
                    state = remember(state) { state.untilPeople() },
                    posterWidth = posterWidth,
                    actions = actions,
                    focusFirst = focusResults,
                    onFirstFocused = onResultsFocused,
                    returnToSeeAll = returnToSeeAll,
                    onReturnedToSeeAll = onReturnedToSeeAll,
                )
            }
        }
    }
}

private fun Modifier.blockInput(blocked: Boolean): Modifier =
    if (!blocked) {
        this
    } else {
        pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
            }
        }
    }
