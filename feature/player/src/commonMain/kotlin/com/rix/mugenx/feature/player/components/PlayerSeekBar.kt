@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.rix.mugenx.feature.player.components

import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.rix.mugenx.core.player.AppPlayer
import com.rix.mugenx.core.data.aniskip.SkipInterval
import com.rix.mugenx.feature.player.formatTime
import kotlinx.coroutines.delay
import kotlin.math.abs

/**
 * Seek bar of the full-screen player, built on the Material 3 Expressive slider: the elapsed
 * time, the thick slider track with its thumb gap, the buffered range and the opening/ending
 * segments known from AniSkip drawn behind the translucent inactive part of the track, and the
 * total duration in a tappable pill that switches to the remaining time. The position is sampled
 * from the player on a short tick and the seek is applied when the drag ends.
 */

private const val PENDING_SEEK_TIMEOUT_MS = 2_000L
private const val PENDING_SEEK_TOLERANCE_MS = 1_500L

internal data class PlaybackProgress(val positionMs: Long, val bufferedMs: Long, val durationMs: Long)

private fun AppPlayer.progress() = PlaybackProgress(
    positionMs = currentPosition.coerceAtLeast(0L),
    bufferedMs = bufferedPosition.coerceAtLeast(0L),
    durationMs = duration.takeIf { it > 0 } ?: 0L,
)

@Composable
internal fun rememberPlaybackProgress(player: AppPlayer, tickMs: Long = 500L): PlaybackProgress {
    var progress by remember(player) { mutableStateOf(player.progress()) }
    LaunchedEffect(player, tickMs) {
        while (true) {
            progress = player.progress()
            delay(tickMs)
        }
    }
    return progress
}

@Composable
internal fun PlayerSeekBar(
    player: AppPlayer,
    skipIntervals: List<SkipInterval>,
    onInteraction: () -> Unit,
    modifier: Modifier = Modifier,
    downFocus: FocusRequester? = null,
) {
    val progress = rememberPlaybackProgress(player)
    var dragging by remember { mutableStateOf<Float?>(null) }
    var pendingSeek by remember { mutableStateOf<Long?>(null) }
    var showRemaining by rememberSaveable { mutableStateOf(false) }
    val duration = progress.durationMs
    LaunchedEffect(pendingSeek) {
        if (pendingSeek != null) {
            delay(PENDING_SEEK_TIMEOUT_MS)
            pendingSeek = null
        }
    }
    pendingSeek?.let { target ->
        if (abs(progress.positionMs - target) < PENDING_SEEK_TOLERANCE_MS) SideEffect { pendingSeek = null }
    }
    val settledPosition = pendingSeek ?: progress.positionMs
    val fraction = dragging ?: if (duration > 0) settledPosition.toFloat() / duration else 0f
    val shownPosition = dragging?.let { (it * duration).toLong() } ?: settledPosition
    val bufferedFraction = if (duration > 0) progress.bufferedMs.toFloat() / duration else 0f
    val colors = MaterialTheme.colorScheme
    val sliderColors = SliderDefaults.colors(
        thumbColor = colors.primary,
        activeTrackColor = colors.primary,
        inactiveTrackColor = colors.secondaryContainer.copy(alpha = 0.45f),
    )
    val sliderState = remember { SliderState() }
    val sliderValue = fraction.coerceIn(0f, 1f)
    SideEffect { if (sliderState.value != sliderValue) sliderState.value = sliderValue }
    val segmentColor = colors.tertiary
    val bufferedColor = colors.onSurface.copy(alpha = 0.35f)

    Row(verticalAlignment = Alignment.CenterVertically, modifier = modifier.fillMaxWidth()) {
        Text(
            text = formatTime(shownPosition),
            style = MaterialTheme.typography.labelLargeEmphasized,
            color = colors.onSurface,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(min = 52.dp),
        )
        Slider(
            state = sliderState,
            onValueChange = {
                sliderState.value = it
                dragging = it
                onInteraction()
            },
            onValueChangeFinished = {
                dragging?.let {
                    val target = (it * duration).toLong()
                    pendingSeek = target
                    player.seekTo(target)
                }
                dragging = null
            },
            enabled = duration > 0,
            colors = sliderColors,
            track = { state ->
                SliderDefaults.Track(
                    sliderState = state,
                    colors = sliderColors,
                    modifier = Modifier.drawBehind {
                        drawTrackPart(0f, bufferedFraction, bufferedColor)
                        if (duration > 0) {
                            skipIntervals.forEach { interval ->
                                drawTrackPart(
                                    interval.startMs.toFloat() / duration,
                                    interval.endMs.toFloat() / duration,
                                    segmentColor,
                                )
                            }
                        }
                    },
                )
            },
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 8.dp)
                .then(if (downFocus != null) Modifier.focusProperties { down = downFocus } else Modifier),
        )
        Surface(
            onClick = {
                showRemaining = !showRemaining
                onInteraction()
            },
            shape = CircleShape,
            color = colors.surfaceContainerHigh.copy(alpha = 0.7f),
            contentColor = colors.onSurface,
        ) {
            Text(
                text = if (showRemaining) "-" + formatTime(duration - shownPosition) else formatTime(duration),
                style = MaterialTheme.typography.labelLargeEmphasized,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(min = 52.dp).padding(horizontal = 10.dp, vertical = 6.dp),
            )
        }
    }
}

private fun DrawScope.drawTrackPart(from: Float, to: Float, color: Color) {
    val start = from.coerceIn(0f, 1f) * size.width
    val end = to.coerceIn(0f, 1f) * size.width
    if (end <= start) return
    val radius = size.height / 2
    drawRoundRect(
        color = color,
        topLeft = Offset(start, 0f),
        size = Size(end - start, size.height),
        cornerRadius = CornerRadius(radius, radius),
    )
}
