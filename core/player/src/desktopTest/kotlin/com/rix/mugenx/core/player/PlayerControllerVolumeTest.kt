package com.rix.mugenx.core.player

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.rix.mugenx.core.network.BufferSizeOption
import com.rix.mugenx.core.network.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okio.Path.Companion.toOkioPath
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * The volume: one level in PlayerController for every control, sent where each platform wants
 * it. Desktop: the app's own saved volume. Android: the system media volume,
 * here a fake one with 15 steps, plus the boost past 100%.
 */
class PlayerControllerVolumeTest {

    private class FakeEngine : PlayerEngine {
        override val currentPosition = 0L
        override val bufferedPosition = 0L
        override val duration = 0L
        override val isPlaying: StateFlow<Boolean> = MutableStateFlow(false)
        override val playWhenReady: StateFlow<Boolean> = MutableStateFlow(false)
        override val status: StateFlow<PlaybackStatus> = MutableStateFlow(PlaybackStatus.IDLE)
        override val speed: StateFlow<Float> = MutableStateFlow(1f)
        override val tracks: StateFlow<PlayerTracks> = MutableStateFlow(PlayerTracks())
        override val videoSize: StateFlow<Pair<Int, Int>?> = MutableStateFlow(null)
        override val events: SharedFlow<PlayerEvent> = MutableSharedFlow()
        override fun play() = Unit
        override fun pause() = Unit
        override fun seekTo(positionMs: Long) = Unit
        override fun setSpeed(speed: Float) = Unit
        override fun selectVideoTrack(id: String?) = Unit
        override fun selectAudioTrack(id: String) = Unit
        override fun selectTextTrack(id: String?) = Unit
        override var volume = 1f
        override val maxVolumeBoost = 2f
        override var volumeBoost = 1f
        override fun load(media: MediaRequest, positionMs: Long, playWhenReady: Boolean) = Unit
        override fun stop() = Unit
        override fun release() = Unit
        override fun setSubtitleOffset(offsetMs: Long) = Unit
    }

    private class FakeSystemVolume(var current: Int) : SystemStepVolumeOutput() {
        override val maxStep = 15
        override val step: Int get() = current
        val writes = mutableListOf<Int>()
        override fun setStep(step: Int) {
            writes += step
            current = step
        }
    }

    private val dir = Files.createTempDirectory("volume-test")

    private fun settings(scope: CoroutineScope = CoroutineScope(Dispatchers.IO + SupervisorJob())) = SettingsRepository(
        PreferenceDataStoreFactory.createWithPath(scope = scope, produceFile = { dir.resolve("settings.preferences_pb").toOkioPath() }),
    )

    private suspend fun SettingsRepository.awaitVolume(level: Float) =
        withTimeout(5_000) { preferences.first { it.playerVolume == level } }

    @Test
    fun `desktop - one level, applied with the boost and saved`(): Unit = runBlocking {
        val settings = settings()
        val engines = mutableListOf<FakeEngine>()
        val controller = PlayerController({ FakeEngine().also(engines::add) }, settings, StreamHeaders(), AppVolumeOutput)
        assertEquals(1f, controller.currentVolume)

        controller.setVolume(0.4f)
        assertEquals(0.4f, controller.volume.value)
        assertEquals(0.4f, engines.last().volume)
        assertEquals(1f, engines.last().volumeBoost)

        controller.setVolume(1.6f)
        assertEquals(1f, engines.last().volume)
        assertEquals(1.6f, engines.last().volumeBoost)
        controller.setVolume(5f)
        assertEquals(2f, controller.currentVolume)
        settings.awaitVolume(2f)
    }

