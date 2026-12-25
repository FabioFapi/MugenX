@file:OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3ExpressiveApi::class)

package com.rix.mugenx.feature.calendar

import com.rix.mugenx.core.ui.shortcut.ShortcutHandler
import com.rix.mugenx.core.ui.shortcut.AppShortcut
import com.rix.mugenx.core.ui.component.TvSafeHorizontal
import com.rix.mugenx.core.ui.component.TvSafeVertical
import com.rix.mugenx.core.ui.platform.PlatformBackHandler
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import org.jetbrains.compose.resources.pluralStringResource
import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.RectangleShape
import com.rix.mugenx.core.ui.component.withTitleArt
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.geometry.Offset
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.ButtonDefaults
import com.rix.mugenx.core.ui.device.LocalFocusVisible
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.material3.ripple
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.combinedClickable
import com.rix.mugenx.core.ui.state.LoadState
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.AlertDialog
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.foundation.layout.RowScope
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.foundation.focusGroup
import com.rix.mugenx.core.ui.modifier.rememberTvFocus
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.EventBusy
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rix.mugenx.core.ui.image.AppAsyncImage
import com.rix.mugenx.core.common.currentTimeMillis
import com.rix.mugenx.core.common.formatPattern
import com.rix.mugenx.core.common.formatTime
import com.rix.mugenx.core.common.startOfDayEpochMillis
import com.rix.mugenx.core.common.toLocalDate
import com.rix.mugenx.core.common.toLocalDateTime
import com.rix.mugenx.core.data.ReminderKey
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.model.MediaType
import com.rix.mugenx.core.model.ScheduledRelease
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.ui.component.ProviderSwitcherButton
import com.rix.mugenx.core.ui.component.ProviderSwitcherInlineButton
import com.rix.mugenx.core.ui.component.ProviderSwitcherSheet
import com.rix.mugenx.core.ui.device.LocalIsDesktop
import com.rix.mugenx.core.ui.device.LocalIsTv
import com.rix.mugenx.core.ui.modifier.ShimmerTextShape
import com.rix.mugenx.core.ui.modifier.focusHighlight
import com.rix.mugenx.core.ui.modifier.shimmer
import com.rix.mugenx.core.ui.platform.AppVerticalScrollbar
import com.rix.mugenx.core.ui.platform.rememberNotificationPermissionGate
import com.rix.mugenx.core.ui.state.SkeletonLayout
import kotlinx.coroutines.delay
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.daysUntil
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/**
 * Release calendar built from the enabled providers that offer one, one week at a time.
 *
 * Windows at least 600 dp wide (tablets in both orientations, desktop) show the week as seven
 * columns on an hour grid, under one header row (title, dates, "My shows", source notes, source,
 * ‹ Today ›) and one compact line of days ("LUN 23", today on a pill). Only the hours with releases
 * have a row, each as tall as its fullest day needs so the columns stay aligned; a line marks
 * "now" in today's column (between two rows when the current hour has no releases), and releases
 * without a time sit in a row above the hours. Each tile shows the whole cover, time and episode
 * with the bell, the title on up to three lines, and the countdown (last 3 hours) or "Aired"
 * with the version badges. Narrow windows and TVs show an agenda instead: one list grouped by day
 * (Today, Tomorrow...) that opens on today.
 *
 * Titles the user follows (library, Continue watching, reminders) are highlighted and can be the
 * only ones shown ("My shows"). Upcoming releases have a bell that sets a reminder (a system
 * notification when the episode airs). Tapping a release opens its details on the provider that
 * announced it. Day names come from the app's strings, so they follow the app language.
 */

private val CoverShape = RoundedCornerShape(8.dp)
private val GridCoverShape = RoundedCornerShape(8.dp)
private val TimeAxisWidth = 76.dp
private val DayColumnWidth = 56.dp
private val TvCoverWidth = 72.dp
private val TvEndPadding = 360.dp
private const val FocusAttempts = 10
private val GridCardHeight = 132.dp
private val GridCardPadding = 8.dp
private val GridCardGap = 6.dp

private val GridCoverWidth = (GridCardHeight - GridCardPadding * 2) * (2f / 3f)

private const val RevealHoldMs = 5_000L

private val GridWidthThreshold = 600.dp

private val GridHeightThreshold = 480.dp

private const val CountdownWindowMs = 3 * 3600_000L
private const val NowTickMs = 30_000L
private const val MinuteMs = 60_000L
private const val PlaceholderProvider = "placeholder"

