@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rix.mugenx.feature.player

import com.rix.mugenx.core.player.PlayerController
import com.rix.mugenx.core.ui.shortcut.ShortcutHandler
import com.rix.mugenx.core.ui.shortcut.AppShortcut
import com.rix.mugenx.core.player.AppPlayer
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.LoadingIndicator
import androidx.compose.ui.draw.clip
import com.rix.mugenx.core.network.AppPreferences
import com.rix.mugenx.core.network.ResizeModeOption
import com.rix.mugenx.core.player.PlaybackSession
import com.rix.mugenx.core.player.PlaybackStatus
import com.rix.mugenx.core.player.SharedPlayback
import com.rix.mugenx.core.ui.platform.LocalAppViewModelStoreOwner

import com.rix.mugenx.core.ui.platform.BackPriority
import com.rix.mugenx.core.ui.platform.PlatformBackHandler

import com.rix.mugenx.core.ui.device.LocalIsDesktop
import com.rix.mugenx.core.ui.device.LocalIsTv
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconToggleButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rix.mugenx.core.network.SettingsRepository
import com.rix.mugenx.core.player.AppPlayerViewModel
import com.rix.mugenx.core.player.NowPlaying
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.ui.theme.MugenXTheme
import com.rix.mugenx.core.ui.theme.LocalThemePreferences
import com.rix.mugenx.feature.player.components.rememberPlaybackProgress
import com.rix.mugenx.feature.watchparty.WatchPartyButton
import com.rix.mugenx.feature.watchparty.WatchPartySideContent
import com.rix.mugenx.feature.watchparty.watchPartyTitle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

/**
 * Player hosts, both driven by the activity-scoped AppPlayerViewModel so playback continues
 * across tabs.
 *
 * PlayerOverlayHost draws the full-screen player above the whole app. It slides up from the
 * bottom and back down with the Material 3 Expressive spatial springs, is immersive (system bars
 * hidden, shown again with a swipe) and always uses the dark variant of the app theme, so the
 * controls read well over the video. In Picture-in-Picture only the video is shown. Includes the
 * Cast button.
 *
 * MiniPlayerHost draws the collapsed player, on desktop only (phones, tablets and TV stop the
 * playback when the player is left). It is meant to be placed by the navigation shell
 * at the bottom of the content area, so it sits right above the navigation bar (or at the bottom
 * edge next to a navigation rail). It grows in and out with the same springs and is a rounded
 * surface with a shape-morphing play/pause toggle and a wavy progress bar while playing; dragging
 * it up opens the full-screen player.
 */

private const val EXPAND_DRAG_THRESHOLD_PX = -60f

private val MiniVideoWidth = 120.dp

@Composable
private fun rememberPlayerViewModel(): AppPlayerViewModel =
    koinViewModel(viewModelStoreOwner = LocalAppViewModelStoreOwner.current)

private class LastValue<T : Any> {
    var value: T? = null
}

@Composable
private fun <T : Any> rememberLastNonNull(value: T?): T? {
    val last = remember { LastValue<T>() }
    if (value != null) last.value = value
    return last.value
}

