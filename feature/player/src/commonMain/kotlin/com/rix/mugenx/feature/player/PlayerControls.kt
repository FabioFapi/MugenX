@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rix.mugenx.feature.player

import com.rix.mugenx.feature.player.components.trackLabel
import com.rix.mugenx.feature.player.components.formatSpeed
import com.rix.mugenx.feature.player.components.MAX_SPEED
import com.rix.mugenx.feature.player.components.MIN_SPEED
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import org.jetbrains.compose.resources.getString
import com.rix.mugenx.core.common.formatSignedDecimal
import com.rix.mugenx.core.player.TrackOption
import com.rix.mugenx.core.ui.shortcut.digitOf
import com.rix.mugenx.core.ui.shortcut.AppShortcut
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.key
import com.rix.mugenx.core.player.AppPlayer
import com.rix.mugenx.core.player.PlaybackStatus
import com.rix.mugenx.core.player.PlayerController
import org.koin.compose.koinInject
import androidx.lifecycle.compose.LifecycleResumeEffect

import com.rix.mugenx.core.ui.platform.BackPriority
import com.rix.mugenx.core.ui.platform.PlatformBackHandler

import org.jetbrains.compose.resources.StringResource
import com.rix.mugenx.core.ui.device.LocalIsDesktop
import com.rix.mugenx.core.ui.device.LocalIsTv
import com.rix.mugenx.core.ui.component.TvSafeHorizontal
import com.rix.mugenx.core.ui.component.TvSafeVertical
import com.rix.mugenx.core.ui.device.LocalWindowFullscreen
import com.rix.mugenx.core.ui.device.WindowFullscreen
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import com.rix.mugenx.core.player.SleepTimer
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeDown
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.foundation.layout.width
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.VideoSettings
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconToggleButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rix.mugenx.core.data.aniskip.SkipInterval
import com.rix.mugenx.core.data.aniskip.SkipType
import com.rix.mugenx.core.network.ResizeModeOption
import com.rix.mugenx.core.player.NextEpisodePrompt
import com.rix.mugenx.core.player.PlaybackSession
import com.rix.mugenx.core.providerapi.SubtitleTrack
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.ui.text.asString
import com.rix.mugenx.feature.player.components.BufferingIndicator
import com.rix.mugenx.feature.player.components.CenterHint
import com.rix.mugenx.feature.player.components.DoubleTapSeekOverlay
import com.rix.mugenx.feature.player.components.EpisodesPanelContent
import com.rix.mugenx.feature.player.components.LevelFeedback
import com.rix.mugenx.feature.player.components.LevelIndicator
import com.rix.mugenx.feature.player.components.LevelKind
import com.rix.mugenx.feature.player.components.NextEpisodeButton
import com.rix.mugenx.feature.player.components.PlayerPanel
import com.rix.mugenx.feature.player.components.PlayerSeekBar
import com.rix.mugenx.feature.player.components.QUICK_SKIP_SECONDS
import com.rix.mugenx.feature.player.components.QuickSkipButton
import com.rix.mugenx.feature.player.components.SeekFeedback
import com.rix.mugenx.feature.player.components.SkipButton
import com.rix.mugenx.feature.player.components.SourcesPanelContent
import com.rix.mugenx.feature.player.components.SpeedHoldHint
import com.rix.mugenx.feature.player.components.SpeedPanelContent
import com.rix.mugenx.feature.player.components.TracksPanelContent
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Compose player controls over the video, with a gesture-driven model:
 * tap toggles the controls; double tap on the left or right part seeks, and further taps on the
 * same side keep adding time to the seek bubble; double tap in the middle plays or pauses; long
 * press plays at 2x until released; horizontal drag scrubs; vertical drag on the left changes
 * brightness and on the right volume, each with its own edge bar. The controls show title and
 * episode, previous/next, a buffering spinner, a seek bar with AniSkip segments and remaining time,
 * a quick +85 s skip, "Skip opening/ending" and a "Next episode" prompt near the end. Sources and
 * quality, subtitles and audio, speed and episodes open in side panels; a button, not on TV, saves
 * the frame on screen as a picture. The screen lock blocks
 * every control, gesture and Back until unlocked. Everything follows Material 3 Expressive:
 * shape-morphing icon buttons in several sizes, a play/pause toggle that changes shape with its
 * state, the contained loading indicator while buffering and emphasized typography. Motion uses
 * the theme's expressive springs: the top and bottom bars slide in from their edges, the center
 * buttons scale in, the skip and next episode prompts pop in and follow the controls.
 */

private val BarMarginHorizontal = 16.dp
private val BarMarginVertical = 12.dp

private const val CONTROLS_AUTO_HIDE_MS = 3_500L
private const val HOLD_SPEED = 2f
private const val SEEK_FEEDBACK_MS = 800L
private const val LEVEL_FEEDBACK_MS = 1_200L
private const val HINT_MS = 800L
private const val SKIP_BUTTON_VISIBLE_MS = 5_000L
private const val SWIPE_SEEK_RANGE_MS = 90_000f

private val CONTROLS_TOP_ZONE = 96.dp

private const val VOLUME_STEP = 0.05f

private const val SPEED_KEY_STEP = 0.25f
private const val SUBTITLE_KEY_STEP_MS = 100L

private val SeekShortcuts = setOf(
    AppShortcut.SEEK_BACK, AppShortcut.SEEK_FORWARD, AppShortcut.SEEK_BACK_MINUTE, AppShortcut.SEEK_FORWARD_MINUTE,
    AppShortcut.RESTART, AppShortcut.SEEK_PERCENT, AppShortcut.SKIP,
)
private val CONTROLS_BOTTOM_ZONE = 150.dp
private val CONTROLS_CENTER_HALF_WIDTH = 200.dp
private val CONTROLS_CENTER_HALF_HEIGHT = 56.dp