@Composable
fun CalendarScreen(
    onNavigateToDetails: (MediaItem) -> Unit,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    viewModel: CalendarViewModel = koinViewModel(),
) {
    val weekStart by viewModel.weekStart.collectAsStateWithLifecycle()
    val state by viewModel.schedule.collectAsStateWithLifecycle()
    val sources by viewModel.sources.collectAsStateWithLifecycle()
    val selectedSource by viewModel.selectedSource.collectAsStateWithLifecycle()
    val followed by viewModel.followed.collectAsStateWithLifecycle()
    val reminders by viewModel.reminderKeys.collectAsStateWithLifecycle()
    val onlyMine by viewModel.onlyMine.collectAsStateWithLifecycle()
    var showSourceSwitcher by remember { mutableStateOf(false) }
    val inlineSwitcher = LocalIsTv.current || LocalIsDesktop.current
    val current = selectedSource
    val available = sources.orEmpty()
    val canSwitch = available.size > 1 && current != null
    val zone = remember { TimeZone.currentSystemDefault() }
    val now by produceState(currentTimeMillis()) {
        while (true) {
            delay(NowTickMs)
            value = currentTimeMillis()
        }
    }
    val today = now.toLocalDate(zone)
    val isCurrentWeek = weekStart.daysUntil(today) in 0 until DaysInWeek
    var scrollToNowRequest by remember { mutableStateOf(0) }
    val onToday: () -> Unit = {
        if (!isCurrentWeek) viewModel.thisWeek()
        scrollToNowRequest++
    }
    ShortcutHandler(AppShortcut.TODAY) { onToday() }
    ShortcutHandler(AppShortcut.NEXT_SECTION) { viewModel.nextWeek() }
    ShortcutHandler(AppShortcut.PREVIOUS_SECTION) { viewModel.previousWeek() }
    ShortcutHandler(AppShortcut.REFRESH) { viewModel.retry() }
    val askNotificationPermission = rememberNotificationPermissionGate()
    val onToggleReminder: (CalendarEntry) -> Unit = { entry ->
        val key = ReminderKey.of(entry.providerId, entry.release)
        if (key in reminders) viewModel.toggleReminder(entry) else askNotificationPermission { viewModel.toggleReminder(entry) }
    }

    val loadedWeek = (state as? LoadState.Success<CalendarWeek>)?.data
    val followedCount = remember(loadedWeek, followed) {
        loadedWeek?.days?.sumOf { day -> day.entries.count { followed.contains(it) } } ?: 0
    }

    var fabExpanded by rememberSaveable { mutableStateOf(true) }
    val fabScrollConnection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (available.y < -1f) fabExpanded = false else if (available.y > 1f) fabExpanded = true
                return Offset.Zero
            }
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize().nestedScroll(fabScrollConnection)) {
    val sourceInHeader = inlineSwitcher && maxWidth >= GridWidthThreshold
    val useGrid = !LocalIsTv.current && maxWidth >= GridWidthThreshold && maxHeight >= GridHeightThreshold
    val safeArea = if (LocalIsTv.current) Modifier.padding(top = TvSafeVertical, end = TvSafeHorizontal) else Modifier
    Column(modifier = Modifier.fillMaxSize().then(safeArea)) {
        CalendarHeader(
            weekStart = weekStart,
            today = today,
            onlyMine = onlyMine,
            followedCount = followedCount,
            onOnlyMineChange = viewModel::setOnlyMine,
            derivedFrom = loadedWeek?.derivedFrom,
            failedProviders = loadedWeek?.failedProviders.orEmpty(),
            onBack = onBack,
            onPrevious = viewModel::previousWeek,
            onNext = viewModel::nextWeek,
            onToday = onToday,
            sourceButton = if (sourceInHeader && canSwitch) {
                {
                    ProviderSwitcherInlineButton(
                        label = current!!.displayName,
                        onClick = { showSourceSwitcher = true },
                        modifier = Modifier.padding(end = 8.dp),
                    )
                }
            } else {
                null
            },
        )
        if (sources?.isEmpty() == true) {
            NoCalendarProviders()
            return@Column
        }
        SkeletonLayout(
            state = state,
            placeholder = { placeholderWeek(weekStart, zone) },
            error = { message -> NoResults(message = message, onRetry = viewModel::retry) },
            modifier = Modifier.fillMaxSize(),
        ) { week ->
            val days = remember(week, onlyMine, followed) {
                week.days.map { day -> day.copy(entries = day.entries.filter { entry -> !onlyMine || followed.contains(entry) }) }
            }
            val cards = CardContext(
                now = now,
                followed = followed,
                reminders = reminders,
                showProvider = false,
                onOpen = { onNavigateToDetails(it.release.item) },
                onToggleReminder = onToggleReminder,
            )
            Column(modifier = Modifier.fillMaxSize()) {
                if (days.all { it.entries.isEmpty() }) {
                    when {
                        onlyMine -> EmptyWeek(onlyMine = true, onShowAll = { viewModel.setOnlyMine(false) }, onRetry = viewModel::retry)
                        week.derivedFrom != null -> CenteredMessage(
                            title = stringResource(Res.string.calendar_derived_empty_title),
                            hint = stringResource(Res.string.calendar_derived_empty_hint, week.derivedFrom),
                            action = { RetryButton(viewModel::retry) },
                        )
                        else -> EmptyWeek(onlyMine = false, onShowAll = {}, onRetry = viewModel::retry)
                    }
                    return@Column
                }
                key(weekStart) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        if (useGrid) {
                            WeekGrid(days, today, zone, cards, isCurrentWeek, scrollToNowRequest)
                        } else {
                            Agenda(days, today, zone, cards, isCurrentWeek, scrollToNowRequest)
                        }
                    }
                }
            }
        }
    }
    if (!sourceInHeader && canSwitch) {
        ProviderSwitcherButton(
            label = current!!.displayName,
            expanded = fabExpanded,
            onClick = { showSourceSwitcher = true },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
        )
    }
    if (showSourceSwitcher) {
        ProviderSwitcherSheet(
            providers = available,
            selectedProviderId = current?.id,
            onSelect = { id ->
                viewModel.selectSource(id)
                showSourceSwitcher = false
            },
            onDismiss = { showSourceSwitcher = false },
        )
    }
    }
}

internal class CardContext(
    val now: Long,
    val followed: FollowedTitles,
    val reminders: Set<ReminderKey>,
    val showProvider: Boolean,
    val onOpen: (CalendarEntry) -> Unit,
    val onToggleReminder: (CalendarEntry) -> Unit,
) {
    fun isFollowed(entry: CalendarEntry) = followed.contains(entry)

    fun hasReminder(entry: CalendarEntry) = ReminderKey.of(entry.providerId, entry.release) in reminders

    fun canRemind(entry: CalendarEntry) = entry.release.hasTime && entry.release.airingAtEpochMillis > now
}

