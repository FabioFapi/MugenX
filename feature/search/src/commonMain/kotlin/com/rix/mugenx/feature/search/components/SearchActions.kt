package com.rix.mugenx.feature.search.components

import com.rix.mugenx.core.model.Person
import androidx.compose.runtime.Stable
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.model.MediaType
import com.rix.mugenx.feature.search.ClearTarget
import com.rix.mugenx.feature.search.SearchFilters

/**
 * All the actions the search screen can request; composables only call these and the logic
 * stays in the ViewModel. A no-op instance is available for previews.
 */

@Stable
data class SearchActions(
    val onQueryChange: (String) -> Unit,
    val onSubmit: (String) -> Unit,
    val onSearchFromHistory: (String) -> Unit,
    val onInsert: (String) -> Unit,
    val onBack: () -> Unit,
    val onVoiceResult: (String) -> Unit,
    val onOpenItem: (MediaItem) -> Unit,
    val onRemoveHistory: (String) -> Unit,
    val onRemoveRecentItem: (MediaItem) -> Unit,
    val onRequestClear: (ClearTarget) -> Unit,
    val onConfirmClear: () -> Unit,
    val onDismissClear: () -> Unit,
    val onSelectType: (MediaType?) -> Unit,
    val onOpenFilters: () -> Unit,
    val onToggleDraftProvider: (String) -> Unit,
    val onUpdateDraft: (SearchFilters) -> Unit,
    val onCloseFilters: () -> Unit,
    val onRetry: () -> Unit,
    val onRetryProvider: (String) -> Unit,
    val onLoadMore: (String) -> Unit,
    val onLoadMoreAll: () -> Unit,
    val onRetryLoadMore: (String?) -> Unit,
    val onOpenSeeAll: (String) -> Unit,
    val onCloseSeeAll: () -> Unit,
    val onOpenPerson: (Person) -> Unit,
) {
    companion object {
        val Preview = SearchActions(
            onQueryChange = {}, onSubmit = {}, onSearchFromHistory = {}, onInsert = {}, onBack = {},
            onVoiceResult = {}, onOpenItem = {}, onRemoveHistory = {}, onRemoveRecentItem = {},
            onRequestClear = {}, onConfirmClear = {}, onDismissClear = {}, onSelectType = {},
            onOpenFilters = {}, onToggleDraftProvider = {}, onUpdateDraft = {}, onCloseFilters = {},
            onRetry = {}, onRetryProvider = {}, onLoadMore = {}, onLoadMoreAll = {}, onRetryLoadMore = {},
            onOpenSeeAll = {}, onCloseSeeAll = {}, onOpenPerson = {},
        )
    }
}