@Composable
fun PlayerOverlayHost(modifier: Modifier = Modifier) {
    val viewModel = rememberPlayerViewModel()
    val settings: SettingsRepository = koinInject()
    val nowPlaying by viewModel.nowPlaying.collectAsStateWithLifecycle()
    val isExpanded by viewModel.isExpanded.collectAsStateWithLifecycle()
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val player by viewModel.playerFlow.collectAsStateWithLifecycle()
    val session by viewModel.session.collectAsStateWithLifecycle()
    val activeSkip by viewModel.activeSkip.collectAsStateWithLifecycle()
    val skipIntervals by viewModel.skipIntervals.collectAsStateWithLifecycle()
    val nextEpisode by viewModel.nextEpisode.collectAsStateWithLifecycle()
    val sleepTimer by viewModel.sleepTimer.collectAsStateWithLifecycle()
    val sharedPlayback: SharedPlayback = koinInject()
    val inWatchParty by sharedPlayback.inRoom.collectAsStateWithLifecycle()
    val inPip = rememberIsInPictureInPicture()
    val shown = nowPlaying != null && (isExpanded || inPip)
    val playing = rememberLastNonNull(nowPlaying)
    val keepsMiniPlayer = LocalIsDesktop.current
    val leave: () -> Unit = if (keepsMiniPlayer) viewModel::collapse else viewModel::stop

    LaunchedEffect(session?.message) {
        if (session?.message != null) {
            delay(4_000)
            viewModel.clearMessage()
        }
    }
    PlatformBackHandler(enabled = shown && !inPip, priority = BackPriority.OVERLAY) { leave() }
    SystemMediaControlsEffect(viewModel)
    if (shown) FullScreenPlayerEffect()
    val frameCapture = remember { VideoFrameCapture() }
    val takeScreenshot = rememberScreenshotAction { viewModel.takeScreenshot(frameCapture::png) }

    DarkPlayerTheme {
        val motion = MaterialTheme.motionScheme
        AnimatedVisibility(
            visible = shown,
            enter = slideInVertically(motion.defaultSpatialSpec()) { it } + fadeIn(motion.defaultEffectsSpec()),
            exit = slideOutVertically(motion.fastSpatialSpec()) { it } + fadeOut(motion.fastEffectsSpec()),
            modifier = modifier.fillMaxSize(),
        ) {
            Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
                PlayerSurface(
                    player = player,
                    modifier = Modifier.fillMaxSize(),
                    resizeMode = preferences.resizeMode,
                    subtitleStyle = preferences.subtitleStyle,
                    capture = frameCapture,
                )
                if (!inPip) {
                    PlayerControls(
                        player = player,
                        title = playing?.title.orEmpty(),
                        session = session,
                        gesturesEnabled = preferences.playerGestures && !LocalIsTv.current,
                        swipeSeek = preferences.swipeSeek && !LocalIsTv.current,
                        holdToSpeedUp = preferences.longPressSpeedUp,
                        doubleTapSeek = preferences.doubleTapSeek,
                        seekSeconds = preferences.seekSeconds,
                        resizeMode = preferences.resizeMode,
                        onResizeModeChange = settings::setResizeMode,
                        actions = PlayerActions(
                            onCollapse = leave,
                            onSelectSource = viewModel::selectSource,
                            onNext = viewModel::playNext,
                            onPrevious = viewModel::playPrevious,
                            onAddSubtitle = viewModel::addSubtitle,
                            onShiftSubtitles = viewModel::shiftSubtitles,
                            onResetSubtitleOffset = viewModel::resetSubtitleOffset,
                            castButton = { CastButton() },
                            onSkip = viewModel::skip,
                            onPlayEpisode = viewModel::playQueueIndex,
                            onDismissNextEpisode = viewModel::dismissNextEpisode,
                            onSleepMinutes = viewModel::setSleepTimer,
                            onSleepEndOfEpisode = viewModel::sleepAtEndOfEpisode,
                            onCancelSleep = viewModel::cancelSleepTimer,
                            onScreenshot = takeScreenshot,
                            roomButton = { onOpen -> WatchPartyButton(onClick = onOpen) },
                            roomPanelTitle = { watchPartyTitle() },
                            roomPanel = { WatchPartySideContent() },
                        ),
                        sleepTimer = sleepTimer,
                        activeSkip = activeSkip,
                        skipIntervals = skipIntervals,
                        nextEpisode = nextEpisode,
                        showBuffering = !inWatchParty,
                    )
                }
            }
        }
    }
}

@Composable
fun MiniPlayerHost(modifier: Modifier = Modifier) {
    if (!LocalIsDesktop.current) return
    val viewModel = rememberPlayerViewModel()
    val nowPlaying by viewModel.nowPlaying.collectAsStateWithLifecycle()
    val isExpanded by viewModel.isExpanded.collectAsStateWithLifecycle()
    val player by viewModel.playerFlow.collectAsStateWithLifecycle()
    val session by viewModel.session.collectAsStateWithLifecycle()
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val sharedPlayback: SharedPlayback = koinInject()
    val inWatchParty by sharedPlayback.inRoom.collectAsStateWithLifecycle()
    val inPip = rememberIsInPictureInPicture()
    val playing: NowPlaying? = rememberLastNonNull(nowPlaying)
    MiniPlayerShortcuts(viewModel, enabled = nowPlaying != null && !isExpanded, session = session)
    val motion = MaterialTheme.motionScheme

    AnimatedVisibility(
        visible = nowPlaying != null && !isExpanded && !inPip,
        enter = expandVertically(motion.defaultSpatialSpec(), expandFrom = Alignment.Top) +
            slideInVertically(motion.defaultSpatialSpec()) { it } +
            fadeIn(motion.defaultEffectsSpec()),
        exit = shrinkVertically(motion.fastSpatialSpec(), shrinkTowards = Alignment.Top) +
            slideOutVertically(motion.fastSpatialSpec()) { it } +
            fadeOut(motion.fastEffectsSpec()),
        modifier = modifier,
    ) {
        MiniPlayerBar(
            title = playing?.title.orEmpty(),
            session = session,
            player = player,
            preferences = preferences,
            showBuffering = !inWatchParty,
            onExpand = viewModel::expand,
            onPrevious = viewModel::playPrevious,
            onNext = viewModel::playNext,
            onClose = viewModel::stop,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
        )
    }
}

