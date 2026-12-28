package com.rix.mugenx.core.player

import com.rix.mugenx.core.common.AppLog
import com.rix.mugenx.core.common.currentTimeMillis

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rix.mugenx.core.data.PlaybackProgressRepository
import com.rix.mugenx.core.data.ProviderAggregator
import com.rix.mugenx.core.data.SeriesContext
import com.rix.mugenx.core.data.anilist.AniListRepository
import com.rix.mugenx.core.data.kitsu.KitsuRepository
import com.rix.mugenx.core.data.metadata.TitleMetadataRepository
import com.rix.mugenx.core.data.simkl.SimklKind
import com.rix.mugenx.core.data.simkl.SimklRef
import com.rix.mugenx.core.data.simkl.SimklRepository
import com.rix.mugenx.core.data.myanimelist.MyAnimeListRepository
import com.rix.mugenx.core.data.aniskip.AniSkipRepository
import com.rix.mugenx.core.data.aniskip.SkipInterval
import com.rix.mugenx.core.data.aniskip.SkipIntervals
import com.rix.mugenx.core.data.aniskip.SkipType
import com.rix.mugenx.core.model.ExternalIds
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.model.MediaType
import com.rix.mugenx.core.network.AppPreferences
import com.rix.mugenx.core.network.SettingsRepository
import com.rix.mugenx.core.providerapi.PlaybackSource
import com.rix.mugenx.core.providerapi.SubtitleTrack
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.resources.UiText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.time.TimeSource

/**
 * Activity-scoped player ViewModel: what is playing (sources and episode queue), source
 * switching, next/previous episode, periodic saving of the playback position, AniList, MyAnimeList, Kitsu and Simkl
 * progress update once an episode counts as watched, and AniSkip opening/ending intervals for
 * the current episode (prefetched for its neighbours in the queue) with manual or automatic skip.
 * Near the end of an episode with a next one in the queue (from the AniSkip ending, or the last
 * seconds without one) it exposes a NextEpisodePrompt so the controls can offer a "Next episode"
 * button, which can be dismissed for the current episode. With autoplay on, the prompt counts
 * down (only while playing) and then starts the next episode; the end of the video also moves on.
 * Loading the next episode is guarded so the countdown, the end of the video and the buttons
 * never start it twice.
 * A screenshot is the frame given by the video surface, saved with the title, the episode and the
 * position in its name; the session message says where it went, or that it could not be taken.
 */

private const val PROGRESS_SAVE_INTERVAL_MS = 5_000L


private const val SKIP_POLL_INTERVAL_MS = 250L

private const val NEXT_EPISODE_PROMPT_MS = 30_000L

private const val AUTOPLAY_COUNTDOWN_MS = 10_000L

data class NextEpisodePrompt(
    val countdownSeconds: Int?,
    val loading: Boolean = false,
    val nextSeason: String? = null,
)

data class PlaybackSession(
    val item: MediaItem,
    val sources: List<StreamSource>,
    val sourceIndex: Int = 0,
    val queue: List<MediaItem> = emptyList(),
    val queueIndex: Int = -1,
    val queueTitles: List<String> = emptyList(),
    val queueSeasons: List<String> = emptyList(),
    val queueLabels: List<String> = emptyList(),
    val series: MediaItem? = null,
    val version: String? = null,
    val subtitleOffsetMs: Long = 0L,
    val tracking: Tracking? = null,
    val message: UiText? = null,
) {
    val hasNext: Boolean get() = queueIndex in 0 until queue.lastIndex
    val hasPrevious: Boolean get() = queueIndex > 0
    val currentTitle: String? get() = queueTitles.getOrNull(queueIndex)
    val currentSeason: String? get() = queueSeasons.getOrNull(queueIndex)

    val nextStartsSeason: Boolean
        get() = hasNext && queueSeasons.size == queue.size && queueSeasons[queueIndex] != queueSeasons[queueIndex + 1]
}

data class Tracking(
    val aniListId: Int?,
    val episodeNumbers: Map<String, Int>,
    val malId: Int? = null,
    val externalIds: ExternalIds = ExternalIds(),
    val seasonNumbers: Map<String, Int> = emptyMap(),
) {
    companion object {
        fun from(ids: ExternalIds?, episodeNumbers: Map<String, Int>, seasonNumbers: Map<String, Int> = emptyMap()): Tracking? =
            ids?.let { Tracking(it.aniList, episodeNumbers, it.myAnimeList, it, seasonNumbers) }
    }
}