class PlayerActions(
    val onCollapse: () -> Unit,
    val onSelectSource: (Int) -> Unit,
    val onNext: () -> Unit,
    val onPrevious: () -> Unit,
    val onAddSubtitle: (SubtitleTrack) -> Unit,
    val onShiftSubtitles: (Long) -> Unit,
    val onResetSubtitleOffset: () -> Unit,
    val castButton: @Composable () -> Unit,
    val onSkip: () -> Unit = {},
    val onPlayEpisode: (Int) -> Unit = {},
    val onDismissNextEpisode: () -> Unit = {},
    val onSleepMinutes: (Int) -> Unit = {},
    val onSleepEndOfEpisode: () -> Unit = {},
    val onCancelSleep: () -> Unit = {},
    val onScreenshot: () -> Unit = {},
    val roomButton: @Composable (onOpen: () -> Unit) -> Unit = {},
    val roomPanelTitle: @Composable () -> String = { "" },
    val roomPanel: @Composable () -> Unit = {},
)

private enum class PanelType { SOURCES, TRACKS, SPEED, EPISODES, WATCH_PARTY }

private sealed interface BottomPrompt {
    data object NextEpisode : BottomPrompt
    data class Skip(val type: SkipType) : BottomPrompt
}

private enum class TapZone { LEFT, CENTER, RIGHT }

private fun tapZone(x: Float, width: Int): TapZone = when {
    x < width * 0.4f -> TapZone.LEFT
    x > width * 0.6f -> TapZone.RIGHT
    else -> TapZone.CENTER
}

