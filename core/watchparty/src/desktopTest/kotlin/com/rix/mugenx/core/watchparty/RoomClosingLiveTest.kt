package com.rix.mugenx.core.watchparty

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.rix.mugenx.core.common.AppPaths
import com.rix.mugenx.core.data.AdultContentRepository
import com.rix.mugenx.core.data.PluginLoader
import com.rix.mugenx.core.data.profile.ProfileStore
import com.rix.mugenx.core.data.ProviderAggregator
import com.rix.mugenx.core.data.ProviderRegistry
import com.rix.mugenx.core.database.InstalledPluginDao
import com.rix.mugenx.core.database.ProviderStateDao
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.model.MediaType
import com.rix.mugenx.core.network.SettingsRepository
import com.rix.mugenx.core.player.AppVolumeOutput
import com.rix.mugenx.core.player.MediaRequest
import com.rix.mugenx.core.player.PlaybackStatus
import com.rix.mugenx.core.player.PlayerController
import com.rix.mugenx.core.player.PlayerEngine
import com.rix.mugenx.core.player.PlayerEvent
import com.rix.mugenx.core.player.PlayerTracks
import com.rix.mugenx.core.player.SharedPlayback
import com.rix.mugenx.core.player.StreamHeaders
import com.rix.mugenx.core.player.StreamSource
import com.rix.mugenx.core.providerapi.ContentProvider
import com.rix.mugenx.core.providerapi.KeyValueStorage
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import java.lang.reflect.Proxy
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okio.Path
import okio.Path.Companion.toOkioPath

/**
 * Two apps in one room on a real rooms Worker: when the host leaves, the guest is out of the room
 * and its video stops. Runs only with ROOMS_TEST_URL set, for example to a local one started in
 * proxy/rooms with `wrangler dev`.
 */
class RoomClosingLiveTest {
    private val server = System.getenv("ROOMS_TEST_URL").orEmpty()
    private val episode = MediaItem("ep-1", "example", MediaType.ANIME, "Example", null, null, null)
    private val source = StreamSource("https://example.com/video.mp4", "video/mp4")

    @Test
    fun `the host leaving closes the room and stops the guest`() = room { host, guest ->
        host.party.leaveRoom()
        guest.awaitOut()
        withTimeout(5_000) { guest.player.nowPlaying.first { it == null } }
        assertNotNull(host.player.nowPlaying.value)
    }

    @Test
    fun `quitting the host's app closes the room before returning`() = room { host, guest ->
        host.party.leaveRoomAndWait()
        guest.awaitOut()
    }

    @Test
    fun `a guest watching something else keeps its video`() = room { host, guest ->
        guest.player.play("example", "ep-9", "Other", source, item = episode.copy(id = "ep-9"))
        withTimeout(5_000) { guest.party.state.first { it.outOfSync } }
        host.party.leaveRoom()
        guest.awaitOut()
        delay(500)
        assertEquals("ep-9", guest.player.nowPlaying.value?.itemId)
    }

    @Test
    fun `a guest leaving does not close the room and the host can open another one`() = room { host, guest ->
        guest.party.leaveRoom()
        withTimeout(5_000) { host.party.state.first { it.members.size == 1 } }
        delay(1_500)
        assertEquals(RoomStatus.CONNECTED, host.party.state.value.status)
        val code = host.party.state.value.code
        host.party.leaveRoom()
        host.party.createRoom("Host")
        val next = withTimeout(5_000) { host.party.state.first { it.status == RoomStatus.CONNECTED } }
        delay(1_000)
        assertEquals(next.code, host.party.state.value.code)
        assertFalse(code == next.code)
        host.party.leaveRoomAndWait()
    }

    private fun room(block: suspend (App, App) -> Unit) = runBlocking {
        if (server.isEmpty()) return@runBlocking
        withContext(Dispatchers.Main) {
            val apps = CoroutineScope(coroutineContext)
            val host = App(apps)
            val guest = App(apps)
            host.party.createRoom("Host")
            withTimeout(10_000) { host.party.state.first { it.status == RoomStatus.CONNECTED } }
            host.player.play("example", "ep-1", "Example", source, item = episode)
            guest.party.joinRoom(assertNotNull(host.party.state.value.invite), "Guest")
            withTimeout(10_000) { guest.player.nowPlaying.first { it?.itemId == "ep-1" } }
            withTimeout(10_000) { guest.party.state.first { it.status == RoomStatus.CONNECTED && !it.loadingEpisode } }
            block(host, guest)
            coroutineContext.job.cancelChildren()
        }
    }

    private inner class App(scope: CoroutineScope) {
        private val dir = Files.createTempDirectory("room-test")
        private fun store(name: String) =
            PreferenceDataStoreFactory.createWithPath(produceFile = { dir.resolve("$name.preferences_pb").toOkioPath() })

        private val http = HttpClient(OkHttp)
        val player = PlayerController({ FakeEngine() }, SettingsRepository(store("settings")), StreamHeaders(), AppVolumeOutput)
        val party = WatchPartyController(
            WatchPartyConfig(server),
            http,
            WatchPartyPreferences(store("party")),
            player,
            ProviderAggregator(ProviderRegistry(stub(), NoPlugins(http, dir.toOkioPath()), AdultContentRepository(ProfileStore(store("profiles")), stub()))),
            SharedPlayback(),
        )

        init {
            scope.launch {
                party.guestPlayback.collect { player.play(it.item.sourceProviderId, it.item.id, it.item.title, it.sources.first(), item = it.item) }
            }
            scope.launch { party.stopPlayback.collect { player.stop() } }
        }

        suspend fun awaitOut() {
            withTimeout(5_000) { party.state.first { !it.inRoom } }
            assertNull(party.state.value.error)
        }
    }

    private class NoPlugins(http: HttpClient, dir: Path) : PluginLoader(http, stub<InstalledPluginDao>(), AppPaths(dir, dir, dir)) {
        override fun loadProviders(file: Path, entryClassName: String, pluginId: String): List<ContentProvider> = emptyList()
        override fun storageFor(providerId: String): KeyValueStorage = stub()
    }

    private class FakeEngine : PlayerEngine {
        override val currentPosition = 10_000L
        override val bufferedPosition = 20_000L
        override val duration = 60_000L
        override val isPlaying = MutableStateFlow(false)
        override val playWhenReady = MutableStateFlow(false)
        override val status = MutableStateFlow(PlaybackStatus.READY)
        override val speed = MutableStateFlow(1f)
        override val tracks = MutableStateFlow(PlayerTracks())
        override val videoSize = MutableStateFlow<Pair<Int, Int>?>(null)
        override val events: SharedFlow<PlayerEvent> = MutableSharedFlow()
        override fun play() { playWhenReady.value = true }
        override fun pause() { playWhenReady.value = false }
        override fun seekTo(positionMs: Long) = Unit
        override fun setSpeed(speed: Float) = Unit
        override fun selectVideoTrack(id: String?) = Unit
        override fun selectAudioTrack(id: String) = Unit
        override fun selectTextTrack(id: String?) = Unit
        override var volume = 1f
        override val maxVolumeBoost = 2f
        override var volumeBoost = 1f
        override fun load(media: MediaRequest, positionMs: Long, playWhenReady: Boolean) { this.playWhenReady.value = playWhenReady }
        override fun stop() { playWhenReady.value = false }
        override fun release() = Unit
        override fun setSubtitleOffset(offsetMs: Long) = Unit
    }

    private companion object {
        inline fun <reified T> stub(): T =
            Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, _ -> error("${method.name} not expected") } as T
    }
}
