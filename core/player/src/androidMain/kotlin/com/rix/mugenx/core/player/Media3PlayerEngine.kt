package com.rix.mugenx.core.player

import android.content.Context
import android.media.audiofx.LoudnessEnhancer
import android.net.Uri
import android.util.Log
import androidx.media3.cast.CastPlayer
import androidx.media3.common.C
import androidx.media3.common.MediaItem as Media3MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import com.rix.mugenx.core.network.SUBTITLES_OFF
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.rix.mugenx.core.network.BufferSizeOption
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.roundToInt

/**
 * AppPlayer on Media3: an ExoPlayer (decoder, buffering, cache data sources and subtitle offset
 * from the settings) wrapped in a CastPlayer when Google Cast is available. [media3] is the
 * Media3 Player used by PlayerView and by the MediaSession of PlaybackService.
 */
class Media3PlayerEngine(
    context: Context,
    cacheDataSourceFactory: CacheDataSource.Factory,
    config: PlayerConfig,
) : PlayerEngine {
    private val subtitleOffset = SubtitleOffset()

    private val local: ExoPlayer = ExoPlayer.Builder(context, buildRenderersFactory(context, config.softwareDecoding))
        .setMediaSourceFactory(
            DefaultMediaSourceFactory(DefaultDataSource.Factory(context, cacheDataSourceFactory))
                .setSubtitleParserFactory(subtitleOffset.parserFactory),
        )
        .setLoadControl(buildLoadControl(config.buffer))
        .setHandleAudioBecomingNoisy(true)
        .setSeekBackIncrementMs(10_000)
        .setSeekForwardIncrementMs(10_000)
        .build()

    val media3: Player = runCatching { CastPlayer.Builder(context).setLocalPlayer(local).build() }.getOrElse {
        Log.w("PlayerController", "Cast unavailable, falling back to local-only playback", it)
        local
    }

    private val _isPlaying = MutableStateFlow(false)
    override val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()
    private val _playWhenReady = MutableStateFlow(false)
    override val playWhenReady: StateFlow<Boolean> = _playWhenReady.asStateFlow()
    private val _status = MutableStateFlow(PlaybackStatus.IDLE)
    override val status: StateFlow<PlaybackStatus> = _status.asStateFlow()
    private val _speed = MutableStateFlow(1f)
    override val speed: StateFlow<Float> = _speed.asStateFlow()

    private var userSpeed = 1f

    override var syncRate: Float = 1f
        set(value) {
            if (field == value) return
            field = value
            media3.setPlaybackSpeed(userSpeed * value)
        }
    private val _tracks = MutableStateFlow(PlayerTracks())
    override val tracks: StateFlow<PlayerTracks> = _tracks.asStateFlow()
    private val _videoSize = MutableStateFlow<Pair<Int, Int>?>(null)
    override val videoSize: StateFlow<Pair<Int, Int>?> = _videoSize.asStateFlow()
    private val _events = MutableSharedFlow<PlayerEvent>(extraBufferCapacity = 8)
    override val events: SharedFlow<PlayerEvent> = _events.asSharedFlow()

    private var groups: Map<String, Pair<Tracks.Group, Int>> = emptyMap()

    private val listener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _isPlaying.value = isPlaying
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            _playWhenReady.value = playWhenReady
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            _status.value = playbackState.toStatus()
            if (playbackState == Player.STATE_ENDED) _events.tryEmit(PlayerEvent.Ended)
        }

        override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
            _speed.value = if (syncRate == 1f) playbackParameters.speed else userSpeed
        }

        override fun onTracksChanged(tracks: Tracks) = refreshTracks()

        override fun onTrackSelectionParametersChanged(parameters: androidx.media3.common.TrackSelectionParameters) = refreshTracks()

        override fun onVideoSizeChanged(videoSize: VideoSize) {
            _videoSize.value = if (videoSize.width > 0 && videoSize.height > 0) videoSize.width to videoSize.height else null
        }

        override fun onPlayerError(error: PlaybackException) {
            _events.tryEmit(PlayerEvent.Error(error.localizedMessage ?: error.errorCodeName))
        }
    }

    private val audioSessionListener = object : Player.Listener {
        override fun onAudioSessionIdChanged(audioSessionId: Int) {
            releaseEnhancer()
            applyBoost()
        }
    }

    init {
        media3.addListener(listener)
        local.addListener(audioSessionListener)
    }

    override val currentPosition: Long get() = media3.currentPosition
    override val bufferedPosition: Long get() = media3.bufferedPosition
    override val duration: Long get() = media3.duration.takeIf { it != C.TIME_UNSET } ?: 0L

    override var volume: Float
        get() = media3.volume
        set(value) {
            media3.volume = value.coerceIn(0f, 1f)
        }

    private var boost = 1f
    private var enhancer: LoudnessEnhancer? = null

    override val maxVolumeBoost: Float = MAX_VOLUME_BOOST

    override var volumeBoost: Float
        get() = boost
        set(value) {
            val next = value.coerceIn(1f, MAX_VOLUME_BOOST)
            if (next == boost) return
            boost = next
            applyBoost()
        }

    private fun applyBoost() {
        val gainMb = ((boost - 1f) * BOOST_MB_PER_UNIT).roundToInt()
        if (gainMb <= 0) {
            enhancer?.let { runCatching { it.enabled = false } }
            return
        }
        val effect = enhancer ?: createEnhancer() ?: return
        runCatching {
            effect.setTargetGain(gainMb)
            effect.enabled = true
        }.onFailure { Log.w(TAG, "volume boost not applied", it) }
    }

    private fun createEnhancer(): LoudnessEnhancer? {
        val session = local.audioSessionId
        if (session == C.AUDIO_SESSION_ID_UNSET || session == 0) return null
        return runCatching { LoudnessEnhancer(session) }
            .onFailure { Log.w(TAG, "LoudnessEnhancer unavailable", it) }
            .getOrNull()
            ?.also { enhancer = it }
    }

    private fun releaseEnhancer() {
        enhancer?.let { runCatching { it.release() } }
        enhancer = null
    }

    override fun play() = media3.play()
    override fun pause() = media3.pause()
    override fun seekTo(positionMs: Long) = media3.seekTo(positionMs)
    override fun setSpeed(speed: Float) {
        userSpeed = speed
        media3.setPlaybackSpeed(speed * syncRate)
    }


    override fun selectVideoTrack(id: String?) {
        val builder = media3.trackSelectionParameters.buildUpon().clearOverridesOfType(C.TRACK_TYPE_VIDEO)
        val (group, index) = id?.let { groups[it] } ?: run {
            media3.trackSelectionParameters = builder.build()
            return
        }
        media3.trackSelectionParameters = builder.setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, index)).build()
    }

    override fun selectAudioTrack(id: String) = selectGroup(id, C.TRACK_TYPE_AUDIO)

    override fun selectTextTrack(id: String?) {
        if (id == null) {
            media3.trackSelectionParameters = media3.trackSelectionParameters.buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                .build()
        } else {
            selectGroup(id, C.TRACK_TYPE_TEXT)
        }
    }

    private fun selectGroup(id: String, type: Int) {
        val (group, _) = groups[id] ?: return
        media3.trackSelectionParameters = media3.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(type, false)
            .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, 0))
            .build()
    }

    private fun refreshTracks() {
        val current = media3.currentTracks
        val parameters = media3.trackSelectionParameters
        val byId = mutableMapOf<String, Pair<Tracks.Group, Int>>()
        val video = mutableListOf<TrackOption>()
        val audio = mutableListOf<TrackOption>()
        val text = mutableListOf<TrackOption>()
        current.groups.forEachIndexed { groupIndex, group ->
            when (group.type) {
                C.TRACK_TYPE_VIDEO -> for (i in 0 until group.length) {
                    if (!group.isTrackSupported(i)) continue
                    val format = group.getTrackFormat(i)
                    val id = "v$groupIndex.$i"
                    byId[id] = group to i
                    video += TrackOption(id, TrackKind.VIDEO, format.label, format.language, group.isTrackSelected(i), format.width, format.height, format.bitrate)
                }
                C.TRACK_TYPE_AUDIO, C.TRACK_TYPE_TEXT -> {
                    val format = group.getTrackFormat(0)
                    val kind = if (group.type == C.TRACK_TYPE_AUDIO) TrackKind.AUDIO else TrackKind.TEXT
                    val id = "${if (kind == TrackKind.AUDIO) "a" else "t"}$groupIndex"
                    byId[id] = group to 0
                    val option = TrackOption(id, kind, format.label, format.language, group.isSelected)
                    if (kind == TrackKind.AUDIO) audio += option else text += option
                }
            }
        }
        groups = byId
        _tracks.value = PlayerTracks(
            video = video,
            audio = audio,
            text = text,
            videoAuto = parameters.overrides.keys.none { it.type == C.TRACK_TYPE_VIDEO },
            textDisabled = C.TRACK_TYPE_TEXT in parameters.disabledTrackTypes,
        )
    }

    override fun load(media: MediaRequest, positionMs: Long, playWhenReady: Boolean) {
        if (media.firstLoad) applyTrackPreferences(media.trackPreferences)
        val mediaItem = Media3MediaItem.Builder()
            .setUri(media.uri)
            .setMediaMetadata(MediaMetadata.Builder().setTitle(media.title).build())
            .apply {
                if (media.mimeType != null) setMimeType(media.mimeType)
                if (media.subtitles.isNotEmpty()) {
                    setSubtitleConfigurations(
                        media.subtitles.map { sub ->
                            Media3MediaItem.SubtitleConfiguration.Builder(Uri.parse(sub.uri))
                                .setMimeType(sub.mimeType)
                                .setLanguage(sub.languageCode() ?: sub.language)
                                .setLabel(sub.label)
                                .build()
                        },
                    )
                }
            }
            .build()
        media3.setMediaItem(mediaItem, positionMs)
        media3.prepare()
        media3.playWhenReady = playWhenReady
    }

    private fun applyTrackPreferences(preferences: TrackPreferences) {
        val off = preferences.subtitleLanguage == SUBTITLES_OFF
        media3.trackSelectionParameters = media3.trackSelectionParameters.buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
            .clearOverridesOfType(C.TRACK_TYPE_TEXT)
            .setPreferredAudioLanguage(preferences.audioLanguage)
            .setPreferredTextLanguage(preferences.subtitleLanguage.takeUnless { off })
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, off)
            .build()
    }

    override fun stop() {
        media3.stop()
        media3.clearMediaItems()
    }

    override fun release() {
        media3.removeListener(listener)
        local.removeListener(audioSessionListener)
        releaseEnhancer()
        media3.release()
        if (media3 !== local) local.release()
    }

    override fun setSubtitleOffset(offsetMs: Long) {
        subtitleOffset.offsetMs = offsetMs
    }
}