@Composable
fun PlayerControls(
    player: AppPlayer,
    title: String,
    session: PlaybackSession?,
    gesturesEnabled: Boolean,
    doubleTapSeek: Boolean,
    seekSeconds: Int,
    resizeMode: ResizeModeOption,
    onResizeModeChange: (ResizeModeOption) -> Unit,
    actions: PlayerActions,
    modifier: Modifier = Modifier,
    activeSkip: SkipInterval? = null,
    skipIntervals: List<SkipInterval> = emptyList(),
    nextEpisode: NextEpisodePrompt? = null,
    sleepTimer: SleepTimer? = null,
    showBuffering: Boolean = true,
    swipeSeek: Boolean = true,
    holdToSpeedUp: Boolean = true,
) {
    val levels = rememberPlayerLevels(player)
    val resizeLabels = ResizeModeOption.entries.associateWith { stringResource(it.labelRes()) }
    val seekMs = seekSeconds * 1000L
    val isTv = LocalIsTv.current
    val isDesktop = LocalIsDesktop.current
    val fullscreen = LocalWindowFullscreen.current
    var pointerOverControls by remember { mutableStateOf(false) }
    val volumeControl: PlayerController = koinInject()
    val volumeLevel by volumeControl.volume.collectAsState()
    LifecycleResumeEffect(volumeControl) {
        volumeControl.syncVolume()
        onPauseOrDispose {}
    }

    var visible by remember { mutableStateOf(true) }
    var locked by remember { mutableStateOf(false) }
    var holdingSpeed by remember { mutableStateOf(false) }
    var lastInteraction by remember { mutableIntStateOf(0) }
    var hint by remember { mutableStateOf<String?>(null) }
    var dragHint by remember { mutableStateOf<String?>(null) }
    var seekFeedback by remember { mutableStateOf<SeekFeedback?>(null) }
    var levelFeedback by remember { mutableStateOf<LevelFeedback?>(null) }
    var feedbackCounter by remember { mutableIntStateOf(0) }
    var panel by remember { mutableStateOf<PanelType?>(null) }
    var lastSubtitles by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val playPause = rememberPlayPauseButtonState(player)
    val buffering = rememberIsBuffering(player) && showBuffering
    val focus = remember { FocusRequester() }
    val playFocus = remember { FocusRequester() }
    val centerFocus = remember { FocusRequester() }
    var rootFocused by remember { mutableStateOf(false) }
    var focusControlsRequest by remember { mutableIntStateOf(0) }
    var anyFocused by remember { mutableStateOf(false) }
    val promptFocus = remember { FocusRequester() }
    val motion = MaterialTheme.motionScheme

    fun touch() {
        visible = true
        lastInteraction++
    }

    fun seekBy(direction: Int, seconds: Int = seekSeconds) {
        val current = seekFeedback
        val total = if (current != null && current.direction == direction) current.seconds + seconds else seconds
        feedbackCounter++
        seekFeedback = SeekFeedback(direction, total, feedbackCounter)
        val duration = player.duration.takeIf { it > 0 } ?: Long.MAX_VALUE
        player.seekTo((player.currentPosition + direction * seconds * 1000L).coerceIn(0L, duration))
    }

    fun showLevel(kind: LevelKind, level: Float, max: Float = 1f) {
        feedbackCounter++
        levelFeedback = LevelFeedback(kind, level, feedbackCounter, max)
    }

    fun changeVolume(steps: Int) {
        volumeControl.syncVolume()
        val current = volumeControl.currentVolume
        val ceiling = if (current >= 1f) volumeControl.maxVolume else 1f
        volumeControl.setVolume((current + steps * VOLUME_STEP).coerceIn(0f, ceiling))
        showLevel(LevelKind.VOLUME, volumeControl.currentVolume, volumeControl.maxVolume)
    }

    fun setVolume(level: Float) = volumeControl.setVolume(level)

    fun toggleMute() {
        volumeControl.toggleMute()
        showLevel(LevelKind.VOLUME, volumeControl.currentVolume, volumeControl.maxVolume)
    }

    val currentPlayPause by rememberUpdatedState(playPause)

    fun onPhoneVolumeKey(event: KeyEvent): Boolean {
        if (isTv || isDesktop || locked) return false
        val steps = when (event.key) {
            Key.VolumeUp -> 1
            Key.VolumeDown -> -1
            else -> return false
        }
        if (event.type == KeyEventType.KeyDown) changeVolume(steps)
        return true
    }

    fun showSubtitlesHint(track: TrackOption?, all: List<TrackOption>) {
        scope.launch {
            val name = track?.let { trackLabel(it, getString(Res.string.player_subtitles_n, all.indexOf(it) + 1)) }
            hint = getString(Res.string.player_subtitles) + ": " + (name ?: getString(Res.string.player_none))
        }
    }

    fun quickSkip() {
        val duration = player.duration.takeIf { it > 0 } ?: Long.MAX_VALUE
        player.seekTo((player.currentPosition + QUICK_SKIP_SECONDS * 1000L).coerceAtMost(duration))
        touch()
    }

    fun nextResizeMode() {
        val next = ResizeModeOption.entries[(resizeMode.ordinal + 1) % ResizeModeOption.entries.size]
        onResizeModeChange(next)
        hint = resizeLabels.getValue(next)
        touch()
    }

    fun changeSpeed(speed: Float) {
        player.setSpeed(speed.coerceIn(MIN_SPEED, MAX_SPEED))
        scope.launch { hint = getString(Res.string.player_speed_value, formatSpeed(player.speed.value)) }
    }

    fun toggleSubtitles() {
        val tracks = player.tracks.value
        val shown = tracks.text.firstOrNull { it.selected && !tracks.textDisabled }
        if (shown != null) lastSubtitles = shown.id
        val next = if (shown != null) null else tracks.text.firstOrNull { it.id == lastSubtitles } ?: tracks.text.firstOrNull()
        player.selectTextTrack(next?.id)
        showSubtitlesHint(next, tracks.text)
    }

    fun nextSubtitles() {
        val tracks = player.tracks.value
        val shown = tracks.text.indexOfFirst { it.selected && !tracks.textDisabled }
        val next = tracks.text.getOrNull((shown + 1).mod(tracks.text.size.coerceAtLeast(1)))
        if (next != null) player.selectTextTrack(next.id)
        showSubtitlesHint(next, tracks.text)
    }

    fun nextAudio() {
        val audio = player.tracks.value.audio
        if (audio.isEmpty()) return
        val index = (audio.indexOfFirst { it.selected } + 1).mod(audio.size)
        player.selectAudioTrack(audio[index].id)
        scope.launch { hint = trackLabel(audio[index], getString(Res.string.player_audio_n, index + 1)) }
    }

    fun shiftSubtitles(deltaMs: Long) {
        val offset = (session ?: return).subtitleOffsetMs + deltaMs
        actions.onShiftSubtitles(deltaMs)
        scope.launch { hint = getString(Res.string.player_sync, formatSignedDecimal(offset / 1000.0, 1)) }
    }

    fun togglePanel(shortcut: AppShortcut): Boolean {
        val type = when (shortcut) {
            AppShortcut.EPISODES_PANEL -> PanelType.EPISODES.takeIf { (session?.queue?.size ?: 0) > 1 }
            AppShortcut.TRACKS_PANEL -> PanelType.TRACKS
            AppShortcut.SOURCES_PANEL -> PanelType.SOURCES
            AppShortcut.SPEED_PANEL -> PanelType.SPEED
            AppShortcut.WATCH_PARTY_PANEL -> PanelType.WATCH_PARTY
            else -> null
        } ?: return false
        panel = type.takeIf { it != panel }
        touch()
        return true
    }

    fun onDesktopKey(event: KeyEvent): Boolean {
        if (event.type != KeyEventType.KeyDown || locked) return false
        val shortcut = AppShortcut.ofPlayer(event) ?: return false
        when (shortcut) {
            AppShortcut.PLAY_PAUSE -> {
                currentPlayPause.onClick()
                touch()
            }
            AppShortcut.SEEK_BACK -> seekBy(-1)
            AppShortcut.SEEK_FORWARD -> seekBy(1)
            AppShortcut.SEEK_BACK_MINUTE -> seekBy(-1, seconds = 60)
            AppShortcut.SEEK_FORWARD_MINUTE -> seekBy(1, seconds = 60)
            AppShortcut.RESTART -> player.seekTo(0L)
            AppShortcut.SEEK_PERCENT -> {
                val duration = player.duration
                val digit = digitOf(event.key)
                if (duration <= 0 || digit == null) return false
                player.seekTo(duration * digit / 10)
            }
            AppShortcut.SKIP -> if (activeSkip != null) actions.onSkip() else quickSkip()
            AppShortcut.NEXT_EPISODE -> if (session?.hasNext == true) actions.onNext() else return false
            AppShortcut.PREVIOUS_EPISODE -> if (session?.hasPrevious == true) actions.onPrevious() else return false
            AppShortcut.VOLUME_UP -> changeVolume(1)
            AppShortcut.VOLUME_DOWN -> changeVolume(-1)
            AppShortcut.MUTE -> toggleMute()
            AppShortcut.SPEED_UP -> changeSpeed(player.speed.value + SPEED_KEY_STEP)
            AppShortcut.SPEED_DOWN -> changeSpeed(player.speed.value - SPEED_KEY_STEP)
            AppShortcut.SPEED_RESET -> changeSpeed(1f)
            AppShortcut.SUBTITLES -> toggleSubtitles()
            AppShortcut.NEXT_SUBTITLES -> nextSubtitles()
            AppShortcut.SUBTITLES_EARLIER -> shiftSubtitles(-SUBTITLE_KEY_STEP_MS)
            AppShortcut.SUBTITLES_LATER -> shiftSubtitles(SUBTITLE_KEY_STEP_MS)
            AppShortcut.NEXT_AUDIO -> nextAudio()
            AppShortcut.RESIZE -> nextResizeMode()
            AppShortcut.SCREENSHOT -> actions.onScreenshot()
            AppShortcut.PLAYER_FULLSCREEN -> fullscreen?.toggle() ?: return false
            AppShortcut.COLLAPSE -> actions.onCollapse()
            else -> return togglePanel(shortcut)
        }
        if (shortcut in SeekShortcuts) touch()
        return true
    }

    fun onPanelKey(event: KeyEvent): Boolean {
        if (!isDesktop || panel == null || panel == PanelType.WATCH_PARTY || event.type != KeyEventType.KeyDown) return false
        return AppShortcut.ofPlayer(event)?.let(::togglePanel) == true
    }

    LaunchedEffect(visible, lastInteraction, playPause.showPlay, panel, pointerOverControls) {
        if (visible && !playPause.showPlay && panel == null && !pointerOverControls) {
            delay(CONTROLS_AUTO_HIDE_MS)
            visible = false
        }
    }
    LaunchedEffect(seekFeedback?.id) {
        if (seekFeedback != null) {
            delay(SEEK_FEEDBACK_MS)
            seekFeedback = null
        }
    }
    LaunchedEffect(levelFeedback?.id) {
        if (levelFeedback != null) {
            delay(LEVEL_FEEDBACK_MS)
            levelFeedback = null
        }
    }
    LaunchedEffect(hint) {
        if (hint != null) {
            delay(HINT_MS)
            hint = null
        }
    }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    LaunchedEffect(focusControlsRequest) {
        if (focusControlsRequest == 0) return@LaunchedEffect
        withFrameNanos { }
        runCatching { centerFocus.requestFocus() }
        runCatching { playFocus.requestFocus() }
    }
    LaunchedEffect(panel) {
        if (panel == null && focusControlsRequest > 0 && visible) focusControlsRequest++
        if (panel == null && isDesktop) runCatching { focus.requestFocus() }
    }
    LaunchedEffect(visible, locked) {
        if (!visible || locked) runCatching { focus.requestFocus() }
    }
    LaunchedEffect(anyFocused, isTv) {
        if (!(isTv || isDesktop) || anyFocused) return@LaunchedEffect
        withFrameNanos { }
        if (anyFocused) return@LaunchedEffect
        if (isTv && visible && !locked && panel == null) {
            runCatching { centerFocus.requestFocus() }
            runCatching { playFocus.requestFocus() }
        } else {
            runCatching { focus.requestFocus() }
        }
    }
    PlatformBackHandler(enabled = locked, priority = BackPriority.OVERLAY_PANEL) { touch() }
    PlatformBackHandler(enabled = !locked && panel != null, priority = BackPriority.OVERLAY_PANEL) { panel = null }
    PlatformBackHandler(enabled = isTv && visible && !locked && panel == null, priority = BackPriority.OVERLAY_PANEL) { visible = false }
    PlatformBackHandler(enabled = fullscreen?.isFullscreen == true, priority = BackPriority.FULLSCREEN) {
        fullscreen?.setFullscreen(false)
    }

    var brightness by remember(levels) { mutableFloatStateOf(levels.brightness) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onFocusChanged { anyFocused = it.hasFocus }
            .onPreviewKeyEvent(::onPanelKey)
            .focusGroup()
            .pointerInput(isDesktop) {
                if (!isDesktop) return@pointerInput
                val barTop = CONTROLS_TOP_ZONE.toPx()
                val barBottom = CONTROLS_BOTTOM_ZONE.toPx()
                val centerHalfWidth = CONTROLS_CENTER_HALF_WIDTH.toPx()
                val centerHalfHeight = CONTROLS_CENTER_HALF_HEIGHT.toPx()
                awaitPointerEventScope {
                    var last: Offset? = null
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        when (event.type) {
                            PointerEventType.Move, PointerEventType.Enter -> {
                                val position = event.changes.first().position
                                if (event.type == PointerEventType.Move && position != last) touch()
                                last = position
                                pointerOverControls = position.y < barTop ||
                                    position.y > size.height - barBottom ||
                                    (abs(position.x - size.width / 2f) < centerHalfWidth &&
                                        abs(position.y - size.height / 2f) < centerHalfHeight)
                            }
                            PointerEventType.Exit -> pointerOverControls = false
                        }
                    }
                }
            },
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .focusRequester(focus)
                .onFocusChanged { rootFocused = it.isFocused }
                .focusable()
                .pointerHoverIcon(if (isDesktop && !visible && panel == null) HiddenPointerIcon else PointerIcon.Default)
                .onPreviewKeyEvent { event -> if (isDesktop) onDesktopKey(event) else onPhoneVolumeKey(event) }
                .pointerInput(isDesktop, locked, levels) {
                    if (!isDesktop || locked) return@pointerInput
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            if (event.type != PointerEventType.Scroll) continue
                            val dy = event.changes.firstOrNull()?.scrollDelta?.y ?: 0f
                            if (dy != 0f) {
                                changeVolume(if (dy < 0) 1 else -1)
                                event.changes.forEach { it.consume() }
                            }
                        }
                    }
                }
                .onKeyEvent { event ->
                    val code = event.key
                    if (event.type != KeyEventType.KeyDown || locked) return@onKeyEvent false
                    when (code) {
                        Key.MediaFastForward -> {
                            seekBy(1)
                            touch()
                            return@onKeyEvent true
                        }
                        Key.MediaRewind -> {
                            seekBy(-1)
                            touch()
                            return@onKeyEvent true
                        }
                    }
                    if (visible && !rootFocused) {
                        touch()
                        return@onKeyEvent false
                    }
                    when (code) {
                        Key.DirectionCenter, Key.Enter, Key.NumPadEnter, Key.Spacebar, Key.MediaPlayPause -> {
                            if (visible || isTv) currentPlayPause.onClick()
                            touch()
                            true
                        }
                        Key.DirectionLeft -> {
                            seekBy(-1)
                            touch()
                            true
                        }
                        Key.DirectionRight -> {
                            seekBy(1)
                            touch()
                            true
                        }
                        Key.DirectionUp, Key.DirectionDown -> {
                            touch()
                            if (panel == null) {
                                focusControlsRequest++
                            }
                            true
                        }
                        else -> false
                    }
                }
                .pointerInput(player, locked, doubleTapSeek, seekMs, isDesktop, fullscreen) {
                    if (isDesktop) {
                        detectTapGestures(
                            onTap = {
                                if (!locked) currentPlayPause.onClick()
                                touch()
                            },
                            onDoubleTap = { if (!locked) fullscreen?.toggle() },
                        )
                        return@pointerInput
                    }
                    detectTapGestures(
                        onTap = { offset ->
                            val zone = tapZone(offset.x, size.width)
                            val feedback = seekFeedback
                            val sameSide = feedback != null && zone != TapZone.CENTER &&
                                (feedback.direction > 0) == (zone == TapZone.RIGHT)
                            when {
                                !locked && sameSide -> seekBy(if (zone == TapZone.RIGHT) 1 else -1)
                                visible -> visible = false
                                else -> touch()
                            }
                        },
                        onLongPress = {},
                        onDoubleTap = { offset ->
                            if (locked) {
                                touch()
                                return@detectTapGestures
                            }
                            when (tapZone(offset.x, size.width)) {
                                TapZone.CENTER -> currentPlayPause.onClick()
                                TapZone.LEFT -> if (doubleTapSeek) seekBy(-1) else touch()
                                TapZone.RIGHT -> if (doubleTapSeek) seekBy(1) else touch()
                            }
                        },
                    )
                }
                .pointerInput(player, locked, isDesktop, holdToSpeedUp) {
                    if (locked || isDesktop || !holdToSpeedUp) return@pointerInput
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = true)
                        if (!isLongPress(down)) return@awaitEachGesture
                        val previousSpeed = player.speed.value
                        player.setSpeed(HOLD_SPEED)
                        holdingSpeed = true
                        try {
                            do {
                                val event = awaitPointerEvent()
                            } while (event.changes.any { it.pressed })
                        } finally {
                            player.setSpeed(previousSpeed)
                            holdingSpeed = false
                        }
                    }
                }
                .pointerInput(player, locked, gesturesEnabled, swipeSeek, isDesktop) {
                    if (locked || (!gesturesEnabled && !swipeSeek) || isDesktop) return@pointerInput
                    var horizontal: Boolean? = null
                    var startX = 0f
                    var seekTarget = 0L
                    var startPosition = 0L
                    var leftSide = true
                    var volumeAccumulator = 0f
                    var volumeCeiling = 1f
                    detectDragGestures(
                        onDragStart = { offset ->
                            horizontal = null
                            startX = offset.x
                            startPosition = player.currentPosition
                            seekTarget = startPosition
                            leftSide = offset.x < size.width / 2
                            volumeControl.syncVolume()
                            volumeAccumulator = volumeControl.currentVolume
                            volumeCeiling = if (volumeAccumulator >= 1f) volumeControl.maxVolume else 1f
                        },
                        onDragEnd = {
                            if (horizontal == true && swipeSeek) player.seekTo(seekTarget)
                            horizontal = null
                            dragHint = null
                        },
                        onDragCancel = {
                            horizontal = null
                            dragHint = null
                        },
                        onDrag = { change, drag ->
                            change.consume()
                            if (horizontal == null) horizontal = abs(drag.x) > abs(drag.y)
                            if (if (horizontal == true) !swipeSeek else !gesturesEnabled) {
                            } else if (horizontal == true) {
                                val deltaMs = ((change.position.x - startX) / size.width * SWIPE_SEEK_RANGE_MS).toLong()
                                val duration = player.duration.takeIf { it > 0 } ?: Long.MAX_VALUE
                                seekTarget = (startPosition + deltaMs).coerceIn(0, duration)
                                dragHint = formatTime(seekTarget) + "\n" + (if (deltaMs >= 0) "+" else "−") + formatTime(abs(deltaMs))
                            } else if (leftSide && levels.brightnessSupported) {
                                brightness = (brightness - drag.y / size.height).coerceIn(0.01f, 1f)
                                levels.brightness = brightness
                                showLevel(LevelKind.BRIGHTNESS, brightness)
                            } else {
                                volumeAccumulator = (volumeAccumulator - drag.y / size.height * 1.5f).coerceIn(0f, volumeCeiling)
                                volumeControl.setVolume(volumeAccumulator)
                                showLevel(LevelKind.VOLUME, volumeAccumulator, volumeControl.maxVolume)
                            }
                        },
                    )
                },
        ) {
            DoubleTapSeekOverlay(seekFeedback)
            LevelIndicator(levelFeedback, LevelKind.BRIGHTNESS)
            LevelIndicator(levelFeedback, LevelKind.VOLUME)
            CenterHint(text = dragHint ?: hint, modifier = Modifier.align(Alignment.Center))

            if (buffering && (!visible || locked)) {
                BufferingIndicator(modifier = Modifier.align(Alignment.Center))
            }

            AnimatedVisibility(
                visible = holdingSpeed && !locked,
                enter = slideInVertically(motion.defaultSpatialSpec()) { -it } + fadeIn(motion.defaultEffectsSpec()),
                exit = slideOutVertically(motion.fastSpatialSpec()) { -it } + fadeOut(motion.fastEffectsSpec()),
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 88.dp),
            ) {
                SpeedHoldHint()
            }

            if (locked) {
                AnimatedVisibility(
                    visible = visible,
                    enter = scaleIn(motion.defaultSpatialSpec(), initialScale = 0.8f) + fadeIn(motion.defaultEffectsSpec()),
                    exit = scaleOut(motion.fastSpatialSpec(), targetScale = 0.8f) + fadeOut(motion.fastEffectsSpec()),
                    modifier = Modifier.align(Alignment.CenterStart).windowInsetsPadding(WindowInsets.displayCutout),
                ) {
                    FilledTonalIconButton(
                        onClick = {
                            locked = false
                            touch()
                        },
                        shapes = IconButtonDefaults.shapes(),
                        modifier = Modifier.padding(24.dp).size(IconButtonDefaults.mediumContainerSize()),
                    ) {
                        Icon(
                            Icons.Filled.Lock,
                            contentDescription = stringResource(Res.string.player_unlock),
                            modifier = Modifier.size(IconButtonDefaults.mediumIconSize),
                        )
                    }
                }
            } else {
                AnimatedVisibility(
                    visible = visible,
                    enter = fadeIn(motion.defaultEffectsSpec()),
                    exit = fadeOut(motion.fastEffectsSpec()),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(ControlsScrim)
                            .windowInsetsPadding(WindowInsets.displayCutout)
                            .then(
                                if (isTv) {
                                    Modifier.padding(horizontal = TvSafeHorizontal - BarMarginHorizontal, vertical = TvSafeVertical - BarMarginVertical)
                                } else {
                                    Modifier
                                },
                            ),
                    ) {
                        val hintText =  stringResource(Res.string.player_screen_locked)
                        TopBar(
                            title = title,
                            subtitle = listOfNotNull(session?.currentSeason, session?.currentTitle)
                                .filterNot { part -> title.contains(part, ignoreCase = true) }
                                .distinct()
                                .joinToString(" · ")
                                .ifEmpty { null },
                            hasEpisodes = (session?.queue?.size ?: 0) > 1,
                            actions = actions,
                            onEpisodes = { panel = PanelType.EPISODES },
                            onWatchParty = { panel = PanelType.WATCH_PARTY },
                            onLock = {
                                locked = true
                                panel = null
                                hint = hintText
                                touch()
                            },
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .animateEnterExit(
                                    enter = slideInVertically(motion.defaultSpatialSpec()) { -it },
                                    exit = slideOutVertically(motion.fastSpatialSpec()) { -it },
                                ),
                        )
                        CenterButtons(
                            showPlay = playPause.showPlay,
                            buffering = buffering,
                            onPlayPause = {
                                playPause.onClick()
                                touch()
                            },
                            onRewind = {
                                seekBy(-1)
                                touch()
                            },
                            onForward = {
                                seekBy(1)
                                touch()
                            },
                            session = session,
                            actions = actions,
                            onInteraction = ::touch,
                            playFocusRequester = playFocus,
                            modifier = Modifier
                                .focusRequester(centerFocus)
                                .align(Alignment.Center)
                                .animateEnterExit(
                                    enter = scaleIn(motion.defaultSpatialSpec(), initialScale = 0.85f),
                                    exit = scaleOut(motion.fastSpatialSpec(), targetScale = 0.85f),
                                ),
                        )
                        BottomBar(
                            player = player,
                            skipIntervals = skipIntervals,
                            showQuickSkip = activeSkip == null && nextEpisode == null,
                            onQuickSkip = ::quickSkip,
                            onSources = { panel = PanelType.SOURCES },
                            onTracks = { panel = PanelType.TRACKS },
                            onSpeed = { panel = PanelType.SPEED },
                            onResize = ::nextResizeMode,
                            onScreenshot = {
                                actions.onScreenshot()
                                touch()
                            },
                            onInteraction = ::touch,
                            fullscreen = fullscreen,
                            volume = if (isDesktop) {
                                VolumeState(
                                    level = volumeLevel,
                                    max = volumeControl.maxVolume,
                                    onChange = { level -> setVolume(level); touch() },
                                    onToggleMute = { toggleMute(); touch() },
                                )
                            } else {
                                null
                            },
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .animateEnterExit(
                                    enter = slideInVertically(motion.defaultSpatialSpec()) { it },
                                    exit = slideOutVertically(motion.fastSpatialSpec()) { it },
                                ),
                        )
                    }
                }

                val nextEpisodeHolder = remember { arrayOfNulls<NextEpisodePrompt>(1) }
                if (nextEpisode != null) nextEpisodeHolder[0] = nextEpisode
                val lastNextEpisode = nextEpisodeHolder[0]
                var skipTimedOut by remember { mutableStateOf(false) }
                LaunchedEffect(activeSkip) {
                    skipTimedOut = false
                    if (activeSkip != null) {
                        delay(SKIP_BUTTON_VISIBLE_MS)
                        skipTimedOut = true
                    }
                }
                val prompt = when {
                    nextEpisode != null -> BottomPrompt.NextEpisode
                    activeSkip != null && (visible || !skipTimedOut) -> BottomPrompt.Skip(activeSkip.type)
                    else -> null
                }
                LaunchedEffect(prompt, isTv) {
                    if (!isTv || prompt == null || panel != null) return@LaunchedEffect
                    if (visible && prompt !is BottomPrompt.NextEpisode) return@LaunchedEffect
                    if (visible && !rootFocused) return@LaunchedEffect
                    withFrameNanos { }
                    runCatching { promptFocus.requestFocus() }
                }
                val promptBottom by animateDpAsState(
                    targetValue = (if (visible) 120.dp else 32.dp) + if (isTv && visible) TvSafeVertical - BarMarginVertical else 0.dp,
                    animationSpec = motion.defaultSpatialSpec(),
                    label = "promptBottom",
                )
                AnimatedContent(
                    targetState = prompt,
                    transitionSpec = {
                        (scaleIn(motion.defaultSpatialSpec(), initialScale = 0.8f) + fadeIn(motion.defaultEffectsSpec()))
                            .togetherWith(scaleOut(motion.fastSpatialSpec(), targetScale = 0.8f) + fadeOut(motion.fastEffectsSpec()))
                    },
                    contentAlignment = Alignment.BottomEnd,
                    label = "bottomPrompt",
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .windowInsetsPadding(WindowInsets.displayCutout)
                        .padding(end = if (isTv) TvSafeHorizontal else 24.dp, bottom = promptBottom),
                ) { target ->
                    when (target) {
                        BottomPrompt.NextEpisode -> NextEpisodeButton(
                            countdownSeconds = lastNextEpisode?.countdownSeconds,
                            loading = lastNextEpisode?.loading == true,
                            nextSeason = lastNextEpisode?.nextSeason != null,
                            onPlayNext = {
                                actions.onNext()
                                touch()
                            },
                            onDismiss = actions.onDismissNextEpisode,
                            playModifier = Modifier.focusRequester(promptFocus),
                        )
                        is BottomPrompt.Skip -> SkipButton(
                            type = target.type,
                            onSkip = {
                                actions.onSkip()
                                touch()
                            },
                            modifier = Modifier.focusRequester(promptFocus),
                        )
                        null -> Spacer(Modifier)
                    }
                }
            }

            session?.message?.let { message ->
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.inverseSurface,
                    contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = 80.dp, start = 24.dp, end = 24.dp),
                ) {
                    Text(
                        text = message.asString(),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    )
                }
            }
        }

        if (!locked) {
            PlayerPanel(
                visible = panel == PanelType.SOURCES,
                title = stringResource(Res.string.player_source),
                onDismiss = { panel = null },
            ) {
                SourcesPanelContent(player = player, session = session, onSelectSource = actions.onSelectSource)
            }
            PlayerPanel(
                visible = panel == PanelType.TRACKS,
                title = stringResource(Res.string.player_subtitles_audio),
                onDismiss = { panel = null },
            ) {
                TracksPanelContent(
                    player = player,
                    session = session,
                    onAddSubtitle = actions.onAddSubtitle,
                    onShiftSubtitles = actions.onShiftSubtitles,
                    onResetSubtitleOffset = actions.onResetSubtitleOffset,
                )
            }
            PlayerPanel(
                visible = panel == PanelType.SPEED,
                title = stringResource(Res.string.settings_speed),
                onDismiss = { panel = null },
            ) {
                SpeedPanelContent(
                    player = player,
                    sleepTimer = sleepTimer,
                    onSleepMinutes = actions.onSleepMinutes,
                    onSleepEndOfEpisode = actions.onSleepEndOfEpisode,
                    onCancelSleep = actions.onCancelSleep,
                    hasNextEpisode = session?.hasNext == true,
                )
            }
            PlayerPanel(
                visible = panel == PanelType.EPISODES,
                title = stringResource(Res.string.player_episodes),
                onDismiss = { panel = null },
            ) {
                EpisodesPanelContent(
                    session = session,
                    onPlayEpisode = { index ->
                        panel = null
                        actions.onPlayEpisode(index)
                    },
                )
            }
            PlayerPanel(
                visible = panel == PanelType.WATCH_PARTY,
                title = actions.roomPanelTitle(),
                onDismiss = { panel = null },
            ) {
                actions.roomPanel()
            }
        }
    }
}

