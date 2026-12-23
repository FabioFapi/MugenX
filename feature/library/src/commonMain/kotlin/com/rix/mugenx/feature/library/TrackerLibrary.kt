package com.rix.mugenx.feature.library

import com.rix.mugenx.core.ui.shortcut.ShortcutHandler
import com.rix.mugenx.core.ui.shortcut.AppShortcut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rix.mugenx.core.common.formatDecimal
import com.rix.mugenx.core.data.anilist.AniListStatus
import com.rix.mugenx.core.data.myanimelist.MyAnimeListStatus
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.ui.component.MediaListRow
import com.rix.mugenx.core.ui.modifier.shimmer
import com.rix.mugenx.core.ui.state.LoadState
import com.rix.mugenx.core.ui.state.SkeletonLayout
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Anime lists of the linked tracker accounts (AniList, MyAnimeList), grouped by status. Tapping
 * a title searches for it in the providers: the tracker tells what is being watched, providers
 * where to watch it. Each list is downloaded again every time its tab is shown. With a header (on
 * phones) header, status filters and titles scroll together.
 */

@Composable
internal fun AniListLibrary(
    viewModel: LibraryViewModel,
    onSearchTitle: (String) -> Unit,
    modifier: Modifier = Modifier,
    header: (@Composable () -> Unit)? = null,
) {
    val state by viewModel.aniList.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.refreshAniList() }
    ShortcutHandler(AppShortcut.REFRESH) { viewModel.refreshAniList() }
    TrackerLibrary(
        state = state,
        placeholder = { placeholderAniList },
        statuses = AniListStatus.entries,
        statusLabel = { it.labelRes },
        statusOf = { it.status },
        key = { it.media.id },
        onRetry = viewModel::loadAniList,
        modifier = modifier,
        header = header,
    ) { item ->
        TrackerRow(
            title = item.media.title,
            coverUrl = item.media.coverUrl,
            progress = item.progress,
            episodes = item.media.episodes,
            score = item.score.takeIf { it > 0 }?.let { formatDecimal(it, 1) },
            onClick = { onSearchTitle(item.media.title) },
        )
    }
}

@Composable
internal fun MyAnimeListLibrary(
    viewModel: LibraryViewModel,
    onSearchTitle: (String) -> Unit,
    modifier: Modifier = Modifier,
    header: (@Composable () -> Unit)? = null,
) {
    val state by viewModel.myAnimeList.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.refreshMyAnimeList() }
    ShortcutHandler(AppShortcut.REFRESH) { viewModel.refreshMyAnimeList() }
    TrackerLibrary(
        state = state,
        placeholder = { placeholderMyAnimeList },
        statuses = MyAnimeListStatus.entries,
        statusLabel = { it.labelRes },
        statusOf = { it.status },
        key = { it.media.id },
        onRetry = viewModel::loadMyAnimeList,
        modifier = modifier,
        header = header,
    ) { item ->
        TrackerRow(
            title = item.media.title,
            coverUrl = item.media.coverUrl,
            progress = item.progress,
            episodes = item.media.episodes,
            score = item.score.takeIf { it > 0 }?.toString(),
            onClick = { onSearchTitle(item.media.title) },
        )
    }
}

@Composable
private fun <T, S> TrackerLibrary(
    state: LoadState<List<T>>,
    placeholder: () -> List<T>,
    statuses: List<S>,
    statusLabel: (S) -> StringResource,
    statusOf: (T) -> S,
    key: (T) -> Any,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    header: (@Composable () -> Unit)? = null,
    row: @Composable (T) -> Unit,
) {
    var selectedIndex by rememberSaveable { mutableIntStateOf(0) }
    val selectedStatus = statuses[selectedIndex.coerceIn(statuses.indices)]

    SkeletonLayout(
        state = state,
        placeholder = placeholder,
        error = { message ->
            Column(modifier = Modifier.fillMaxSize()) {
                header?.invoke()
                Centered {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(message, color = MaterialTheme.colorScheme.error)
                        Button(onClick = onRetry) { Text(stringResource(Res.string.common_retry)) }
                    }
                }
            }
        },
        modifier = modifier.fillMaxSize(),
    ) { items ->
        val chips: @Composable () -> Unit = {
            LazyRow(
                modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(statuses.size) { index ->
                    val status = statuses[index]
                    val count = items.count { statusOf(it) == status }
                    FilterChip(
                        selected = selectedStatus == status,
                        onClick = { selectedIndex = index },
                        label = { Text(stringResource(Res.string.anilist_status_with_count, stringResource(statusLabel(status)), count)) },
                        modifier = Modifier.shimmer(MaterialTheme.shapes.small),
                    )
                }
            }
        }
        val filtered = items.filter { statusOf(it) == selectedStatus }
        Column(modifier = Modifier.fillMaxSize()) {
            if (header == null) chips()
            if (header == null && filtered.isEmpty()) {
                Centered { EmptyStatus() }
            } else {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    if (header != null) {
                        item(key = "header") { header() }
                        item(key = "chips") { chips() }
                        if (filtered.isEmpty()) item(key = "empty") { EmptyStatus(Modifier.padding(horizontal = 16.dp, vertical = 48.dp)) }
                    }
                    items(filtered, key = key) { item -> row(item) }
                }
            }
        }
    }
}

@Composable
private fun EmptyStatus(modifier: Modifier = Modifier) {
    Text(stringResource(Res.string.anilist_library_empty_category), style = MaterialTheme.typography.bodyLarge, modifier = modifier)
}

@Composable
private fun Centered(content: @Composable () -> Unit) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { content() }
}

@Composable
private fun TrackerRow(
    title: String,
    coverUrl: String?,
    progress: Int,
    episodes: Int?,
    score: String?,
    onClick: () -> Unit,
) {
    val watched = episodes?.let { stringResource(Res.string.anilist_row_episodes_of, progress, it) }
        ?: stringResource(Res.string.anilist_row_episodes, progress)
    val scoreText = score?.let { stringResource(Res.string.anilist_row_score, it) }
    MediaListRow(
        title = title,
        posterUrl = coverUrl,
        supportingText = listOfNotNull(watched, scoreText).joinToString(" · "),
        onClick = onClick,
    )
}
