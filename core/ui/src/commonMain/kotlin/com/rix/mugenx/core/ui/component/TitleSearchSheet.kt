package com.rix.mugenx.core.ui.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.model.TitleSearch
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.ui.modifier.focusHighlightRow
import org.jetbrains.compose.resources.stringResource

/**
 * Where a title of a person can be opened: the sources that have it, as they answer. When the
 * search ends with one title only, it is opened without asking; with none, the user can search
 * it by hand.
 */
@Composable
fun TitleSearchSheet(
    search: TitleSearch,
    onOpen: (MediaItem) -> Unit,
    onSearchByHand: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val open by rememberUpdatedState(onOpen)
    val only = search.onlyMatch
    LaunchedEffect(only) { only?.let { open(it) } }

    AdaptiveSheet(
        title = search.credit.title,
        subtitle = search.credit.year?.toString(),
        onDismissRequest = onDismiss,
        presentation = SheetPresentation.Dialog,
        skipPartiallyExpanded = true,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(bottom = 16.dp),
        ) {
            search.matches.forEach { match ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                        .focusHighlightRow()
                        .clickable { onOpen(match.item) }
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(match.providerName, style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = listOfNotNull(match.item.title, match.item.year?.toString()).joinToString(" · "),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null)
                }
            }
            when {
                search.searching -> Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp))
                    Text(stringResource(Res.string.title_search_searching), style = MaterialTheme.typography.bodyLarge)
                }
                search.matches.isEmpty() -> Text(
                    text = stringResource(if (search.noSources) Res.string.search_no_providers else Res.string.title_search_none),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
                )
            }
            if (search.failedSources > 0) {
                Text(
                    text = stringResource(Res.string.title_search_failed, search.failedSources),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.align(Alignment.End).padding(horizontal = 24.dp, vertical = 8.dp),
            ) {
                TextButton(onClick = onDismiss) { Text(stringResource(Res.string.common_close)) }
                if (!search.searching && search.matches.isEmpty() && !search.noSources) {
                    FilledTonalButton(onClick = { onSearchByHand(search.credit.title) }) {
                        Text(stringResource(Res.string.title_search_by_hand))
                    }
                }
            }
        }
    }
}