private val ControlsScrim = Brush.verticalGradient(
    0f to Color.Black.copy(alpha = 0.7f),
    0.25f to Color.Black.copy(alpha = 0.25f),
    0.75f to Color.Black.copy(alpha = 0.25f),
    1f to Color.Black.copy(alpha = 0.75f),
)

@Composable
private fun rememberIsBuffering(player: AppPlayer): Boolean {
    val status by player.status.collectAsState()
    return status == PlaybackStatus.BUFFERING
}

internal class PlayPauseState(val showPlay: Boolean, val isEnabled: Boolean, val onClick: () -> Unit)

@Composable
internal fun rememberPlayPauseButtonState(player: AppPlayer): PlayPauseState {
    val playWhenReady by player.playWhenReady.collectAsState()
    val status by player.status.collectAsState()
    val showPlay = !playWhenReady || status == PlaybackStatus.ENDED || status == PlaybackStatus.IDLE
    return PlayPauseState(showPlay = showPlay, isEnabled = true) {
        if (showPlay) {
            if (status == PlaybackStatus.ENDED) player.seekTo(0)
            player.play()
        } else {
            player.pause()
        }
    }
}

private suspend fun AwaitPointerEventScope.isLongPress(down: PointerInputChange): Boolean =
    withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
        var lifted = false
        while (!lifted) {
            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
            lifted = change == null || !change.pressed ||
                (change.position - down.position).getDistance() > viewConfiguration.touchSlop
        }
    } == null

