package com.rix.mugenx.feature.details.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.rix.mugenx.core.data.metadata.TmdbCandidate
import com.rix.mugenx.core.data.metadata.TmdbMatchInfo
import com.rix.mugenx.core.data.tmdb.TmdbKind
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.ui.component.MediaListRow
import com.rix.mugenx.feature.details.MatchDialogState
import org.jetbrains.compose.resources.stringResource

/**
 * Corrects the TMDB title a provider's title is tied to: search TMDB (films and series) and pick
 * one, keep the source's own data, or go back to the automatic match. The choice is saved and
 * also changes the title's cards.
 */
@Composable
internal fun TmdbMatchDialog(
    state: MatchDialogState,
    onQueryChange: (String) -> Unit,
    onSelect: (TmdbCandidate) -> Unit,
    onUseSourceData: () -> Unit,
    onAutomatic: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.tmdb_match_change)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val current = when (val c = state.current) {
                    is TmdbMatchInfo.Matched -> stringResource(Res.string.tmdb_match_current, listOfNotNull(c.title, c.year?.toString()).joinToString(" · "))
                    is TmdbMatchInfo.Unmatched -> stringResource(Res.string.tmdb_match_none)
                    TmdbMatchInfo.Disabled -> null
                }
                current?.let {
                    Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                OutlinedTextField(
                    value = state.query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    placeholder = { Text(stringResource(Res.string.tmdb_match_search_hint)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                if (state.searching) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp)) {
                    if (!state.searching && state.results.isEmpty()) {
                        item(key = "empty") {
                            Text(stringResource(Res.string.tmdb_match_no_results), modifier = Modifier.padding(vertical = 8.dp))
                        }
                    }
                    items(state.results, key = { "${it.kind.path}/${it.id}" }) { candidate ->
                        val kind = stringResource(if (candidate.kind == TmdbKind.MOVIE) Res.string.tmdb_match_movie else Res.string.tmdb_match_series)
                        MediaListRow(
                            title = candidate.title,
                            posterUrl = candidate.posterUrl,
                            supportingText = listOfNotNull(kind, candidate.year?.toString()).joinToString(" · "),
                            onClick = { onSelect(candidate) },
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.common_cancel)) } },
        dismissButton = {
            Row {
                val current = state.current
                if (current is TmdbMatchInfo.Matched && current.manual || current is TmdbMatchInfo.Unmatched && current.manual) {
                    TextButton(onClick = onAutomatic) { Text(stringResource(Res.string.tmdb_match_automatic)) }
                }
                if (!(current is TmdbMatchInfo.Unmatched && current.manual)) {
                    TextButton(onClick = onUseSourceData) { Text(stringResource(Res.string.tmdb_match_use_source)) }
                }
            }
        },
    )
}
