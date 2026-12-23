package com.rix.mugenx.feature.library

import com.rix.mugenx.core.ui.component.withTitleArt
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.ui.component.MediaListRow
import com.rix.mugenx.core.ui.component.SettingsSwitchItem
import org.koin.compose.viewmodel.koinViewModel

/**
 * Updates tab of the library: saved series with episodes released since the user last opened
 * them, found by the periodic check (which can also be run now). Opening a title marks its new
 * episodes as seen.
 */
@Composable
fun UpdatesScreen(
    onNavigateToDetails: (MediaItem) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: UpdatesViewModel = koinViewModel(),
    header: @Composable () -> Unit = {},
) {
    val titles by viewModel.titles.collectAsStateWithLifecycle()
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()

    LazyColumn(modifier = modifier.fillMaxSize()) {
        item(key = "header") { header() }
        item(key = "auto") {
            SettingsSwitchItem(
                title = stringResource(Res.string.updates_auto_check),
                subtitle = stringResource(Res.string.updates_auto_check_summary),
                checked = preferences.episodeUpdateCheck,
                onCheckedChange = viewModel::setAutoCheck,
            )
        }
        item(key = "actions") {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.End,
            ) {
                if (!titles.isNullOrEmpty()) {
                    TextButton(onClick = viewModel::markAllSeen) { Text(stringResource(Res.string.updates_mark_all_seen)) }
                }
                TextButton(onClick = viewModel::checkNow) { Text(stringResource(Res.string.updates_check_now)) }
            }
        }
        val list = titles
        when {
            list == null -> item(key = "loading") {
                Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            list.isEmpty() -> item(key = "empty") {
                Text(
                    text = stringResource(Res.string.updates_empty),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.fillMaxWidth().padding(32.dp),
                )
            }
            else -> items(list, key = { "${it.item.sourceProviderId}/${it.item.id}" }) { update ->
                val art = update.item.withTitleArt()
                MediaListRow(
                    title = art.title,
                    posterUrl = art.posterUrl,
                    supportingText = listOfNotNull(
                        pluralStringResource(Res.plurals.updates_new_episodes, update.newEpisodes, update.newEpisodes),
                        update.lastEpisodeLabel,
                    ).joinToString(" · "),
                    onClick = { onNavigateToDetails(update.item) },
                )
            }
        }
    }
}