@Composable
private fun CalendarHeader(
    weekStart: LocalDate,
    today: LocalDate,
    onlyMine: Boolean,
    followedCount: Int,
    onOnlyMineChange: (Boolean) -> Unit,
    derivedFrom: String?,
    failedProviders: List<String>,
    onBack: (() -> Unit)?,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onToday: () -> Unit,
    sourceButton: (@Composable () -> Unit)? = null,
) {
    val end = weekStart.plus(DaysInWeek - 1, DateTimeUnit.DAY)
    val range = weekRange(weekStart, end, today, compact = false)
    val isTv = LocalIsTv.current
    val title: @Composable RowScope.() -> Unit = {
        if (onBack != null) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(Res.string.common_back))
            }
        }
        if (isTv) {
            Column(modifier = Modifier.padding(start = 12.dp)) {
                Text(
                    text = stringResource(Res.string.calendar_title),
                    style = MaterialTheme.typography.titleLargeEmphasized,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = range,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        } else {
            Text(
                text = stringResource(Res.string.calendar_title),
                style = MaterialTheme.typography.titleLargeEmphasized,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = if (onBack == null) 12.dp else 0.dp).alignByBaseline(),
            )
            Text(
                text = range,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                modifier = Modifier.padding(start = 12.dp).alignByBaseline(),
            )
        }
    }
    val controls: @Composable RowScope.() -> Unit = {
        FilterChip(
            selected = onlyMine,
            onClick = { onOnlyMineChange(!onlyMine) },
            label = {
                Text(
                    text = stringResource(Res.string.calendar_only_mine) + if (followedCount > 0) " · $followedCount" else "",
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(end = 8.dp),
                )
            },
            leadingIcon = {
                Icon(
                    Icons.Rounded.Star,
                    contentDescription = null,
                    modifier = Modifier.padding(start = 8.dp).size(18.dp),
                )
            },
            shape = CircleShape,
            modifier = Modifier.padding(end = 8.dp).height(ButtonDefaults.MinHeight),
        )
        if (derivedFrom != null) {
            NoteButton(
                icon = Icons.Rounded.Info,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                text = stringResource(Res.string.calendar_derived_note, derivedFrom),
            )
        }
        if (failedProviders.isNotEmpty()) {
            NoteButton(
                icon = Icons.Rounded.Warning,
                tint = MaterialTheme.colorScheme.error,
                text = stringResource(Res.string.calendar_providers_failed, failedProviders.joinToString(", ")),
            )
        }
        sourceButton?.invoke()
        IconButton(onClick = onPrevious, shapes = IconButtonDefaults.shapes()) {
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = stringResource(Res.string.calendar_previous_week))
        }
        FilledTonalButton(onClick = onToday, modifier = Modifier.padding(horizontal = 4.dp)) {
            Icon(Icons.Rounded.Today, contentDescription = null, modifier = Modifier.size(18.dp))
            Text(stringResource(Res.string.calendar_today), modifier = Modifier.padding(start = 6.dp))
        }
        IconButton(onClick = onNext, shapes = IconButtonDefaults.shapes()) {
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = stringResource(Res.string.calendar_next_week))
        }
    }
    BoxWithConstraints(modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 8.dp, top = 4.dp, bottom = 4.dp)) {
        if (maxWidth >= GridWidthThreshold) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, content = title)
                controls()
            }
        } else {
            CompactHeaderRow(
                weekStart = weekStart,
                end = end,
                onlyMine = onlyMine,
                followedCount = followedCount,
                onOnlyMineChange = onOnlyMineChange,
                derivedFrom = derivedFrom,
                failedProviders = failedProviders,
                onBack = onBack,
                onPrevious = onPrevious,
                onNext = onNext,
                onToday = onToday,
            )
        }
    }
}

@Composable
private fun CompactHeaderRow(
    weekStart: LocalDate,
    end: LocalDate,
    onlyMine: Boolean,
    followedCount: Int,
    onOnlyMineChange: (Boolean) -> Unit,
    derivedFrom: String?,
    failedProviders: List<String>,
    onBack: (() -> Unit)?,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onToday: () -> Unit,
) {
    val range = weekRange(weekStart, end, today = null, compact = true)
    val onlyMineLabel = stringResource(Res.string.calendar_only_mine) + if (followedCount > 0) " · $followedCount" else ""
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        if (onBack != null) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(Res.string.common_back))
            }
        }
        IconButton(onClick = onPrevious, shapes = IconButtonDefaults.shapes()) {
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = stringResource(Res.string.calendar_previous_week))
        }
        Text(
            text = range,
            style = MaterialTheme.typography.titleMediumEmphasized,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        IconButton(onClick = onNext, shapes = IconButtonDefaults.shapes()) {
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = stringResource(Res.string.calendar_next_week))
        }
        Spacer(Modifier.weight(1f))
        if (derivedFrom != null) {
            NoteButton(
                icon = Icons.Rounded.Info,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                text = stringResource(Res.string.calendar_derived_note, derivedFrom),
            )
        }
        if (failedProviders.isNotEmpty()) {
            NoteButton(
                icon = Icons.Rounded.Warning,
                tint = MaterialTheme.colorScheme.error,
                text = stringResource(Res.string.calendar_providers_failed, failedProviders.joinToString(", ")),
            )
        }
        IconToggleButton(
            checked = onlyMine,
            onCheckedChange = onOnlyMineChange,
            shapes = IconButtonDefaults.toggleableShapes(),
        ) {
            Icon(
                if (onlyMine) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                contentDescription = onlyMineLabel,
                tint = if (onlyMine) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        IconButton(onClick = onToday, shapes = IconButtonDefaults.shapes()) {
            Icon(Icons.Rounded.Today, contentDescription = stringResource(Res.string.calendar_today))
        }
    }
}

@Composable
private fun NoteButton(icon: ImageVector, tint: Color, text: String) {
    var open by remember { mutableStateOf(false) }
    IconButton(onClick = { open = true }) {
        Icon(icon, contentDescription = text, tint = tint)
    }
    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            icon = { Icon(icon, contentDescription = null, tint = tint) },
            text = { Text(text) },
            confirmButton = { TextButton(onClick = { open = false }) { Text(stringResource(Res.string.common_close)) } },
        )
    }
}

@Composable
private fun NoCalendarProviders() {
    CenteredMessage(
        title = stringResource(Res.string.calendar_no_providers),
        hint = stringResource(Res.string.calendar_no_providers_hint),
    )
}

