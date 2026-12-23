package com.rix.mugenx.feature.details.components

import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.foundation.focusGroup
import com.rix.mugenx.core.ui.device.LocalIsTv
import androidx.compose.material3.AlertDialog
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import com.rix.mugenx.core.model.isGenericEpisodeTitle
import com.rix.mugenx.core.ui.modifier.initialTvFocus
import com.rix.mugenx.core.ui.modifier.rememberTvFocus
import com.rix.mugenx.core.ui.component.TvLongPressHint
import com.rix.mugenx.core.ui.image.AppAsyncImage
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.style.TextOverflow
import com.rix.mugenx.core.ui.modifier.onSecondaryClick
import com.rix.mugenx.core.ui.modifier.focusHighlightRow
import com.rix.mugenx.core.ui.modifier.FocusRowShape
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.RemoveDone
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Surface
import com.rix.mugenx.core.common.formatDecimal
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DropdownMenuGroup
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenuPopup
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.TextButton
import androidx.compose.runtime.mutableStateOf
import com.rix.mugenx.core.data.WatchProgress
import androidx.compose.ui.Alignment
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.rix.mugenx.core.model.Episode
import com.rix.mugenx.core.model.Season
import com.rix.mugenx.core.player.DownloadInfo
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.ui.modifier.LocalShimmerState
import com.rix.mugenx.core.ui.modifier.ShimmerTextShape
import com.rix.mugenx.core.ui.modifier.shimmer
import com.rix.mugenx.core.ui.theme.MugenXTheme

/**
 * Season selection (version such as SUB/ITA with segmented buttons, season number with
 * chips, keeping the other axis when possible; seasons named by the source get one row of chips
 * with their names), episode count header and episode rows. A row
 * shows the watched state (check icon, or a resume position with a partial progress bar), its
 * download indicator and a menu, also opened by a long press, to mark it watched or unwatched
 * and to mark the previous episodes as watched.
 */

private val TvVersionsMaxWidth = 720.dp

@Composable
internal fun SeasonSelector(
    seasons: List<Season>,
    selected: Season?,
    onSelect: (index: Int) -> Unit,
    modifier: Modifier = Modifier,
    fullWidth: Boolean = false,
) {
    val labels = remember(seasons) { seasons.map { it.label }.distinct() }
    val numbers = remember(seasons) { seasons.map { it.number }.distinct() }
    val named = remember(seasons) { seasonsAreNamed(seasons) }
    val current = selected ?: seasons.firstOrNull() ?: return

    fun select(number: Int = current.number, label: String? = current.label, keepNumber: Boolean) {
        seasons.seasonIndexFor(number, label, keepNumber)?.let(onSelect)
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier.padding(vertical = 8.dp),
    ) {
        if (named) {
            SeasonChipRow {
                seasons.forEachIndexed { index, season ->
                    FilterChip(
                        selected = season == current,
                        onClick = { onSelect(index) },
                        label = { Text(season.label ?: stringResource(Res.string.details_season, season.number)) },
                    )
                }
            }
            return@Column
        }
        if (labels.size > 1) {
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier
                    .padding(horizontal = 16.dp)
                    .then(
                        when {
                            fullWidth -> Modifier.fillMaxWidth()
                            LocalIsTv.current -> Modifier.widthIn(max = TvVersionsMaxWidth).fillMaxWidth()
                            else -> Modifier
                        },
                    )
                    .height(IntrinsicSize.Min),
            ) {
                labels.forEachIndexed { index, label ->
                    SegmentedButton(
                        selected = label == current.label,
                        onClick = { select(label = label, keepNumber = false) },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = labels.size),
                        modifier = Modifier.fillMaxHeight(),
                    ) {
                        Text(label ?: stringResource(Res.string.details_original_version))
                    }
                }
            }
        }
        if (numbers.size > 1) {
            SeasonChipRow {
                numbers.forEach { number ->
                    FilterChip(
                        selected = number == current.number,
                        onClick = { select(number = number, keepNumber = true) },
                        label = { Text(stringResource(Res.string.details_season, number)) },
                    )
                }
            }
        }
    }
}

internal fun seasonsAreNamed(seasons: List<Season>): Boolean =
    seasons.distinctBy { it.number }.size > 1 &&
        seasons.groupBy { it.label }.values.all { same -> same.distinctBy { it.number }.size == 1 }

internal fun List<Season>.seasonIndexFor(number: Int, label: String?, keepNumber: Boolean): Int? {
    val exact = indexOfFirst { it.number == number && it.label == label }
    val fallback = if (keepNumber) indexOfFirst { it.number == number } else indexOfFirst { it.label == label }
    return (if (exact >= 0) exact else fallback).takeIf { it >= 0 }
}

@Composable
private fun SeasonChipRow(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        content = content,
    )
}

