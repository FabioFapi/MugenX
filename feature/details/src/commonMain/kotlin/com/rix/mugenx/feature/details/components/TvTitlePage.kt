package com.rix.mugenx.feature.details.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rix.mugenx.core.data.LibraryStatus
import com.rix.mugenx.core.data.metadata.TitleExtras
import com.rix.mugenx.core.model.MediaDetails
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.player.DownloadInfo
import com.rix.mugenx.core.player.DownloadState
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.ui.component.displayScore
import com.rix.mugenx.core.ui.modifier.LocalShimmerState
import com.rix.mugenx.core.ui.modifier.ShimmerTextShape
import com.rix.mugenx.core.ui.modifier.rememberTvFocus
import com.rix.mugenx.core.ui.modifier.shimmer
import org.jetbrains.compose.resources.stringResource

/**
 * Title page of the TV details: over the left of the picture the title's TMDB logo (the title in
 * text when there is none), its badges and a short synopsis (the genres wait on the info page,
 * so that the whole menu fits), then a vertical menu
 * walked with Up and Down. An entry with a null action is not shown:
 * play or resume (with the episode and how far it got), episodes, restart, trailer, library
 * status, download (films), more like this and more info. After a load error the menu starts
 * with Retry.
 *
 * The focus goes to Play once it can play, or back to the entry of [returnedFrom] when the user
 * comes back from one of the other pages; the page then shows up at once, while the first time
 * it builds up piece by piece.
 */

private val TitleColumnMaxWidth = 560.dp

private val LogoHeight = 76.dp
private val LogoMaxWidth = 380.dp
private val LogoSkeletonWidth = 240.dp

private val TitlePageTop = 28.dp

internal enum class TvTitleAction { Retry, Play, Episodes, Restart, Trailer, Library, Download, MoreLikeThis, Info }

private fun TvDetailsPage.action(): TvTitleAction? = when (this) {
    TvDetailsPage.Title -> null
    TvDetailsPage.Episodes -> TvTitleAction.Episodes
    TvDetailsPage.MoreLikeThis -> TvTitleAction.MoreLikeThis
    TvDetailsPage.Info -> TvTitleAction.Info
}

