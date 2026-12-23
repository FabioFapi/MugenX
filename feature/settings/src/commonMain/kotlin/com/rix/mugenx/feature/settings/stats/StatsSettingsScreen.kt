package com.rix.mugenx.feature.settings.stats

import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingFlat
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.filled.WbTwilight
import com.rix.mugenx.core.common.formatPattern
import com.rix.mugenx.core.common.weekdayName
import com.rix.mugenx.core.data.ActivityStats
import com.rix.mugenx.core.data.DayPart
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rix.mugenx.core.common.DateStyle
import com.rix.mugenx.core.common.formatDate
import com.rix.mugenx.core.common.formatTime
import com.rix.mugenx.core.common.startOfDayEpochMillis
import com.rix.mugenx.core.common.today
import com.rix.mugenx.core.data.HistoryEntry
import com.rix.mugenx.core.data.TopTitle
import com.rix.mugenx.core.data.WatchStats
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.ui.component.MediaCover
import com.rix.mugenx.core.ui.component.stackedItemShape
import com.rix.mugenx.core.ui.device.LocalIsDesktop
import com.rix.mugenx.core.ui.device.LocalIsTv
import com.rix.mugenx.core.ui.modifier.focusHighlight
import com.rix.mugenx.feature.settings.SettingsSubScreenHeader
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/**
 * Stats and history, in two tabs.
 *
 * Statistics: the time watched (with how many episodes, movies and titles), four equal tiles
 * (episodes and movies finished, titles in progress, the last days), the activity (a chart of
 * the last 30 days, the streak of days, the last week against the one before, favourite day and
 * time), the titles watched longest with their share of the time. History: the incognito switch, then the days, newest first, with
 * the episodes of a series played in a row collapsed into one expandable row
 * ([groupHistory]). A row opens the series (or movie); it is removed with a swipe on touch
 * screens and with its cross with mouse or remote, with undo. Clearing everything is in the menu.
 *
 * Layout: one column at most [ContentMaxWidth] wide (centred in a wide pane), every element on
 * the same [Gutter], grouped rows with the app's stacked shapes.
 */
@Composable
fun StatsSettingsScreen(
    onBack: () -> Unit,
    onNavigateToDetails: (MediaItem) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: StatsSettingsViewModel = koinViewModel(),
) {
    val history by viewModel.history.collectAsStateWithLifecycle()
    val stats by viewModel.stats.collectAsStateWithLifecycle()
    val inProgress by viewModel.inProgress.collectAsStateWithLifecycle()
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(StatsTab.STATS) }
    var confirmClear by rememberSaveable { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val removedText = stringResource(Res.string.history_removed)
    val undoText = stringResource(Res.string.common_undo)

    LaunchedEffect(viewModel) {
        viewModel.removed.collect { entries ->
            snackbar.currentSnackbarData?.dismiss()
            val result = snackbar.showSnackbar(removedText, actionLabel = undoText, duration = SnackbarDuration.Short)
            if (result == SnackbarResult.ActionPerformed) viewModel.undoRemove(entries)
        }
    }

    StatsSettingsContent(
        tab = tab,
        onTab = { tab = it },
        stats = stats,
        inProgress = inProgress,
        history = history,
        incognito = preferences.incognito,
        onBack = onBack,
        onOpen = onNavigateToDetails,
        onIncognito = viewModel::setIncognito,
        onRemove = viewModel::remove,
        onClear = { confirmClear = true },
        snackbar = snackbar,
        modifier = modifier,
    )

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            icon = { Icon(Icons.Filled.DeleteSweep, contentDescription = null) },
            title = { Text(stringResource(Res.string.history_clear)) },
            text = { Text(stringResource(Res.string.history_clear_message)) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.clear()
                    confirmClear = false
                }) { Text(stringResource(Res.string.history_clear)) }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text(stringResource(Res.string.common_cancel)) } },
        )
    }
}