@Composable
internal fun EpisodeCountHeader(count: Int, onDownloadAll: () -> Unit, modifier: Modifier = Modifier) {
    var confirmDownload by remember { mutableStateOf(false) }
    if (confirmDownload) {
        AlertDialog(
            onDismissRequest = { confirmDownload = false },
            title = { Text(stringResource(Res.string.details_download_season)) },
            text = {
                Text(
                    stringResource(
                        Res.string.details_download_season_confirm,
                        pluralStringResource(Res.plurals.details_episode_count, count, count),
                    ),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmDownload = false
                    onDownloadAll()
                }) { Text(stringResource(Res.string.details_download_season)) }
            },
            dismissButton = {
                TextButton(
                    onClick = { confirmDownload = false },
                    modifier = Modifier.initialTvFocus(),
                ) { Text(stringResource(Res.string.common_cancel)) }
            },
        )
    }
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 8.dp),
        ) {
            Text(
                text = pluralStringResource(Res.plurals.details_episode_count, count, count),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f).shimmer(ShimmerTextShape),
            )
            TextButton(onClick = { confirmDownload = true }, modifier = Modifier.shimmer(CircleShape)) {
                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(stringResource(Res.string.details_download_season), modifier = Modifier.padding(start = 6.dp))
            }
        }
        TvLongPressHint(modifier = Modifier.padding(horizontal = 16.dp))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun EpisodeListItem(
    episode: Episode,
    download: DownloadInfo?,
    progress: WatchProgress?,
    onClick: () -> Unit,
    onDownload: () -> Unit,
    onSetWatched: (Boolean) -> Unit,
    onMarkPreviousWatched: (() -> Unit)?,
    modifier: Modifier = Modifier,
    score: Double? = null,
    compact: Boolean = false,
    thumbnailWidth: Dp = ThumbnailWidth,
    fallbackThumbnailUrl: String? = null,
    focusRequester: FocusRequester? = null,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val watched = progress?.isWatched == true
    val partial = progress != null && !watched && progress.positionMs > 0
    val episodeLabel = stringResource(Res.string.details_episode, episode.episodeNumber)
    val ownTitle = episode.title?.takeUnless { isGenericEpisodeTitle(it, episode.episodeNumber) }
    val isTv = LocalIsTv.current
    val loading = LocalShimmerState.current.enabled
    val ownFocus = remember { FocusRequester() }
    val rowFocus = focusRequester ?: ownFocus
    val stillUrl = episode.thumbnailUrl ?: fallbackThumbnailUrl
    val actions: @Composable () -> Unit = {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (loading) {
                repeat(2) { Box(Modifier.padding(4.dp).size(40.dp).shimmer(CircleShape)) }
                return@Row
            }
            DownloadIndicator(
                download = download,
                contentDescription = stringResource(Res.string.details_download_episode, episode.episodeNumber),
                onDownload = onDownload,
            )
            Box {
                IconButton(
                    onClick = { menuOpen = true },
                    modifier = Modifier.focusProperties { right = FocusRequester.Cancel },
                ) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = stringResource(Res.string.details_episode_options))
                }
                EpisodeMenu(
                    expanded = menuOpen,
                    watched = watched,
                    onDismiss = { menuOpen = false },
                    onSetWatched = onSetWatched,
                    onMarkPreviousWatched = onMarkPreviousWatched,
                )
            }
        }
    }
    val row: @Composable (Modifier) -> Unit = { itemModifier ->
    ListItem(
        headlineContent = {
            Text(ownTitle ?: episodeLabel, modifier = Modifier.shimmer(ShimmerTextShape))
        },
        supportingContent = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val details = listOfNotNull(
                    episodeLabel.takeIf { ownTitle != null },
                    episode.runtimeMinutes?.let { stringResource(Res.string.details_episode_runtime, it) },
                    stringResource(Res.string.details_episode_filler).takeIf { episode.isFiller },
                    stringResource(Res.string.details_episode_watched).takeIf { watched },
                    progress?.takeIf { partial }?.let { stringResource(Res.string.details_episode_resume, formatPosition(it.positionMs)) },
                )
                if (details.isNotEmpty()) {
                    Text(details.joinToString(" · "), modifier = Modifier.shimmer(ShimmerTextShape))
                }
                episode.synopsis?.takeIf { it.isNotBlank() && !compact }?.let { synopsis ->
                    Text(
                        text = synopsis,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (partial && !compact) {
                    LinearProgressIndicator(
                        progress = { progress.fraction },
                        drawStopIndicator = {},
                        modifier = Modifier.fillMaxWidth(0.6f).height(3.dp),
                    )
                }
            }
        },
        leadingContent = if (stillUrl != null) {
            {
                EpisodeThumbnail(
                    url = stillUrl,
                    watched = watched,
                    score = score,
                    resumeFraction = if (partial) progress.fraction else null,
                    width = thumbnailWidth,
                )
            }
        } else if (loading) {
            { Box(Modifier.width(thumbnailWidth).aspectRatio(16f / 9f).shimmer(ThumbnailShape)) }
        } else if (watched) {
            {
                Icon(
                    Icons.Rounded.CheckCircle,
                    contentDescription = stringResource(Res.string.details_episode_watched),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        } else null,
        trailingContent = if (isTv) null else ({ actions() }),
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = itemModifier
            .focusRequester(rowFocus)
            .rememberTvFocus("episode/${episode.item.id}")
            .focusHighlightRow()
            .onSecondaryClick { menuOpen = true }
            .combinedClickable(
                interactionSource = null,
                indication = ripple(color = Color.Unspecified, focusRingShape = FocusRowShape),
                onClick = onClick,
                onLongClick = { menuOpen = true },
            ),
    )
    }
    if (isTv) {
        Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            row(Modifier.weight(1f))
            Box(
                modifier = Modifier
                    .focusProperties {
                        onEnter = { if (requestedFocusDirection != FocusDirection.Right) rowFocus.requestFocus() }
                    }
                    .focusGroup(),
            ) {
                actions()
            }
        }
    } else {
        row(modifier)
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun EpisodeMenu(
    expanded: Boolean,
    watched: Boolean,
    onDismiss: () -> Unit,
    onSetWatched: (Boolean) -> Unit,
    onMarkPreviousWatched: (() -> Unit)?,
) {
    val count = if (onMarkPreviousWatched != null) 2 else 1
    DropdownMenuPopup(expanded = expanded, onDismissRequest = onDismiss) {
        DropdownMenuGroup(shapes = MenuDefaults.groupShape(0, 1)) {
            DropdownMenuItem(
                onClick = {
                    onDismiss()
                    onSetWatched(!watched)
                },
                text = { Text(stringResource(if (watched) Res.string.details_mark_unwatched else Res.string.details_mark_watched)) },
                shape = MenuDefaults.itemShape(0, count).shape,
                leadingIcon = {
                    Icon(
                        if (watched) Icons.Rounded.RemoveDone else Icons.Rounded.Done,
                        contentDescription = null,
                        modifier = Modifier.size(MenuDefaults.LeadingIconSize),
                    )
                },
            )
            if (onMarkPreviousWatched != null) {
                DropdownMenuItem(
                    onClick = {
                        onDismiss()
                        onMarkPreviousWatched()
                    },
                    text = { Text(stringResource(Res.string.details_mark_previous_watched)) },
                    shape = MenuDefaults.itemShape(1, count).shape,
                    leadingIcon = {
                        Icon(Icons.Rounded.DoneAll, contentDescription = null, modifier = Modifier.size(MenuDefaults.LeadingIconSize))
                    },
                )
            }
        }
    }
}

internal fun formatPosition(positionMs: Long): String {
    val totalSeconds = positionMs / 1000
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    fun Long.pad() = toString().padStart(2, '0')
    return if (hours > 0) "$hours:${minutes.pad()}:${seconds.pad()}" else "$minutes:${seconds.pad()}"
}

@Preview(showBackground = true)
@Composable
private fun SeasonSelectorPreview() {
    val seasons = listOf(
        Season(1, emptyList(), "SUB"), Season(1, emptyList(), "ITA"),
        Season(2, emptyList(), "SUB"), Season(2, emptyList(), "ITA"),
        Season(3, emptyList(), "SUB"),
    )
    var selected by remember { mutableIntStateOf(0) }
    MugenXTheme {
        SeasonSelector(seasons = seasons, selected = seasons[selected], onSelect = { selected = it })
    }
}

@Preview(showBackground = true)
@Composable
private fun SeasonSelectorNamedPreview() {
    val seasons = (1..9).map { Season(it, emptyList(), "Stagione $it") }
    var selected by remember { mutableIntStateOf(0) }
    MugenXTheme {
        SeasonSelector(seasons = seasons, selected = seasons[selected], onSelect = { selected = it })
    }
}

private val ThumbnailShape = RoundedCornerShape(8.dp)
private val ThumbnailWidth = 112.dp

@Composable
private fun EpisodeThumbnail(
    url: String?,
    watched: Boolean,
    score: Double? = null,
    resumeFraction: Float? = null,
    width: Dp = ThumbnailWidth,
) {
    Box(
        modifier = Modifier
            .width(width)
            .aspectRatio(16f / 9f)
            .clip(ThumbnailShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center,
    ) {
        AppAsyncImage(
            model = url,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            alpha = if (watched) 0.5f else 1f,
            modifier = Modifier.fillMaxSize(),
            loadingShimmer = RectangleShape,
        )
        if (watched) {
            Icon(
                Icons.Rounded.CheckCircle,
                contentDescription = stringResource(Res.string.details_episode_watched),
                tint = MaterialTheme.colorScheme.primary,
            )
        }
        if (score != null) {
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = MaterialTheme.colorScheme.tertiaryContainer,
                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                modifier = Modifier.align(Alignment.TopEnd).padding(4.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                ) {
                    Icon(Icons.Rounded.Star, contentDescription = null, modifier = Modifier.size(10.dp))
                    Text(
                        text = formatDecimal(score, 1),
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(start = 2.dp),
                    )
                }
            }
        }
        if (resumeFraction != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth(resumeFraction.coerceIn(0f, 1f))
                    .height(3.dp)
                    .background(MaterialTheme.colorScheme.primary),
            )
        }
    }
}