    @Test
    fun `desktop - saved level comes back and survives an engine rebuild`(): Unit = runBlocking {
        val firstRun = CoroutineScope(Dispatchers.IO + SupervisorJob())
        val first = settings(firstRun)
        PlayerController({ FakeEngine() }, first, StreamHeaders(), AppVolumeOutput).setVolume(0.3f)
        first.awaitVolume(0.3f)
        firstRun.coroutineContext[Job]!!.cancelAndJoin()

        val settings = settings()
        val engines = mutableListOf<FakeEngine>()
        val controller = PlayerController({ FakeEngine().also(engines::add) }, settings, StreamHeaders(), AppVolumeOutput)
        assertEquals(0.3f, controller.currentVolume)
        assertEquals(0.3f, engines.last().volume)

        settings.setBufferSize(BufferSizeOption.LONG)
        withTimeout(5_000) { settings.preferences.first { it.bufferSize == BufferSizeOption.LONG } }
        controller.play("p", "i", "t", StreamSource("https://x/v.m3u8", null))
        assertEquals(2, engines.size)
        assertEquals(0.3f, engines.last().volume)
    }

    @Test
    fun `mute restores the last audible level`(): Unit = runBlocking {
        val controller = PlayerController({ FakeEngine() }, settings(), StreamHeaders(), AppVolumeOutput)
        controller.setVolume(0.7f)
        controller.toggleMute()
        assertEquals(0f, controller.currentVolume)
        controller.toggleMute()
        assertEquals(0.7f, controller.currentVolume)

        controller.setVolume(0.05f)
        controller.setVolume(0f)
        controller.toggleMute()
        assertEquals(0.25f, controller.currentVolume)
    }

    @Test
    fun `phone - the level is the system media volume, the player stays at full`(): Unit = runBlocking {
        val system = FakeSystemVolume(current = 9)
        val engine = FakeEngine()
        val controller = PlayerController({ engine }, settings(), StreamHeaders(), system)
        assertEquals(9f / 15, controller.currentVolume)
        assertEquals(emptyList(), system.writes)
        assertEquals(1f, engine.volume)

        controller.setVolume(0.5f)
        assertEquals(0.5f, controller.currentVolume)
        assertEquals(8, system.current)
        controller.setVolume(0.52f)
        assertEquals(0.52f, controller.currentVolume)
        assertEquals(8, system.current)
        assertEquals(1f, engine.volume)
        assertEquals(1f, engine.volumeBoost)
    }

    @Test
    fun `phone - keys or other apps change the volume, the player picks it up`(): Unit = runBlocking {
        val system = FakeSystemVolume(current = 9)
        val controller = PlayerController({ FakeEngine() }, settings(), StreamHeaders(), system)
        controller.setVolume(0.5f)
        system.current = 3
        controller.syncVolume()
        assertEquals(3f / 15, controller.currentVolume)

        controller.setVolume(0.22f)
        controller.syncVolume()
        assertEquals(0.22f, controller.currentVolume)
    }

    @Test
    fun `phone - the boost needs the system at its top and ends with the player`(): Unit = runBlocking {
        val settings = settings()
        val system = FakeSystemVolume(current = 9)
        val engine = FakeEngine()
        val controller = PlayerController({ engine }, settings, StreamHeaders(), system)
        controller.setVolume(1.5f)
        assertEquals(15, system.current)
        assertEquals(1.5f, engine.volumeBoost)
        controller.syncVolume()
        assertEquals(1.5f, controller.currentVolume)

        system.current = 12
        controller.syncVolume()
        assertEquals(12f / 15, controller.currentVolume)
        assertEquals(1f, engine.volumeBoost)

        controller.setVolume(1.8f)
        controller.stop()
        assertEquals(1f, controller.currentVolume)
        assertEquals(1f, engine.volumeBoost)
        assertEquals(1f, settings.preferences.value.playerVolume)
        assertNull(system.writes.firstOrNull { it > 15 })
    }

    @Test
    fun `phone - a new playback does not undo a change made meanwhile`(): Unit = runBlocking {
        val system = FakeSystemVolume(current = 9)
        val controller = PlayerController({ FakeEngine() }, settings(), StreamHeaders(), system)
        controller.setVolume(0.6f)
        system.current = 4
        controller.play("p", "i", "t", StreamSource("https://x/v.m3u8", null))
        assertEquals(4, system.current)
        assertEquals(4f / 15, controller.currentVolume)
    }
}
