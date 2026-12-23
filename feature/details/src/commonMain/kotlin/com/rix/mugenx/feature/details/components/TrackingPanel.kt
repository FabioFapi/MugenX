package com.rix.mugenx.feature.details.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.rix.mugenx.core.common.formatDecimal
import com.rix.mugenx.core.data.anilist.AniListEntry
import com.rix.mugenx.core.data.anilist.AniListMedia
import com.rix.mugenx.core.data.anilist.AniListStatus
import com.rix.mugenx.core.data.myanimelist.MyAnimeListEntry
import com.rix.mugenx.core.data.myanimelist.MyAnimeListMedia
import com.rix.mugenx.core.data.myanimelist.MyAnimeListStatus
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.ui.text.asString
import com.rix.mugenx.core.ui.theme.MugenXTheme
import com.rix.mugenx.feature.details.AniListPanelState
import com.rix.mugenx.feature.details.MyAnimeListPanelState
import com.rix.mugenx.feature.details.TrackerPanelState
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

/**
 * "Your lists" card of a title: its entry on each linked tracker (AniList, MyAnimeList) — list
 * status, watched episodes and score — editable in place. With both accounts linked, a segmented
 * button switches between them; each service keeps its own entry, statuses and score scale
 * (AniList half points, MyAnimeList whole points).
 */

private enum class Tracker(val label: String) { ANILIST("AniList"), MYANIMELIST("MyAnimeList") }

@Composable
internal fun TrackingPanel(
    aniList: AniListPanelState,
    myAnimeList: MyAnimeListPanelState,
    onSaveAniList: (status: AniListStatus?, progress: Int?, score: Double?) -> Unit,
    onRemoveFromAniList: () -> Unit,
    onSaveMyAnimeList: (status: MyAnimeListStatus?, progress: Int?, score: Int?) -> Unit,
    onRemoveFromMyAnimeList: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val available = listOfNotNull(
        Tracker.ANILIST.takeIf { aniList != TrackerPanelState.Hidden },
        Tracker.MYANIMELIST.takeIf { myAnimeList != TrackerPanelState.Hidden },
    )
    if (available.isEmpty()) return
    var selected by rememberSaveable { mutableStateOf(Tracker.ANILIST) }
    val current = selected.takeIf { it in available } ?: available.first()

    Card(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(Res.string.details_tracking_title), style = MaterialTheme.typography.titleMedium)
            if (available.size > 1) {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    available.forEachIndexed { index, tracker ->
                        SegmentedButton(
                            selected = current == tracker,
                            onClick = { selected = tracker },
                            shape = SegmentedButtonDefaults.itemShape(index, available.size),
                        ) { Text(tracker.label, maxLines = 1) }
                    }
                }
            } else {
                Text(current.label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            when (current) {
                Tracker.ANILIST -> TrackerContent(aniList) { ready ->
                    AniListEditor(ready.media, saving = ready.saving, onSave = onSaveAniList, onRemove = onRemoveFromAniList)
                }
                Tracker.MYANIMELIST -> TrackerContent(myAnimeList) { ready ->
                    MyAnimeListEditor(ready.media, saving = ready.saving, onSave = onSaveMyAnimeList, onRemove = onRemoveFromMyAnimeList)
                }
            }
        }
    }
}

@Composable
private fun <M> TrackerContent(state: TrackerPanelState<M>, ready: @Composable (TrackerPanelState.Ready<M>) -> Unit) {
    when (state) {
        TrackerPanelState.Loading -> LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        is TrackerPanelState.Error -> Text(state.message.asString(), color = MaterialTheme.colorScheme.error)
        is TrackerPanelState.Ready -> ready(state)
        TrackerPanelState.Hidden -> Unit
    }
}

@Composable
private fun AniListEditor(
    media: AniListMedia,
    saving: Boolean,
    onSave: (AniListStatus?, Int?, Double?) -> Unit,
    onRemove: () -> Unit,
) {
    val entry = media.entry
    TrackerEditor(
        statuses = AniListStatus.entries,
        statusLabel = { it.labelRes },
        selected = entry?.status,
        inList = entry != null,
        progress = entry?.progress ?: 0,
        total = media.episodes,
        score = entry?.score ?: 0.0,
        scoreStep = 0.5,
        saving = saving,
        removeLabel = stringResource(Res.string.anilist_remove_from_list),
        onStatus = { onSave(it, null, null) },
        onProgress = { onSave(null, it, null) },
        onScore = { onSave(null, null, it) },
        onRemove = onRemove,
    )
}

