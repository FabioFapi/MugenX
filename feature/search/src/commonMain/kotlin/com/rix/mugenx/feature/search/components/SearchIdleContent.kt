package com.rix.mugenx.feature.search.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.NorthWest
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.feature.search.ClearTarget
import com.rix.mugenx.feature.search.key

/**
 * Empty query content: recent searches and recently opened titles, with a confirmation dialog
 * before clearing them.
 */

@Composable
internal fun SearchIdleContent(
    history: List<String>,
    recentItems: List<MediaItem>,
    actions: SearchActions,
    modifier: Modifier = Modifier,
) {
    if (history.isEmpty() && recentItems.isEmpty()) {
        IdleHint(modifier)
        return
    }
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(SegmentGap),
    ) {
        if (history.isNotEmpty()) {
            item(key = "history-header") {
                SearchSectionHeader(
                    title = stringResource(Res.string.search_recent),
                    actionLabel = stringResource(Res.string.search_clear_all),
                    onAction = { actions.onRequestClear(ClearTarget.HISTORY) },
                )
            }
            itemsIndexed(history, key = { _, query -> "history-$query" }) { index, query ->
                SegmentedListItem(
                    index = index,
                    count = history.size,
                    headline = query,
                    onClick = { actions.onSearchFromHistory(query) },
                    leading = { Icon(Icons.Filled.History, contentDescription = null) },
                    trailing = {
                        Row {
                            IconButton(onClick = { actions.onInsert(query) }) {
                                Icon(Icons.Filled.NorthWest, contentDescription = stringResource(Res.string.search_insert))
                            }
                            IconButton(onClick = { actions.onRemoveHistory(query) }) {
                                Icon(Icons.Filled.Clear, contentDescription = stringResource(Res.string.common_remove))
                            }
                        }
                    },
                    modifier = Modifier.animateItem(),
                )
            }
        }
        if (recentItems.isNotEmpty()) {
            item(key = "recent-header") {
                SearchSectionHeader(
                    title = stringResource(Res.string.search_recent_items),
                    actionLabel = stringResource(Res.string.search_clear_all),
                    onAction = { actions.onRequestClear(ClearTarget.RECENT_ITEMS) },
                )
            }
            itemsIndexed(recentItems, key = { _, item -> "recent-${item.key}" }) { index, item ->
                MediaListItem(
                    item = item,
                    index = index,
                    count = recentItems.size,
                    onClick = { actions.onOpenItem(item) },
                    trailing = {
                        IconButton(onClick = { actions.onRemoveRecentItem(item) }) {
                            Icon(Icons.Filled.Clear, contentDescription = stringResource(Res.string.common_remove))
                        }
                    },
                    modifier = Modifier.animateItem(),
                )
            }
        }
    }
}

@Composable
private fun IdleHint(modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                Icons.Filled.Search,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(48.dp),
            )
            Text(
                text = stringResource(Res.string.search_placeholder),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 12.dp),
            )
        }
    }
}

@Composable
internal fun ConfirmClearDialog(target: ClearTarget, actions: SearchActions) {
    val (title, message) = when (target) {
        ClearTarget.HISTORY -> Res.string.search_clear_history_title to Res.string.search_clear_history_message
        ClearTarget.RECENT_ITEMS -> Res.string.search_clear_recent_items_title to Res.string.search_clear_recent_items_message
    }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = actions.onDismissClear,
        title = { Text(stringResource(title)) },
        text = { Text(stringResource(message)) },
        confirmButton = {
            androidx.compose.material3.TextButton(onClick = actions.onConfirmClear) { Text(stringResource(Res.string.search_clear_all)) }
        },
        dismissButton = {
            androidx.compose.material3.TextButton(onClick = actions.onDismissClear) { Text(stringResource(Res.string.common_cancel)) }
        },
    )
}
