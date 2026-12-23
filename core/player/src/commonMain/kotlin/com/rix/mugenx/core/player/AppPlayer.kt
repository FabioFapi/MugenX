package com.rix.mugenx.core.player

import com.rix.mugenx.core.network.BufferSizeOption
import com.rix.mugenx.core.network.SUBTITLES_OFF
import com.rix.mugenx.core.network.SubtitleStyle
import com.rix.mugenx.core.providerapi.SubtitleTrack
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * The app's view of a video player, implemented by Media3 ExoPlayer on Android and by VLC (vlcj)
 * on desktop. The UI and AppPlayerViewModel only use this interface; the video itself is drawn by
 * the platform PlayerSurface composable of feature:player.
 */

enum class PlaybackStatus { IDLE, BUFFERING, READY, ENDED }

enum class TrackKind { VIDEO, AUDIO, TEXT }

data class TrackOption(
    val id: String,
    val kind: TrackKind,
    val label: String?,
    val language: String?,
    val selected: Boolean,
    val width: Int = 0,
    val height: Int = 0,
    val bitrate: Int = 0,
)

data class PlayerTracks(
    val video: List<TrackOption> = emptyList(),
    val audio: List<TrackOption> = emptyList(),
    val text: List<TrackOption> = emptyList(),
    val videoAuto: Boolean = true,
    val textDisabled: Boolean = false,
)

sealed interface PlayerEvent {
    data object Ended : PlayerEvent
    data class Error(val message: String) : PlayerEvent
}

interface AppPlayer {
    val currentPosition: Long

    val bufferedPosition: Long

    val duration: Long

    val isPlaying: StateFlow<Boolean>

    val playWhenReady: StateFlow<Boolean>

    val status: StateFlow<PlaybackStatus>

    val speed: StateFlow<Float>

    val tracks: StateFlow<PlayerTracks>

    val videoSize: StateFlow<Pair<Int, Int>?>

    val events: SharedFlow<PlayerEvent>

    fun play()

    fun pause()

    fun seekTo(positionMs: Long)

    fun setSpeed(speed: Float)

    var syncRate: Float
        get() = 1f
        @Suppress("UNUSED_PARAMETER") set(value) {}

    fun selectVideoTrack(id: String?)

    fun selectAudioTrack(id: String)

    fun selectTextTrack(id: String?)

    var volume: Float

    val maxVolumeBoost: Float get() = 1f

    var volumeBoost: Float
        get() = 1f
        @Suppress("UNUSED_PARAMETER") set(value) {}
}

data class TrackPreferences(
    val audioLanguage: String? = null,
    val subtitleLanguage: String? = null,
)

data class MediaRequest(
    val uri: String,
    val mimeType: String?,
    val title: String,
    val headers: Map<String, String>,
    val subtitles: List<SubtitleTrack>,
    val trackPreferences: TrackPreferences = TrackPreferences(),
    val firstLoad: Boolean = false,
)

fun MediaRequest.initialSubtitle(): SubtitleTrack? {
    val wanted = trackPreferences.subtitleLanguage
    if (wanted == SUBTITLES_OFF) return null
    if (wanted != null) subtitles.firstOrNull { it.languageCode() == wanted }?.let { return it }
    return subtitles.firstOrNull()
}

fun SubtitleTrack.languageCode(): String? = LanguageCodes.normalize(language) ?: LanguageCodes.normalize(label)

data class PlayerConfig(val buffer: BufferSizeOption, val softwareDecoding: Boolean)

interface PlayerEngine : AppPlayer {
    fun load(media: MediaRequest, positionMs: Long, playWhenReady: Boolean)

    fun stop()

    fun release()

    fun setSubtitleOffset(offsetMs: Long)

    fun setSubtitleStyle(style: SubtitleStyle) = Unit
}

fun interface PlayerEngineFactory {
    fun create(config: PlayerConfig): PlayerEngine
}
