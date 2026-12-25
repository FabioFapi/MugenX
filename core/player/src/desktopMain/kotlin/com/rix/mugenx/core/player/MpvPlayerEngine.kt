package com.rix.mugenx.core.player

import com.rix.mugenx.core.network.SubtitleBackgroundOption
import com.rix.mugenx.core.network.SubtitleEdgeOption
import com.rix.mugenx.core.network.SubtitleStyle
import androidx.compose.ui.graphics.ImageBitmap
import com.rix.mugenx.core.common.AppLog
import com.rix.mugenx.core.network.BufferSizeOption
import com.sun.jna.Memory
import com.sun.jna.Pointer
import com.sun.jna.ptr.PointerByReference
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Desktop video playback through libmpv. The Windows and macOS
 * builds ship their own libmpv ([bundledMpvDir]); Linux uses the installed one (libmpv2).
 *
 * - Streams are opened directly by mpv (FFmpeg): every header of the source goes in
 *   http-header-fields, and FFmpeg decrypts AES-128 HLS itself. When a stream cannot be opened
 *   that way it is tried once more through [HlsProxy], the path the VLC engine used.
 * - Video: mpv's software render API draws each frame into memory (decoding stays hardware
 *   accelerated with hwdec=auto-copy), and the frame is exposed as [frame] for the Compose
 *   PlayerSurface, so the Compose controls are drawn over the video. Subtitles are drawn by mpv.
 * - HDR (PQ and HLG): the software render API does not convert it, so its colors would come out
 *   washed out. mpv's gpu filter brings it to SDR, already at the size of the frames drawn here
 *   and with its lightest settings, so 4K at 60 fps stays smooth on integrated graphics too. If
 *   the filter cannot start on this computer, or stops working, the video plays as it is. Only
 *   its EGL variant is used: the Vulkan one crashes the process when Vulkan cannot start. The
 *   filter draws the subtitles and does not give them back when it is removed: mpv's sub filter,
 *   added and removed at once, does.
 * - An end of file that is not a real end (nothing played, no duration, or broken off with more
 *   than a minute left) is reported as [PlayerEvent.Error], so the next source is tried and the
 *   episode is not marked watched.
 * - Qualities: mpv lists the variants of an HLS master as one video track at most, so the
 *   variants are read from the master playlist ([HlsProxy.fetchVariants]). Choosing one reopens
 *   the stream at the same position through [HlsProxy] with only that variant; Auto goes back to
 *   the direct stream.
 * - mpv's warnings and errors go to the app log (Settings → Diagnostics), capped per media.
 *
 * Threads: one waits for mpv events, one renders frames (the render context is created, used
 * and freed on it, as render.h asks).
 */