@Composable
private fun EmptyWeek(onlyMine: Boolean, onShowAll: () -> Unit, onRetry: () -> Unit) {
    CenteredMessage(
        title = stringResource(if (onlyMine) Res.string.calendar_empty_mine else Res.string.calendar_empty_week),
        action = {
            if (onlyMine) TextButton(onClick = onShowAll) { Text(stringResource(Res.string.calendar_show_all)) } else RetryButton(onRetry)
        },
    )
}

@Composable
internal fun NoResults(message: String, onRetry: () -> Unit) {
    CenteredMessage(
        title = stringResource(Res.string.calendar_no_results),
        hint = message,
        icon = Icons.Rounded.WarningAmber,
        action = { RetryButton(onRetry) },
    )
}

@Composable
private fun RetryButton(onRetry: () -> Unit) {
    FilledTonalButton(onClick = onRetry) { Text(stringResource(Res.string.common_retry)) }
}

@Composable
private fun CenteredMessage(
    title: String,
    hint: String? = null,
    icon: ImageVector = Icons.Rounded.EventBusy,
    action: (@Composable () -> Unit)? = null,
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(48.dp),
        )
        Text(text = title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        if (hint != null) {
            Text(
                text = hint,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        action?.invoke()
    }
}

private sealed interface GridItem {
    val key: String

    data object Untimed : GridItem {
        override val key get() = "untimed"
    }

    data class Hour(val row: HourRow) : GridItem {
        override val key get() = "hour-${row.hour}"
    }

    data object Now : GridItem {
        override val key get() = "now"
    }
}

@Composable
private fun WeekGrid(
    days: List<CalendarDay>,
    today: LocalDate,
    zone: TimeZone,
    cards: CardContext,
    isCurrentWeek: Boolean,
    scrollToNowRequest: Int,
) {
    val rows = remember(days, zone) { hourRows(days, zone) }
    val hasUntimed = days.any { it.untimed.isNotEmpty() }
    val untimedSlots = days.maxOf { it.untimed.size }
    val byDayAndHour = remember(days, zone) {
        days.map { day -> day.timed.groupBy { it.release.airingAtEpochMillis.toLocalDateTime(zone).hour } }
    }
    val nowTime = cards.now.toLocalDateTime(zone)
    val todayIndex = days.indexOfFirst { it.date == today }
    val nowInsideRow = isCurrentWeek && rows.any { it.hour == nowTime.hour }
    val items = remember(rows, hasUntimed, isCurrentWeek, nowTime.hour) {
        buildList {
            if (hasUntimed) add(GridItem.Untimed)
            var nowPlaced = !isCurrentWeek || rows.isEmpty() || rows.any { it.hour == nowTime.hour }
            rows.forEach { row ->
                if (!nowPlaced && row.hour > nowTime.hour) {
                    add(GridItem.Now)
                    nowPlaced = true
                }
                add(GridItem.Hour(row))
            }
            if (!nowPlaced) add(GridItem.Now)
        }
    }
    val listState = rememberLazyListState()

    LaunchedEffect(scrollToNowRequest, items) {
        if (!isCurrentWeek || rows.isEmpty()) return@LaunchedEffect
        val index = items.indexOfFirst { it is GridItem.Now || (it is GridItem.Hour && it.row.hour >= nowTime.hour) }
            .takeIf { it >= 0 } ?: items.lastIndex
        listState.animateScrollToItem(index)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        DayHeaders(days, today)
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Box(modifier = Modifier.fillMaxSize()) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 96.dp),
            ) {
                items(items, key = { it.key }) { item ->
                    when (item) {
                        GridItem.Untimed -> GridRow(
                            label = stringResource(Res.string.calendar_no_time),
                            height = slotsHeight(untimedSlots),
                            todayIndex = todayIndex,
                        ) { dayIndex ->
                            GridCell(days[dayIndex].untimed, cards, showTime = false)
                        }
                        is GridItem.Hour -> GridRow(
                            label = hourLabel(item.row.hour),
                            height = slotsHeight(item.row.slots),
                            todayIndex = todayIndex,
                            nowFraction = if (nowInsideRow && item.row.hour == nowTime.hour) nowTime.minute / 60f else null,
                        ) { dayIndex ->
                            GridCell(byDayAndHour[dayIndex][item.row.hour].orEmpty(), cards, showTime = true)
                        }
                        GridItem.Now -> NowGapRow(todayIndex)
                    }
                }
            }
            AppVerticalScrollbar(listState, Modifier.align(Alignment.CenterEnd).fillMaxHeight())
        }
    }
}

private fun slotsHeight(slots: Int): Dp = GridCardHeight * slots + GridCardGap * (slots + 1)

private fun hourLabel(hour: Int): String = hour.toString().padStart(2, '0') + ":00"

@Composable
private fun dayShortName(date: LocalDate): String = stringResource(
    when (date.dayOfWeek.isoDayNumber) {
        1 -> Res.string.calendar_day_short_mon
        2 -> Res.string.calendar_day_short_tue
        3 -> Res.string.calendar_day_short_wed
        4 -> Res.string.calendar_day_short_thu
        5 -> Res.string.calendar_day_short_fri
        6 -> Res.string.calendar_day_short_sat
        else -> Res.string.calendar_day_short_sun
    },
)

@Composable
private fun dayFullName(date: LocalDate): String = stringResource(
    when (date.dayOfWeek.isoDayNumber) {
        1 -> Res.string.calendar_day_full_mon
        2 -> Res.string.calendar_day_full_tue
        3 -> Res.string.calendar_day_full_wed
        4 -> Res.string.calendar_day_full_thu
        5 -> Res.string.calendar_day_full_fri
        6 -> Res.string.calendar_day_full_sat
        else -> Res.string.calendar_day_full_sun
    },
)

