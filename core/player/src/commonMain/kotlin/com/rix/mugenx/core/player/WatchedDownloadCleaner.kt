package com.rix.mugenx.core.player

import com.rix.mugenx.core.common.AppLog
import com.rix.mugenx.core.data.PlaybackProgressRepository
import com.rix.mugenx.core.network.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * "Delete watched downloads": when the player moves on from a title (next episode, another title,
 * player closed) and that title counts as watched, its completed download is deleted. Checked only
 * then, so a video is never deleted while it plays.
 */
class WatchedDownloadCleaner(
    private val player: PlayerController,
    private val progress: PlaybackProgressRepository,
    private val downloads: DownloadRepository,
    private val settings: SettingsRepository,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    fun start() {
        scope.launch {
            var previous: NowPlaying? = null
            player.nowPlaying.collect { current ->
                val left = previous
                previous = current
                val moved = left != null && (current?.providerId != left.providerId || current.itemId != left.itemId)
                if (moved) launch { deleteIfWatched(left!!) }
            }
        }
    }

    private suspend fun deleteIfWatched(left: NowPlaying) {
        if (!settings.preferences.value.deleteWatchedDownloads) return
        delay(SAVE_GRACE_MS)
        val key = DownloadMetadata.idFor(left.providerId, left.itemId)
        val download = downloads.downloads.value.firstOrNull { it.key == key && it.state == DownloadState.COMPLETED } ?: return
        if (!progress.isWatched(left.providerId, left.itemId)) return
        AppLog.d(TAG, "deleting the watched download ${download.title}")
        runCatching { downloads.remove(download.id) }.onFailure { AppLog.w(TAG, "watched download not deleted", it) }
    }

    private companion object {
        const val TAG = "WatchedDownloads"
        const val SAVE_GRACE_MS = 3_000L
    }
}
