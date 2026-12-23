@file:OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3ExpressiveApi::class)

package com.rix.mugenx.feature.player.components

import androidx.compose.runtime.collectAsState
import com.rix.mugenx.core.common.formatDecimal
import com.rix.mugenx.core.common.formatSignedDecimal
import com.rix.mugenx.core.common.hostOf
import com.rix.mugenx.core.player.AppPlayer
import com.rix.mugenx.core.player.TrackOption
import com.rix.mugenx.core.ui.platform.PickedFile
import com.rix.mugenx.core.ui.platform.rememberOpenFileLauncher

import com.rix.mugenx.core.common.currentTimeMillis

import com.rix.mugenx.core.player.SleepTimer
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.rix.mugenx.core.player.PlaybackSession
import com.rix.mugenx.core.providerapi.SubtitleTrack
import com.rix.mugenx.core.resources.*
import kotlin.math.roundToInt

/**
 * Material 3 Expressive contents of the player side panels: playback speed (toggle button
 * presets, a stepper with shape-morphing buttons and a slider),
 * sources and video quality (adaptive or a fixed resolution), subtitle and audio tracks with
 * subtitle delay and loading subtitles from a file, and the episode queue, grouped by season
 * under a header when it spans more than one. Track lists follow
 * the player through a listener, so they update as soon as a source reports its tracks.
 */

private val SpeedPresets = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)
internal const val MIN_SPEED = 0.25f
internal const val MAX_SPEED = 3f
private const val SPEED_STEP = 0.05f


internal fun formatSpeed(speed: Float): String {
    val rounded = (speed * 100).roundToInt() / 100f
    return if (rounded % 1f == 0f) rounded.toInt().toString() else rounded.toString().trimEnd('0')
}

@Composable
internal fun ColumnScope.SpeedPanelContent(
    player: AppPlayer,
    sleepTimer: SleepTimer? = null,
    onSleepMinutes: (Int) -> Unit = {},
    onSleepEndOfEpisode: () -> Unit = {},
    onCancelSleep: () -> Unit = {},
    hasNextEpisode: Boolean = false,
) {
    val speed by player.speed.collectAsState()
    fun apply(value: Float) {
        val target = ((value / SPEED_STEP).roundToInt() * SPEED_STEP).coerceIn(MIN_SPEED, MAX_SPEED)
        player.setSpeed(target)
    }

    Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState())) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            FilledTonalIconButton(
                onClick = { apply(speed - SPEED_STEP) },
                shapes = IconButtonDefaults.shapes(),
                modifier = Modifier.size(IconButtonDefaults.mediumContainerSize()),
            ) {
                Icon(Icons.Filled.Remove, contentDescription = stringResource(Res.string.player_speed_less))
            }
            Text(
                text = stringResource(Res.string.player_speed_value, formatSpeed(speed)),
                style = MaterialTheme.typography.displaySmallEmphasized,
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                textAlign = TextAlign.Center,
            )
            FilledTonalIconButton(
                onClick = { apply(speed + SPEED_STEP) },
                shapes = IconButtonDefaults.shapes(),
                modifier = Modifier.size(IconButtonDefaults.mediumContainerSize()),
            ) {
                Icon(Icons.Filled.Add, contentDescription = stringResource(Res.string.player_speed_more))
            }
        }
        Slider(
            value = speed,
            onValueChange = ::apply,
            valueRange = MIN_SPEED..MAX_SPEED,
            modifier = Modifier.padding(vertical = 8.dp),
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            SpeedPresets.forEach { preset ->
                ToggleButton(
                    checked = speed == preset,
                    onCheckedChange = { apply(preset) },
                ) {
                    Text(stringResource(Res.string.player_speed_value, formatSpeed(preset)))
                }
            }
        }
        Spacer(Modifier.height(20.dp))
        SleepTimerSection(
            timer = sleepTimer,
            hasNextEpisode = hasNextEpisode,
            onMinutes = onSleepMinutes,
            onEndOfEpisode = onSleepEndOfEpisode,
            onCancel = onCancelSleep,
        )
    }
}

