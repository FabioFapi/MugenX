package com.rix.mugenx.feature.details.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.rix.mugenx.core.data.metadata.TitleExtras
import com.rix.mugenx.core.model.MediaDetails
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.player.DownloadInfo
import com.rix.mugenx.core.player.DownloadState
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.ui.component.displayScore
import com.rix.mugenx.core.ui.image.AppAsyncImage
import com.rix.mugenx.core.ui.modifier.ShimmerTextShape
import com.rix.mugenx.core.ui.modifier.focusHighlight
import com.rix.mugenx.core.ui.modifier.shimmer
import com.rix.mugenx.core.ui.platform.blurSupported
import org.jetbrains.compose.resources.stringResource

/**
 * Title block of the desktop details, written over the lower left of the banner: the title's
 * logo (when TMDB has one), the title, its badges and, at the right end, the actions with the
 * big rounded Play button. It is a whole list item of [height] with its content at the bottom,
 * so the banner behind it can be as tall as the window needs. Like DetailsHeader, it reports
 * where the title text ends inside the item, to know when the title slides under the top bar.
 */

private val LogoHeight = 88.dp
private val LogoMaxWidth = 360.dp
private val PlayButtonSize = 96.dp
private val SideButtonSize = 52.dp

@Composable
internal fun DesktopTitleBlock(
    item: MediaItem,
    details: MediaDetails?,
    playEnabled: Boolean,
    showDownload: Boolean,
    onPlay: () -> Unit,
    onDownload: () -> Unit,
    download: DownloadInfo?,
    onTitleEnd: (bottomInItem: Float) -> Unit,
    height: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier,
    playLabel: String? = null,
    extras: TitleExtras? = null,
    onTrailer: (String) -> Unit = {},
) {
    val block = remember { arrayOfNulls<LayoutCoordinates>(1) }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .onPlaced { block[0] = it },
    ) {
        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                extras?.logoUrl?.let { TitleLogo(it) }
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.headlineLargeEmphasized,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .padding(top = if (extras?.logoUrl != null) 8.dp else 0.dp)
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
            }
            DesktopActions(
                playEnabled = playEnabled,
                showDownload = showDownload,
                onPlay = onPlay,
                onDownload = onDownload,
                download = download,
                playLabel = playLabel,
                trailerUrl = extras?.trailerUrl,
                onTrailer = onTrailer,
            )
        }
    }
}

@Composable
internal fun TitleLogo(
    url: String,
    modifier: Modifier = Modifier,
    height: Dp = LogoHeight,
    maxWidth: Dp = LogoMaxWidth,
) {
    Box(modifier = modifier.height(height).widthIn(max = maxWidth).fillMaxWidth()) {
        if (blurSupported) {
            AppAsyncImage(
                model = url,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                alignment = Alignment.CenterStart,
                colorFilter = ColorFilter.tint(Color.Black.copy(alpha = 0.45f), BlendMode.SrcIn),
                modifier = Modifier.matchParentSize().blur(6.dp),
            )
        }
        AppAsyncImage(
            model = url,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            alignment = Alignment.CenterStart,
            modifier = Modifier.matchParentSize(),
            loadingShimmer = ShimmerTextShape,
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun DesktopActions(
    playEnabled: Boolean,
    showDownload: Boolean,
    onPlay: () -> Unit,
    onDownload: () -> Unit,
    download: DownloadInfo?,
    playLabel: String?,
    trailerUrl: String?,
    onTrailer: (String) -> Unit,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (trailerUrl != null) {
                FilledTonalIconButton(
                    onClick = { onTrailer(trailerUrl) },
                    modifier = Modifier.size(SideButtonSize).focusHighlight(CircleShape, focusedScale = 1.08f),
                ) {
                    Icon(Icons.Rounded.Movie, contentDescription = stringResource(Res.string.details_trailer))
                }
            }
            if (showDownload) {
                val label = when (download?.state) {
                    null, DownloadState.FAILED -> stringResource(Res.string.common_download)
                    DownloadState.COMPLETED -> stringResource(Res.string.details_downloaded)
                    DownloadState.QUEUED -> stringResource(Res.string.downloads_state_queued)
                    DownloadState.DOWNLOADING, DownloadState.PAUSED -> "${download.percent}%"
                }
                FilledTonalIconButton(
                    onClick = onDownload,
                    enabled = download == null || download.state == DownloadState.FAILED,
                    modifier = Modifier.size(SideButtonSize).focusHighlight(CircleShape, focusedScale = 1.08f).shimmer(CircleShape),
                ) {
                    when (download?.state) {
                        DownloadState.DOWNLOADING, DownloadState.PAUSED ->
                            Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                        else -> Icon(
                            if (download?.state == DownloadState.COMPLETED) Icons.Rounded.DownloadDone else Icons.Rounded.Download,
                            contentDescription = label,
                        )
                    }
                }
            }
            PlayButton(enabled = playEnabled, onClick = onPlay, label = playLabel ?: stringResource(Res.string.common_play))
        }
        if (playLabel != null) {
            Text(
                text = playLabel,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 8.dp).widthIn(max = 180.dp),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PlayButton(enabled: Boolean, onClick: () -> Unit, label: String) {
    val shape = MaterialShapes.Slanted.toShape()
    val scheme = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = shape,
        color = if (enabled) scheme.primary else scheme.onSurface.copy(alpha = 0.12f),
        contentColor = if (enabled) scheme.onPrimary else scheme.onSurface.copy(alpha = 0.38f),
        modifier = Modifier.size(PlayButtonSize).focusHighlight(shape, focusedScale = 1.05f).shimmer(shape),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.PlayArrow, contentDescription = label, modifier = Modifier.size(48.dp))
        }
    }
}