private fun Int.toStatus() = when (this) {
    Player.STATE_BUFFERING -> PlaybackStatus.BUFFERING
    Player.STATE_READY -> PlaybackStatus.READY
    Player.STATE_ENDED -> PlaybackStatus.ENDED
    else -> PlaybackStatus.IDLE
}

private fun buildRenderersFactory(context: Context, preferSoftwareDecoding: Boolean): DefaultRenderersFactory =
    DefaultRenderersFactory(context).setExtensionRendererMode(
        if (preferSoftwareDecoding) {
            DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER
        } else {
            DefaultRenderersFactory.EXTENSION_RENDERER_MODE_OFF
        },
    )

private fun buildLoadControl(bufferSize: BufferSizeOption): DefaultLoadControl {
    val (minBufferMs, maxBufferMs) = when (bufferSize) {
        BufferSizeOption.SHORT -> 15_000 to 30_000
        BufferSizeOption.MEDIUM -> 30_000 to 60_000
        BufferSizeOption.LONG -> 60_000 to 120_000
    }
    return DefaultLoadControl.Builder()
        .setBufferDurationsMs(
            minBufferMs,
            maxBufferMs,
            DefaultLoadControl.DEFAULT_BUFFER_FOR_PLAYBACK_MS,
            DefaultLoadControl.DEFAULT_BUFFER_FOR_PLAYBACK_AFTER_REBUFFER_MS,
        )
        .build()
}

private const val TAG = "Media3PlayerEngine"

private const val MAX_VOLUME_BOOST = 2f

private const val BOOST_MB_PER_UNIT = 1000f
