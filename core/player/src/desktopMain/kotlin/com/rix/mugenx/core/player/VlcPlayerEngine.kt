package com.rix.mugenx.core.player

import androidx.compose.ui.graphics.ImageBitmap
import com.rix.mugenx.core.common.AppLog
import java.io.File
import kotlin.math.roundToInt
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import uk.co.caprica.vlcj.factory.MediaPlayerFactory
import uk.co.caprica.vlcj.factory.discovery.NativeDiscovery
import uk.co.caprica.vlcj.log.LogLevel
import uk.co.caprica.vlcj.log.NativeLog
import uk.co.caprica.vlcj.player.base.MediaPlayer
import uk.co.caprica.vlcj.player.base.MediaPlayerEventAdapter
import uk.co.caprica.vlcj.player.embedded.EmbeddedMediaPlayer
import uk.co.caprica.vlcj.player.embedded.videosurface.callback.BufferFormat
import uk.co.caprica.vlcj.player.embedded.videosurface.callback.BufferFormatCallbackAdapter
import uk.co.caprica.vlcj.player.embedded.videosurface.callback.RenderCallbackAdapter
import uk.co.caprica.vlcj.player.embedded.videosurface.callback.format.RV32BufferFormat

/**
 * Desktop video playback through libVLC (vlcj): the fallback while builds move to libmpv
 * ([MpvPlayerEngine]), used when libmpv is missing. The Windows build ships its own libVLC in the app
 * resources ([bundledVlcDir]), so nothing has to be installed; elsewhere (and as a fallback) an
 * installed VLC is found with vlcj's native discovery. Frames are rendered off-screen
 * into [frame], which the desktop PlayerSurface draws as a Compose image, so the Compose player
 * controls can be drawn over the video.
 *
 * Streams are opened through [HlsProxy] (all request headers, AES-128 HLS decrypted in the app,
 * since many Linux libVLC builds cannot). Subtitles: the first subtitle of the source is attached as an external
 * subtitle file; VLC's own embedded subtitle and audio tracks are listed for selection.
 * Qualities: the HLS variants read by the proxy are the video tracks; forcing one reopens the
 * stream at the same position with only that variant (libVLC has no variant tracks of its own).
 *
 * libVLC reports a stream it cannot open (or that breaks off) as "finished", like a real end.
 * Such an end is turned into [PlayerEvent.Error] (see [onFinished]), so the app tries the next
 * source instead of marking the episode watched and moving on to the next one. libVLC's errors
 * go to the app log (Settings → Diagnostics).
 *
 * A stream that cannot be opened through the proxy is tried once more directly (VLC's own HTTP
 * access, with the Referer and User-Agent of the source) before the error is reported: whichever
 * of the two is at fault, the video still starts, and the log says which path worked.
 */
