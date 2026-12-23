package com.rix.mugenx.feature.downloads

import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.FocusDirection
import com.rix.mugenx.core.ui.device.LocalIsTv
import androidx.compose.ui.graphics.RectangleShape
import com.rix.mugenx.core.ui.platform.LocalAppViewModelStoreOwner

import com.rix.mugenx.core.ui.platform.PlatformBackHandler

import com.rix.mugenx.core.common.formatFileSize

import com.rix.mugenx.core.ui.modifier.onSecondaryClick
import com.rix.mugenx.core.ui.modifier.focusHighlightRow
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.WavyProgressIndicatorDefaults
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.layout.ContentScale
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rix.mugenx.core.ui.image.AppAsyncImage
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.model.MediaType
import com.rix.mugenx.core.player.AppPlayerViewModel
import com.rix.mugenx.core.player.DownloadInfo
import com.rix.mugenx.core.player.DownloadMetadata
import com.rix.mugenx.core.player.DownloadState
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.ui.modifier.ShimmerTextShape
import com.rix.mugenx.core.ui.modifier.shimmer
import com.rix.mugenx.core.ui.state.SkeletonLayout
import org.koin.compose.viewmodel.koinViewModel

/**
 * Downloads screen: space used and free, then every download with poster, state, size and
 * progress. Tapping a completed download plays it; the side button pauses, resumes or retries.
 * A long press starts multi-selection, to delete several downloads after a confirmation.
 */

@Composable
fun DownloadsScreen(
    modifier: Modifier = Modifier,
    viewModel: DownloadsViewModel = koinViewModel(),
    header: (@Composable () -> Unit)? = null,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val selection by viewModel.selection.collectAsStateWithLifecycle()
    val playerViewModel: AppPlayerViewModel = koinViewModel(viewModelStoreOwner = LocalAppViewModelStoreOwner.current)
    var confirmDelete by remember { mutableStateOf<Set<String>?>(null) }
    val selecting = selection.isNotEmpty()

    PlatformBackHandler(enabled = selecting) { viewModel.clearSelection() }

    fun play(download: DownloadInfo) {
        val item = MediaItem(
            id = download.metadata?.itemId ?: download.id,
            sourceProviderId = download.metadata?.providerId ?: "download",
            type = MediaType.MOVIE,
            title = download.title,
            posterUrl = download.metadata?.posterUrl,
            backdropUrl = null,
            year = null,
        )
        playerViewModel.play(item, download.uri, mimeType = download.mimeType)
    }

    SkeletonLayout(
        state = state,
        placeholder = { PlaceholderDownloads },
        error = {},
        modifier = modifier.fillMaxSize(),
    ) { ui ->
        Column(modifier = Modifier.fillMaxSize()) {
            if (selecting) {
                SelectionBar(
                    count = selection.size,
                    onClose = viewModel::clearSelection,
                    onSelectAll = viewModel::selectAll,
                    onDelete = { confirmDelete = selection },
                )
            }
            if (ui.downloads.isEmpty()) {
                header?.invoke()
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(text = stringResource(Res.string.downloads_empty), style = MaterialTheme.typography.bodyLarge)
                }
            } else {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    if (header != null) item(key = "header") { header() }
                    item(key = "storage") { StorageHeader(usedBytes = ui.usedBytes, freeBytes = ui.freeBytes) }
                    items(ui.downloads, key = { it.id }) { download ->
                        DownloadRow(
                            download = download,
                            selecting = selecting,
                            selected = download.id in selection,
                            onClick = {
                                when {
                                    selecting -> viewModel.toggleSelection(download.id)
                                    download.state == DownloadState.COMPLETED -> play(download)
                                }
                            },
                            onLongClick = { viewModel.toggleSelection(download.id) },
                            onAction = { viewModel.togglePause(download) },
                            onRemove = { confirmDelete = setOf(download.id) },
                        )
                    }
                }
            }
        }
    }

    confirmDelete?.let { ids ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text(pluralStringResource(Res.plurals.downloads_delete_confirm, ids.size, ids.size)) },
            confirmButton = {
                TextButton(onClick = {
                    if (ids == selection) viewModel.deleteSelected() else ids.forEach(viewModel::remove)
                    confirmDelete = null
                }) { Text(stringResource(Res.string.downloads_delete)) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text(stringResource(Res.string.common_cancel)) } },
        )
    }
}

@Composable
private fun StorageHeader(usedBytes: Long, freeBytes: Long) {
    Text(
        text = stringResource(
            Res.string.downloads_storage,
            formatFileSize(usedBytes),
            formatFileSize(freeBytes),
        ),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp).shimmer(ShimmerTextShape),
    )
}