@Composable
internal fun StatsSettingsContent(
    tab: StatsTab,
    onTab: (StatsTab) -> Unit,
    stats: WatchStats?,
    inProgress: Int?,
    history: List<HistoryDay>?,
    incognito: Boolean,
    onBack: () -> Unit,
    onOpen: (MediaItem) -> Unit,
    onIncognito: (Boolean) -> Unit,
    onRemove: (HistoryGroup) -> Unit,
    onClear: () -> Unit,
    snackbar: SnackbarHostState,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(modifier = Modifier.widthIn(max = ContentMaxWidth).fillMaxSize()) {
            SettingsSubScreenHeader(
                title = stringResource(Res.string.settings_stats),
                onBack = onBack,
                actions = {
                    if (tab == StatsTab.HISTORY && !history.isNullOrEmpty()) {
                        HistoryMenu(onClear = { onClear() })
                    }
                },
            )
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth().padding(horizontal = Gutter, vertical = 4.dp)) {
                StatsTab.entries.forEachIndexed { index, entry ->
                    SegmentedButton(
                        selected = tab == entry,
                        onClick = { onTab(entry) },
                        shape = SegmentedButtonDefaults.itemShape(index, StatsTab.entries.size),
                        icon = { SegmentedButtonDefaults.Icon(active = tab == entry) { Icon(entry.icon, contentDescription = null, modifier = Modifier.size(18.dp)) } },
                    ) {
                        Text(stringResource(if (entry == StatsTab.STATS) Res.string.stats_tab_stats else Res.string.library_tab_history))
                    }
                }
            }
            LazyColumn(
                contentPadding = PaddingValues(start = Gutter, end = Gutter, top = 8.dp, bottom = 32.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                when (tab) {
                    StatsTab.STATS -> statsContent(stats, inProgress, onOpen)
                    StatsTab.HISTORY -> historyContent(
                        days = history,
                        incognito = incognito,
                        onIncognito = onIncognito,
                        onOpen = onOpen,
                        onRemove = onRemove,
                    )
                }
            }
        }
        SnackbarHost(snackbar, modifier = Modifier.align(Alignment.BottomCenter).padding(Gutter))
    }

}

internal enum class StatsTab(val icon: ImageVector) { STATS(Icons.Filled.BarChart), HISTORY(Icons.Filled.History) }

private val Gutter = 16.dp

private val ContentMaxWidth = 840.dp

private val GroupOuterCorner = 20.dp
private val GroupInnerCorner = 4.dp
private val GroupGap = 2.dp

private fun groupShape(index: Int, count: Int): Shape = stackedItemShape(index, count, outer = GroupOuterCorner, inner = GroupInnerCorner)

@Composable
private fun HistoryMenu(onClear: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) {
            Icon(Icons.Filled.MoreVert, contentDescription = stringResource(Res.string.common_more_options))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(Res.string.history_clear)) },
                leadingIcon = { Icon(Icons.Filled.DeleteSweep, contentDescription = null) },
                onClick = {
                    open = false
                    onClear()
                },
            )
        }
    }
}

private fun LazyListScope.statsContent(stats: WatchStats?, inProgress: Int?, onOpen: (MediaItem) -> Unit) {
    when {
        stats == null -> item(key = "stats-loading") { Loading() }
        stats.titleCount == 0 -> item(key = "stats-empty") {
            EmptyState(Icons.Filled.BarChart, stringResource(Res.string.stats_empty_title), stringResource(Res.string.stats_empty))
        }
        else -> {
            item(key = "stats-hero") { WatchTimeHero(stats) }
            item(key = "stats-tiles") { StatTiles(stats, inProgress, Modifier.padding(top = 8.dp)) }
            stats.activity?.let { activity ->
                item(key = "stats-activity-header") { SectionTitle(stringResource(Res.string.stats_activity)) }
                item(key = "stats-chart") { DailyChart(activity) }
                item(key = "stats-habits") { Habits(activity, Modifier.padding(top = TileGap)) }
            }
            if (stats.topTitles.isNotEmpty()) {
                item(key = "stats-top-header") { SectionTitle(stringResource(Res.string.stats_top_titles)) }
                val longest = stats.topTitles.maxOf { it.watchedMs }.coerceAtLeast(1L)
                itemsIndexed(stats.topTitles, key = { _, top -> "top-${top.title}" }) { index, top ->
                    TopTitleRow(
                        rank = index + 1,
                        top = top,
                        fraction = top.watchedMs.toFloat() / longest,
                        shape = groupShape(index, stats.topTitles.size),
                        onClick = { onOpen(top.item) },
                        modifier = Modifier.padding(bottom = GroupGap),
                    )
                }
            }
        }
    }
}