@Composable
private fun monthName(date: LocalDate, short: Boolean): String {
    val full = stringResource(
        when (date.month.ordinal) {
            0 -> Res.string.calendar_month_1
            1 -> Res.string.calendar_month_2
            2 -> Res.string.calendar_month_3
            3 -> Res.string.calendar_month_4
            4 -> Res.string.calendar_month_5
            5 -> Res.string.calendar_month_6
            6 -> Res.string.calendar_month_7
            7 -> Res.string.calendar_month_8
            8 -> Res.string.calendar_month_9
            9 -> Res.string.calendar_month_10
            10 -> Res.string.calendar_month_11
            else -> Res.string.calendar_month_12
        },
    )
    return if (short) full.take(3) else full
}

@Composable
private fun weekRange(start: LocalDate, end: LocalDate, today: LocalDate?, compact: Boolean): String {
    val startMonth = monthName(start, short = true)
    val endMonth = monthName(end, short = true)
    val year = if (today != null && end.year != today.year) " ${end.year}" else ""
    val first = if (compact && start.month == end.month) "${start.day}" else "${start.day} $startMonth"
    return "$first – ${end.day} $endMonth$year"
}

@Composable
private fun DayHeaders(days: List<CalendarDay>, today: LocalDate) {
    val colors = MaterialTheme.colorScheme
    Row(modifier = Modifier.fillMaxWidth().padding(end = 12.dp, bottom = 4.dp)) {
        Spacer(Modifier.width(TimeAxisWidth))
        days.forEach { day ->
            val isToday = day.date == today
            Box(contentAlignment = Alignment.Center, modifier = Modifier.weight(1f)) {
                Text(
                    text = "${dayShortName(day.date)} ${day.date.day}",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (isToday) FontWeight.Bold else null,
                    color = if (isToday) colors.onPrimary else colors.onSurfaceVariant,
                    maxLines = 1,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (isToday) colors.primary else Color.Transparent)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }
    }
}

@Composable
private fun GridRow(
    label: String,
    height: Dp,
    todayIndex: Int,
    nowFraction: Float? = null,
    cell: @Composable (dayIndex: Int) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column {
        HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.5f))
        Row(modifier = Modifier.fillMaxWidth().height(height).padding(end = 12.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = colors.onSurfaceVariant,
                textAlign = TextAlign.End,
                maxLines = 2,
                modifier = Modifier.width(TimeAxisWidth).padding(end = 8.dp, top = 4.dp),
            )
            repeat(DaysInWeek) { dayIndex ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(if (dayIndex == todayIndex) colors.primary.copy(alpha = 0.05f) else Color.Transparent)
                        .padding(horizontal = 3.dp),
                ) {
                    cell(dayIndex)
                    if (nowFraction != null && dayIndex == todayIndex) NowLine(height * nowFraction)
                }
            }
        }
    }
}

@Composable
private fun NowGapRow(todayIndex: Int) {
    Row(modifier = Modifier.fillMaxWidth().height(12.dp).padding(end = 12.dp)) {
        Spacer(Modifier.width(TimeAxisWidth))
        repeat(DaysInWeek) { dayIndex ->
            Box(modifier = Modifier.weight(1f).fillMaxHeight().padding(horizontal = 3.dp)) {
                if (dayIndex == todayIndex) NowLine(6.dp)
            }
        }
    }
}

@Composable
private fun NowLine(offset: Dp) {
    val primary = MaterialTheme.colorScheme.primary
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().offset(y = offset - 4.dp),
    ) {
        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(primary))
        Box(modifier = Modifier.weight(1f).height(2.dp).background(primary))
    }
}

@Composable
private fun GridCell(entries: List<CalendarEntry>, cards: CardContext, showTime: Boolean) {
    Column(
        verticalArrangement = Arrangement.spacedBy(GridCardGap),
        modifier = Modifier.fillMaxWidth().padding(top = GridCardGap),
    ) {
        entries.forEach { entry ->
            key(entry.key) { GridCard(entry, cards, showTime) }
        }
    }
}

