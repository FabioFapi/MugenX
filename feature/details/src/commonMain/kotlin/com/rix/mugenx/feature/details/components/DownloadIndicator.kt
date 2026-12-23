@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rix.mugenx.feature.details.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.WavyProgressIndicatorDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.rix.mugenx.core.player.DownloadInfo
import com.rix.mugenx.core.player.DownloadState
import com.rix.mugenx.core.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * Download state of an episode, at the end of its row: download button, progress while queued
 * or downloading (Material 3 Expressive wavy indicator, flat while paused), a check when
 * downloaded, and a retry button when the download failed.
 */

@Composable
internal fun DownloadIndicator(
    download: DownloadInfo?,
    contentDescription: String,
    onDownload: () -> Unit,
    modifier: Modifier = Modifier,
) {
    when (download?.state) {
        null -> IconButton(onClick = onDownload, modifier = modifier) {
            Icon(Icons.Rounded.Download, contentDescription = contentDescription)
        }
        DownloadState.FAILED -> IconButton(onClick = onDownload, modifier = modifier) {
            Icon(Icons.Rounded.ErrorOutline, contentDescription = contentDescription, tint = MaterialTheme.colorScheme.error)
        }
        DownloadState.COMPLETED -> Box(modifier = modifier.size(48.dp), contentAlignment = Alignment.Center) {
            Icon(
                Icons.Rounded.DownloadDone,
                contentDescription = stringResource(Res.string.details_downloaded),
                tint = MaterialTheme.colorScheme.primary,
            )
        }
        DownloadState.QUEUED -> Box(modifier = modifier.size(48.dp), contentAlignment = Alignment.Center) {
            CircularWavyProgressIndicator(modifier = Modifier.size(28.dp))
        }
        DownloadState.DOWNLOADING, DownloadState.PAUSED -> Box(modifier = modifier.size(48.dp), contentAlignment = Alignment.Center) {
            val paused = download?.state == DownloadState.PAUSED
            CircularWavyProgressIndicator(
                progress = { (download?.percent ?: 0) / 100f },
                modifier = Modifier.size(28.dp),
                amplitude = { if (paused) 0f else WavyProgressIndicatorDefaults.indicatorAmplitude(it) },
            )
        }
    }
}