@Composable
internal fun ColumnScope.SourcesPanelContent(
    player: AppPlayer,
    session: PlaybackSession?,
    onSelectSource: (Int) -> Unit,
) {
    val tracks by player.tracks.collectAsState()
    val sources = session?.sources.orEmpty()
    val qualities = tracks.video.sortedByDescending { it.height }
    val auto = tracks.videoAuto

    Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState())) {
        if (qualities.size > 1) {
            PanelSectionTitle(stringResource(Res.string.player_quality))
            PanelOptionGroup {
                PanelOption(
                    text = stringResource(Res.string.player_quality_auto),
                    selected = auto,
                    shape = panelItemShape(0, qualities.size + 1),
                    onClick = { player.selectVideoTrack(null) },
                )
                qualities.forEachIndexed { position, format ->
                    PanelOption(
                        shape = panelItemShape(position + 1, qualities.size + 1),
                        text = if (format.height > 0) {
                            stringResource(Res.string.player_quality_height, format.height)
                        } else {
                            format.label ?: stringResource(Res.string.player_quality)
                        },
                        supporting = format.bitrate.takeIf { it > 0 }?.let { "${formatDecimal(it / 1_000_000.0, 1)} Mbps" },
                        selected = !auto && format.selected,
                        onClick = { player.selectVideoTrack(format.id) },
                    )
                }
            }
        }
        if (sources.isNotEmpty()) {
            PanelSectionTitle(stringResource(Res.string.player_source))
            PanelOptionGroup {
                sources.forEachIndexed { index, source ->
                    PanelOption(
                        shape = panelItemShape(index, sources.size),
                        text = source.label ?: stringResource(Res.string.player_source_n, index + 1),
                        supporting = hostOf(source.uri),
                        selected = index == session?.sourceIndex,
                        onClick = { onSelectSource(index) },
                    )
                }
            }
        }
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
internal fun ColumnScope.TracksPanelContent(
    player: AppPlayer,
    session: PlaybackSession?,
    onAddSubtitle: (SubtitleTrack) -> Unit,
    onShiftSubtitles: (Long) -> Unit,
    onResetSubtitleOffset: () -> Unit,
) {
    val tracks by player.tracks.collectAsState()
    val fileLabel = stringResource(Res.string.player_file)
    val picker = rememberOpenFileLauncher(
        mimeTypes = listOf("application/x-subrip", "text/vtt", "text/*", "application/octet-stream"),
        extensions = listOf("srt", "vtt", "ass", "ssa", "ttml", "dfxp", "xml"),
    ) { file ->
        if (file != null) onAddSubtitle(subtitleTrackFor(file, fileLabel))
    }
    val textGroups = tracks.text
    val audioGroups = tracks.audio
    val textDisabled = tracks.textDisabled
    val offsetMs = session?.subtitleOffsetMs ?: 0L

    Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState())) {
        PanelSectionTitle(stringResource(Res.string.player_subtitles))
        PanelOptionGroup {
            PanelOption(
                shape = panelItemShape(0, textGroups.size + 1),
                text = stringResource(Res.string.player_none),
                selected = textDisabled || textGroups.none { it.selected },
                onClick = { player.selectTextTrack(null) },
            )
            textGroups.forEachIndexed { index, group ->
                PanelOption(
                    shape = panelItemShape(index + 1, textGroups.size + 1),
                    text = trackLabel(group, stringResource(Res.string.player_subtitles_n, index + 1)),
                    selected = group.selected && !textDisabled,
                    onClick = { player.selectTextTrack(group.id) },
                )
            }
        }
        OutlinedButton(
            onClick = picker,
            shapes = ButtonDefaults.shapes(),
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        ) {
            Text(stringResource(Res.string.player_load_from_file))
        }

        PanelSectionTitle(stringResource(Res.string.player_subtitle_delay))
        Text(
            text = stringResource(Res.string.player_sync, formatSignedDecimal(offsetMs / 1000.0, 1)),
            style = MaterialTheme.typography.titleLargeEmphasized,
            modifier = Modifier.padding(start = 8.dp, bottom = 8.dp),
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(-1_000L, -100L, 100L, 1_000L).forEach { delta ->
                FilledTonalButton(onClick = { onShiftSubtitles(delta) }, shapes = ButtonDefaults.shapes()) {
                    Text("${formatSignedDecimal(delta / 1000.0, 1)} s")
                }
            }
            TextButton(onClick = onResetSubtitleOffset, shapes = ButtonDefaults.shapes()) {
                Text(stringResource(Res.string.player_sync_reset))
            }
        }
        Text(
            text = stringResource(Res.string.player_sync_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 8.dp, top = 4.dp),
        )

        if (audioGroups.size > 1) {
            PanelSectionTitle(stringResource(Res.string.player_audio))
            PanelOptionGroup {
                audioGroups.forEachIndexed { index, group ->
                    PanelOption(
                        shape = panelItemShape(index, audioGroups.size),
                        text = trackLabel(group, stringResource(Res.string.player_audio_n, index + 1)),
                        selected = group.selected,
                        onClick = { player.selectAudioTrack(group.id) },
                    )
                }
            }
        }
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
internal fun ColumnScope.EpisodesPanelContent(session: PlaybackSession?, onPlayEpisode: (Int) -> Unit) {
    val queue = session?.queue.orEmpty()
    val current = session?.queueIndex ?: -1
    val seasons = session?.queueSeasons.orEmpty().takeIf { it.size == queue.size }
    val groups = remember(queue, seasons) {
        if (seasons == null) {
            listOf(Triple<String?, Int, Int>(null, 0, queue.size))
        } else {
            buildList {
                var start = 0
                for (i in 1..queue.size) {
                    if (i == queue.size || seasons[i] != seasons[start]) {
                        add(Triple<String?, Int, Int>(seasons[start], start, i - start))
                        start = i
                    }
                }
            }
        }
    }
    val initialItem = remember(groups, current) {
        if (current < 0) 0 else {
            val headers = groups.count { (label, start, _) -> label != null && start <= current }
            current + headers - (if (headers > 0) 1 else 0)
        }
    }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = initialItem)
    LazyColumn(
        state = listState,
        verticalArrangement = Arrangement.spacedBy(PanelItemGap),
        modifier = Modifier.weight(1f),
    ) {
        groups.forEach { (label, start, size) ->
            if (label != null) {
                item(key = "season-$start") { PanelSectionTitle(label) }
            }
            items(size, key = { queue[start + it].id }) { offset ->
                val index = start + offset
                PanelOption(
                    shape = panelItemShape(offset, size),
                    text = session?.queueTitles?.getOrNull(index) ?: queue[index].title,
                    selected = index == current,
                    onClick = { onPlayEpisode(index) },
                )
            }
        }
        item { Spacer(Modifier.height(20.dp)) }
    }
}

