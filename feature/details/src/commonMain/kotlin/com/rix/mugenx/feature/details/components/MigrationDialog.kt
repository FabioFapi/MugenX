package com.rix.mugenx.feature.details.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.unit.dp
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.ui.component.MediaListRow
import com.rix.mugenx.feature.details.MigrationState

/**
 * Picks the same title on another provider; the library entry (status and categories) moves to the
 * chosen one.
 */
@Composable
internal fun MigrationDialog(
    title: String,
    state: MigrationState,
    onSelect: (MediaItem) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.details_migrate_title, title)) },
        text = {
            LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 480.dp)) {
                if (state.searching) {
                    item(key = "progress") { LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) }
                }
                if (!state.searching && state.results.isEmpty()) {
                    item(key = "empty") { Text(stringResource(Res.string.details_migrate_empty)) }
                }
                state.results.forEach { group ->
                    item(key = "header-${group.providerName}") {
                        Text(
                            group.providerName,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
                        )
                    }
                    items(group.items, key = { "${it.sourceProviderId}/${it.id}" }) { candidate ->
                        Box {
                            MediaListRow(
                                title = candidate.title,
                                posterUrl = candidate.posterUrl,
                                supportingText = candidate.year?.toString(),
                                onClick = { onSelect(candidate) },
                            )
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.common_cancel)) } },
    )
}