@Composable
private fun WatchTimeHero(stats: WatchStats) {
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Schedule, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(Res.string.stats_watch_time), style = MaterialTheme.typography.labelLarge)
            }
            Text(
                formatWatchTime(stats.watchedMs),
                style = MaterialTheme.typography.displaySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                stringResource(Res.string.stats_hero_subtitle, stats.playedCount, stats.titleCount),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

private data class Tile(
    val icon: ImageVector,
    val value: String,
    val label: String,
    val detail: String? = null,
    val detailColor: Color? = null,
)

@Composable
private fun StatTiles(stats: WatchStats, inProgress: Int?, modifier: Modifier = Modifier) {
    val tiles = listOf(
        Tile(Icons.Filled.CheckCircle, stats.finishedEpisodes.toString(), stringResource(Res.string.stats_episodes_finished)),
        Tile(Icons.Filled.Movie, stats.finishedMovies.toString(), stringResource(Res.string.stats_movies_finished)),
        Tile(Icons.Filled.PlayCircle, inProgress?.toString() ?: "–", stringResource(Res.string.stats_in_progress)),
        Tile(Icons.Filled.DateRange, stats.recentPlayedCount.toString(), stringResource(Res.string.stats_recent_tile, stats.recentDays)),
    )
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        TileRows(tiles, columns = if (maxWidth >= WideTilesMinWidth) 4 else 2)
    }
}

private val WideTilesMinWidth = 560.dp
private val TileGap = 8.dp