internal fun trackLabel(track: TrackOption, fallback: String): String =
    listOfNotNull(track.label, track.language?.uppercase()).distinct().joinToString(" · ").ifBlank { fallback }

private fun subtitleTrackFor(file: PickedFile, fallbackLabel: String): SubtitleTrack {
    val name = file.name
    val mime = when (name.substringAfterLast('.', "").lowercase()) {
        "vtt" -> "text/vtt"
        "ass", "ssa" -> "text/x-ssa"
        "ttml", "xml", "dfxp" -> "application/ttml+xml"
        else -> "application/x-subrip"
    }
    return SubtitleTrack(uri = file.location, mimeType = mime, label = name.ifBlank { fallbackLabel })
}

private val SleepMinutes = listOf(15, 30, 45, 60)

@Composable
private fun SleepTimerSection(
    timer: SleepTimer?,
    hasNextEpisode: Boolean,
    onMinutes: (Int) -> Unit,
    onEndOfEpisode: () -> Unit,
    onCancel: () -> Unit,
) {
    PanelSectionTitle(stringResource(Res.string.player_sleep_timer))
    val remaining = timer?.endsAtEpochMillis?.let { end ->
        val minutes = ((end - currentTimeMillis()) / 60_000L).coerceAtLeast(0) + 1
        stringResource(Res.string.player_sleep_remaining, minutes.toInt())
    }
    val options = buildList {
        add(Triple(stringResource(Res.string.player_sleep_off), timer == null, onCancel))
        SleepMinutes.forEach { minutes ->
            add(Triple(stringResource(Res.string.player_sleep_minutes, minutes), false) { onMinutes(minutes) })
        }
        if (hasNextEpisode) add(Triple(stringResource(Res.string.player_sleep_end_of_episode), timer?.endOfEpisode == true, onEndOfEpisode))
    }
    PanelOptionGroup {
        options.forEachIndexed { index, (label, selected, onClick) ->
            PanelOption(
                text = label,
                selected = selected,
                onClick = onClick,
                shape = panelItemShape(index, options.size),
                supporting = remaining.takeIf { index == 0 && timer?.endsAtEpochMillis != null },
            )
        }
    }
}