private fun ResizeModeOption.labelRes(): StringResource = when (this) {
    ResizeModeOption.FIT -> Res.string.settings_resize_fit
    ResizeModeOption.FILL -> Res.string.settings_resize_fill
    ResizeModeOption.ZOOM -> Res.string.settings_resize_zoom
}

@Composable
private fun BarIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier,
        shapes = IconButtonDefaults.shapes(),
        colors = IconButtonDefaults.iconButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
    ) {
        Icon(icon, contentDescription = contentDescription)
    }
}

@Composable
private fun TopBar(
    title: String,
    subtitle: String?,
    hasEpisodes: Boolean,
    actions: PlayerActions,
    onEpisodes: () -> Unit,
    onWatchParty: () -> Unit,
    onLock: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FilledTonalIconButton(
            onClick = actions.onCollapse,
            shapes = IconButtonDefaults.shapes(),
        ) {
            if (LocalIsDesktop.current) {
                Icon(Icons.Filled.ExpandMore, contentDescription = stringResource(Res.string.player_collapse))
            } else {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(Res.string.player_close))
            }
        }
        Column(modifier = Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(
                text = title,
                color = MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.titleLargeEmphasized,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            subtitle?.let {
                Text(
                    text = it,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (hasEpisodes) {
            BarIconButton(Icons.AutoMirrored.Filled.PlaylistPlay, stringResource(Res.string.player_episodes), onEpisodes)
        }
        val isTv = LocalIsTv.current
        if (!isTv) BarIconButton(Icons.Filled.LockOpen, stringResource(Res.string.player_lock), onLock)
        actions.roomButton(onWatchParty)
        if (!isTv) actions.castButton()
    }
}

@Composable
private fun CenterButtons(
    showPlay: Boolean,
    buffering: Boolean,
    onPlayPause: () -> Unit,
    onRewind: () -> Unit,
    onForward: () -> Unit,
    session: PlaybackSession?,
    actions: PlayerActions,
    onInteraction: () -> Unit,
    modifier: Modifier = Modifier,
    playFocusRequester: FocusRequester = remember { FocusRequester() },
) {
    val hasPrevious = session?.hasPrevious == true
    val hasNext = session?.hasNext == true
    val tonal = IconButtonDefaults.filledTonalIconButtonColors(
        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.75f),
        contentColor = MaterialTheme.colorScheme.onSurface,
    )
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        FilledTonalIconButton(
            onClick = { actions.onPrevious(); onInteraction() },
            enabled = hasPrevious,
            shapes = IconButtonDefaults.shapes(),
            colors = tonal,
            modifier = Modifier.size(IconButtonDefaults.smallContainerSize()),
        ) {
            Icon(Icons.Filled.SkipPrevious, contentDescription = stringResource(Res.string.player_previous_episode))
        }
        FilledTonalIconButton(
            onClick = onRewind,
            shapes = IconButtonDefaults.shapes(),
            colors = tonal,
            modifier = Modifier.size(IconButtonDefaults.mediumContainerSize()),
        ) {
            Icon(
                Icons.Filled.FastRewind,
                contentDescription = stringResource(Res.string.player_rewind),
                modifier = Modifier.size(IconButtonDefaults.mediumIconSize),
            )
        }
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(IconButtonDefaults.mediumContainerSize())) {
            if (buffering) {
                ContainedLoadingIndicator(modifier = Modifier.size(IconButtonDefaults.mediumContainerSize()))
            } else {
                FilledIconToggleButton(
                    checked = !showPlay,
                    onCheckedChange = { onPlayPause() },
                    shapes = IconButtonDefaults.toggleableShapes(),
                    modifier = Modifier.focusRequester(playFocusRequester).size(IconButtonDefaults.mediumContainerSize()),
                ) {
                    Icon(
                        if (showPlay) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                        contentDescription = stringResource(if (showPlay) Res.string.common_play else Res.string.common_pause),
                        modifier = Modifier.size(IconButtonDefaults.mediumIconSize),
                    )
                }
            }
        }
        FilledTonalIconButton(
            onClick = onForward,
            shapes = IconButtonDefaults.shapes(),
            colors = tonal,
            modifier = Modifier.size(IconButtonDefaults.mediumContainerSize()),
        ) {
            Icon(
                Icons.Filled.FastForward,
                contentDescription = stringResource(Res.string.player_forward),
                modifier = Modifier.size(IconButtonDefaults.mediumIconSize),
            )
        }
        FilledTonalIconButton(
            onClick = { actions.onNext(); onInteraction() },
            enabled = hasNext,
            shapes = IconButtonDefaults.shapes(),
            colors = tonal,
            modifier = Modifier.size(IconButtonDefaults.smallContainerSize()),
        ) {
            Icon(Icons.Filled.SkipNext, contentDescription = stringResource(Res.string.player_next_episode))
        }
    }
}