@Composable
private fun GridCard(entry: CalendarEntry, cards: CardContext, showTime: Boolean) {
    val release = entry.release
    val followed = cards.isFollowed(entry)
    val aired = release.hasTime && release.airingAtEpochMillis <= cards.now
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.medium
    val accent = if (followed) colors.onPrimaryContainer else colors.primary
    val interactions = remember { MutableInteractionSource() }
    val hovered by interactions.collectIsHoveredAsState()
    val focused by interactions.collectIsFocusedAsState()
    var heldOpen by remember { mutableStateOf(false) }
    LaunchedEffect(heldOpen) {
        if (heldOpen) {
            delay(RevealHoldMs)
            heldOpen = false
        }
    }
    val revealed = hovered || heldOpen || (focused && LocalFocusVisible.current)
    val reveal by animateFloatAsState(
        targetValue = if (revealed) 1f else 0f,
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "tileReveal",
    )
    val haptics = LocalHapticFeedback.current
    Surface(
        shape = shape,
        color = if (followed) colors.primaryContainer else colors.surfaceContainer,
        contentColor = if (followed) colors.onPrimaryContainer else colors.onSurface,
        modifier = Modifier
            .fillMaxWidth()
            .height(GridCardHeight)
            .focusHighlight(shape, focusedScale = 1f)
            .clip(shape)
            .combinedClickable(
                interactionSource = interactions,
                indication = ripple(),
                onClick = { cards.onOpen(entry) },
                onLongClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    heldOpen = !heldOpen
                },
            ),
    ) {
        Row(modifier = Modifier.fillMaxSize().padding(GridCardPadding)) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(GridCoverWidth * (1f - reveal))
                    .clipToBounds(),
            ) {
                Box(modifier = Modifier.wrapContentWidth(Alignment.End, unbounded = true).width(GridCoverWidth).fillMaxHeight()) {
                    FullCover(release.item)
                }
            }
            Spacer(Modifier.width(GridCardPadding * (1f - reveal)))
            Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = listOfNotNull(
                            if (showTime && release.hasTime) formatTime(release.airingAtEpochMillis) else null,
                            release.episodeNumber?.let { stringResource(Res.string.calendar_episode_short, it) },
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.labelMedium,
                        color = accent,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).shimmer(ShimmerTextShape),
                    )
                    ReminderButton(entry, cards, compact = true)
                }
                Text(
                    text = release.item.withTitleArt().title,
                    style = MaterialTheme.typography.labelLarge,
                    textAlign = TextAlign.Start,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 4.dp).shimmer(ShimmerTextShape),
                )
                Spacer(Modifier.weight(1f))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(modifier = Modifier.weight(1f)) {
                        TimingLabel(release, cards.now, followed)
                    }
                    versionLabels(release.item.badges).take(2).forEach { label ->
                        Pill(label, modifier = Modifier.padding(start = 4.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun FullCover(item: MediaItem) {
    val art = item.withTitleArt()
    val modifier = Modifier.fillMaxHeight().aspectRatio(2f / 3f).clip(GridCoverShape).shimmer(GridCoverShape)
    if (art.posterUrl != null) {
        AppAsyncImage(model = art.posterUrl, contentDescription = art.title, contentScale = ContentScale.Fit, modifier = modifier, loadingShimmer = RectangleShape)
    } else {
        Box(modifier = modifier.background(MaterialTheme.colorScheme.secondaryContainer))
    }
}

@Composable
private fun TimingLabel(release: ScheduledRelease, now: Long, followed: Boolean) {
    if (!release.hasTime) return
    val aired = release.airingAtEpochMillis <= now
    val remaining = release.airingAtEpochMillis - now
    val text = when {
        aired -> stringResource(Res.string.calendar_aired)
        remaining < CountdownWindowMs -> stringResource(Res.string.calendar_airs_in, formatRemaining(remaining))
        else -> return
    }
    val colors = MaterialTheme.colorScheme
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = when {
            aired -> if (followed) colors.onPrimaryContainer.copy(alpha = 0.7f) else colors.onSurfaceVariant
            followed -> colors.onPrimaryContainer
            else -> colors.primary
        },
        fontWeight = if (aired) null else FontWeight.SemiBold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

private sealed interface AgendaItem {
    val key: String

    data class DayHeader(val date: LocalDate, val count: Int, val mine: Int) : AgendaItem {
        override val key get() = "day-$date"
    }

    data class EmptyDay(val date: LocalDate) : AgendaItem {
        override val key get() = "empty-$date"
    }

    data class Now(val date: LocalDate) : AgendaItem {
        override val key get() = "now-$date"
    }

    data class NoTime(val date: LocalDate) : AgendaItem {
        override val key get() = "notime-$date"
    }

    data class Release(val entry: CalendarEntry, val showTime: Boolean) : AgendaItem {
        override val key get() = entry.key
    }
}

@Composable
internal fun Agenda(
    days: List<CalendarDay>,
    today: LocalDate,
    zone: TimeZone,
    cards: CardContext,
    isCurrentWeek: Boolean,
    scrollToNowRequest: Int,
) {
    val items = remember(days, today, cards.now, cards.followed) {
        buildList {
            days.forEach { day ->
                add(AgendaItem.DayHeader(day.date, day.entries.size, day.entries.count { cards.isFollowed(it) }))
                if (day.entries.isEmpty()) {
                    add(AgendaItem.EmptyDay(day.date))
                    return@forEach
                }
                val timed = day.timed
                val marker = if (day.date == today) nowMarkerIndex(timed, cards.now) else null
                timed.forEachIndexed { index, entry ->
                    if (index == marker) add(AgendaItem.Now(day.date))
                    val previous = timed.getOrNull(index - 1)
                    val sameTime = previous != null && index != marker &&
                        previous.release.airingAtEpochMillis / MinuteMs == entry.release.airingAtEpochMillis / MinuteMs
                    add(AgendaItem.Release(entry, showTime = !sameTime))
                }
                if (day.untimed.isNotEmpty()) {
                    add(AgendaItem.NoTime(day.date))
                    day.untimed.forEach { add(AgendaItem.Release(it, showTime = false)) }
                }
            }
        }
    }
    val isTv = LocalIsTv.current
    val nowIndex = items.indexOfFirst { it is AgendaItem.Now }.takeIf { it >= 0 }
        ?: items.indexOfFirst { it is AgendaItem.DayHeader && it.date == today }
    val placeholder = days.firstNotNullOfOrNull { it.entries.firstOrNull() }?.providerId == PlaceholderProvider
    val listState = key(placeholder, days.firstOrNull()?.date) {
        rememberLazyListState(initialFirstVisibleItemIndex = if (isCurrentWeek) nowIndex.coerceAtLeast(0) else 0)
    }
    LaunchedEffect(scrollToNowRequest) {
        if (scrollToNowRequest == 0 || !isCurrentWeek || nowIndex < 0) return@LaunchedEffect
        if (isTv) listState.scrollToItem(nowIndex) else listState.animateScrollToItem(nowIndex)
    }

    val nowKey = remember(items, today) {
        val from = items.indexOfFirst { it is AgendaItem.Now }.takeIf { it >= 0 }
            ?: items.indexOfFirst { it is AgendaItem.DayHeader && it.date == today }
        if (from < 0) null else items.drop(from).firstOrNull { it is AgendaItem.Release }?.key
    }
    val nowFocus = remember { FocusRequester() }
    var focusedKey by remember { mutableStateOf<String?>(null) }
    var agendaFocused by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    PlatformBackHandler(enabled = isTv && isCurrentWeek && agendaFocused && nowKey != null && focusedKey != nowKey) {
        scope.launch {
            val now = items.indexOfFirst { it is AgendaItem.Now }.takeIf { it >= 0 }
                ?: items.indexOfFirst { it is AgendaItem.DayHeader && it.date == today }
            listState.scrollToItem(now.coerceAtLeast(0))
            repeat(FocusAttempts) {
                withFrameNanos { }
                if (runCatching { nowFocus.requestFocus() }.getOrDefault(false)) return@launch
            }
        }
    }
    val shownDate by remember(items, listState) {
        derivedStateOf {
            items.take(listState.firstVisibleItemIndex + 1).filterIsInstance<AgendaItem.DayHeader>().lastOrNull()?.date
        }
    }

    Row(modifier = Modifier.fillMaxSize().onFocusChanged { agendaFocused = it.hasFocus }) {
    if (isTv) {
        DayColumn(
            days = days,
            selected = shownDate,
            today = today,
            onSelect = { date ->
                val index = items.indexOfFirst { it is AgendaItem.DayHeader && it.date == date }
                if (index >= 0) scope.launch { listState.scrollToItem(index) }
            },
        )
    }
    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().then(
                if (isTv) {
                    Modifier
                        .focusProperties { onExit = { if (requestedFocusDirection == FocusDirection.Right) cancelFocusChange() } }
                        .focusGroup()
                } else {
                    Modifier
                },
            ),
            contentPadding = PaddingValues(start = 8.dp, end = 16.dp, bottom = if (isTv) TvEndPadding else 96.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items.forEach { item ->
                when (item) {
                    is AgendaItem.DayHeader -> stickyHeader(key = item.key, contentType = "day") { AgendaDayHeader(item, today) }
                    is AgendaItem.EmptyDay -> item(key = item.key) {
                        Text(
                            text = stringResource(Res.string.calendar_empty_day),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = TimeAxisWidth + 4.dp, bottom = 8.dp),
                        )
                    }
                    is AgendaItem.Now -> item(key = item.key) { NowMarker() }
                    is AgendaItem.NoTime -> item(key = item.key) {
                        Text(
                            text = stringResource(Res.string.calendar_no_time),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = TimeAxisWidth + 4.dp, top = 4.dp),
                        )
                    }
                    is AgendaItem.Release -> item(key = item.key, contentType = "release") {
                        AgendaRow(
                            entry = item.entry,
                            showTime = item.showTime,
                            cards = cards,
                            focusRequester = if (item.key == nowKey) nowFocus else null,
                            modifier = Modifier.onFocusChanged {
                                if (it.hasFocus) focusedKey = item.key else if (focusedKey == item.key) focusedKey = null
                            },
                        )
                    }
                }
            }
        }
        AppVerticalScrollbar(listState, Modifier.align(Alignment.CenterEnd).fillMaxHeight())
    }
    }
}

@Composable
private fun DayColumn(
    days: List<CalendarDay>,
    selected: LocalDate?,
    today: LocalDate,
    onSelect: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    val focusManager = LocalFocusManager.current
    val requesters = remember(days.size) { List(days.size) { FocusRequester() } }
    val selectedIndex = days.indexOfFirst { it.date == selected }.coerceAtLeast(0)
    val colors = MaterialTheme.colorScheme
    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier
            .padding(start = 8.dp, top = 8.dp)
            .width(DayColumnWidth)
            .focusProperties { onEnter = { requesters.getOrNull(selectedIndex)?.requestFocus() } }
            .focusGroup()
            .verticalScroll(rememberScrollState()),
    ) {
        days.forEachIndexed { index, day ->
            val isSelected = index == selectedIndex
            Surface(
                onClick = { focusManager.moveFocus(FocusDirection.Right) },
                shape = MaterialTheme.shapes.large,
                color = if (isSelected) colors.secondaryContainer else colors.surface,
                contentColor = if (day.date == today) colors.primary else colors.onSurface,
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(requesters[index])
                    .onFocusChanged { if (it.isFocused && !isSelected) onSelect(day.date) },
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(vertical = 4.dp)) {
                    Text(text = dayShortName(day.date), style = MaterialTheme.typography.labelSmall)
                    Text(text = day.date.day.toString(), style = MaterialTheme.typography.titleMediumEmphasized)
                }
            }
        }
    }
}