data class SleepTimer(val endsAtEpochMillis: Long? = null, val endOfEpisode: Boolean = false)

class AppPlayerViewModel(
    private val playerController: PlayerController,
    private val playbackProgressRepository: PlaybackProgressRepository,
    private val settingsRepository: SettingsRepository,
    private val aggregator: ProviderAggregator,
    private val aniListRepository: AniListRepository,
    private val myAnimeListRepository: MyAnimeListRepository,
    private val kitsuRepository: KitsuRepository,
    private val simklRepository: SimklRepository,
    private val metadataRepository: TitleMetadataRepository,
    private val aniSkipRepository: AniSkipRepository,
    private val sharedPlayback: SharedPlayback,
    private val screenshots: ScreenshotRepository,
) : ViewModel() {

    private val trackedItems = mutableSetOf<String>()
    private val malTrackedItems = mutableSetOf<String>()
    private val kitsuTrackedItems = mutableSetOf<String>()
    private val simklTrackedItems = mutableSetOf<String>()

    val nowPlaying: StateFlow<NowPlaying?> = playerController.nowPlaying
    val isExpanded: StateFlow<Boolean> = playerController.isExpanded
    val preferences: StateFlow<AppPreferences> = settingsRepository.preferences

    private val watchedFraction: Float get() = preferences.value.watchedPercent / 100f
    val playerFlow: StateFlow<AppPlayer> = playerController.player
    val player: AppPlayer get() = playerController.player.value

    private val _session = MutableStateFlow<PlaybackSession?>(null)
    val session: StateFlow<PlaybackSession?> = _session.asStateFlow()

    private var progressJob: Job? = null

    private val failedSources = mutableSetOf<Int>()

    private val skipTimes = MutableStateFlow<Map<String, List<SkipInterval>>>(emptyMap())
    private val _activeSkip = MutableStateFlow<SkipInterval?>(null)
    val activeSkip: StateFlow<SkipInterval?> = _activeSkip.asStateFlow()
    private val autoSkipped = mutableSetOf<SkipType>()
    private var skipJob: Job? = null

    val skipIntervals: StateFlow<List<SkipInterval>> = combine(_session, skipTimes) { s, times ->
        s?.let { times[it.item.id] }.orEmpty()
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _nextEpisode = MutableStateFlow<NextEpisodePrompt?>(null)
    val nextEpisode: StateFlow<NextEpisodePrompt?> = _nextEpisode.asStateFlow()
    private var nextPromptDismissed = false
    private var autoplayRemainingMs: Long? = null
    private var autoAdvanced = false
    private var episodeJob: Job? = null
    private var completeCurrent = false
    private val loadingEpisode: Boolean get() = episodeJob?.isActive == true

    private val _sleepTimer = MutableStateFlow<SleepTimer?>(null)
    val sleepTimer: StateFlow<SleepTimer?> = _sleepTimer.asStateFlow()
    private var sleepJob: Job? = null

    private var screenshotJob: Job? = null

    fun setSleepTimer(minutes: Int) {
        sleepJob?.cancel()
        val durationMs = minutes * 60_000L
        _sleepTimer.value = SleepTimer(endsAtEpochMillis = currentTimeMillis() + durationMs)
        sleepJob = viewModelScope.launch {
            delay(durationMs)
            player.pause()
            _sleepTimer.value = null
        }
    }

    fun sleepAtEndOfEpisode() {
        sleepJob?.cancel()
        _sleepTimer.value = SleepTimer(endOfEpisode = true)
    }

    fun cancelSleepTimer() {
        sleepJob?.cancel()
        _sleepTimer.value = null
    }

    private fun onEnded() {
        viewModelScope.launch {
            saveProgressNow()
            markWatchedOnTrackers()
            if (_sleepTimer.value?.endOfEpisode == true) {
                _sleepTimer.value = null
            } else if (preferences.value.autoplayNext && !sharedPlayback.following.value) {
                autoAdvance()
            }
        }
    }

    private fun onPlayerError(errorMessage: String) {
        val s = _session.value ?: return
        failedSources += s.sourceIndex
        val next = s.sources.indices.firstOrNull { it !in failedSources }
        val failedName = s.sources[s.sourceIndex].label?.let(UiText::Raw) ?: UiText.Res(Res.string.player_source_n, s.sourceIndex + 1)
        if (next != null) {
            val nextName = s.sources[next].label?.let(UiText::Raw) ?: UiText.Res(Res.string.player_source_n, next + 1)
            _session.value = s.copy(sourceIndex = next, message = UiText.Res(Res.string.player_source_failed_next, failedName, nextName))
            playerController.switchSource(s.sources[next])
        } else {
            _session.value = s.copy(message = UiText.Res(Res.string.player_cannot_play, errorMessage))
        }
    }

    init {
        playerController.setProgressSaver { saveProgressNow() }
        viewModelScope.launch {
            playerController.player.collectLatest { p ->
                p.events.collect { event ->
                    when (event) {
                        PlayerEvent.Ended -> onEnded()
                        is PlayerEvent.Error -> onPlayerError(event.message)
                    }
                }
            }
        }
    }

    fun play(
        item: MediaItem,
        uri: String,
        mimeType: String?,
        subtitles: List<SubtitleTrack> = emptyList(),
        headers: Map<String, String> = emptyMap(),
    ) = playSources(item, listOf(StreamSource(uri, mimeType, headers, subtitles)))

    fun playSources(
        item: MediaItem,
        sources: List<StreamSource>,
        queue: List<MediaItem> = emptyList(),
        queueIndex: Int = -1,
        tracking: Tracking? = null,
        queueTitles: List<String> = emptyList(),
        queueSeasons: List<String> = emptyList(),
        queueLabels: List<String> = emptyList(),
        series: MediaItem? = null,
        version: String? = null,
        fromStart: Boolean = false,
    ) {
        if (sources.isEmpty()) return
        viewModelScope.launch {
            saveProgressNow()
            completeCurrent = false
            val resumeMs = if (fromStart) 0L else playbackProgressRepository.resumePositionMs(item)
            failedSources.clear()
            playerController.setSubtitleOffset(0L)
            _session.value = PlaybackSession(
                item = item,
                sources = sources,
                queue = queue,
                queueIndex = queueIndex,
                queueTitles = queueTitles,
                queueSeasons = queueSeasons,
                queueLabels = queueLabels,
                series = series,
                version = version,
                tracking = tracking,
            )
            autoSkipped.clear()
            _activeSkip.value = null
            nextPromptDismissed = false
            autoplayRemainingMs = null
            autoAdvanced = false
            _nextEpisode.value = null
            loadSkipTimes(item, queue, queueIndex, tracking)
            playerController.play(
                providerId = item.sourceProviderId,
                itemId = item.id,
                title = item.title,
                source = sources.first(),
                startPositionMs = resumeMs,
                playbackSpeed = settingsRepository.preferences.value.playbackSpeed,
                item = item,
            )
            startProgressTracking()
            startSkipTracking()
        }
    }

    fun skip() {
        val interval = _activeSkip.value ?: return
        player.seekTo(SkipIntervals.effectiveEnd(interval, player.duration))
        _activeSkip.value = null
    }

    private fun loadSkipTimes(item: MediaItem, queue: List<MediaItem>, queueIndex: Int, tracking: Tracking?) {
        if (tracking == null) return
        val targets = listOfNotNull(item, queue.getOrNull(queueIndex + 1), queue.getOrNull(queueIndex - 1))
            .filter { it.id !in skipTimes.value }
        if (targets.isEmpty()) return
        viewModelScope.launch {
            val malId = aniSkipRepository.resolveMalId(tracking.malId, tracking.aniListId) ?: return@launch
            targets.forEach { target ->
                val episode = tracking.episodeNumbers[target.id] ?: return@forEach
                val intervals = aniSkipRepository.skipTimes(malId, episode)
                skipTimes.value = skipTimes.value + (target.id to intervals)
            }
        }
    }

    private fun startSkipTracking() {
        skipJob?.cancel()
        skipJob = viewModelScope.launch {
            var lastTick = TimeSource.Monotonic.markNow()
            while (isActive) {
                delay(SKIP_POLL_INTERVAL_MS)
                val elapsed = lastTick.elapsedNow().inWholeMilliseconds
                lastTick = TimeSource.Monotonic.markNow()
                val s = _session.value ?: continue
                val intervals = skipTimes.value[s.item.id].orEmpty()
                val active = SkipIntervals.activeAt(intervals, player.currentPosition, player.duration)
                updateNextEpisodePrompt(s, intervals, elapsed)
                val autoSkip = preferences.value.aniSkipAuto && !sharedPlayback.following.value
                if (active != null && autoSkip && player.isPlaying.value && autoSkipped.add(active.type)) {
                    _activeSkip.value = active
                    skip()
                    val message = when (active.type) {
                        SkipType.OPENING -> Res.string.player_skipped_opening
                        SkipType.ENDING -> Res.string.player_skipped_ending
                        SkipType.RECAP -> Res.string.player_skipped_recap
                    }
                    _session.value = _session.value?.copy(message = UiText.Res(message))
                    continue
                }
                _activeSkip.value = active
            }
        }
    }

    private fun nextEpisodeWindow(session: PlaybackSession, intervals: List<SkipInterval>): Long? {
        if (!session.hasNext || nextPromptDismissed) return null
        val duration = player.duration
        if (duration <= 0) return null
        val position = player.currentPosition
        val ending = intervals.firstOrNull { it.type == SkipType.ENDING }
        val show = (ending != null && position >= ending.startMs) || duration - position <= NEXT_EPISODE_PROMPT_MS
        return if (show) (duration - position).coerceAtLeast(0L) else null
    }

    private fun isNearEnd(intervals: List<SkipInterval>): Boolean {
        val duration = player.duration
        if (duration <= 0) return false
        val position = player.currentPosition
        val ending = intervals.firstOrNull { it.type == SkipType.ENDING }
        return duration - position <= NEXT_EPISODE_PROMPT_MS ||
            (ending != null && position >= ending.startMs) ||
            position >= duration * watchedFraction
    }

    private fun completeCurrentIfNearEnd() {
        val s = _session.value ?: return
        if (!isNearEnd(skipTimes.value[s.item.id].orEmpty())) return
        completeCurrent = true
        viewModelScope.launch {
            saveProgressNow()
            markWatchedOnTrackers()
        }
    }

    private fun updateNextEpisodePrompt(session: PlaybackSession, intervals: List<SkipInterval>, elapsedMs: Long) {
        val left = nextEpisodeWindow(session, intervals)
        if (left == null) {
            autoplayRemainingMs = null
            _nextEpisode.value = null
            return
        }
        val countdownMs = if (preferences.value.autoplayNext) {
            val previous = autoplayRemainingMs
            val remaining = when {
                previous == null -> AUTOPLAY_COUNTDOWN_MS
                player.isPlaying.value && !loadingEpisode -> (previous - elapsedMs).coerceAtLeast(0L)
                else -> previous
            }
            autoplayRemainingMs = remaining
            if (remaining == 0L) autoAdvance()
            minOf(remaining, left)
        } else {
            autoplayRemainingMs = null
            null
        }
        _nextEpisode.value = NextEpisodePrompt(
            countdownSeconds = countdownMs?.let { ((it + 999) / 1000).toInt() },
            loading = loadingEpisode,
            nextSeason = if (session.nextStartsSeason) session.queueSeasons[session.queueIndex + 1] else null,
        )
    }

    private fun autoAdvance() {
        val s = _session.value ?: return
        if (!s.hasNext || autoAdvanced || loadingEpisode || sharedPlayback.following.value) return
        if (_sleepTimer.value?.endOfEpisode == true) {
            autoAdvanced = true
            _sleepTimer.value = null
            completeCurrentIfNearEnd()
            player.pause()
            return
        }
        autoAdvanced = true
        completeCurrentIfNearEnd()
        playQueueIndex(s.queueIndex + 1)
    }

    fun dismissNextEpisode() {
        nextPromptDismissed = true
        autoplayRemainingMs = null
        _nextEpisode.value = null
    }

    fun selectSource(index: Int) {
        val s = _session.value ?: return
        val source = s.sources.getOrNull(index) ?: return
        failedSources.clear()
        _session.value = s.copy(sourceIndex = index, message = null)
        playerController.switchSource(source)
    }

    fun playNext() {
        val s = _session.value ?: return
        if (!s.hasNext) return
        completeCurrentIfNearEnd()
        playQueueIndex(s.queueIndex + 1)
    }

    fun playPrevious() {
        val s = _session.value ?: return
        playQueueIndex(s.queueIndex - 1)
    }

    fun playQueueIndex(index: Int) {
        val s = _session.value ?: return
        if (index == s.queueIndex) return
        val next = s.queue.getOrNull(index) ?: return
        episodeJob?.cancel()
        episodeJob = viewModelScope.launch {
            _nextEpisode.value = _nextEpisode.value?.copy(loading = true)
            val sources = aggregator.loadLinks(next).filterIsInstance<PlaybackSource.Media3Playable>().map { it.toStreamSource() }
            if (sources.isEmpty()) {
                _session.value = _session.value?.copy(message = UiText.Res(Res.string.player_no_video_for, next.title))
                _nextEpisode.value = _nextEpisode.value?.copy(loading = false)
                return@launch
            }
            playSources(next, sources, s.queue, index, s.tracking, s.queueTitles, s.queueSeasons, s.queueLabels, s.series, s.version)
        }
    }

    fun addSubtitle(track: SubtitleTrack) = playerController.addSubtitle(track)

    fun shiftSubtitles(deltaMs: Long) {
        val s = _session.value ?: return
        val offset = s.subtitleOffsetMs + deltaMs
        _session.value = s.copy(subtitleOffsetMs = offset)
        playerController.setSubtitleOffset(offset)
    }

    fun resetSubtitleOffset() = shiftSubtitles(-(_session.value?.subtitleOffsetMs ?: 0L))

    fun takeScreenshot(captureFrame: suspend () -> ByteArray?) {
        val playing = nowPlaying.value ?: return
        if (screenshotJob?.isActive == true) return
        val current = _session.value
        val episode = listOfNotNull(current?.currentSeason, current?.currentTitle).distinct().joinToString(" ").ifEmpty { null }
        val name = screenshotName(playing.title, episode, player.currentPosition)
        screenshotJob = viewModelScope.launch {
            val message = try {
                val png = captureFrame()
                if (png == null) UiText.Res(Res.string.player_screenshot_failed)
                else UiText.Res(Res.string.player_screenshot_saved, screenshots.save(png, name))
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                AppLog.w("Screenshot", "not saved", error)
                UiText.Res(Res.string.player_screenshot_failed)
            }
            _session.value = _session.value?.copy(message = message)
        }
    }

    fun clearMessage() {
        _session.value = _session.value?.copy(message = null)
    }

    fun expand() = playerController.expand()

    fun collapse() {
        playerController.collapse()
        viewModelScope.launch { saveProgressNow() }
    }

    fun stop() {
        playerController.collapse()
        viewModelScope.launch { stopAndSave() }
    }

    suspend fun stopAndSave() {
        saveProgressNow()
        progressJob?.cancel()
        skipJob?.cancel()
        episodeJob?.cancel()
        _activeSkip.value = null
        _nextEpisode.value = null
        _session.value = null
        trackedItems.clear()
        malTrackedItems.clear()
        kitsuTrackedItems.clear()
        simklTrackedItems.clear()
        playerController.stop()
    }

    private fun startProgressTracking() {
        progressJob?.cancel()
        progressJob = viewModelScope.launch {
            while (isActive) {
                delay(PROGRESS_SAVE_INTERVAL_MS)
                saveProgressNow()
                val duration = player.duration
                if (duration > 0 && player.currentPosition >= duration * watchedFraction) markWatchedOnTrackers()
            }
        }
    }

    private fun markWatchedOnTrackers() {
        markWatchedOnAniList()
        markWatchedOnMyAnimeList()
        markWatchedOnKitsu()
        markWatchedOnSimkl()
    }

    private fun markWatchedOnSimkl() {
        val s = _session.value ?: return
        if (!preferences.value.simklAutoProgress || !simklRepository.enabled || simklRepository.user.value == null) return
        val title = s.series ?: s.item
        if (title.type == MediaType.EPISODE || !simklTrackedItems.add(s.item.id)) return
        viewModelScope.launch {
            runCatching {
                val known = SimklRef.from(s.tracking?.externalIds, title.type)
                val match = if (known?.kind == SimklKind.ANIME || title.type == MediaType.ANIME) null else metadataRepository.match(title)
                val ref = known ?: SimklRef.from(match?.tmdbId?.let { ExternalIds(tmdb = "${match.kind}/$it") }, title.type) ?: return@launch
                val seasons = s.tracking?.seasonNumbers.orEmpty()
                val season = match?.season.takeIf { seasons.values.toSet() == setOf(1) } ?: seasons[s.item.id]
                val episode = if (ref.kind == SimklKind.MOVIE) 1 else s.tracking?.episodeNumbers?.get(s.item.id) ?: return@launch
                simklRepository.markWatched(ref, season, episode)
            }.onFailure {
                simklTrackedItems.remove(s.item.id)
                _session.value = _session.value?.copy(message = UiText.from(it, Res.string.simkl_error_unavailable))
            }
        }
    }

    private fun markWatchedOnKitsu() {
        val s = _session.value ?: return
        val tracking = s.tracking ?: return
        if (!preferences.value.kitsuAutoProgress || kitsuRepository.user.value == null) return
        val episode = tracking.episodeNumbers[s.item.id] ?: return
        if (!kitsuTrackedItems.add(s.item.id)) return
        viewModelScope.launch {
            runCatching {
                val malId = aniSkipRepository.resolveMalId(tracking.malId, tracking.aniListId)
                kitsuRepository.markWatched(malId, tracking.aniListId, episode)
            }.onFailure {
                kitsuTrackedItems.remove(s.item.id)
                _session.value = _session.value?.copy(message = UiText.from(it, Res.string.kitsu_error_unavailable))
            }
        }
    }

    private fun markWatchedOnMyAnimeList() {
        val s = _session.value ?: return
        val tracking = s.tracking ?: return
        if (!preferences.value.myAnimeListAutoProgress || myAnimeListRepository.user.value == null) return
        val episode = tracking.episodeNumbers[s.item.id] ?: return
        if (!malTrackedItems.add(s.item.id)) return
        viewModelScope.launch {
            runCatching {
                val malId = aniSkipRepository.resolveMalId(tracking.malId, tracking.aniListId) ?: return@launch
                myAnimeListRepository.markWatched(malId, episode)
            }.onFailure {
                malTrackedItems.remove(s.item.id)
                _session.value = _session.value?.copy(message = UiText.from(it, Res.string.mal_error_unavailable))
            }
        }
    }

    private fun markWatchedOnAniList() {
        val s = _session.value ?: return
        val tracking = s.tracking ?: return
        val aniListId = tracking.aniListId ?: return
        if (!preferences.value.aniListAutoProgress || aniListRepository.user.value == null) return
        val episode = tracking.episodeNumbers[s.item.id] ?: return
        if (!trackedItems.add(s.item.id)) return
        viewModelScope.launch {
            runCatching { aniListRepository.markWatched(aniListId, episode) }
                .onFailure {
                    trackedItems.remove(s.item.id)
                    _session.value = _session.value?.copy(message = UiText.from(it, Res.string.anilist_error_unavailable))
                }
        }
    }

    override fun onCleared() {
        playerController.setProgressSaver(null)
        super.onCleared()
    }

    private suspend fun saveProgressNow() {
        val s = _session.value ?: return
        if (settingsRepository.preferences.value.incognito) return
        val duration = player.duration
        if (duration <= 0) return
        val position = if (completeCurrent) duration else player.currentPosition
        val context = s.series?.let { SeriesContext(it, s.version, s.queueLabels.getOrNull(s.queueIndex)) }
        playbackProgressRepository.save(s.item, position, duration, context)
    }

}

fun PlaybackSource.Media3Playable.toStreamSource(): StreamSource {
    val details = listOfNotNull(
        label,
        quality?.let { "${it}p" },
    )
    return StreamSource(uri, mimeType, headers, subtitles, details.joinToString(" · ").ifEmpty { null })
}
