package com.rix.mugenx.feature.details.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.rix.mugenx.core.data.WatchProgress
import com.rix.mugenx.core.model.Episode
import com.rix.mugenx.core.model.Season
import com.rix.mugenx.core.player.DownloadInfo
import com.rix.mugenx.core.player.DownloadMetadata
import com.rix.mugenx.core.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * Episodes page of the TV details: on the left the title's logo and the seasons in a column, on
 * the right the episodes of the season under the remote. Moving the focus over a season shows
 * its episodes at once (OK goes over to them); coming back from the episodes the focus lands on
 * the season they belong to, not on whichever happens to sit at the same height.
 *
 * What the column lists depends on the seasons (see seasonsAreNamed): seasons by name or
 * number; versions (SUB / ITA) when there is one season in several versions; season numbers
 * with the versions as chips above them when there are both.
 *
 * The page opens on the episode to resume ([resumeEpisodeId]) when it is in the selected season,
 * else on the season's first one. Changing season slides the new episodes in from the side of
 * the move.
 */

private val SeasonColumnWidth = 280.dp
private val LogoHeight = 64.dp
private val LogoMaxWidth = 260.dp

private val TvThumbnailWidth = 168.dp

private data class SeasonEntry(val label: String, val count: Int, val target: Int, val selected: Boolean)