class VlcPlayerEngine private constructor(
    private val factory: MediaPlayerFactory,
    private val localFileFor: (String) -> String?,
    private val proxy: HlsProxy,
) : PlayerEngine, VideoFrameSource {

    private val player: EmbeddedMediaPlayer = factory.mediaPlayers().newEmbeddedMediaPlayer()

    private val _frame = MutableStateFlow<ImageBitmap?>(null)

    override val frame: StateFlow<ImageBitmap?> = _frame.asStateFlow()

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
            player.controls().setRate(userSpeed * value)
        }
    private val _tracks = MutableStateFlow(PlayerTracks())
    override val tracks: StateFlow<PlayerTracks> = _tracks.asStateFlow()
    private val _videoSize = MutableStateFlow<Pair<Int, Int>?>(null)
    override val videoSize: StateFlow<Pair<Int, Int>?> = _videoSize.asStateFlow()
    private val _events = MutableSharedFlow<PlayerEvent>(extraBufferCapacity = 8)
    override val events: SharedFlow<PlayerEvent> = _events.asSharedFlow()

    @Volatile
    private var targetVolume = 1f

    @Volatile
    private var targetBoost = 1f

    @Volatile
    private var sawPlaying = false

    @Volatile
    private var lastTimeMs = 0L

    @Volatile
    private var lastLengthMs = 0L

    @Volatile
    private var brokenAtMs = 0L

    @Volatile
    private var lastVlcError: String? = null

    @Volatile
    private var vlcLogLines = 0

    @Volatile
    private var lastVlcLine: String? = null

    private val nativeLog: NativeLog? = runCatching {
        factory.application().newLog().apply {
            setLevel(LogLevel.WARNING)
            addLogListener { level, module, _, _, _, _, _, message ->
                val line = listOfNotNull(module, message).joinToString(": ")
                if (level == LogLevel.ERROR) lastVlcError = line
                if (line == lastVlcLine || vlcLogLines >= MAX_VLC_LOG_LINES) return@addLogListener
                lastVlcLine = line
                vlcLogLines++
                AppLog.w("libVLC", "${level.name.lowercase()} $line")
            }
        }
    }.onFailure { AppLog.w(TAG, "libVLC log not available", it) }.getOrNull()

    private var currentMedia: MediaRequest? = null
    private var currentStartMs = 0L

    @Volatile
    private var viaProxy = false

    @Volatile
    private var directTried = false

    private var pendingSubtitle: String? = null
    private var pendingSubtitleSelected = true

    private var currentMrl: String? = null

    private var forcedVariant: Int? = null

    private var restoreAudio: Int? = null
    private var restoreText: Int? = null

    @Volatile
    private var reloading = false

    @Volatile
    private var pauseAfterReload = false
    private var subtitleOffsetMs = 0L

    @Volatile
    private var frameWidth = 0

    @Volatile
    private var frameHeight = 0

    private val renderer: RenderCallbackAdapter =
        object : RenderCallbackAdapter() {
            private var bytes = ByteArray(0)
            private val frames = VideoFrameBuffers()

            override fun onDisplay(mediaPlayer: MediaPlayer, buffer: IntArray) {
                val width = frameWidth
                val height = frameHeight
                if (width <= 0 || height <= 0 || buffer.size < width * height) return
                if (bytes.size != width * height * 4) bytes = ByteArray(width * height * 4)
                ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asIntBuffer().put(buffer, 0, width * height)
                _frame.value = frames.frame(bytes, width, height, width * 4) ?: return
            }
        }

    init {
        val formatCallback = object : BufferFormatCallbackAdapter() {
            override fun getBufferFormat(sourceWidth: Int, sourceHeight: Int): BufferFormat {
                frameWidth = sourceWidth
                frameHeight = sourceHeight
                renderer.setBuffer(IntArray(sourceWidth * sourceHeight))
                _videoSize.value = sourceWidth to sourceHeight
                _tracks.value = _tracks.value.copy(video = videoTracks())
                return RV32BufferFormat(sourceWidth, sourceHeight)
            }
        }
        player.videoSurface().set(factory.videoSurfaces().newVideoSurface(formatCallback, renderer, true))
        player.events().addMediaPlayerEventListener(object : MediaPlayerEventAdapter() {
            override fun playing(mediaPlayer: MediaPlayer) {
                sawPlaying = true
                if (directTried) AppLog.d(TAG, "playing without the proxy")
                _isPlaying.value = true
                _playWhenReady.value = true
                _status.value = PlaybackStatus.READY
                if (reloading) {
                    reloadPositionMs?.let { target ->
                        if (target - mediaPlayer.status().time() > RELOAD_SEEK_TOLERANCE_MS) {
                            mediaPlayer.submit { mediaPlayer.controls().setTime(target) }
                        }
                    }
                }
                reloading = false
                if (pauseAfterReload) {
                    pauseAfterReload = false
                    _playWhenReady.value = false
                    mediaPlayer.submit { mediaPlayer.controls().setPause(true) }
                }
                applyVolume()
                attachPendingSubtitle()
                restoreTracks()
                refreshTracks()
            }

            override fun paused(mediaPlayer: MediaPlayer) {
                _isPlaying.value = false
                _playWhenReady.value = false
                _status.value = PlaybackStatus.READY
            }

            override fun stopped(mediaPlayer: MediaPlayer) {
                if (reloading) return
                _isPlaying.value = false
                _status.value = PlaybackStatus.IDLE
            }

            override fun timeChanged(mediaPlayer: MediaPlayer, newTime: Long) {
                if (newTime > 0) lastTimeMs = newTime
            }

            override fun lengthChanged(mediaPlayer: MediaPlayer, newLength: Long) {
                if (newLength > 0) lastLengthMs = newLength
            }

            override fun finished(mediaPlayer: MediaPlayer) = onFinished()

            override fun error(mediaPlayer: MediaPlayer) {
                _isPlaying.value = false
                if (!sawPlaying && retryDirect("playback error")) return
                _status.value = PlaybackStatus.IDLE
                _events.tryEmit(PlayerEvent.Error(withVlcError("VLC: playback error")))
            }

            override fun buffering(mediaPlayer: MediaPlayer, newCache: Float) {
                if (newCache < 100f) {
                    _status.value = PlaybackStatus.BUFFERING
                } else if (_status.value == PlaybackStatus.BUFFERING) {
                    _status.value = PlaybackStatus.READY
                }
            }
        })
    }

    @Volatile
    private var reloadPositionMs: Long? = null

    private fun onFinished() {
        _isPlaying.value = false
        val length = lastLengthMs
        val time = lastTimeMs
        val failure = when {
            !sawPlaying || length <= 0L -> "VLC: the stream could not be played"
            length - time > BROKEN_OFF_MARGIN_MS && time < length * 0.9 -> {
                brokenAtMs = time
                "VLC: the stream stopped at ${time / 1000}s of ${length / 1000}s"
            }
            else -> null
        }
        if (failure != null) {
            AppLog.w(TAG, "$failure (played=$sawPlaying, time=$time, length=$length, video=${_videoSize.value}, proxy=$viaProxy)")
            if (brokenAtMs == 0L && retryDirect(failure)) return
            _status.value = PlaybackStatus.IDLE
            _events.tryEmit(PlayerEvent.Error(withVlcError(failure)))
        } else {
            _status.value = PlaybackStatus.ENDED
            _events.tryEmit(PlayerEvent.Ended)
        }
    }

    private fun retryDirect(reason: String): Boolean {
        val media = currentMedia ?: return false
        if (!viaProxy || directTried) return false
        directTried = true
        AppLog.w(TAG, "$reason through the proxy: trying ${HlsProxy.describe(media.uri)} directly")
        player.submit { start(media.uri, directOptions(media), currentStartMs, _playWhenReady.value, proxied = false) }
        return true
    }

    private fun directOptions(media: MediaRequest): List<String> = buildList {
        media.headers.entries.firstOrNull { it.key.equals("Referer", ignoreCase = true) }?.let { add(":http-referrer=${it.value}") }
        media.headers.entries.firstOrNull { it.key.equals("User-Agent", ignoreCase = true) }?.let { add(":http-user-agent=${it.value}") }
    }

    private fun withVlcError(message: String): String =
        lastVlcError?.let { "$message ($it)" } ?: message

    override val currentPosition: Long
        get() {
            val time = player.status().time()
            reloadPositionMs?.let { reloadPosition ->
                if (reloading || time <= 0L) return reloadPosition
                reloadPositionMs = null
            }
            return time.takeIf { it > 0 } ?: brokenAtMs
        }
    override val bufferedPosition: Long get() = currentPosition
    override val duration: Long get() = player.status().length().coerceAtLeast(0L)

    override var volume: Float
        get() = targetVolume
        set(value) {
            targetVolume = value.coerceIn(0f, 1f)
            applyVolume()
        }

    override val maxVolumeBoost: Float = 2f

    override var volumeBoost: Float
        get() = targetBoost
        set(value) {
            targetBoost = value.coerceIn(1f, maxVolumeBoost)
            applyVolume()
        }

    private fun applyVolume() {
        val wanted = (targetVolume * targetBoost * 100).roundToInt()
        runCatching { if (player.audio().volume() != wanted) player.audio().setVolume(wanted) }
    }

    override fun play() {
        player.controls().play()
        _playWhenReady.value = true
    }

    override fun pause() {
        player.controls().setPause(true)
        _playWhenReady.value = false
    }

    override fun seekTo(positionMs: Long) {
        if (reloadPositionMs != null) reloadPositionMs = positionMs.coerceAtLeast(0L)
        player.controls().setTime(positionMs.coerceAtLeast(0L))
    }

    override fun setSpeed(speed: Float) {
        userSpeed = speed
        player.controls().setRate(speed * syncRate)
        _speed.value = speed
    }

    override fun selectVideoTrack(id: String?) {
        val variant = id?.removePrefix("v")?.toIntOrNull()
        if (variant == forcedVariant) return
        val media = currentMedia ?: return
        forcedVariant = variant
        _tracks.value = _tracks.value.copy(videoAuto = variant == null, video = videoTracks())
        restoreAudio = player.audio().track().takeIf { it >= 0 }
        restoreText = player.subpictures().track()
        val position = currentPosition
        reloadPositionMs = position
        reloading = true
        pauseAfterReload = !_playWhenReady.value
        open(media, position, playWhenReady = true)
    }

    override fun selectAudioTrack(id: String) {
        id.removePrefix("a").toIntOrNull()?.let { player.audio().setTrack(it) }
        refreshTracks()
    }

    override fun selectTextTrack(id: String?) {
        player.subpictures().setTrack(id?.removePrefix("t")?.toIntOrNull() ?: -1)
        refreshTracks()
    }

    private fun refreshTracks() {
        val audioId = player.audio().track()
        val textId = player.subpictures().track()
        val audio = player.audio().trackDescriptions().filter { it.id() >= 0 }.map {
            TrackOption("a${it.id()}", TrackKind.AUDIO, it.description(), null, it.id() == audioId)
        }
        val text = player.subpictures().trackDescriptions().filter { it.id() >= 0 }.map {
            TrackOption("t${it.id()}", TrackKind.TEXT, it.description(), null, it.id() == textId)
        }
        _tracks.value = PlayerTracks(
            video = videoTracks(),
            audio = audio,
            text = text,
            videoAuto = forcedVariant == null,
            textDisabled = textId < 0,
        )
    }

    private fun videoTracks(): List<TrackOption> {
        if (!viaProxy) return emptyList()
        val height = _videoSize.value?.second ?: 0
        val video = currentMrl?.let(proxy::variants).orEmpty().map { variant ->
            TrackOption(
                id = "v${variant.index}",
                kind = TrackKind.VIDEO,
                label = null,
                language = null,
                selected = forcedVariant?.let { it == variant.index } ?: (height > 0 && variant.height == height),
                width = variant.width,
                height = variant.height,
                bitrate = variant.bandwidth,
            )
        }
        return video
    }

    private fun restoreTracks() {
        restoreAudio?.let { runCatching { player.audio().setTrack(it) } }
        restoreText?.let { runCatching { player.subpictures().setTrack(it) } }
        restoreAudio = null
        restoreText = null
    }

    override fun load(media: MediaRequest, positionMs: Long, playWhenReady: Boolean) {
        if (media != currentMedia) forcedVariant = null
        pauseAfterReload = false
        reloadPositionMs = null
        restoreAudio = null
        restoreText = null
        open(media, positionMs, playWhenReady)
    }

    private fun open(media: MediaRequest, positionMs: Long, playWhenReady: Boolean) {
        val local = localFileFor(media.uri)
        val mrl = local ?: proxy.urlFor(media.uri, media.headers, isPlaylist = media.isHlsPlaylist(), variant = forcedVariant)
        currentMedia = media
        currentMrl = mrl
        currentStartMs = positionMs
        directTried = false
        AppLog.d(TAG, "load ${HlsProxy.describe(media.uri)} (mime=${media.mimeType}, headers=${media.headers.keys}, start=${positionMs}ms)")
        start(mrl, emptyList(), positionMs, playWhenReady, proxied = local == null && mrl != media.uri)
    }

    private fun MediaRequest.isHlsPlaylist(): Boolean =
        mimeType?.contains("mpegurl", ignoreCase = true) == true ||
            uri.substringBefore('?').endsWith(".m3u8", ignoreCase = true)

    private fun start(mrl: String, extraOptions: List<String>, positionMs: Long, playWhenReady: Boolean, proxied: Boolean) {
        val options = buildList {
            if (positionMs > 0) add(":start-time=${positionMs / 1000.0}")
            addAll(extraOptions)
        }.toTypedArray()
        viaProxy = proxied
        val initial = currentMedia?.initialSubtitle()
        pendingSubtitle = (initial ?: currentMedia?.subtitles?.firstOrNull())?.uri
        pendingSubtitleSelected = initial != null
        sawPlaying = false
        lastTimeMs = positionMs.coerceAtLeast(0L)
        lastLengthMs = 0L
        brokenAtMs = 0L
        lastVlcError = null
        lastVlcLine = null
        vlcLogLines = 0
        _status.value = PlaybackStatus.BUFFERING
        _playWhenReady.value = playWhenReady
        if (playWhenReady) player.media().play(mrl, *options) else player.media().startPaused(mrl, *options)
    }

    private fun attachPendingSubtitle() {
        val subtitle = pendingSubtitle ?: return
        pendingSubtitle = null
        val local = File(subtitle)
        val uri = if (local.exists()) local.toURI().toString() else subtitle
        runCatching { player.subpictures().setSubTitleUri(uri) }.onFailure { AppLog.w(TAG, "subtitle not loaded", it) }
        if (!pendingSubtitleSelected) runCatching { player.subpictures().setTrack(-1) }
        player.subpictures().setDelay(subtitleOffsetMs * 1000)
    }

    override fun stop() {
        reloading = false
        currentMedia = null
        currentMrl = null
        player.controls().stop()
        _frame.value = null
        _videoSize.value = null
    }

    override fun release() {
        runCatching { nativeLog?.release() }
        runCatching { player.release() }
        runCatching { factory.release() }
    }

    override fun setSubtitleOffset(offsetMs: Long) {
        subtitleOffsetMs = offsetMs
        runCatching { player.subpictures().setDelay(offsetMs * 1000) }
    }

    companion object {
        private const val TAG = "VlcPlayerEngine"
        private const val RELOAD_SEEK_TOLERANCE_MS = 1_000L

        private const val BROKEN_OFF_MARGIN_MS = 60_000L

        private const val MAX_VLC_LOG_LINES = 60

        private val bundledVlcDir: File?
            get() = System.getProperty("compose.application.resources.dir")
                ?.let { File(it, "vlc") }
                ?.let { root -> listOf(root, File(root, "lib")) }
                ?.firstOrNull { dir -> BUNDLED_LIBRARY_NAMES.any { File(dir, it).isFile } }

        private val BUNDLED_LIBRARY_NAMES = listOf("libvlc.dll", "libvlc.so", "libvlc.dylib")

        val vlcAvailable: Boolean by lazy {
            bundledVlcDir?.let { dir ->
                val current = System.getProperty("jna.library.path")
                System.setProperty(
                    "jna.library.path",
                    listOfNotNull(dir.absolutePath, current?.takeIf { it.isNotBlank() }).joinToString(File.pathSeparator),
                )
                AppLog.d(TAG, "using the bundled libVLC in $dir")
            }
            runCatching { NativeDiscovery().discover() }
                .onFailure { AppLog.w(TAG, "libVLC discovery failed", it) }
                .getOrDefault(false)
        }

        fun create(localFileFor: (String) -> String?, proxy: HlsProxy): PlayerEngine =
            if (!vlcAvailable) {
                UnavailablePlayerEngine("No video player found: install mpv (libmpv) or VLC to play videos")
            } else {
                runCatching { VlcPlayerEngine(MediaPlayerFactory("--no-video-title-show"), localFileFor, proxy) }
                    .getOrElse {
                        AppLog.w(TAG, "libVLC could not start", it)
                        UnavailablePlayerEngine("VLC could not start: ${it.message}")
                    }
            }
    }
}