@Composable
private fun BottomBar(
    player: AppPlayer,
    skipIntervals: List<SkipInterval>,
    showQuickSkip: Boolean,
    onQuickSkip: () -> Unit,
    onSources: () -> Unit,
    onTracks: () -> Unit,
    onSpeed: () -> Unit,
    onResize: () -> Unit,
    onScreenshot: () -> Unit,
    onInteraction: () -> Unit,
    modifier: Modifier = Modifier,
    fullscreen: WindowFullscreen? = null,
    volume: VolumeState? = null,
) {
    Column(modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
        val firstBarButton = remember { FocusRequester() }
        PlayerSeekBar(
            player = player,
            skipIntervals = skipIntervals,
            onInteraction = onInteraction,
            downFocus = firstBarButton.takeIf { LocalIsTv.current },
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.85f),
                contentColor = MaterialTheme.colorScheme.onSurface,
            ) {
                Row(modifier = Modifier.padding(horizontal = 4.dp)) {
                    BarIconButton(Icons.Filled.Speed, stringResource(Res.string.settings_speed), onSpeed, modifier = Modifier.focusRequester(firstBarButton))
                    BarIconButton(Icons.Filled.Subtitles, stringResource(Res.string.player_subtitles_audio), onTracks)
                    BarIconButton(Icons.Filled.VideoSettings, stringResource(Res.string.player_source), onSources)
                    BarIconButton(Icons.Filled.AspectRatio, stringResource(Res.string.player_resize), onResize)
                    if (!LocalIsTv.current) BarIconButton(Icons.Filled.PhotoCamera, stringResource(Res.string.player_screenshot), onScreenshot)
                }
            }
            volume?.let { VolumeControl(it, modifier = Modifier.padding(start = 8.dp)) }
            Spacer(Modifier.weight(1f))
            if (showQuickSkip) QuickSkipButton(onClick = onQuickSkip)
            fullscreen?.let { window ->
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.85f),
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(start = 8.dp),
                ) {
                    if (window.isFullscreen) {
                        BarIconButton(Icons.Filled.FullscreenExit, stringResource(Res.string.player_exit_fullscreen), { window.setFullscreen(false) })
                    } else {
                        BarIconButton(Icons.Filled.Fullscreen, stringResource(Res.string.player_fullscreen), { window.setFullscreen(true) })
                    }
                }
            }
        }
    }
}