@Composable
private fun AgendaDayHeader(header: AgendaItem.DayHeader, today: LocalDate) {
    val colors = MaterialTheme.colorScheme
    val isToday = header.date == today
    val relative = when (header.date) {
        today -> stringResource(Res.string.calendar_today)
        today.plus(1, DateTimeUnit.DAY) -> stringResource(Res.string.calendar_tomorrow)
        today.minus(1, DateTimeUnit.DAY) -> stringResource(Res.string.calendar_yesterday)
        else -> dayFullName(header.date)
    }
    val date = monthName(header.date, short = false)
    Surface(color = colors.surface, modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(start = 8.dp, top = 16.dp, bottom = 8.dp),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(if (isToday) colors.primary else colors.surfaceContainerHigh),
            ) {
                Text(
                    text = header.date.day.toString(),
                    style = MaterialTheme.typography.titleMediumEmphasized,
                    color = if (isToday) colors.onPrimary else colors.onSurface,
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = relative,
                    style = MaterialTheme.typography.titleMediumEmphasized,
                    color = if (isToday) colors.primary else colors.onSurface,
                )
                Text(text = date, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
            DayCounts(total = header.count, mine = header.mine)
        }
    }
}

@Composable
private fun NowMarker() {
    val primary = MaterialTheme.colorScheme.primary
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = stringResource(Res.string.calendar_now),
            style = MaterialTheme.typography.labelMedium,
            color = primary,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier.width(TimeAxisWidth),
        )
        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(primary))
        HorizontalDivider(thickness = 2.dp, color = primary)
    }
}