@Composable
internal fun TvEpisodesPage(
    title: String,
    logoUrl: String?,
    seasons: List<Season>,
    selected: Int,
    onSelectSeason: (Int) -> Unit,
    downloads: Map<String, DownloadInfo>,
    watchProgress: Map<String, WatchProgress>,
    onPlayEpisode: (Episode, Season) -> Unit,
    onDownloadEpisode: (Episode) -> Unit,
    onDownloadSeason: (Season) -> Unit,
    onSetWatched: (Episode, Boolean) -> Unit,
    onMarkPreviousWatched: (Episode, Season) -> Unit,
    modifier: Modifier = Modifier,
    resumeEpisodeId: String? = null,
    episodeScores: Map<String, Double>? = null,
    imageUrl: String? = null,
    message: String? = null,
) {
    if (seasons.isEmpty()) return
    val selectedIndex = selected.coerceIn(0, seasons.size - 1)
    val current = seasons[selectedIndex]
    val focusManager = LocalFocusManager.current

    val openSeason = remember { selectedIndex }
    val openEpisode = remember {
        seasons[openSeason].episodes.indexOfFirst { it.item.id == resumeEpisodeId }.coerceAtLeast(0)
    }
    val openFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { openFocus.requestFocusWhenReady() }

    val named = remember(seasons) { seasonsAreNamed(seasons) }
    val labels = remember(seasons) { seasons.map { it.label }.distinct() }
    val numbers = remember(seasons) { seasons.map { it.number }.distinct() }
    val versions = !named && labels.size > 1
    val versionChips = versions && numbers.size > 1
    val original = stringResource(Res.string.details_original_version)
    val entries = when {
        versions && !versionChips -> labels.mapNotNull { label ->
            val target = seasons.seasonIndexFor(current.number, label, keepNumber = false) ?: return@mapNotNull null
            SeasonEntry(label ?: original, seasons[target].episodes.size, target, label == current.label)
        }
        versionChips -> numbers.mapNotNull { number ->
            val target = seasons.seasonIndexFor(number, current.label, keepNumber = true) ?: return@mapNotNull null
            SeasonEntry(stringResource(Res.string.details_season, number), seasons[target].episodes.size, target, number == current.number)
        }
        else -> seasons.mapIndexed { index, season ->
            val label = season.label?.takeIf { named } ?: stringResource(Res.string.details_season, season.number)
            SeasonEntry(label, season.episodes.size, index, index == selectedIndex)
        }
    }
    val entryFocus = remember(entries.size) { List(entries.size) { FocusRequester() } }
    val selectedEntry = entries.indexOfFirst { it.selected }.coerceAtLeast(0)

    Row(modifier = modifier.fillMaxSize().padding(start = TvPageStart, top = TvPageTop, end = 32.dp)) {
        Column(modifier = Modifier.width(SeasonColumnWidth).fillMaxHeight()) {
            if (logoUrl != null) {
                TitleLogo(logoUrl, height = LogoHeight, maxWidth = LogoMaxWidth, modifier = Modifier.tvEntrance(0))
            } else {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.tvEntrance(0),
                )
            }
            Text(
                text = stringResource(Res.string.details_tv_episodes),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 20.dp, start = 18.dp).tvEntrance(1),
            )
            if (versionChips) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(top = 12.dp, start = 12.dp).tvEntrance(2),
                ) {
                    labels.forEach { label ->
                        FilterChip(
                            selected = label == current.label,
                            onClick = { seasons.seasonIndexFor(current.number, label, keepNumber = false)?.let(onSelectSeason) },
                            label = { Text(label ?: original) },
                        )
                    }
                }
            }
            Column(
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier
                    .padding(top = 12.dp)
                    .weight(1f)
                    .focusProperties {
                        onEnter = {
                            if (requestedFocusDirection == FocusDirection.Left) entryFocus.getOrNull(selectedEntry)?.requestFocus()
                        }
                    }
                    .focusGroup()
                    .verticalScroll(rememberScrollState()),
            ) {
                entries.forEachIndexed { index, entry ->
                    TvMenuEntry(
                        label = entry.label,
                        trailing = entry.count.toString(),
                        selected = entry.selected,
                        onClick = { focusManager.moveFocus(FocusDirection.Right) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .tvEntrance(3 + index.coerceAtMost(MaxStaggered))
                            .focusRequester(entryFocus[index])
                            .onFocusChanged { if (it.isFocused && !entry.selected) onSelectSeason(entry.target) },
                    )
                }
                Spacer(Modifier.height(24.dp))
            }
        }
        Spacer(Modifier.width(32.dp))
        Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
            message?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
            val motion = MaterialTheme.motionScheme
            AnimatedContent(
                targetState = selectedIndex,
                transitionSpec = {
                    val down = targetState > initialState
                    val spatial = motion.fastSpatialSpec<IntOffset>()
                    (slideInVertically(spatial) { height -> if (down) height / 10 else -height / 10 } + fadeIn(motion.fastEffectsSpec())) togetherWith
                        (slideOutVertically(spatial) { height -> if (down) -height / 10 else height / 10 } + fadeOut(motion.fastEffectsSpec()))
                },
                label = "tvSeasonEpisodes",
                modifier = Modifier.fillMaxSize().tvEntrance(2),
            ) { index ->
                val season = seasons[index]
                val start = if (index == openSeason) openEpisode else 0
                val listState = rememberLazyListState(initialFirstVisibleItemIndex = start)
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(bottom = 32.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    item(key = "count", contentType = "episodes-count") {
                        EpisodeCountHeader(count = season.episodes.size, onDownloadAll = { onDownloadSeason(season) })
                    }
                    itemsIndexed(season.episodes, key = { _, episode -> episode.item.id }, contentType = { _, _ -> "episode" }) { i, episode ->
                        EpisodeListItem(
                            episode = episode,
                            download = downloads[DownloadMetadata.idFor(episode.item.sourceProviderId, episode.item.id)],
                            progress = watchProgress[episode.item.id],
                            onClick = { onPlayEpisode(episode, season) },
                            onDownload = { onDownloadEpisode(episode) },
                            onSetWatched = { watched -> onSetWatched(episode, watched) },
                            onMarkPreviousWatched = if (i > 0) {
                                { onMarkPreviousWatched(episode, season) }
                            } else null,
                            score = episodeScores?.get(episode.item.id),
                            thumbnailWidth = TvThumbnailWidth,
                            fallbackThumbnailUrl = imageUrl,
                            focusRequester = if (index == openSeason && i == openEpisode) openFocus else null,
                        )
                    }
                }
            }
        }
    }
}

private const val MaxStaggered = 8
