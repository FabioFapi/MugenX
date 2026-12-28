package com.rix.mugenx.feature.player

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.test.withKeyDown
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.model.MediaType
import com.rix.mugenx.core.network.ResizeModeOption
import com.rix.mugenx.core.network.SettingsRepository
import com.rix.mugenx.core.player.AppVolumeOutput
import com.rix.mugenx.core.player.MediaRequest
import com.rix.mugenx.core.player.PlaybackSession
import com.rix.mugenx.core.player.PlaybackStatus
import com.rix.mugenx.core.player.PlayerController
import com.rix.mugenx.core.player.PlayerEngine
import com.rix.mugenx.core.player.PlayerEvent
import com.rix.mugenx.core.player.PlayerTracks
import com.rix.mugenx.core.player.StreamHeaders
import com.rix.mugenx.core.player.TrackKind
import com.rix.mugenx.core.player.TrackOption
import com.rix.mugenx.core.resources.Res
import com.rix.mugenx.core.resources.player_screenshot
import com.rix.mugenx.core.ui.device.LocalIsDesktop
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import org.koin.compose.KoinIsolatedContext
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import kotlin.test.Test
import kotlin.test.assertEquals

/** The keys of the full player on desktop, pressed one after the other on a player that records them. */
@OptIn(ExperimentalTestApi::class)
class PlayerShortcutsTest {
    private class FakeEngine : PlayerEngine {
        override var currentPosition = 300_000L
        override val bufferedPosition = 0L
        override val duration = 1_000_000L
        override val isPlaying = MutableStateFlow(true)
        override val playWhenReady = MutableStateFlow(true)
        override val status = MutableStateFlow(PlaybackStatus.READY)
        override val speed = MutableStateFlow(1f)
        override val tracks = MutableStateFlow(
            PlayerTracks(
                audio = listOf(track("a1", TrackKind.AUDIO, true), track("a2", TrackKind.AUDIO, false)),
                text = listOf(track("s1", TrackKind.TEXT, false), track("s2", TrackKind.TEXT, true)),
            ),
        )
        override val videoSize = MutableStateFlow<Pair<Int, Int>?>(null)
        override val events = MutableSharedFlow<PlayerEvent>()
        override var volume = 1f

        override fun play() { playWhenReady.value = true }
        override fun pause() { playWhenReady.value = false }
        override fun seekTo(positionMs: Long) { currentPosition = positionMs }
        override fun setSpeed(speed: Float) { this.speed.value = speed }
        override fun selectVideoTrack(id: String?) = Unit
        override fun selectAudioTrack(id: String) {
            tracks.value = tracks.value.let { all -> all.copy(audio = all.audio.map { it.copy(selected = it.id == id) }) }
        }
        override fun selectTextTrack(id: String?) {
            tracks.value = tracks.value.let { all ->
                all.copy(text = all.text.map { it.copy(selected = it.id == id) }, textDisabled = id == null)
            }
        }
        override fun load(media: MediaRequest, positionMs: Long, playWhenReady: Boolean) = Unit
        override fun stop() = Unit
        override fun release() = Unit
        override fun setSubtitleOffset(offsetMs: Long) = Unit

        val audio get() = tracks.value.audio.single { it.selected }.id
        val subtitles get() = tracks.value.text.singleOrNull { it.selected }?.id

        private fun track(id: String, kind: TrackKind, selected: Boolean) =
            TrackOption(id = id, kind = kind, label = id, language = null, selected = selected)
    }