class UnavailablePlayerEngine(private val reason: String) : PlayerEngine {
    override val currentPosition: Long = 0L
    override val bufferedPosition: Long = 0L
    override val duration: Long = 0L
    override val isPlaying: StateFlow<Boolean> = MutableStateFlow(false)
    override val playWhenReady: StateFlow<Boolean> = MutableStateFlow(false)
    override val status: StateFlow<PlaybackStatus> = MutableStateFlow(PlaybackStatus.IDLE)
    override val speed: StateFlow<Float> = MutableStateFlow(1f)
    override val tracks: StateFlow<PlayerTracks> = MutableStateFlow(PlayerTracks())
    override val videoSize: StateFlow<Pair<Int, Int>?> = MutableStateFlow(null)
    private val _events = MutableSharedFlow<PlayerEvent>(extraBufferCapacity = 4)
    override val events: SharedFlow<PlayerEvent> = _events.asSharedFlow()
    override var volume: Float = 1f

    override fun play() = Unit
    override fun pause() = Unit
    override fun seekTo(positionMs: Long) = Unit
    override fun setSpeed(speed: Float) = Unit
    override fun selectVideoTrack(id: String?) = Unit
    override fun selectAudioTrack(id: String) = Unit
    override fun selectTextTrack(id: String?) = Unit

    override fun load(media: MediaRequest, positionMs: Long, playWhenReady: Boolean) {
        _events.tryEmit(PlayerEvent.Error(reason))
    }

    override fun stop() = Unit
    override fun release() = Unit
    override fun setSubtitleOffset(offsetMs: Long) = Unit
}