private class VolumeState(
    val level: Float,
    val max: Float,
    val onChange: (Float) -> Unit,
    val onToggleMute: () -> Unit,
)

@Composable
private fun VolumeControl(state: VolumeState, modifier: Modifier = Modifier) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.85f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = modifier,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 4.dp, end = 16.dp),
        ) {
            val icon = when {
                state.level <= 0f -> Icons.AutoMirrored.Filled.VolumeOff
                state.level < 0.5f -> Icons.AutoMirrored.Filled.VolumeDown
                else -> Icons.AutoMirrored.Filled.VolumeUp
            }
            BarIconButton(
                icon = icon,
                contentDescription = stringResource(if (state.level <= 0f) Res.string.player_unmute else Res.string.player_mute),
                onClick = state.onToggleMute,
            )
            val boosted = state.level > 1f
            Slider(
                value = state.level,
                onValueChange = state.onChange,
                valueRange = 0f..state.max,
                colors = if (boosted) {
                    SliderDefaults.colors(
                        thumbColor = MaterialTheme.colorScheme.tertiary,
                        activeTrackColor = MaterialTheme.colorScheme.tertiary,
                    )
                } else {
                    SliderDefaults.colors()
                },
                modifier = Modifier.width(VolumeSliderWidth),
            )
            Text(
                text = "${(state.level * 100).roundToInt()}",
                style = MaterialTheme.typography.labelMedium,
                textAlign = TextAlign.End,
                modifier = Modifier.width(36.dp),
            )
        }
    }
}

private val VolumeSliderWidth = 150.dp

internal fun formatTime(ms: Long): String {
    if (ms <= 0) return "0:00"
    val total = ms / 1000
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    fun Long.pad() = toString().padStart(2, '0')
    return if (h > 0) "$h:${m.pad()}:${s.pad()}" else "$m:${s.pad()}"
}