@Composable
private fun MiniPlayerShortcuts(viewModel: AppPlayerViewModel, enabled: Boolean, session: PlaybackSession?) {
    val volume: PlayerController = koinInject()
    val player by viewModel.playerFlow.collectAsStateWithLifecycle()
    val playPause = rememberPlayPauseButtonState(player)
    ShortcutHandler(AppShortcut.MINI_PLAY_PAUSE, enabled) { playPause.onClick() }
    ShortcutHandler(AppShortcut.MINI_EXPAND, enabled) { viewModel.expand() }
    ShortcutHandler(AppShortcut.MINI_NEXT, enabled && session?.hasNext == true) { viewModel.playNext() }
    ShortcutHandler(AppShortcut.MINI_PREVIOUS, enabled && session?.hasPrevious == true) { viewModel.playPrevious() }
    ShortcutHandler(AppShortcut.MINI_MUTE, enabled) { volume.toggleMute() }
    ShortcutHandler(AppShortcut.MINI_CLOSE, enabled) { viewModel.stop() }
}

@Composable
private fun MiniPlayerBar(
    title: String,
    session: PlaybackSession?,
    player: AppPlayer,
    preferences: AppPreferences,
    showBuffering: Boolean,
    onExpand: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val offsetY = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val playPause = rememberPlayPauseButtonState(player)
    val progress = rememberPlaybackProgress(player)
    val status by player.status.collectAsStateWithLifecycle()
    val loading = showBuffering && (status == PlaybackStatus.BUFFERING || status == PlaybackStatus.IDLE)
    val fraction = if (progress.durationMs > 0) progress.positionMs.toFloat() / progress.durationMs else 0f
    val settleSpec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    val episode = listOfNotNull(session?.currentSeason, session?.currentTitle)
        .filterNot { part -> title.contains(part, ignoreCase = true) }
        .distinct()
        .joinToString(" · ")
        .ifEmpty { null }
    val hasQueue = (session?.queue?.size ?: 0) > 1

    Surface(
        onClick = onExpand,
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shadowElevation = 6.dp,
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer { translationY = offsetY.value }
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragEnd = {
                        scope.launch {
                            if (offsetY.value < EXPAND_DRAG_THRESHOLD_PX) onExpand()
                            offsetY.animateTo(0f, settleSpec)
                        }
                    },
                    onVerticalDrag = { change, dragAmount ->
                        change.consume()
                        scope.launch { offsetY.snapTo((offsetY.value + dragAmount).coerceAtMost(0f)) }
                    },
                )
            },
    ) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .width(MiniVideoWidth)
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color.Black),
                ) {
                    PlayerSurface(
                        player = player,
                        modifier = Modifier.fillMaxSize(),
                        resizeMode = ResizeModeOption.FIT,
                        subtitleStyle = preferences.subtitleStyle,
                    )
                    androidx.compose.animation.AnimatedVisibility(
                        visible = loading,
                        enter = fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()),
                        exit = fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()),
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)),
                        ) {
                            LoadingIndicator(color = Color.White, modifier = Modifier.size(36.dp))
                        }
                    }
                }
                Column(
                    modifier = Modifier.weight(1f).padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMediumEmphasized,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val secondLine = if (loading) stringResource(Res.string.common_loading) else episode
                    if (secondLine != null) {
                        Text(
                            text = secondLine,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (hasQueue) {
                    IconButton(onClick = onPrevious, enabled = session?.hasPrevious == true, shapes = IconButtonDefaults.shapes()) {
                        Icon(Icons.Filled.SkipPrevious, contentDescription = stringResource(Res.string.player_previous_episode))
                    }
                }
                FilledIconToggleButton(
                    checked = !playPause.showPlay,
                    onCheckedChange = { playPause.onClick() },
                    enabled = playPause.isEnabled,
                    shapes = IconButtonDefaults.toggleableShapes(),
                ) {
                    Icon(
                        if (playPause.showPlay) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                        contentDescription = stringResource(if (playPause.showPlay) Res.string.common_play else Res.string.common_pause),
                    )
                }
                if (hasQueue) {
                    IconButton(onClick = onNext, enabled = session?.hasNext == true, shapes = IconButtonDefaults.shapes()) {
                        Icon(Icons.Filled.SkipNext, contentDescription = stringResource(Res.string.player_next_episode))
                    }
                }
                IconButton(onClick = onClose, shapes = IconButtonDefaults.shapes()) {
                    Icon(Icons.Filled.Close, contentDescription = stringResource(Res.string.player_close))
                }
            }
            val progressModifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 12.dp)
            if (playPause.showPlay) {
                LinearProgressIndicator(progress = { fraction }, modifier = progressModifier)
            } else {
                LinearWavyProgressIndicator(progress = { fraction }, modifier = progressModifier)
            }
        }
    }
}

@Composable
private fun DarkPlayerTheme(content: @Composable () -> Unit) {
    MugenXTheme(preferences = LocalThemePreferences.current.copy(useDarkTheme = true), content = content)
}
