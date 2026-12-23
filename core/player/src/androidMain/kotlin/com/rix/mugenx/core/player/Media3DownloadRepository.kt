package com.rix.mugenx.core.player

import android.content.Context
import android.net.Uri
import android.os.StatFs
import android.util.Log
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadRequest
import androidx.media3.exoplayer.offline.DownloadService
import androidx.media3.exoplayer.scheduler.Requirements
import com.rix.mugenx.core.network.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach

/**
 * Offline downloads. Requests go through [ComposeDownloadService], so downloads keep running in
 * the background with a progress notification; the list (also completed, failed and paused ones)
 * is read from Media3's download index. Each title has one download, with id
 * [DownloadMetadata.idFor]. With "only on Wi-Fi" in the settings, downloads wait for an unmetered
 * network (WorkManager starts the service again when one is back).
 */

const val STOP_REASON_PAUSED = 1

private const val TAG = "Media3Downloads"

private const val PROGRESS_REFRESH_MS = 1_000L

class Media3DownloadRepository(
    private val context: Context,
    private val downloadManager: DownloadManager,
    settingsRepository: SettingsRepository,
    private val streamHeaders: StreamHeaders,
    private val notifications: DownloadNotifications,
) : DownloadRepository {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _downloads = MutableStateFlow(allDownloads())
    override val downloads: StateFlow<List<DownloadInfo>> = _downloads.asStateFlow()

    val manager: DownloadManager get() = downloadManager

    private val listener = object : DownloadManager.Listener {
        override fun onDownloadChanged(manager: DownloadManager, download: Download, finalException: Exception?) {
            _downloads.value = allDownloads()
            notifications.onDownloadChanged(download)
        }

        override fun onDownloadRemoved(manager: DownloadManager, download: Download) {
            _downloads.value = allDownloads()
        }

        override fun onInitialized(manager: DownloadManager) {
            _downloads.value = allDownloads()
        }
    }

    private fun allDownloads(): List<DownloadInfo> {
        val live = downloadManager.currentDownloads.associateBy { it.request.id }
        return buildList {
            downloadManager.downloadIndex.getDownloads().use { cursor ->
                while (cursor.moveToNext()) add(live[cursor.download.request.id] ?: cursor.download)
            }
        }.sortedByDescending { it.startTimeMs }.mapNotNull { it.toInfo() }
    }

    init {
        downloadManager.addListener(listener)
        settingsRepository.preferences
            .map { it.maxParallelDownloads }
            .distinctUntilChanged()
            .onEach { downloadManager.maxParallelDownloads = it }
            .launchIn(scope)
        settingsRepository.preferences
            .map { it.downloadOnlyOnWifi }
            .distinctUntilChanged()
            .onEach { wifiOnly ->
                downloadManager.requirements = Requirements(if (wifiOnly) Requirements.NETWORK_UNMETERED else Requirements.NETWORK)
            }
            .launchIn(scope)
        scope.launch {
            while (isActive) {
                delay(PROGRESS_REFRESH_MS)
                if (downloadManager.currentDownloads.any { it.state == Download.STATE_DOWNLOADING }) _downloads.value = allDownloads()
            }
        }
    }

    override fun download(
        providerId: String,
        itemId: String,
        uri: String,
        title: String,
        mimeType: String?,
        headers: Map<String, String>,
        posterUrl: String?,
    ) {
        streamHeaders.register(uri, headers)
        val request = DownloadRequest.Builder(DownloadMetadata.idFor(providerId, itemId), Uri.parse(uri))
            .setData(DownloadMetadata(providerId, itemId, title, posterUrl, headers).encode())
            .apply { if (mimeType != null) setMimeType(mimeType) }
            .build()
        runCatching { DownloadService.sendAddDownload(context, ComposeDownloadService::class.java, request, false) }
            .onFailure {
                Log.w(TAG, "download service not started, queuing $title directly", it)
                scope.launch { downloadManager.addDownload(request) }
            }
    }

    override fun pause(id: String) =
        DownloadService.sendSetStopReason(context, ComposeDownloadService::class.java, id, STOP_REASON_PAUSED, false)

    override fun resume(id: String) =
        DownloadService.sendSetStopReason(context, ComposeDownloadService::class.java, id, Download.STOP_REASON_NONE, false)

    override fun retry(id: String) {
        val download = downloadManager.downloadIndex.getDownload(id) ?: return
        DownloadMetadata.decode(download.request.data)?.let { streamHeaders.register(download.request.uri.toString(), it.headers) }
        DownloadService.sendAddDownload(context, ComposeDownloadService::class.java, download.request, false)
    }

    override fun remove(id: String) {
        notifications.cancel(id)
        runCatching { DownloadService.sendRemoveDownload(context, ComposeDownloadService::class.java, id, false) }
            .onFailure { scope.launch { downloadManager.removeDownload(id) } }
    }

    override fun freeBytes(): Long = runCatching { StatFs(PlayerCacheModule.downloadDir(context).absolutePath).availableBytes }.getOrDefault(0L)
}

fun Download.toInfo(): DownloadInfo? {
    val simpleState = when (state) {
        Download.STATE_QUEUED, Download.STATE_RESTARTING -> DownloadState.QUEUED
        Download.STATE_DOWNLOADING -> DownloadState.DOWNLOADING
        Download.STATE_STOPPED -> DownloadState.PAUSED
        Download.STATE_COMPLETED -> DownloadState.COMPLETED
        Download.STATE_FAILED -> DownloadState.FAILED
        else -> return null
    }
    val percent = when {
        simpleState == DownloadState.COMPLETED -> 100
        percentDownloaded >= 0f -> percentDownloaded.toInt().coerceIn(0, 100)
        else -> 0
    }
    return DownloadInfo(
        id = request.id,
        uri = request.uri.toString(),
        mimeType = request.mimeType,
        metadata = DownloadMetadata.decode(request.data),
        state = simpleState,
        percent = percent,
        bytes = bytesDownloaded,
    )
}
