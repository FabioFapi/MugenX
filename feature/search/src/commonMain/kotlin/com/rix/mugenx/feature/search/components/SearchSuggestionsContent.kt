package com.rix.mugenx.feature.search.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.NorthWest
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.unit.dp
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.model.MediaType
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.ui.modifier.ShimmerProvider
import com.rix.mugenx.feature.search.key

/**
 * Suggestions while typing: text suggestions that can be inserted into the field and titles
 * that open directly, with skeleton rows while titles load.
 */

private val PlaceholderSuggestionItems = (1..3).map {
    MediaItem(
        id = "placeholder-suggestion-$it",
        sourceProviderId = "placeholder",
        type = MediaType.MOVIE,
        title = "Titolo in caricamento",
        posterUrl = null,
        backdropUrl = null,
        year = 2000,
    )
}

@Composable
internal fun SearchSuggestionsContent(
    texts: List<String>,
    items: List<MediaItem>,
    isLoading: Boolean,
    actions: SearchActions,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(SegmentGap),
    ) {
        if (texts.isNotEmpty()) {
            item(key = "texts-header") { SearchSectionHeader(title = stringResource(Res.string.search_suggestions)) }
            itemsIndexed(texts, key = { index, text -> "text-$index-$text" }) { index, text ->
                SegmentedListItem(
                    index = index,
                    count = texts.size,
                    headline = text,
                    onClick = { actions.onSubmit(text) },
                    leading = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailing = {
                        IconButton(onClick = { actions.onInsert(text) }) {
                            Icon(Icons.Filled.NorthWest, contentDescription = stringResource(Res.string.search_insert))
                        }
                    },
                )
            }
        }
        when {
            items.isNotEmpty() -> {
                item(key = "items-header") { SearchSectionHeader(title = stringResource(Res.string.search_suggested_results)) }
                itemsIndexed(items, key = { _, item -> "item-${item.key}" }) { index, item ->
                    MediaListItem(item = item, index = index, count = items.size, onClick = { actions.onOpenItem(item) })
                }
            }
            isLoading -> item(key = "items-loading") {
                ShimmerProvider(enabled = true) {
                    androidx.compose.foundation.layout.Column(verticalArrangement = Arrangement.spacedBy(SegmentGap)) {
                        SearchSectionHeader(title = stringResource(Res.string.search_suggested_results))
                        PlaceholderSuggestionItems.forEachIndexed { index, item ->
                            MediaListItem(item = item, index = index, count = PlaceholderSuggestionItems.size, onClick = {})
                        }
                    }
                }
            }
        }
    }
}
