package com.rix.mugenx.core.player

import androidx.compose.ui.graphics.toPixelMap
import com.rix.mugenx.core.network.BufferSizeOption
import com.rix.mugenx.core.providerapi.SubtitleTrack
import com.sun.net.httpserver.HttpServer
import java.io.File
import java.net.InetSocketAddress
import java.util.Collections
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient

/**
 * The libmpv engine against a real libmpv: a 3 s clip (frames, duration, real end) and the same
 * clip as AES-128 HLS behind a server that refuses requests without the source's headers.
 * An HDR clip checks that its colors are converted and that subtitles come back after it.
 * Skipped where libmpv is not installed (`apt install libmpv2`).
 */
class MpvPlayerEngineTest {
    private val dir = File(javaClass.getResource("/mpv/clip.mp4")!!.toURI()).parentFile
    private val requests = Collections.synchronizedList(mutableListOf<String>())
    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        createContext("/") { exchange ->
            val name = exchange.requestURI.path.substringAfterLast('/')
            val token = exchange.requestHeaders.getFirst("X-Token")
            val origin = exchange.requestHeaders.getFirst("Origin")
            synchronized(requests) { requests += "$name token=$token origin=$origin ua=${exchange.requestHeaders.getFirst("User-Agent")}" }
            val file = File(dir, name)
            if (token != "abc" || origin != "https://site.example" || !file.isFile) {
                exchange.sendResponseHeaders(if (file.isFile) 403 else 404, -1)
            } else {
                val bytes = file.readBytes()
                exchange.sendResponseHeaders(200, bytes.size.toLong())
                exchange.responseBody.use { it.write(bytes) }
            }
            exchange.close()
        }
        start()
    }
    private val base = "http://127.0.0.1:${server.address.port}"
    private val engine: PlayerEngine? = MpvPlayerEngine.create(
        localFileFor = { null },
        proxy = HlsProxy(OkHttpClient()),
        config = PlayerConfig(BufferSizeOption.MEDIUM, softwareDecoding = true),
    )

    @AfterTest
    fun tearDown() {
        engine?.release()
        server.stop(0)
    }

    private fun request(uri: String, headers: Map<String, String> = emptyMap()) =
        MediaRequest(uri, null, "test", headers, emptyList())

    @Test
    fun playsAFileToItsRealEnd(): Unit = runBlocking<Unit> {
        val player = engine ?: return@runBlocking println("libmpv not installed: skipped")
        player.volume = 0f
        player.load(request(File(dir, "clip.mp4").absolutePath), 0, playWhenReady = true)
        val event = withTimeout(20_000) { player.events.first() }
        assertEquals(PlayerEvent.Ended, event)
        assertTrue(player.duration in 2_500..3_500, "duration ${player.duration}")
        val frame = (player as VideoFrameSource).frame.value
        assertNotNull(frame, "a frame was rendered")
        assertEquals(320 to 240, frame.width to frame.height)
        assertEquals(320 to 240, player.videoSize.value)
    }

    @Test
    fun playsEncryptedHlsSendingEveryHeader(): Unit = runBlocking<Unit> {
        val player = engine ?: return@runBlocking println("libmpv not installed: skipped")
        player.volume = 0f
        val headers = mapOf(
            "X-Token" to "abc",
            "Origin" to "https://site.example",
            "Accept" to "text/html,application/xhtml+xml,*/*",
            "User-Agent" to "TestAgent/1.0",
            "Referer" to "https://site.example/",
        )
        player.load(request("$base/index.m3u8", headers), 0, playWhenReady = true)
        val event = withTimeout(30_000) { player.events.first() }
        assertEquals(PlayerEvent.Ended, event, "requests: $requests")
        assertTrue(requests.any { it.startsWith("enc.key token=abc") }, "key fetched with the headers: $requests")
        assertTrue(requests.any { it.startsWith("seg0.ts token=abc origin=https://site.example ua=TestAgent/1.0") }, "$requests")
        assertNotNull((player as VideoFrameSource).frame.value)
    }

    @Test
    fun startsPausedAtThePositionAndListsTracks(): Unit = runBlocking<Unit> {
        val player = engine ?: return@runBlocking println("libmpv not installed: skipped")
        player.load(request(File(dir, "clip.mp4").absolutePath), 1_500, playWhenReady = false)
        val tracks = withTimeout(20_000) {
            player.tracks.first { t -> t.video.any { it.selected } && t.audio.isNotEmpty() }
        }
        withTimeout(20_000) { player.status.first { it == PlaybackStatus.READY } }
        assertEquals(false, player.playWhenReady.value)
        assertEquals(false, player.isPlaying.value)
        assertTrue(player.currentPosition in 1_000..2_000, "position ${player.currentPosition}")
        val video = tracks.video.single()
        assertEquals(320 to 240, video.width to video.height)
        assertTrue(tracks.textDisabled, "$tracks")
        withTimeout(10_000) { (player as VideoFrameSource).frame.first { it != null } }
    }

    @Test
    fun aMissingStreamIsAnErrorAfterTheProxyTry(): Unit = runBlocking<Unit> {
        val player = engine ?: return@runBlocking println("libmpv not installed: skipped")
        player.load(request("$base/missing.m3u8", mapOf("X-Token" to "abc", "Origin" to "https://site.example")), 0, playWhenReady = true)
        val error = withTimeout(30_000) { player.events.filterIsInstance<PlayerEvent.Error>().first() }
        assertTrue(error.message.startsWith("mpv:"), error.message)
        assertEquals(2, requests.count { it.startsWith("missing.m3u8") }, "$requests")
    }

    @Test
    fun hdrColorsAreConverted(): Unit = runBlocking<Unit> {
        val player = engine as? MpvPlayerEngine ?: return@runBlocking println("libmpv not installed: skipped")
        player.volume = 0f
        player.load(request(File(dir, "hdr.mp4").absolutePath), 0, playWhenReady = true)
        withTimeout(10_000) { player.status.first { it == PlaybackStatus.READY } }
        delay(1_000)
        if (!player.convertsHdr) return@runBlocking println("gpu filter not available: skipped")
        val color = assertNotNull(player.frame.value).toPixelMap()[80, 60]
        assertTrue(color.red > 0.9f && color.green < 0.2f && color.blue < 0.2f, "$color")
    }

    @Test
    fun subtitlesAreShownAfterAnHdrVideo(): Unit = runBlocking<Unit> {
        val player = engine ?: return@runBlocking println("libmpv not installed: skipped")
        player.volume = 0f
        player.load(request(File(dir, "hdr.mp4").absolutePath), 0, playWhenReady = true)
        withTimeout(10_000) { player.status.first { it == PlaybackStatus.READY } }
        delay(1_000)
        val subtitles = listOf(SubtitleTrack(File(dir, "black.srt").absolutePath, "en"))
        player.load(request(File(dir, "black.mp4").absolutePath).copy(subtitles = subtitles), 0, playWhenReady = true)
        delay(2_000)
        val pixels = assertNotNull((player as VideoFrameSource).frame.value).toPixelMap()
        assertTrue((0 until pixels.height).any { y -> (0 until pixels.width).any { x -> pixels[x, y].green > 0.4f } }, "no subtitle drawn")
    }

    @Test
    fun theHdrFilterKeepsTheShapeOfTheVideo() {
        assertEquals(1920 to 1080, MpvPlayerEngine.hdrFilterSize(3840, 2160, sideways = false))
        assertEquals(1280 to 720, MpvPlayerEngine.hdrFilterSize(1280, 720, sideways = false))
        assertEquals(1080 to 1920, MpvPlayerEngine.hdrFilterSize(1920, 1080, sideways = true))
        assertEquals(null, MpvPlayerEngine.hdrFilterSize(0, 0, sideways = false))
    }
}