    private object EmptyPreferences : DataStore<Preferences> {
        override val data = flowOf(emptyPreferences())
        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences) = transform(emptyPreferences())
    }

    private val engine = FakeEngine()
    private val controller = PlayerController({ engine }, SettingsRepository(EmptyPreferences), StreamHeaders(), AppVolumeOutput)
    private val called = mutableListOf<String>()

    private fun episode(id: String) =
        MediaItem(id = id, sourceProviderId = "p", type = MediaType.EPISODE, title = id, posterUrl = null, backdropUrl = null, year = null)

    private fun runPlayer(block: ComposeUiTest.() -> Unit) = runComposeUiTest {
        val koin = koinApplication { modules(module { single { controller } }) }
        val queue = listOf(episode("one"), episode("two"), episode("three"))
        setContent {
            KoinIsolatedContext(koin) {
                CompositionLocalProvider(LocalIsDesktop provides true) {
                    MaterialTheme {
                        PlayerControls(
                            player = engine,
                            title = "Title",
                            session = PlaybackSession(
                                item = queue[1], sources = emptyList(), queue = queue, queueIndex = 1,
                                queueTitles = listOf("one", "two", "three"),
                            ),
                            gesturesEnabled = true,
                            doubleTapSeek = true,
                            seekSeconds = 10,
                            resizeMode = ResizeModeOption.entries.first(),
                            onResizeModeChange = { called += "resize" },
                            actions = PlayerActions(
                                onCollapse = { called += "collapse" },
                                onSelectSource = {},
                                onNext = { called += "next" },
                                onPrevious = { called += "previous" },
                                onAddSubtitle = {},
                                onShiftSubtitles = { called += "shift $it" },
                                onResetSubtitleOffset = {},
                                onScreenshot = { called += "screenshot" },
                                castButton = {},
                                roomPanel = {
                                    Text("room panel")
                                    TextField(rememberTextFieldState())
                                },
                            ),
                        )
                    }
                }
            }
        }
        mainClock.autoAdvance = false
        mainClock.advanceTimeBy(500)
        block()
    }

    private fun ComposeUiTest.press(key: Key, modifier: Key? = null) {
        onRoot().performKeyInput { if (modifier == null) pressKey(key) else withKeyDown(modifier) { pressKey(key) } }
        mainClock.advanceTimeBy(500)
    }

    @Test
    fun keysMoveThroughTheVideo() = runPlayer {
        press(Key.DirectionRight)
        assertEquals(310_000L, engine.currentPosition)
        press(Key.J)
        assertEquals(300_000L, engine.currentPosition)
        press(Key.DirectionRight, primary)
        assertEquals(360_000L, engine.currentPosition)
        press(Key.S)
        assertEquals(445_000L, engine.currentPosition)
        press(Key.Seven)
        assertEquals(700_000L, engine.currentPosition)
        press(Key.NumPad2)
        assertEquals(200_000L, engine.currentPosition)
        press(Key.MoveHome)
        assertEquals(0L, engine.currentPosition)
    }

    @Test
    fun keysChangeSpeedVolumeAndTracks() = runPlayer {
        press(Key.Plus)
        press(Key.Period, Key.ShiftLeft)
        assertEquals(1.5f, engine.speed.value)
        press(Key.Minus)
        assertEquals(1.25f, engine.speed.value)
        press(Key.Backspace)
        assertEquals(1f, engine.speed.value)
        press(Key.M)
        assertEquals(0f, controller.volume.value)
        press(Key.M)
        assertEquals(1f, controller.volume.value)
        press(Key.C)
        assertEquals(null, engine.subtitles)
        press(Key.C)
        assertEquals("s2", engine.subtitles)
        press(Key.C, Key.ShiftLeft)
        assertEquals("s1", engine.subtitles)
        press(Key.A)
        assertEquals("a2", engine.audio)
        press(Key.A)
        assertEquals("a1", engine.audio)
    }

    @Test
    fun keysRunTheActionsOfThePlayer() = runPlayer {
        press(Key.Spacebar)
        assertEquals(false, engine.playWhenReady.value)
        press(Key.N)
        press(Key.P, Key.ShiftLeft)
        press(Key.H)
        press(Key.G)
        press(Key.R)
        press(Key.I)
        assertEquals(listOf("next", "previous", "shift 100", "shift -100", "resize", "collapse"), called)
        press(Key.N, Key.CtrlLeft)
        assertEquals(6, called.size)
    }

    @Test
    fun theScreenshotHasAKeyAndAButton() = runPlayer {
        press(Key.S, Key.ShiftLeft)
        assertEquals(listOf("screenshot"), called)
        assertEquals(300_000L, engine.currentPosition)
        onNodeWithContentDescription(runBlocking { getString(Res.string.player_screenshot) }).performClick()
        assertEquals(listOf("screenshot", "screenshot"), called)
    }

    @Test
    fun lettersTypedInTheRoomPanelAreText() = runPlayer {
        press(Key.W)
        onNodeWithText("room panel").assertExists()
        press(Key.N)
        press(Key.W)
        onNodeWithText("room panel").assertExists()
        assertEquals(emptyList(), called)
    }

    @Test
    fun anotherPanelClosesWithItsKeyAndTheKeysWorkAgain() = runPlayer {
        press(Key.E)
        onNodeWithText("three").assertExists()
        press(Key.E)
        mainClock.advanceTimeBy(1_000)
        onNodeWithText("three").assertDoesNotExist()
        press(Key.N)
        assertEquals(listOf("next"), called)
    }

    private val primary = if (com.rix.mugenx.core.ui.platform.isMacOs) Key.MetaLeft else Key.CtrlLeft
}