@Composable
private fun MyAnimeListEditor(
    media: MyAnimeListMedia,
    saving: Boolean,
    onSave: (MyAnimeListStatus?, Int?, Int?) -> Unit,
    onRemove: () -> Unit,
) {
    val entry = media.entry
    TrackerEditor(
        statuses = MyAnimeListStatus.entries,
        statusLabel = { it.labelRes },
        selected = entry?.status,
        inList = entry != null,
        progress = entry?.progress ?: 0,
        total = media.episodes,
        score = entry?.score?.toDouble() ?: 0.0,
        scoreStep = 1.0,
        saving = saving,
        removeLabel = stringResource(Res.string.mal_remove_from_list),
        onStatus = { onSave(it, null, null) },
        onProgress = { onSave(null, it, null) },
        onScore = { onSave(null, null, it.roundToInt()) },
        onRemove = onRemove,
    )
}

@Composable
private fun <S> TrackerEditor(
    statuses: List<S>,
    statusLabel: (S) -> StringResource,
    selected: S?,
    inList: Boolean,
    progress: Int,
    total: Int?,
    score: Double,
    scoreStep: Double,
    saving: Boolean,
    removeLabel: String,
    onStatus: (S) -> Unit,
    onProgress: (Int) -> Unit,
    onScore: (Double) -> Unit,
    onRemove: () -> Unit,
) {
    val enabled = !saving
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.horizontalScroll(rememberScrollState()),
    ) {
        statuses.forEach { status ->
            FilterChip(
                selected = selected == status,
                onClick = { onStatus(status) },
                label = { Text(stringResource(statusLabel(status))) },
                enabled = enabled,
            )
        }
    }

    if (!inList) {
        Text(stringResource(Res.string.anilist_not_in_list), style = MaterialTheme.typography.bodySmall)
        return
    }

    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = if (total != null) {
                stringResource(Res.string.anilist_episodes_watched_of, progress, total)
            } else {
                stringResource(Res.string.anilist_episodes_watched, progress)
            },
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = { onProgress((progress - 1).coerceAtLeast(0)) }, enabled = enabled && progress > 0) {
            Icon(Icons.Filled.Remove, contentDescription = stringResource(Res.string.anilist_episode_less))
        }
        IconButton(onClick = { onProgress(progress + 1) }, enabled = enabled && (total == null || progress < total)) {
            Icon(Icons.Filled.Add, contentDescription = stringResource(Res.string.anilist_episode_more))
        }
    }

    val steps = (10 / scoreStep).roundToInt() - 1
    val slider = remember(score, steps) { SliderState(value = score.toFloat(), steps = steps, trackRange = 0f..10f) }
    val decimals = if (scoreStep < 1.0) 1 else 0
    Text(
        if (slider.value > 0f) stringResource(Res.string.anilist_score, formatDecimal(slider.value.toDouble(), decimals))
        else stringResource(Res.string.anilist_score_none),
    )
    Slider(
        state = slider,
        onValueChange = { slider.value = ((it / scoreStep).roundToInt() * scoreStep).toFloat() },
        onValueChangeFinished = { onScore(slider.value.toDouble()) },
        enabled = enabled,
    )
    TextButton(onClick = onRemove, enabled = enabled) { Text(removeLabel) }
}

@Preview(showBackground = true)
@Composable
private fun TrackingPanelPreview() {
    MugenXTheme {
        TrackingPanel(
            aniList = TrackerPanelState.Ready(
                AniListMedia(1, "Frieren", null, 28, AniListEntry(1, AniListStatus.CURRENT, 12, 9.5)),
            ),
            myAnimeList = TrackerPanelState.Ready(
                MyAnimeListMedia(52991, "Sousou no Frieren", null, 28, MyAnimeListEntry(MyAnimeListStatus.WATCHING, 12, 10)),
            ),
            onSaveAniList = { _, _, _ -> },
            onRemoveFromAniList = {},
            onSaveMyAnimeList = { _, _, _ -> },
            onRemoveFromMyAnimeList = {},
            modifier = Modifier.padding(16.dp),
        )
    }
}