@Composable
private fun StatTile(tile: Tile, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(GroupOuterCorner),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier,
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Icon(tile.icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            BasicText(
                tile.value,
                style = MaterialTheme.typography.headlineSmall.copy(color = LocalContentColor.current),
                maxLines = 1,
                autoSize = TextAutoSize.StepBased(minFontSize = 14.sp, maxFontSize = MaterialTheme.typography.headlineSmall.fontSize),
            )
            Text(
                tile.label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                minLines = 2,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            tile.detail?.let { detail ->
                Text(
                    detail,
                    style = MaterialTheme.typography.labelMedium,
                    color = tile.detailColor ?: MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun TileRows(tiles: List<Tile>, columns: Int, modifier: Modifier = Modifier) {
    Column(verticalArrangement = Arrangement.spacedBy(TileGap), modifier = modifier) {
        tiles.chunked(columns).forEach { row ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(TileGap),
                modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
            ) {
                row.forEach { tile -> StatTile(tile, Modifier.weight(1f).fillMaxHeight()) }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun DailyChart(activity: ActivityStats) {
    val days = activity.last30Days
    val total = days.sumOf { it.watchedMs }
    val totalText = formatWatchTime(total)
    val description = stringResource(Res.string.stats_chart_description, days.size, totalText)
    val barColor = MaterialTheme.colorScheme.primary
    val emptyColor = MaterialTheme.colorScheme.surfaceContainerHighest
    Surface(
        shape = RoundedCornerShape(GroupOuterCorner),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(Res.string.stats_recent, days.size),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f),
                )
                Text(totalText, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            }
            Spacer(Modifier.height(16.dp))
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(ChartHeight)
                    .semantics { contentDescription = description },
            ) {
                val count = days.size
                val gap = 3.dp.toPx()
                val barWidth = ((size.width - gap * (count - 1)) / count).coerceAtLeast(1f)
                val longest = days.maxOf { it.watchedMs }.coerceAtLeast(1L)
                val radius = CornerRadius(minOf(barWidth / 2, 4.dp.toPx()))
                days.forEachIndexed { index, day ->
                    val x = index * (barWidth + gap)
                    val isToday = index == count - 1
                    if (day.watchedMs <= 0) {
                        val h = 3.dp.toPx()
                        drawRoundRect(emptyColor, Offset(x, size.height - h), Size(barWidth, h), radius)
                    } else {
                        val h = (day.watchedMs.toFloat() / longest * size.height).coerceAtLeast(4.dp.toPx())
                        drawRoundRect(
                            if (isToday) barColor else barColor.copy(alpha = 0.55f),
                            Offset(x, size.height - h),
                            Size(barWidth, h),
                            radius,
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Row {
                Text(
                    remember(days.first().date) { formatPattern(days.first().date.startOfDayEpochMillis(), "d MMM") },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    stringResource(Res.string.history_today),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private val ChartHeight = 120.dp

@Composable
private fun Habits(activity: ActivityStats, modifier: Modifier = Modifier) {
    val change = weekChange(activity)
    val tiles = buildList {
        add(
            Tile(
                icon = Icons.Filled.LocalFireDepartment,
                value = activity.currentStreak.toString(),
                label = stringResource(Res.string.stats_streak_label),
                detail = stringResource(Res.string.stats_streak_best, activity.bestStreak),
            ),
        )
        add(
            Tile(
                icon = when {
                    change == null || change == 0 -> Icons.AutoMirrored.Filled.TrendingFlat
                    change > 0 -> Icons.AutoMirrored.Filled.TrendingUp
                    else -> Icons.AutoMirrored.Filled.TrendingDown
                },
                value = formatWatchTime(activity.last7DaysMs),
                label = stringResource(Res.string.stats_recent, 7),
                detail = when {
                    change == null -> null
                    change == 0 -> stringResource(Res.string.stats_week_same)
                    else -> stringResource(Res.string.stats_week_compare, if (change > 0) "+$change%" else "−${-change}%")
                },
                detailColor = when {
                    change == null || change == 0 -> null
                    change > 0 -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.error
                },
            ),
        )
        activity.favoriteWeekday?.let { weekday ->
            add(
                Tile(
                    icon = Icons.Filled.Event,
                    value = weekdayName(weekday.ordinal + 1, short = false).replaceFirstChar { it.uppercase() },
                    label = stringResource(Res.string.stats_favorite_day),
                ),
            )
        }
        activity.favoriteDayPart?.let { part ->
            add(
                Tile(
                    icon = when (part) {
                        DayPart.MORNING -> Icons.Filled.WbSunny
                        DayPart.AFTERNOON -> Icons.Filled.LightMode
                        DayPart.EVENING -> Icons.Filled.WbTwilight
                        DayPart.NIGHT -> Icons.Filled.Bedtime
                    },
                    value = stringResource(
                        when (part) {
                            DayPart.MORNING -> Res.string.stats_daypart_morning
                            DayPart.AFTERNOON -> Res.string.stats_daypart_afternoon
                            DayPart.EVENING -> Res.string.stats_daypart_evening
                            DayPart.NIGHT -> Res.string.stats_daypart_night
                        },
                    ),
                    label = stringResource(Res.string.stats_favorite_time),
                ),
            )
        }
    }
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        TileRows(tiles, columns = if (maxWidth >= WideTilesMinWidth) 4 else 2)
    }
}

private fun weekChange(activity: ActivityStats): Int? {
    if (activity.previous7DaysMs <= 0) return null
    return ((activity.last7DaysMs - activity.previous7DaysMs) * 100 / activity.previous7DaysMs).toInt()
}

@Composable
private fun TopTitleRow(
    rank: Int,
    top: TopTitle,
    fraction: Float,
    shape: Shape,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier.fillMaxWidth().focusHighlight(shape, focusedScale = 1f),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                rank.toString(),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.width(24.dp),
            )
            MediaCover(title = top.title, posterUrl = top.posterUrl, modifier = Modifier.width(40.dp))
            Column(
                modifier = Modifier.weight(1f).padding(start = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        top.title,
                        style = MaterialTheme.typography.bodyLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        formatWatchTime(top.watchedMs),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 12.dp),
                    )
                }
                Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(fraction.coerceIn(0.04f, 1f))
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(3.dp))
                                .background(MaterialTheme.colorScheme.primary),
                        )
                    }
            }
        }
    }
}

private fun LazyListScope.historyContent(
    days: List<HistoryDay>?,
    incognito: Boolean,
    onIncognito: (Boolean) -> Unit,
    onOpen: (MediaItem) -> Unit,
    onRemove: (HistoryGroup) -> Unit,
) {
    item(key = "incognito") { IncognitoCard(incognito, onIncognito) }
    when {
        days == null -> item(key = "history-loading") { Loading() }
        days.isEmpty() -> item(key = "history-empty") {
            EmptyState(Icons.Filled.History, stringResource(Res.string.history_empty), stringResource(Res.string.history_empty_hint))
        }
        else -> days.forEach { day ->
            item(key = "day-${day.date}") { DayHeader(day.date) }
            itemsIndexed(day.groups, key = { _, group -> "${day.date}/${group.key}" }) { index, group ->
                HistoryGroupRow(
                    group = group,
                    shape = groupShape(index, day.groups.size),
                    onOpen = onOpen,
                    onRemove = { onRemove(group) },
                    modifier = Modifier.padding(bottom = GroupGap),
                )
            }
        }
    }
}

@Composable
private fun IncognitoCard(enabled: Boolean, onChange: (Boolean) -> Unit) {
    val shape = RoundedCornerShape(GroupOuterCorner)
    Surface(
        onClick = { onChange(!enabled) },
        shape = shape,
        color = if (enabled) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer,
        contentColor = if (enabled) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.fillMaxWidth().focusHighlight(shape, focusedScale = 1f),
    ) {
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.VisibilityOff, contentDescription = null)
            Column(modifier = Modifier.weight(1f).padding(horizontal = 16.dp)) {
                Text(stringResource(Res.string.history_incognito), style = MaterialTheme.typography.bodyLarge)
                Text(
                    stringResource(if (enabled) Res.string.history_incognito_active else Res.string.history_incognito_summary),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (enabled) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(checked = enabled, onCheckedChange = onChange)
        }
    }
}

@Composable
private fun DayHeader(day: LocalDate) {
    val today = remember { today() }
    val label = when (day) {
        today -> stringResource(Res.string.history_today)
        today.minus(1, DateTimeUnit.DAY) -> stringResource(Res.string.history_yesterday)
        else -> formatDate(day.startOfDayEpochMillis(), DateStyle.LONG)
    }
    SectionTitle(label)
}

@Composable
private fun HistoryGroupRow(
    group: HistoryGroup,
    shape: Shape,
    onOpen: (MediaItem) -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val swipeToRemove = !LocalIsDesktop.current && !LocalIsTv.current
    if (!swipeToRemove) {
        HistoryGroupCard(group, shape, onOpen, onRemove = onRemove, modifier = modifier)
        return
    }
    val state = rememberSwipeToDismissBoxState()
    SwipeToDismissBox(
        state = state,
        enableDismissFromStartToEnd = false,
        onDismiss = { onRemove() },
        backgroundContent = {
            Box(
                contentAlignment = Alignment.CenterEnd,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(shape)
                    .background(MaterialTheme.colorScheme.errorContainer)
                    .padding(end = 24.dp),
            ) {
                if (state.dismissDirection == SwipeToDismissBoxValue.EndToStart) {
                    Icon(
                        Icons.Filled.Delete,
                        contentDescription = stringResource(Res.string.history_remove),
                        tint = MaterialTheme.colorScheme.onErrorContainer,
                    )
                }
            }
        },
        modifier = modifier,
    ) {
        HistoryGroupCard(group, shape, onOpen, onRemove = null)
    }
}

@Composable
private fun HistoryGroupCard(
    group: HistoryGroup,
    shape: Shape,
    onOpen: (MediaItem) -> Unit,
    onRemove: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    var expanded by rememberSaveable(group.key) { mutableStateOf(false) }
    val latest = group.latest.entry
    val time = remember(group.latest.watchedAtEpochMillis) { formatTime(group.latest.watchedAtEpochMillis) }
    val supporting = if (group.isGroup) {
        listOfNotNull(stringResource(Res.string.history_episodes_count, group.entries.size), latest.version, time)
    } else {
        listOfNotNull(latest.label, latest.version, time)
    }.joinToString(" · ")

    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column {
            Surface(
                onClick = { onOpen(latest.series ?: latest.item) },
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = RectangleShape,
                modifier = Modifier.fillMaxWidth().focusHighlight(shape, focusedScale = 1f),
            ) {
                Row(
                    modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MediaCover(
                        title = latest.title,
                        posterUrl = latest.series?.posterUrl ?: latest.item.posterUrl,
                        modifier = Modifier.width(CoverWidth),
                    )
                    Column(
                        modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(latest.title, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(
                            supporting,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (group.isGroup) {
                        IconButton(onClick = { expanded = !expanded }) {
                            Icon(
                                if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                contentDescription = stringResource(if (expanded) Res.string.history_hide_episodes else Res.string.history_show_episodes),
                            )
                        }
                    }
                    if (onRemove != null) {
                        IconButton(onClick = onRemove) {
                            Icon(Icons.Rounded.Close, contentDescription = stringResource(Res.string.history_remove))
                        }
                    }
                }
            }
            AnimatedVisibility(visible = expanded && group.isGroup) {
                Column(modifier = Modifier.padding(bottom = 6.dp)) {
                    group.entries.forEach { entry -> EpisodeLine(entry, onOpen) }
                }
            }
        }
    }
}

@Composable
private fun EpisodeLine(entry: HistoryEntry, onOpen: (MediaItem) -> Unit) {
    val time = remember(entry.watchedAtEpochMillis) { formatTime(entry.watchedAtEpochMillis) }
    val shape = RoundedCornerShape(12.dp)
    Surface(
        onClick = { onOpen(entry.entry.series ?: entry.entry.item) },
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = shape,
        modifier = Modifier.fillMaxWidth().focusHighlight(shape, focusedScale = 1f),
    ) {
        Row(
            modifier = Modifier.padding(start = EpisodeIndent, end = Gutter, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                entry.entry.label ?: entry.entry.item.title,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(time, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private val CoverWidth = 44.dp

private val EpisodeIndent: Dp = 12.dp + CoverWidth + 12.dp

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.fillMaxWidth().padding(top = 24.dp, bottom = 8.dp),
    )
}

@Composable
private fun EmptyState(icon: ImageVector, title: String, text: String) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp, horizontal = 24.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(72.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(MaterialTheme.colorScheme.secondaryContainer),
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.size(36.dp))
        }
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun Loading() {
    Box(modifier = Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator()
    }
}

@Composable
private fun formatWatchTime(ms: Long): String {
    val totalMinutes = ms / 60_000L
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    return if (hours > 0) {
        stringResource(Res.string.stats_hours_minutes, hours.toInt(), minutes.toInt())
    } else {
        stringResource(Res.string.stats_minutes, minutes.toInt())
    }
}