@Composable
private fun SelectionBar(count: Int, onClose: () -> Unit, onSelectAll: () -> Unit, onDelete: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
    ) {
        IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, contentDescription = stringResource(Res.string.common_close)) }
        Text(
            text = stringResource(Res.string.downloads_selected, count),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onSelectAll) {
            Icon(Icons.Rounded.SelectAll, contentDescription = stringResource(Res.string.downloads_select_all))
        }
        IconButton(onClick = onDelete) {
            Icon(Icons.Rounded.Delete, contentDescription = stringResource(Res.string.downloads_delete))
        }
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun DownloadRow(
    download: DownloadInfo,
    selecting: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onAction: () -> Unit,
    onRemove: () -> Unit,
) {
    val size = formatFileSize(download.bytes)
    val status = when (download.state) {
        DownloadState.QUEUED -> stringResource(Res.string.downloads_state_queued)
        DownloadState.DOWNLOADING -> stringResource(Res.string.downloads_state_downloading, download.percent, size)
        DownloadState.PAUSED -> stringResource(Res.string.downloads_state_paused, download.percent)
        DownloadState.COMPLETED -> stringResource(Res.string.downloads_state_completed, size)
        DownloadState.FAILED -> stringResource(Res.string.downloads_state_failed)
    }
    val isTv = LocalIsTv.current
    val focusManager = LocalFocusManager.current
    var rowFocused by remember { mutableStateOf(false) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .onFocusChanged { rowFocused = it.isFocused }
            .onPreviewKeyEvent { event ->
                val direction = when {
                    !isTv || selecting -> null
                    rowFocused && event.key == Key.DirectionRight -> FocusDirection.Next
                    !rowFocused && event.key == Key.DirectionLeft -> FocusDirection.Previous
                    else -> null
                }
                if (direction != null && event.type == KeyEventType.KeyDown) focusManager.moveFocus(direction)
                direction != null
            }
            .focusHighlightRow()
            .onSecondaryClick(onLongClick)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        if (selecting) Checkbox(checked = selected, onCheckedChange = { onClick() })
        Poster(url = download.metadata?.posterUrl, title = download.title)
        Column(modifier = Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(
                text = download.title,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.shimmer(ShimmerTextShape),
            )
            Text(
                text = status,
                style = MaterialTheme.typography.bodySmall,
                color = if (download.state == DownloadState.FAILED) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp).shimmer(ShimmerTextShape),
            )
            if (download.state != DownloadState.COMPLETED) {
                val indicatorModifier = Modifier.fillMaxWidth().padding(top = 6.dp).shimmer(CircleShape)
                if (download.state == DownloadState.QUEUED) {
                    LinearWavyProgressIndicator(modifier = indicatorModifier)
                } else {
                    val moving = download.state == DownloadState.DOWNLOADING
                    LinearWavyProgressIndicator(
                        progress = { download.percent / 100f },
                        modifier = indicatorModifier,
                        amplitude = { if (moving) WavyProgressIndicatorDefaults.indicatorAmplitude(it) else 0f },
                        gapSize = 0.dp
                    )
                }
            }
        }
        if (!selecting) {
            when (download.state) {
                DownloadState.COMPLETED -> IconButton(onClick = onClick) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = stringResource(Res.string.common_play))
                }
                DownloadState.PAUSED -> IconButton(onClick = onAction) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = stringResource(Res.string.downloads_resume))
                }
                DownloadState.FAILED -> IconButton(onClick = onAction) {
                    Icon(Icons.Rounded.Refresh, contentDescription = stringResource(Res.string.common_retry))
                }
                else -> IconButton(onClick = onAction) {
                    Icon(Icons.Rounded.Pause, contentDescription = stringResource(Res.string.common_pause))
                }
            }
            IconButton(onClick = onRemove) {
                Icon(Icons.Rounded.Delete, contentDescription = stringResource(Res.string.common_remove))
            }
        }
    }
}

@Composable
private fun Poster(url: String?, title: String) {
    val modifier = Modifier.width(48.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(6.dp))
    if (url != null) {
        AppAsyncImage(model = url, contentDescription = title, contentScale = ContentScale.Crop, modifier = modifier.shimmer(RoundedCornerShape(6.dp)), loadingShimmer = RectangleShape)
    } else {
        Box(modifier = modifier.background(MaterialTheme.colorScheme.primaryContainer).shimmer(RoundedCornerShape(6.dp)))
    }
}

private val PlaceholderDownloads = DownloadsUiState(
    downloads = (1..4).map {
        DownloadInfo(
            id = "placeholder-$it",
            uri = "placeholder-$it",
            mimeType = null,
            metadata = DownloadMetadata("placeholder", "$it", "Titolo in caricamento"),
            state = DownloadState.COMPLETED,
            percent = 100,
            bytes = 0L,
        )
    },
    usedBytes = 0L,
    freeBytes = 0L,
)