class MpvPlayerEngine private constructor(
    private val mpv: LibMpv,
    private val handle: Pointer,
    private val localFileFor: (String) -> String?,
    private val proxy: HlsProxy,
) : PlayerEngine, VideoFrameSource {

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
            set("speed", (userSpeed * value).toString())
        }
    private val _tracks = MutableStateFlow(PlayerTracks())
    override val tracks: StateFlow<PlayerTracks> = _tracks.asStateFlow()
    private val _videoSize = MutableStateFlow<Pair<Int, Int>?>(null)
    override val videoSize: StateFlow<Pair<Int, Int>?> = _videoSize.asStateFlow()
    private val _events = MutableSharedFlow<PlayerEvent>(extraBufferCapacity = 8)
    override val events: SharedFlow<PlayerEvent> = _events.asSharedFlow()

    @Volatile private var running = true
    @Volatile private var targetVolume = 1f
    @Volatile private var targetBoost = 1f
    @Volatile private var videoForced = false

    @Volatile private var currentMedia: MediaRequest? = null
    @Volatile private var currentStartMs = 0L
    @Volatile private var viaProxy = false
    @Volatile private var proxyTried = false
    @Volatile private var currentEntryId = -1L
    @Volatile private var sawPlaying = false
    @Volatile private var ended = false
    @Volatile private var lastTimeMs = 0L
    @Volatile private var lastLengthMs = 0L
    @Volatile private var bufferedMs = 0L
    @Volatile private var brokenAtMs = 0L
    @Volatile private var pendingSubtitle: String? = null
    @Volatile private var pendingSubtitleSelected = true
    @Volatile private var subtitleOffsetMs = 0L
    @Volatile private var paused = true
    @Volatile private var coreIdle = true
    @Volatile private var pausedForCache = false
    @Volatile private var displayWidth = 0
    @Volatile private var displayHeight = 0
    @Volatile private var lastMpvError: String? = null
    @Volatile private var logLines = 0
    @Volatile private var lastLogLine: String? = null

    @Volatile private var hlsVariants: List<HlsVariant> = emptyList()

    @Volatile private var forcedVariant: Int? = null

    @Volatile private var restoreAudioLanguage: String? = null
    @Volatile private var restoreSubtitle: String? = null
    @Volatile private var restorePending = false

    private val filterLock = Any()
    private var hdrFilter = ""
    private var hdrFilterUnavailable = false
    private var subtitlesInFilter = false
    internal val convertsHdr: Boolean get() = synchronized(filterLock) { hdrFilter.isNotEmpty() }

    private val frameSignal = Semaphore(0)
    private val updateCallback = LibMpv.UpdateCallback { frameSignal.release() }
    private val renderReady = CountDownLatch(1)
    @Volatile private var renderStarted = false

    private val renderThread = Thread({ renderLoop() }, "mpv-render").apply { isDaemon = true }
    private val eventThread = Thread({ eventLoop() }, "mpv-events").apply { isDaemon = true }

    init {
        listOf(
            "time-pos" to LibMpv.FORMAT_DOUBLE,
            "duration" to LibMpv.FORMAT_DOUBLE,
            "demuxer-cache-time" to LibMpv.FORMAT_DOUBLE,
            "pause" to LibMpv.FORMAT_FLAG,
            "core-idle" to LibMpv.FORMAT_FLAG,
            "paused-for-cache" to LibMpv.FORMAT_FLAG,
            "speed" to LibMpv.FORMAT_DOUBLE,
            "dwidth" to LibMpv.FORMAT_INT64,
            "dheight" to LibMpv.FORMAT_INT64,
            "track-list/count" to LibMpv.FORMAT_INT64,
            "vid" to LibMpv.FORMAT_STRING,
            "aid" to LibMpv.FORMAT_STRING,
            "sid" to LibMpv.FORMAT_STRING,
            "video-params/gamma" to LibMpv.FORMAT_STRING,
            "video-params/dw" to LibMpv.FORMAT_INT64,
            "video-params/dh" to LibMpv.FORMAT_INT64,
        ).forEach { (name, format) -> mpv.mpv_observe_property(handle, 0, name, format) }
        mpv.mpv_request_log_messages(handle, "warn")
        renderThread.start()
        renderReady.await(5, TimeUnit.SECONDS)
        eventThread.start()
    }

    override val currentPosition: Long get() = lastTimeMs.takeIf { it > 0 } ?: brokenAtMs
    override val bufferedPosition: Long get() = maxOf(bufferedMs, currentPosition)
    override val duration: Long get() = lastLengthMs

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
        set("volume", (targetVolume * targetBoost * 100).roundToInt().toString())
    }

    override fun play() {
        set("pause", "no")
        _playWhenReady.value = true
    }

    override fun pause() {
        set("pause", "yes")
        _playWhenReady.value = false
    }

    override fun seekTo(positionMs: Long) {
        val target = positionMs.coerceAtLeast(0L)
        lastTimeMs = target
        command("seek", (target / 1000.0).toString(), "absolute")
    }

    override fun setSpeed(speed: Float) {
        userSpeed = speed
        set("speed", (speed * syncRate).toString())
        _speed.value = speed
    }

    override fun selectVideoTrack(id: String?) {
        val variant = id?.takeIf { it.startsWith("q") }?.removePrefix("q")?.toIntOrNull()
        if (variant != null || (id == null && forcedVariant != null)) {
            if (variant != forcedVariant) reopenAtQuality(variant)
            return
        }
        videoForced = id != null
        set("vid", id?.removePrefix("v") ?: "auto")
        refreshTracks()
    }

    override fun selectAudioTrack(id: String) {
        set("aid", id.removePrefix("a"))
        refreshTracks()
    }

    override fun selectTextTrack(id: String?) {
        set("sid", id?.removePrefix("t") ?: "no")
        refreshTracks()
    }

    override fun setSubtitleOffset(offsetMs: Long) {
        subtitleOffsetMs = offsetMs
        set("sub-delay", (offsetMs / 1000.0).toString())
    }

    override fun load(media: MediaRequest, positionMs: Long, playWhenReady: Boolean) {
        if (media != currentMedia) {
            forcedVariant = null
            hlsVariants = emptyList()
            restorePending = false
            currentMedia = media
            fetchVariants(media)
        }
        currentMedia = media
        currentStartMs = positionMs
        proxyTried = false
        if (media.firstLoad) applyTrackPreferences(media.trackPreferences)
        val local = localFileFor(media.uri)
        AppLog.d(TAG, "load ${HlsProxy.describe(media.uri)} (mime=${media.mimeType}, headers=${media.headers.keys}, start=${positionMs}ms${if (local != null) ", downloaded" else ""})")
        val forced = forcedVariant
        if (local != null) {
            start(local, emptyMap(), positionMs, playWhenReady, proxied = false)
        } else if (forced != null) {
            start(proxy.urlFor(media.uri, media.headers, isPlaylist = true, variant = forced), emptyMap(), positionMs, playWhenReady, proxied = true)
        } else {
            start(media.uri, media.headers, positionMs, playWhenReady, proxied = false)
        }
    }

    private fun start(url: String, headers: Map<String, String>, positionMs: Long, playWhenReady: Boolean, proxied: Boolean) {
        viaProxy = proxied
        sawPlaying = false
        ended = false
        _videoSize.value = null
        clearHdrFilter()
        lastTimeMs = positionMs.coerceAtLeast(0L)
        lastLengthMs = 0L
        bufferedMs = 0L
        brokenAtMs = 0L
        lastMpvError = null
        lastLogLine = null
        logLines = 0
        val initial = currentMedia?.initialSubtitle()
        pendingSubtitle = (initial ?: currentMedia?.subtitles?.firstOrNull())?.uri
        pendingSubtitleSelected = initial != null
        val userAgent = headers.entries.firstOrNull { it.key.equals("User-Agent", true) }?.value ?: DEFAULT_USER_AGENT
        val referer = headers.entries.firstOrNull { it.key.equals("Referer", true) }?.value.orEmpty()
        set("user-agent", userAgent)
        set("referrer", referer)
        command("change-list", "http-header-fields", "clr", "")
        headers.filterKeys { !it.equals("User-Agent", true) && !it.equals("Referer", true) }
            .forEach { (name, value) -> command("change-list", "http-header-fields", "append", "$name: $value") }
        set("start", if (positionMs > 0) "+${positionMs / 1000.0}" else "none")
        set("pause", if (playWhenReady) "no" else "yes")
        _status.value = PlaybackStatus.BUFFERING
        _playWhenReady.value = playWhenReady
        command("loadfile", url, "replace")
    }

    private fun applyTrackPreferences(preferences: TrackPreferences) {
        val off = preferences.subtitleLanguage == com.rix.mugenx.core.network.SUBTITLES_OFF
        set("alang", preferences.audioLanguage.orEmpty())
        set("slang", preferences.subtitleLanguage.takeUnless { off }.orEmpty())
        set("sid", if (off) "no" else "auto")
        set("aid", "auto")
    }

    override fun setSubtitleStyle(style: SubtitleStyle) {
        set("sub-font-size", (MPV_SUB_FONT_SIZE * style.scalePercent / 100).toString())
        set("sub-color", style.color.argb.toMpvColor())
        set("sub-bold", if (style.bold) "yes" else "no")
        set("sub-border-color", "#FF000000")
        set("sub-border-size", if (style.edge == SubtitleEdgeOption.OUTLINE) "3" else "0")
        set("sub-shadow-offset", if (style.edge == SubtitleEdgeOption.SHADOW) "2" else "0")
        set("sub-shadow-color", "#C0000000")
        val alpha = (style.background.alpha * 255).toInt()
        set("sub-back-color", "#%02X000000".format(alpha))
        set("sub-border-style", if (style.background == SubtitleBackgroundOption.NONE) "outline-and-shadow" else "background-box")
    }

    private fun fetchVariants(media: MediaRequest) {
        if (localFileFor(media.uri) != null || !media.isHlsPlaylist() || !media.uri.startsWith("http", ignoreCase = true)) return
        thread(isDaemon = true, name = "mpv-variants") {
            val variants = proxy.fetchVariants(media.uri, media.headers)
            if (currentMedia != media) return@thread
            hlsVariants = variants
            if (variants.size > 1) AppLog.d(TAG, "${variants.size} qualities: ${variants.joinToString { "${it.height}p" }}")
            refreshTracks()
        }
    }

    private fun reopenAtQuality(variant: Int?) {
        val media = currentMedia ?: return
        forcedVariant = variant
        val tracks = _tracks.value
        restoreAudioLanguage = tracks.audio.firstOrNull { it.selected }?.language
        restoreSubtitle = if (tracks.textDisabled) SUBTITLES_OFF else tracks.text.firstOrNull { it.selected }?.language
        restorePending = true
        refreshTracks()
        val position = currentPosition
        currentStartMs = position
        proxyTried = false
        val label = variant?.let { hlsVariants.getOrNull(it)?.height }?.let { "${it}p" } ?: "auto"
        AppLog.d(TAG, "quality $label at ${position}ms")
        if (variant == null) {
            start(media.uri, media.headers, position, _playWhenReady.value, proxied = false)
        } else {
            start(proxy.urlFor(media.uri, media.headers, isPlaylist = true, variant = variant), emptyMap(), position, _playWhenReady.value, proxied = true)
        }
    }

    private fun restoreTrackLanguages() {
        if (!restorePending) return
        restorePending = false
        val tracks = _tracks.value
        restoreAudioLanguage?.let { language ->
            tracks.audio.firstOrNull { it.language == language }?.let { set("aid", it.id.removePrefix("a")) }
        }
        when (val subtitle = restoreSubtitle) {
            SUBTITLES_OFF -> set("sid", "no")
            null -> Unit
            else -> tracks.text.firstOrNull { it.language == subtitle }?.let { set("sid", it.id.removePrefix("t")) }
        }
    }

    private fun MediaRequest.isHlsPlaylist(): Boolean =
        mimeType?.contains("mpegurl", true) == true || uri.substringBefore('?').endsWith(".m3u8", true)

    private fun retryThroughProxy(reason: String): Boolean {
        val media = currentMedia ?: return false
        if (viaProxy || proxyTried || localFileFor(media.uri) != null) return false
        if (!media.uri.startsWith("http", ignoreCase = true)) return false
        proxyTried = true
        AppLog.w(TAG, "$reason directly: trying ${HlsProxy.describe(media.uri)} through the proxy")
        start(proxy.urlFor(media.uri, media.headers, isPlaylist = media.isHlsPlaylist()), emptyMap(), currentStartMs, _playWhenReady.value, proxied = true)
        return true
    }

    override fun stop() {
        command("stop")
        _frame.value = null
        _videoSize.value = null
        _isPlaying.value = false
        _status.value = PlaybackStatus.IDLE
    }

    override fun release() {
        if (!running) return
        running = false
        frameSignal.release()
        mpv.mpv_wakeup(handle)
        eventThread.join(2_000)
        renderThread.join(2_000)
        runCatching { mpv.mpv_terminate_destroy(handle) }
    }

    private fun eventLoop() {
        while (running) {
            val event = MpvEvent(mpv.mpv_wait_event(handle, -1.0))
            if (!running) break
            runCatching { handle(event) }.onFailure { AppLog.w(TAG, "event ${event.id} not handled", it) }
            if (event.id == LibMpv.EVENT_SHUTDOWN) break
        }
    }

    private fun handle(event: MpvEvent) {
        when (event.id) {
            LibMpv.EVENT_PROPERTY_CHANGE -> onProperty(event)
            LibMpv.EVENT_START_FILE -> currentEntryId = event.startEntryId
            LibMpv.EVENT_FILE_LOADED -> {
                applyVolume()
                set("sub-delay", (subtitleOffsetMs / 1000.0).toString())
                pendingSubtitle?.let { subtitle ->
                    pendingSubtitle = null
                    val local = File(subtitle)
                    command("sub-add", if (local.exists()) local.absolutePath else subtitle, if (pendingSubtitleSelected) "select" else "auto")
                }
                refreshTracks()
                restoreTrackLanguages()
            }
            LibMpv.EVENT_PLAYBACK_RESTART -> {
                sawPlaying = true
                if (proxyTried) AppLog.d(TAG, "playing through the proxy")
                updateStatus()
                updateHdrFilter()
            }
            LibMpv.EVENT_END_FILE -> if (event.endEntryId == currentEntryId) onEndFile(event.endReason, event.endError)
            LibMpv.EVENT_LOG_MESSAGE -> onLog(event)
        }
    }

    private fun onProperty(event: MpvEvent) {
        when (event.propertyName) {
            "time-pos" -> event.propertyDouble?.let { if (it > 0) lastTimeMs = (it * 1000).toLong() }
            "duration" -> event.propertyDouble?.let { if (it > 0) lastLengthMs = (it * 1000).toLong() }
            "demuxer-cache-time" -> bufferedMs = ((event.propertyDouble ?: 0.0) * 1000).toLong()
            "pause" -> {
                paused = event.propertyFlag ?: paused
                _playWhenReady.value = !paused
                updateStatus()
            }
            "core-idle" -> {
                coreIdle = event.propertyFlag ?: true
                updateStatus()
            }
            "paused-for-cache" -> {
                pausedForCache = event.propertyFlag ?: false
                updateStatus()
            }
            "speed" -> event.propertyDouble?.let { _speed.value = if (syncRate == 1f) it.toFloat() else userSpeed }
            "dwidth" -> {
                displayWidth = (event.propertyLong ?: 0L).toInt()
                updateVideoSize()
            }
            "dheight" -> {
                displayHeight = (event.propertyLong ?: 0L).toInt()
                updateVideoSize()
            }
            "track-list/count", "vid", "aid", "sid" -> refreshTracks()
            "video-params/gamma", "video-params/dw", "video-params/dh" -> updateHdrFilter()
        }
    }

    private fun updateHdrFilter() = synchronized(filterLock) {
        val gamma = get("video-params/gamma") ?: return@synchronized
        val width = get("video-params/dw")?.toIntOrNull() ?: return@synchronized
        val height = get("video-params/dh")?.toIntOrNull() ?: return@synchronized
        val sideways = (get("video-params/rotate")?.toIntOrNull() ?: 0) % 180 != 0
        val size = if (gamma in HDR_GAMMAS && !hdrFilterUnavailable) hdrFilterSize(width, height, sideways) else null
        if (size != null) {
            val filter = "gpu=w=${size.first}:h=${size.second}:api=egl"
            if (hdrFilter == filter) return@synchronized
            if (mpv.mpv_set_property_string(handle, "vf", filter) >= 0) {
                hdrFilter = filter
                subtitlesInFilter = true
                AppLog.d(TAG, "HDR video ($gamma) converted to SDR with $filter")
                return@synchronized
            }
            hdrFilterUnavailable = true
            AppLog.w(TAG, "HDR video, but the gpu filter could not start: colors are not converted")
        }
        clearHdrFilter()
        if (subtitlesInFilter) {
            subtitlesInFilter = false
            set("vf", "sub")
            set("vf", "")
        }
    }

    private fun clearHdrFilter() = synchronized(filterLock) {
        if (hdrFilter.isEmpty()) return@synchronized
        hdrFilter = ""
        set("vf", "")
    }

    private fun updateVideoSize() {
        val w = displayWidth
        val h = displayHeight
        if (w > 0 && h > 0) _videoSize.value = w to h
    }

    private fun updateStatus() {
        if (ended) return
        _isPlaying.value = sawPlaying && !paused && !coreIdle
        _status.value = when {
            !sawPlaying || pausedForCache -> PlaybackStatus.BUFFERING
            else -> PlaybackStatus.READY
        }
    }

    private fun onEndFile(reason: Int, error: Int) {
        if (reason == LibMpv.END_FILE_STOP || reason == LibMpv.END_FILE_QUIT) return
        _isPlaying.value = false
        val length = lastLengthMs
        val time = lastTimeMs
        val errorText = if (reason == LibMpv.END_FILE_ERROR) runCatching { mpv.mpv_error_string(error) }.getOrDefault("error $error") else null
        val failure = when {
            !sawPlaying || length <= 0L -> "mpv: ${errorText ?: "the stream could not be played"}"
            length - time > BROKEN_OFF_MARGIN_MS && time < length * 0.9 -> {
                brokenAtMs = time
                "mpv: the stream stopped at ${time / 1000}s of ${length / 1000}s"
            }
            else -> null
        }
        if (failure == null) {
            ended = true
            _status.value = PlaybackStatus.ENDED
            _events.tryEmit(PlayerEvent.Ended)
            return
        }
        AppLog.w(TAG, "$failure (played=$sawPlaying, time=$time, length=$length, video=${_videoSize.value}, proxy=$viaProxy)")
        if (brokenAtMs == 0L && !sawPlaying && retryThroughProxy(failure)) return
        _status.value = PlaybackStatus.IDLE
        _events.tryEmit(PlayerEvent.Error(lastMpvError?.let { "$failure ($it)" } ?: failure))
    }

    private fun onLog(event: MpvEvent) {
        val level = event.logLevel.orEmpty()
        val line = "${event.logPrefix.orEmpty()}: ${event.logText.orEmpty().trim()}"
        if ((level == "error" || level == "fatal") && event.logPrefix != "gpu") lastMpvError = line
        if (HDR_FILTER_FAILURES.any { it in line }) {
            synchronized(filterLock) { hdrFilterUnavailable = true }
            AppLog.w(TAG, "the gpu filter does not work here: HDR colors are not converted")
            updateHdrFilter()
        }
        if (line == lastLogLine || logLines >= MAX_LOG_LINES) return
        lastLogLine = line
        logLines++
        AppLog.w("libmpv", "$level $line")
    }

    private fun refreshTracks() {
        val count = get("track-list/count")?.toIntOrNull() ?: 0
        val video = mutableListOf<TrackOption>()
        val audio = mutableListOf<TrackOption>()
        val text = mutableListOf<TrackOption>()
        for (i in 0 until count) {
            val base = "track-list/$i"
            val type = get("$base/type") ?: continue
            val id = get("$base/id") ?: continue
            val selected = get("$base/selected") == "yes"
            val language = get("$base/lang")
            val title = get("$base/title")
            when (type) {
                "video" -> {
                    if (get("$base/albumart") == "yes") continue
                    val w = get("$base/demux-w")?.toIntOrNull() ?: 0
                    val h = get("$base/demux-h")?.toIntOrNull() ?: 0
                    val bitrate = get("$base/demux-bitrate")?.toIntOrNull() ?: get("$base/hls-bitrate")?.toIntOrNull() ?: 0
                    video += TrackOption("v$id", TrackKind.VIDEO, title ?: if (h > 0) "${h}p" else null, language, selected, w, h, bitrate)
                }
                "audio" -> audio += TrackOption("a$id", TrackKind.AUDIO, title, language, selected)
                "sub" -> text += TrackOption("t$id", TrackKind.TEXT, title, language, selected)
            }
        }
        val variants = hlsVariants
        val qualities = if (video.size <= 1 && variants.size > 1) {
            val height = displayHeight
            variants.map { variant ->
                TrackOption(
                    id = "q${variant.index}",
                    kind = TrackKind.VIDEO,
                    label = null,
                    language = null,
                    selected = forcedVariant?.let { it == variant.index } ?: (height > 0 && variant.height == height),
                    width = variant.width,
                    height = variant.height,
                    bitrate = variant.bandwidth,
                )
            }
        } else {
            video
        }
        _tracks.value = PlayerTracks(
            video = qualities,
            audio = audio,
            text = text,
            videoAuto = !videoForced && forcedVariant == null,
            textDisabled = text.none { it.selected },
        )
    }

    private fun renderLoop() {
        val result = PointerByReference()
        val apiType = nativeString("sw")
        val created = mpv.mpv_render_context_create(result, handle, renderParams(LibMpv.RENDER_PARAM_API_TYPE to apiType))
        val context = result.value
        if (created < 0 || context == null) {
            AppLog.w(TAG, "mpv render context not created: ${mpv.mpv_error_string(created)}")
            renderReady.countDown()
            return
        }
        renderStarted = true
        mpv.mpv_render_context_set_update_callback(context, updateCallback, null)
        renderReady.countDown()
        val renderer = FrameRenderer(context)
        try {
            while (running) {
                frameSignal.tryAcquire(100, TimeUnit.MILLISECONDS)
                if (!running) break
                frameSignal.drainPermits()
                val flags = mpv.mpv_render_context_update(context)
                if (flags and LibMpv.RENDER_UPDATE_FRAME != 0L) {
                    runCatching { renderer.render() }.onFailure { AppLog.w(TAG, "frame not rendered", it) }
                }
            }
        } finally {
            mpv.mpv_render_context_set_update_callback(context, null, null)
            mpv.mpv_render_context_free(context)
        }
    }

    private inner class FrameRenderer(private val context: Pointer) {
        private val format = nativeString("bgr0")
        private val size = Memory(8)
        private val stride = Memory(8)
        private var buffer: Memory? = null
        private var bufferOwner: Memory? = null
        private var bytes = ByteArray(0)
        private var width = 0
        private var height = 0
        private val frames = VideoFrameBuffers()

        fun render() {
            var w = displayWidth
            var h = displayHeight
            if (w <= 0 || h <= 0) return
            if (w > MAX_FRAME_WIDTH) {
                h = (h.toLong() * MAX_FRAME_WIDTH / w).toInt()
                w = MAX_FRAME_WIDTH
            }
            val rowBytes = (w * 4 + 63) / 64 * 64
            if (w != width || h != height) {
                width = w
                height = h
                bufferOwner = Memory(rowBytes.toLong() * h + 64)
                buffer = bufferOwner!!.align(64) as Memory
                bytes = ByteArray(rowBytes * h)
            }
            val target = buffer ?: return
            size.setInt(0, w)
            size.setInt(4, h)
            stride.setLong(0, rowBytes.toLong())
            val params = renderParams(
                LibMpv.RENDER_PARAM_SW_SIZE to size,
                LibMpv.RENDER_PARAM_SW_FORMAT to format,
                LibMpv.RENDER_PARAM_SW_STRIDE to stride,
                LibMpv.RENDER_PARAM_SW_POINTER to target,
            )
            val code = mpv.mpv_render_context_render(context, params)
            if (code < 0) return
            target.read(0, bytes, 0, bytes.size)
            _frame.value = frames.frame(bytes, w, h, rowBytes) ?: return
        }
    }

    private fun set(name: String, value: String) {
        if (!running) return
        val code = mpv.mpv_set_property_string(handle, name, value)
        if (code < 0) AppLog.w(TAG, "set $name=$value: ${mpv.mpv_error_string(code)}")
    }

    private fun get(name: String): String? {
        if (!running) return null
        val pointer = mpv.mpv_get_property_string(handle, name) ?: return null
        return try {
            pointer.getString(0, "UTF-8")
        } finally {
            mpv.mpv_free(pointer)
        }
    }

    private fun command(vararg args: String) {
        if (!running) return
        val code = mpv.mpv_command(handle, arrayOf(*args, null))
        if (code < 0) AppLog.w(TAG, "${args.first()}: ${mpv.mpv_error_string(code)}")
    }

    companion object {
        private const val TAG = "MpvPlayerEngine"
        private const val BROKEN_OFF_MARGIN_MS = 60_000L
        private const val MAX_LOG_LINES = 60
        private const val MAX_FRAME_WIDTH = 1920

        private val HDR_GAMMAS = setOf("pq", "hlg")
        private val HDR_FILTER_FAILURES = listOf("Creating filter 'gpu' failed", "Disabling filter gpu")

        internal fun hdrFilterSize(width: Int, height: Int, sideways: Boolean): Pair<Int, Int>? {
            val w = if (sideways) height else width
            val h = if (sideways) width else height
            return when {
                w <= 0 || h <= 0 -> null
                w > MAX_FRAME_WIDTH -> MAX_FRAME_WIDTH to (h.toLong() * MAX_FRAME_WIDTH / w).toInt().coerceAtLeast(1)
                else -> w to h
            }
        }

        private const val SUBTITLES_OFF = "<off>"

        private const val MPV_SUB_FONT_SIZE = 55
        private const val DEFAULT_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Safari/537.36"

        private val bundledMpvDir: File?
            get() = System.getProperty("compose.application.resources.dir")
                ?.let { File(it, "mpv") }
                ?.takeIf { it.isDirectory }

        private val library: LibMpv? by lazy {
            runCatching { LibMpv.load(bundledMpvDir) }
                .onFailure { AppLog.w(TAG, "libmpv not loaded", it) }
                .getOrNull()
        }

        val mpvAvailable: Boolean get() = library != null

        fun create(localFileFor: (String) -> String?, proxy: HlsProxy, config: PlayerConfig): PlayerEngine? {
            val mpv = library ?: return null
            return runCatching {
                useCNumericLocale()
                val handle = mpv.mpv_create() ?: error("mpv_create failed")
                options(config).forEach { (name, value) ->
                    val code = mpv.mpv_set_option_string(handle, name, value)
                    if (code < 0) AppLog.w(TAG, "option $name=$value: ${mpv.mpv_error_string(code)}")
                }
                val init = mpv.mpv_initialize(handle)
                if (init < 0) {
                    mpv.mpv_terminate_destroy(handle)
                    error("mpv_initialize: ${mpv.mpv_error_string(init)}")
                }
                MpvPlayerEngine(mpv, handle, localFileFor, proxy).also {
                    if (!it.renderStarted) {
                        it.release()
                        error("no render context")
                    }
                }
            }.onFailure { AppLog.w(TAG, "libmpv could not start", it) }.getOrNull()
        }

        private fun options(config: PlayerConfig): List<Pair<String, String>> = listOf(
            "vo" to "libmpv",
            "hwdec" to if (config.softwareDecoding) "no" else "auto-copy",
            "idle" to "yes",
            "keep-open" to "no",
            "terminal" to "no",
            "input-default-bindings" to "no",
            "input-vo-keyboard" to "no",
            "osc" to "no",
            "ytdl" to "no",
            "audio-display" to "no",
            "volume-max" to "200",
            "hls-bitrate" to "max",
            "network-timeout" to "30",
            "cache" to "yes",
            "demuxer-max-bytes" to when (config.buffer) {
                BufferSizeOption.SHORT -> "50MiB"
                BufferSizeOption.MEDIUM -> "150MiB"
                BufferSizeOption.LONG -> "400MiB"
            },
            "demuxer-readahead-secs" to when (config.buffer) {
                BufferSizeOption.SHORT -> "15"
                BufferSizeOption.MEDIUM -> "60"
                BufferSizeOption.LONG -> "180"
            },
            "sub-auto" to "no",
            "hdr-compute-peak" to "no",
            "scale" to "bilinear",
            "dscale" to "bilinear",
            "cscale" to "bilinear",
            "dither" to "no",
            "correct-downscaling" to "no",
            "linear-downscaling" to "no",
            "sigmoid-upscaling" to "no",
            "msg-level" to "all=warn",
        )
    }
}

private fun Long.toMpvColor(): String = "#%08X".format(this and 0xFFFFFFFF)