@Composable
private fun AgendaRow(
    entry: CalendarEntry,
    showTime: Boolean,
    cards: CardContext,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
) {
    val release = entry.release
    val item = release.item
    val art = item.withTitleArt()
    val followed = cards.isFollowed(entry)
    val aired = release.hasTime && release.airingAtEpochMillis <= cards.now
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.large
    val isTv = LocalIsTv.current
    val ownFocus = remember { FocusRequester() }
    val cardFocus = focusRequester ?: ownFocus
    Row(modifier = modifier) {
        Box(modifier = Modifier.width(TimeAxisWidth).padding(top = 14.dp), contentAlignment = Alignment.TopCenter) {
            if (showTime && release.hasTime) {
                Text(
                    text = formatTime(release.airingAtEpochMillis),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (aired) colors.onSurfaceVariant else colors.onSurface,
                    modifier = Modifier.shimmer(ShimmerTextShape),
                )
            }
        }
        Surface(
            onClick = { cards.onOpen(entry) },
            shape = shape,
            color = if (followed) colors.primaryContainer else colors.surfaceContainerLow,
            contentColor = if (followed) colors.onPrimaryContainer else colors.onSurface,
            modifier = Modifier.weight(1f).focusRequester(cardFocus).rememberTvFocus("calendar/${entry.key}").focusHighlight(shape, focusedScale = 1f),
        ) {
            Row(modifier = Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Cover(art, width = if (isTv) TvCoverWidth else 52.dp, shape = CoverShape)
                Column(
                    modifier = Modifier.padding(start = 12.dp).weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = art.title,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.shimmer(ShimmerTextShape),
                    )
                    val details = release.details()
                    if (details.isNotEmpty()) {
                        Text(
                            text = details,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (followed) colors.onPrimaryContainer else colors.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.shimmer(ShimmerTextShape),
                        )
                    }
                    Badges(entry, cards)
                }
                if (!isTv) ReminderButton(entry, cards, compact = false)
            }
        }
    }
}

@Composable
private fun Cover(art: MediaItem, width: Dp, shape: androidx.compose.ui.graphics.Shape) {
    val modifier = Modifier.width(width).aspectRatio(2f / 3f).clip(shape).shimmer(shape)
    if (art.posterUrl != null) {
        AppAsyncImage(model = art.posterUrl, contentDescription = art.title, contentScale = ContentScale.Crop, modifier = modifier, loadingShimmer = RectangleShape)
    } else {
        Box(modifier = modifier.background(MaterialTheme.colorScheme.secondaryContainer))
    }
}

@Composable
private fun ReminderButton(entry: CalendarEntry, cards: CardContext, compact: Boolean) {
    if (!cards.canRemind(entry)) return
    val active = cards.hasReminder(entry)
    val size = if (compact) 24.dp else 40.dp
    IconButton(
        onClick = { cards.onToggleReminder(entry) },
        modifier = Modifier.size(size),
        shapes = IconButtonDefaults.shapes(),
    ) {
        Icon(
            if (active) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsNone,
            contentDescription = stringResource(if (active) Res.string.calendar_reminder_remove else Res.string.calendar_reminder_set),
            tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(if (compact) 16.dp else 22.dp),
        )
    }
}

@Composable
private fun Badges(entry: CalendarEntry, cards: CardContext) {
    val release = entry.release
    val followed = cards.isFollowed(entry)
    val versions = versionLabels(release.item.badges).take(3)
    val provider = entry.providerName.takeIf { cards.showProvider }
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        TimingLabel(release, cards.now, followed)
        if (followed) {
            Icon(Icons.Rounded.Star, contentDescription = stringResource(Res.string.calendar_following), modifier = Modifier.size(14.dp))
        }
        versions.forEach { Pill(it) }
        if (provider != null) Pill(provider)
    }
}

@Composable
private fun DayCounts(total: Int, mine: Int) {
    val colors = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = if (total > 0) pluralStringResource(Res.plurals.calendar_day_episodes, total, total) else "–",
            style = MaterialTheme.typography.labelSmall,
            color = colors.onSurfaceVariant,
            modifier = Modifier.shimmer(ShimmerTextShape),
        )
        if (mine > 0) {
            Icon(Icons.Rounded.Star, contentDescription = null, tint = colors.primary, modifier = Modifier.size(12.dp))
            Text(text = pluralStringResource(Res.plurals.calendar_day_mine, mine, mine), style = MaterialTheme.typography.labelSmall, color = colors.primary, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun Pill(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSecondaryContainer,
        maxLines = 1,
        modifier = modifier
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.secondaryContainer)
            .padding(horizontal = 6.dp, vertical = 1.dp),
    )
}

@Composable
private fun ScheduledRelease.details(): String {
    val episodeText = episodeNumber?.let { episode ->
        totalEpisodes?.let { stringResource(Res.string.calendar_episode_of, episode, it) }
            ?: stringResource(Res.string.calendar_episode, episode)
    }
    return listOfNotNull(episodeText, note?.takeIf { it.isNotBlank() }).joinToString(" · ")
}

@Composable
private fun formatRemaining(millis: Long): String {
    val totalMinutes = ((millis + 59_999) / 60_000).coerceAtLeast(1)
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    return if (hours > 0) {
        stringResource(Res.string.calendar_hours_minutes, hours.toInt(), minutes.toInt())
    } else {
        stringResource(Res.string.calendar_minutes, minutes.toInt())
    }
}

private fun placeholderWeek(start: LocalDate, zone: TimeZone): CalendarWeek {
    val entries = (0 until DaysInWeek).flatMap { day ->
        (0 until 3).map { n ->
            CalendarEntry(
                providerId = PlaceholderProvider,
                providerName = "",
                release = ScheduledRelease(
                    item = MediaItem(
                        id = "placeholder-$day-$n",
                        sourceProviderId = "placeholder",
                        type = MediaType.ANIME,
                        title = "Titolo in caricamento",
                        posterUrl = null,
                        backdropUrl = null,
                        year = null,
                    ),
                    airingAtEpochMillis = start.plus(day, DateTimeUnit.DAY).startOfDayEpochMillis(zone) + (16L + n * 2) * 3_600_000L,
                    episodeNumber = 1,
                    totalEpisodes = 12,
                ),
            )
        }
    }
    return buildWeek(start, entries, zone)
}
