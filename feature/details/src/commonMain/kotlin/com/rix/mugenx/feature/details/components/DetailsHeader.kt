package com.rix.mugenx.feature.details.components

import androidx.compose.ui.focus.FocusRequester
import androidx.compose.foundation.layout.widthIn
import com.rix.mugenx.core.ui.modifier.focusHighlight
import com.rix.mugenx.core.ui.modifier.initialTvFocus
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.geometry.Offset
import androidx.compose.runtime.remember
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.rix.mugenx.core.data.metadata.TitleExtras
import androidx.compose.material.icons.rounded.Movie
import com.rix.mugenx.core.model.MediaDetails
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.player.DownloadInfo
import com.rix.mugenx.core.player.DownloadState
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.ui.modifier.ShimmerTextShape
import com.rix.mugenx.core.ui.modifier.shimmer
import com.rix.mugenx.core.ui.component.displayScore

/**
 * Title block of the details screen: title, metadata badges and the main actions (play,
 * download). Reports where the title text ends inside the block, so the screen knows when it
 * slides under the top bar.
 */

@Composable
internal fun DetailsHeader(
    item: MediaItem,
    details: MediaDetails?,
    playEnabled: Boolean,
    showDownload: Boolean,
    onPlay: () -> Unit,
    onDownload: () -> Unit,
    download: DownloadInfo?,
    onTitleEnd: (bottomInBlock: Float) -> Unit,
    modifier: Modifier = Modifier,
    playLabel: String? = null,
    extras: TitleExtras? = null,
    onTrailer: (String) -> Unit = {},
) {
    val block = remember { arrayOfNulls<LayoutCoordinates>(1) }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .onPlaced { block[0] = it }
            .padding(top = 16.dp),
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.headlineLargeEmphasized,
                modifier = Modifier
                    .onGloballyPositioned { title ->
                        block[0]?.takeIf { it.isAttached }?.let { parent ->
                            onTitleEnd(parent.localPositionOf(title, Offset.Zero).y + title.size.height)
                        }
                    }
                    .shimmer(ShimmerTextShape),
            )
            DetailsMetaBadges(
                year = item.year,
                type = item.type,
                status = details?.status,
                score = item.displayScore(fallback = details?.score ?: item.score),
                nextEpisodeAtEpochMillis = details?.nextEpisodeAtEpochMillis,
                runtimeMinutes = extras?.runtimeMinutes,
                ageRating = extras?.ageRating,
                modifier = Modifier.padding(top = 12.dp),
            )
            DetailsActions(
                playEnabled = playEnabled,
                showDownload = showDownload,
                onPlay = onPlay,
                onDownload = onDownload,
                download = download,
                playLabel = playLabel,
                trailerUrl = extras?.trailerUrl,
                onTrailer = onTrailer,
                modifier = Modifier.padding(top = 20.dp, bottom = 8.dp),
            )
        }
    }
}

@Composable
internal fun DetailsActions(
    playEnabled: Boolean,
    showDownload: Boolean,
    onPlay: () -> Unit,
    onDownload: () -> Unit,
    download: DownloadInfo?,
    modifier: Modifier = Modifier,
    playLabel: String? = null,
    trailerUrl: String? = null,
    onTrailer: (String) -> Unit = {},
    fillWidth: Boolean = true,
    playFocus: FocusRequester? = null,
) {
    val height = ButtonDefaults.MediumContainerHeight
    val iconSize = ButtonDefaults.iconSizeFor(height)
    Row(
        horizontalArrangement = Arrangement.spacedBy(if (fillWidth) 8.dp else 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = if (fillWidth) modifier.widthIn(max = 560.dp).fillMaxWidth() else modifier,
    ) {
        Button(
            onClick = onPlay,
            enabled = playEnabled,
            shapes = ButtonDefaults.shapesFor(height),
            contentPadding = ButtonDefaults.contentPaddingFor(height),
            modifier = (if (fillWidth) Modifier.weight(1f) else Modifier)
                .heightIn(min = height)
                .initialTvFocus(ready = playEnabled, requester = playFocus)
                .focusHighlight(CircleShape, focusedScale = 1.03f)
                .shimmer(CircleShape),
        ) {
            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(iconSize))
            Spacer(Modifier.width(ButtonDefaults.iconSpacingFor(height)))
            Text(
                playLabel ?: stringResource(Res.string.common_play),
                style = ButtonDefaults.textStyleFor(height),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (showDownload) {
            FilledTonalButton(
                onClick = onDownload,
                enabled = download == null || download.state == DownloadState.FAILED,
                shapes = ButtonDefaults.shapesFor(height),
                contentPadding = ButtonDefaults.contentPaddingFor(height),
                modifier = Modifier.heightIn(min = height).focusHighlight(CircleShape, focusedScale = 1.06f).shimmer(CircleShape),
            ) {
                val icon = if (download?.state == DownloadState.COMPLETED) Icons.Rounded.DownloadDone else Icons.Rounded.Download
                Icon(icon, contentDescription = null, modifier = Modifier.size(iconSize))
                Spacer(Modifier.width(ButtonDefaults.iconSpacingFor(height)))
                Text(downloadLabel(download), style = ButtonDefaults.textStyleFor(height))
            }
        }
        if (trailerUrl != null) {
            FilledTonalButton(
                onClick = { onTrailer(trailerUrl) },
                shapes = ButtonDefaults.shapesFor(height),
                contentPadding = ButtonDefaults.contentPaddingFor(height),
                modifier = Modifier.heightIn(min = height).focusHighlight(CircleShape, focusedScale = 1.06f),
            ) {
                Icon(Icons.Rounded.Movie, contentDescription = null, modifier = Modifier.size(iconSize))
                Spacer(Modifier.width(ButtonDefaults.iconSpacingFor(height)))
                Text(stringResource(Res.string.details_trailer), style = ButtonDefaults.textStyleFor(height), maxLines = 1)
            }
        }
    }
}

@Composable
internal fun downloadLabel(download: DownloadInfo?): String = when (download?.state) {
    null, DownloadState.FAILED -> stringResource(Res.string.common_download)
    DownloadState.COMPLETED -> stringResource(Res.string.details_downloaded)
    DownloadState.QUEUED -> stringResource(Res.string.downloads_state_queued)
    DownloadState.DOWNLOADING, DownloadState.PAUSED -> "${download.percent}%"
}
