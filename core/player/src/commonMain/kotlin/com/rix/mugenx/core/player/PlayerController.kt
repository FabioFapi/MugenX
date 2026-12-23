package com.rix.mugenx.core.player

import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.network.SettingsRepository
import com.rix.mugenx.core.providerapi.SubtitleTrack
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The app's single player, which outlives navigation so the mini player keeps playing across
 * tabs. Builds the platform engine ([PlayerEngineFactory]: ExoPlayer, wrapped for Google Cast, on
 * Android; VLC on desktop) and rebuilds it when the decoder or buffering settings change; applies
 * stream headers, the subtitle offset and style, and the preferred audio and subtitle languages
 * (when a new video starts).
 */

data class NowPlaying(
    val providerId: String,
    val itemId: String,
    val title: String,
    val uri: String,
    val mimeType: String?,
    val item: MediaItem? = null,
)

data class StreamSource(
    val uri: String,
    val mimeType: String?,
    val headers: Map<String, String> = emptyMap(),
    val subtitles: List<SubtitleTrack> = emptyList(),
    val label: String? = null,
)

class PlayerController(
    private val engineFactory: PlayerEngineFactory,
    private val settingsRepository: SettingsRepository,
    private val streamHeaders: StreamHeaders,
    private val volumeOutput: VolumeOutput,
) {
    private var subtitleOffsetMs = 0L

    private var builtWith: PlayerConfig = currentConfig()

    private val _volume = MutableStateFlow(if (volumeOutput.saved) settingsRepository.preferences.value.playerVolume else 1f)
    val volume: StateFlow<Float> = _volume.asStateFlow()

    val currentVolume: Float get() = _volume.value

    private var lastAudibleVolume = 1f

    private val _player = MutableStateFlow(engineFactory.create(builtWith))
    val player: StateFlow<PlayerEngine> = _player.asStateFlow()

    init {
        syncVolume()
        applyVolume(_player.value)
        lastAudibleVolume = _volume.value.takeIf { it > 0f } ?: 1f
    }

    val maxVolume: Float get() = _player.value.maxVolumeBoost.coerceAtLeast(1f)

    fun setVolume(level: Float) {
        val next = level.coerceIn(0f, maxVolume)
        if (next > 0f) lastAudibleVolume = next
        if (next == _volume.value) return
        _volume.value = next
        applyVolume(_player.value)
        if (volumeOutput.saved) settingsRepository.setPlayerVolume(next)
    }

    fun toggleMute() {
        setVolume(if (_volume.value > 0f) 0f else lastAudibleVolume.coerceAtLeast(MIN_UNMUTED_VOLUME))
    }

    fun syncVolume() {
        val outside = volumeOutput.read(_volume.value) ?: return
        _volume.value = outside.coerceIn(0f, maxVolume)
        _player.value.volumeBoost = _volume.value.coerceAtLeast(1f)
    }

    private fun applyVolume(engine: PlayerEngine) {
        volumeOutput.apply(_volume.value.coerceIn(0f, engine.maxVolumeBoost.coerceAtLeast(1f)), engine)
    }

    private fun endSessionBoost() {
        if (!volumeOutput.boostEndsWithPlayer || _volume.value <= 1f) return
        _volume.value = 1f
        applyVolume(_player.value)
    }

    private val _nowPlaying = MutableStateFlow<NowPlaying?>(null)
    val nowPlaying: StateFlow<NowPlaying?> = _nowPlaying.asStateFlow()

    private val _isExpanded = MutableStateFlow(false)
    val isExpanded: StateFlow<Boolean> = _isExpanded.asStateFlow()

    private var extraSubtitles: List<SubtitleTrack> = emptyList()
    private var current: Pair<NowPlaying, StreamSource>? = null

    fun play(
        providerId: String,
        itemId: String,
        title: String,
        source: StreamSource,
        startPositionMs: Long = 0L,
        playbackSpeed: Float = 1f,
        item: MediaItem? = null,
    ) {
        rebuildIfSettingsChanged()
        extraSubtitles = emptyList()
        val playing = NowPlaying(providerId, itemId, title, source.uri, source.mimeType, item)
        current = playing to source
        _nowPlaying.value = playing
        load(startPositionMs, playWhenReady = true, firstLoad = true)
        player.value.setSpeed(playbackSpeed)
        _isExpanded.value = true
    }

    fun switchSource(source: StreamSource) {
        val (playing, _) = current ?: return
        val position = player.value.currentPosition
        current = playing.copy(uri = source.uri, mimeType = source.mimeType) to source
        _nowPlaying.value = current!!.first
        load(position, playWhenReady = player.value.playWhenReady.value)
    }

    fun addSubtitle(track: SubtitleTrack) {
        extraSubtitles = extraSubtitles + track
        load(player.value.currentPosition, playWhenReady = player.value.playWhenReady.value)
    }

    val subtitleOffset: Long get() = subtitleOffsetMs

    val currentSource: StreamSource? get() = current?.second

    fun setSubtitleOffset(offsetMs: Long) {
        if (subtitleOffsetMs == offsetMs) return
        subtitleOffsetMs = offsetMs
        player.value.setSubtitleOffset(offsetMs)
        if (current != null) load(player.value.currentPosition, playWhenReady = player.value.playWhenReady.value)
    }

    private fun load(positionMs: Long, playWhenReady: Boolean, firstLoad: Boolean = false) {
        val (playing, source) = current ?: return
        streamHeaders.setActive(source.uri, source.headers)
        syncVolume()
        applyVolume(player.value)
        val preferences = settingsRepository.preferences.value
        player.value.setSubtitleStyle(preferences.subtitleStyle)
        val request = MediaRequest(
            uri = source.uri,
            mimeType = source.mimeType,
            title = playing.title,
            headers = source.headers,
            subtitles = source.subtitles + extraSubtitles,
            trackPreferences = TrackPreferences(
                audioLanguage = preferences.preferredAudioLanguage,
                subtitleLanguage = preferences.preferredSubtitleLanguage,
            ),
            firstLoad = firstLoad,
        )
        player.value.load(request, positionMs, playWhenReady)
    }

    fun expand() {
        if (_nowPlaying.value != null) _isExpanded.value = true
    }

    fun collapse() {
        _isExpanded.value = false
    }

    private var progressSaver: (suspend () -> Unit)? = null

    fun setProgressSaver(saver: (suspend () -> Unit)?) {
        progressSaver = saver
    }

    suspend fun saveProgress() {
        progressSaver?.invoke()
    }

    fun stop() {
        player.value.stop()
        endSessionBoost()
        current = null
        _nowPlaying.value = null
        _isExpanded.value = false
    }

    private fun currentConfig() = settingsRepository.preferences.value.let { PlayerConfig(it.bufferSize, it.preferSoftwareDecoding) }

    private fun rebuildIfSettingsChanged() {
        val wanted = currentConfig()
        if (wanted == builtWith) return
        val old = _player.value
        old.stop()
        old.release()
        builtWith = wanted
        _player.value = engineFactory.create(wanted).also {
            it.setSubtitleOffset(subtitleOffsetMs)
            applyVolume(it)
        }
    }

    private companion object {
        const val MIN_UNMUTED_VOLUME = 0.25f
    }
}
