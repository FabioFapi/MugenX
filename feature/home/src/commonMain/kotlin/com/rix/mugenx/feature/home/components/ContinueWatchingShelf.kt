@file:OptIn(ExperimentalFoundationApi::class)

package com.rix.mugenx.feature.home.components

import androidx.compose.foundation.layout.Row
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.RectangleShape
import com.rix.mugenx.core.ui.modifier.rememberTvFocus
import com.rix.mugenx.core.ui.component.TvLongPressHint
import androidx.compose.ui.focus.focusRestorer
import com.rix.mugenx.core.ui.modifier.focusHighlight
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import com.rix.mugenx.core.ui.modifier.HorizontalShelf
import com.rix.mugenx.core.ui.modifier.mouseDragScroll
import com.rix.mugenx.core.ui.modifier.onSecondaryClick
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rix.mugenx.core.ui.image.AppAsyncImage
import com.rix.mugenx.core.data.ContinueWatchingEntry
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.ui.modifier.ShimmerTextShape
import com.rix.mugenx.core.ui.modifier.shimmer

/**
 * "Continue watching" row: one backdrop card per series and version (SUB, ITA...) with the
 * series title, the version and episode being watched, and its playback progress. The row
 * scrolls edge to edge; only its title is inset. A long press opens a dialog to open the
 * series details or remove the card from the row.
 */

@Composable
internal fun ContinueWatchingShelf(
    entries: List<ContinueWatchingEntry>,
    onItemClick: (ContinueWatchingEntry) -> Unit,
    onOpenDetails: (MediaItem) -> Unit,
    onRemove: (ContinueWatchingEntry) -> Unit,
    modifier: Modifier = Modifier,
) {
    var selected by remember { mutableStateOf<ContinueWatchingEntry?>(null) }
    var focused by remember { mutableStateOf(false) }
    Column(modifier = modifier.padding(vertical = 16.dp).onFocusChanged { focused = it.hasFocus }) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 16.dp),
        ) {
            Text(
                text = stringResource(Res.string.home_continue_watching),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.shimmer(ShimmerTextShape),
            )
            TvLongPressHint(modifier = Modifier.padding(start = 16.dp).alpha(if (focused) 1f else 0f))
        }
        val rowState = rememberLazyListState()
        HorizontalShelf(state = rowState, modifier = Modifier.padding(top = 12.dp)) {
            LazyRow(
                state = rowState,
                modifier = Modifier.focusRestorer().mouseDragScroll(rowState),
                contentPadding = PaddingValues(start = 16.dp, end = shelfEndPadding()),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(entries, key = { it.key }) { entry ->
                    ContinueWatchingCard(
                        entry = entry,
                        onClick = { onItemClick(entry) },
                        onLongClick = { selected = entry },
                        modifier = Modifier.animateItem(),
                    )
                }
            }
        }
    }
    selected?.let { entry ->
        ContinueWatchingDialog(
            entry = entry,
            onOpenDetails = entry.series?.let { series -> { selected = null; onOpenDetails(series) } },
            onRemove = {
                selected = null
                onRemove(entry)
            },
            onDismiss = { selected = null },
        )
    }
}

@Composable
private fun ContinueWatchingDialog(
    entry: ContinueWatchingEntry,
    onOpenDetails: (() -> Unit)?,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.History, contentDescription = null) },
        title = { Text(entry.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Text(
                listOfNotNull(entry.version, entry.label).joinToString(" · ").ifEmpty { null }
                    ?.let { stringResource(Res.string.home_continue_watching_remove_message_with, it) }
                    ?: stringResource(Res.string.home_continue_watching_remove_message),
            )
        },
        confirmButton = {
            TextButton(onClick = onRemove) {
                Icon(Icons.Rounded.VisibilityOff, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
                Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                Text(stringResource(Res.string.home_continue_watching_remove))
            }
        },
        dismissButton = {
            if (onOpenDetails != null) {
                TextButton(onClick = onOpenDetails) {
                    Icon(Icons.Rounded.Info, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
                    Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                    Text(stringResource(Res.string.common_info))
                }
            } else {
                TextButton(onClick = onDismiss) { Text(stringResource(Res.string.common_cancel)) }
            }
        },
    )
}

@Composable
private fun ContinueWatchingCard(
    entry: ContinueWatchingEntry,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val progress = if (entry.durationMs > 0) (entry.positionMs.toFloat() / entry.durationMs).coerceIn(0f, 1f) else 0f
    val haptics = LocalHapticFeedback.current
    Column(modifier = modifier.width(220.dp)) {
        Surface(
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier
                .rememberTvFocus("continue/${entry.key}")
                .focusHighlight(MaterialTheme.shapes.medium, focusedScale = 1.06f)
                .clip(MaterialTheme.shapes.medium)
                .onSecondaryClick(onLongClick)
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onLongClick()
                    },
                    onLongClickLabel = stringResource(Res.string.home_continue_watching_options),
                )
                .shimmer(MaterialTheme.shapes.medium),
        ) {
            Box(modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f)) {
                val imageUrl = entry.imageUrl
                if (imageUrl != null) {
                    AppAsyncImage(
                        model = imageUrl,
                        contentDescription = entry.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                        loadingShimmer = RectangleShape,
                    )
                } else {
                    Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.primaryContainer))
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(44.dp)
                        .background(Color.Black.copy(alpha = 0.5f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = stringResource(Res.string.home_resume),
                        tint = Color.White,
                    )
                }
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(3.dp),
                )
            }
        }
        Text(
            text = entry.title,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp).shimmer(ShimmerTextShape),
        )
        val minutesLeft = ((entry.durationMs - entry.positionMs) / 60_000L).toInt()
        val remaining = if (entry.durationMs > 0 && minutesLeft > 0) {
            stringResource(Res.string.home_minutes_left, minutesLeft)
        } else {
            null
        }
        val subtitle = listOfNotNull(entry.version, entry.label, remaining).joinToString(" · ")
        if (subtitle.isNotEmpty()) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp).shimmer(ShimmerTextShape),
            )
        }
    }
}
