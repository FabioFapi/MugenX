package com.rix.mugenx.feature.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.rix.mugenx.core.common.AppLog
import com.rix.mugenx.core.common.linux.LinuxSessionBus
import com.rix.mugenx.core.player.AppPlayerViewModel
import kotlinx.coroutines.delay

/** Now Playing on macOS, the system media transport controls on Windows, MPRIS on Linux. */
@Composable
actual fun SystemMediaControlsEffect(viewModel: AppPlayerViewModel) {
    LaunchedEffect(viewModel) {
        val nowPlaying = systemNowPlaying(viewModel) ?: return@LaunchedEffect
        var shown = false
        while (true) {
            val video = viewModel.nowPlaying.value
            if (video != null) {
                val player = viewModel.player
                val session = viewModel.session.value
                nowPlaying.show(
                    PlayingVideo(
                        title = video.title,
                        playing = player.playWhenReady.value,
                        positionMs = player.currentPosition,
                        durationMs = player.duration,
                        hasPrevious = session?.hasPrevious == true,
                        hasNext = session?.hasNext == true,
                    ),
                )
            } else if (shown) {
                nowPlaying.clear()
            }
            shown = video != null
            delay(REFRESH_MS)
        }
    }
}

private var instance: SystemNowPlaying? = null

private lateinit var target: AppPlayerViewModel

private object SystemMediaActions : MediaActions {
    override fun play() = target.player.play()
    override fun pause() = target.player.pause()
    override fun togglePlayPause() = if (target.player.playWhenReady.value) pause() else play()
    override fun next() = target.playNext()
    override fun previous() = target.playPrevious()
    override fun seekTo(positionMs: Long) = target.player.seekTo(positionMs)
}

private fun systemNowPlaying(viewModel: AppPlayerViewModel): SystemNowPlaying? {
    target = viewModel
    instance?.let { return it }
    val os = System.getProperty("os.name").orEmpty().lowercase()
    return runCatching {
        when {
            os.startsWith("mac") -> MacNowPlaying(SystemMediaActions)
            os.startsWith("windows") -> WindowsNowPlaying(SystemMediaActions)
            else -> LinuxSessionBus.connection?.let { LinuxNowPlaying(it, SystemMediaActions) }
        }
    }.onFailure { AppLog.w("SystemNowPlaying", "media keys not available", it) }.getOrNull()?.also { instance = it }
}

private const val REFRESH_MS = 1_000L