@Composable
internal fun TvTitlePage(
    item: MediaItem,
    details: MediaDetails?,
    extras: TitleExtras?,
    playEnabled: Boolean,
    onPlay: () -> Unit,
    libraryStatus: LibraryStatus?,
    onSetLibraryStatus: (LibraryStatus) -> Unit,
    onRemoveFromLibrary: () -> Unit,
    returnedFrom: TvDetailsPage?,
    modifier: Modifier = Modifier,
    playLabel: String? = null,
    playSupporting: String? = null,
    playProgress: Float? = null,
    message: String? = null,
    onRetry: (() -> Unit)? = null,
    onEpisodes: (() -> Unit)? = null,
    onRestart: (() -> Unit)? = null,
    onTrailer: (() -> Unit)? = null,
    download: DownloadInfo? = null,
    onDownload: (() -> Unit)? = null,
    onMoreLikeThis: (() -> Unit)? = null,
    onInfo: (() -> Unit)? = null,
    onEditCategories: () -> Unit = {},
    onMigrate: () -> Unit = {},
) {
    val entrance = returnedFrom == null
    val loading = LocalShimmerState.current.enabled
    val requesters = remember { TvTitleAction.entries.associateWith { FocusRequester() } }
    val target = returnedFrom?.action() ?: if (onRetry != null) TvTitleAction.Retry else TvTitleAction.Play
    val ready = target != TvTitleAction.Play || playEnabled
    LaunchedEffect(target, ready) {
        if (ready) requesters.getValue(target).requestFocusWhenReady()
    }
    Column(
        modifier = modifier
            .fillMaxHeight()
            .widthIn(max = TitleColumnMaxWidth + TvPageStart)
            .verticalScroll(rememberScrollState())
            .padding(start = TvPageStart, top = TitlePageTop, end = 24.dp, bottom = 24.dp),
    ) {
        var step = 0
        val logoUrl = extras?.logoUrl
        if (logoUrl != null) {
            TitleLogo(logoUrl, height = LogoHeight, maxWidth = LogoMaxWidth, modifier = Modifier.tvEntrance(step++, entrance))
        } else if (loading) {
            Box(Modifier.size(LogoSkeletonWidth, LogoHeight).shimmer(ShimmerTextShape))
        } else {
            Text(
                text = item.title,
                style = MaterialTheme.typography.displaySmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.tvEntrance(step++, entrance).shimmer(ShimmerTextShape),
            )
        }
        DetailsMetaBadges(
            year = item.year,
            type = item.type,
            status = details?.status,
            score = item.displayScore(fallback = details?.score ?: item.score),
            nextEpisodeAtEpochMillis = if (loading) 0L else details?.nextEpisodeAtEpochMillis,
            runtimeMinutes = extras?.runtimeMinutes,
            ageRating = extras?.ageRating,
            modifier = Modifier.padding(top = 12.dp).tvEntrance(step++, entrance),
        )
        details?.synopsis?.takeIf { it.isNotBlank() }?.let { synopsis ->
            Text(
                text = synopsis,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .padding(top = 10.dp)
                    .widthIn(max = TitleColumnMaxWidth)
                    .tvEntrance(step++, entrance)
                    .shimmer(ShimmerTextShape),
            )
        }
        message?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(top = 12.dp).widthIn(max = TitleColumnMaxWidth),
            )
        }

        Column(
            modifier = Modifier.padding(top = 14.dp),
        ) {
            @Composable
            fun entry(action: TvTitleAction, content: @Composable (Modifier) -> Unit) {
                content(
                    Modifier
                        .tvEntrance(step++, entrance)
                        .focusRequester(requesters.getValue(action))
                        .rememberTvFocus("tv-title/${action.name}"),
                )
            }
            if (onRetry != null) {
                entry(TvTitleAction.Retry) {
                    TvMenuEntry(label = stringResource(Res.string.common_retry), icon = Icons.Rounded.Refresh, onClick = onRetry, modifier = it)
                }
            }
            entry(TvTitleAction.Play) {
                TvMenuEntry(
                    label = playLabel ?: stringResource(Res.string.common_play),
                    icon = Icons.Rounded.PlayArrow,
                    onClick = onPlay,
                    enabled = playEnabled,
                    supporting = playSupporting,
                    progress = playProgress,
                    modifier = it,
                )
            }
            if (onEpisodes != null) {
                entry(TvTitleAction.Episodes) {
                    TvMenuEntry(
                        label = stringResource(Res.string.details_tv_episodes),
                        icon = Icons.AutoMirrored.Rounded.ViewList,
                        onClick = onEpisodes,
                        modifier = it,
                    )
                }
            }
            if (onRestart != null) {
                entry(TvTitleAction.Restart) {
                    TvMenuEntry(
                        label = stringResource(Res.string.details_tv_restart),
                        icon = Icons.Rounded.Replay,
                        onClick = onRestart,
                        modifier = it,
                    )
                }
            }
            if (onTrailer != null || loading) {
                entry(TvTitleAction.Trailer) {
                    TvMenuEntry(label = stringResource(Res.string.details_trailer), icon = Icons.Rounded.Movie, onClick = { onTrailer?.invoke() }, modifier = it)
                }
            }
            entry(TvTitleAction.Library) { entryModifier ->
                var menuOpen by remember { mutableStateOf(false) }
                Box(modifier = entryModifier) {
                    TvMenuEntry(
                        label = stringResource(libraryStatus?.labelRes() ?: Res.string.library_add),
                        icon = if (libraryStatus != null) Icons.Rounded.Check else Icons.Rounded.Add,
                        onClick = { menuOpen = true },
                    )
                    LibraryMenu(
                        expanded = menuOpen,
                        currentStatus = libraryStatus,
                        onSelect = { status ->
                            onSetLibraryStatus(status)
                            menuOpen = false
                        },
                        onRemove = {
                            onRemoveFromLibrary()
                            menuOpen = false
                        },
                        onDismiss = { menuOpen = false },
                        onCategories = {
                            menuOpen = false
                            onEditCategories()
                        },
                        onMigrate = {
                            menuOpen = false
                            onMigrate()
                        },
                    )
                }
            }
            if (onDownload != null) {
                entry(TvTitleAction.Download) {
                    TvMenuEntry(
                        label = downloadLabel(download),
                        icon = if (download?.state == DownloadState.COMPLETED) Icons.Rounded.DownloadDone else Icons.Rounded.Download,
                        onClick = onDownload,
                        enabled = download == null || download.state == DownloadState.FAILED,
                        modifier = it,
                    )
                }
            }
            if (onMoreLikeThis != null) {
                entry(TvTitleAction.MoreLikeThis) {
                    TvMenuEntry(
                        label = stringResource(Res.string.details_tv_more_like_this),
                        icon = Icons.Rounded.GridView,
                        onClick = onMoreLikeThis,
                        modifier = it,
                    )
                }
            }
            if (onInfo != null) {
                entry(TvTitleAction.Info) {
                    TvMenuEntry(
                        label = stringResource(Res.string.details_tv_more_info),
                        icon = Icons.Rounded.Info,
                        onClick = onInfo,
                        modifier = it,
                    )
                }
            }
        }
    }
}
