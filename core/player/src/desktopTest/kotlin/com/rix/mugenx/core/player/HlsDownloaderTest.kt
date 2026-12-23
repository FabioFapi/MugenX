package com.rix.mugenx.core.player

import com.sun.net.httpserver.HttpServer
import java.io.File
import java.net.InetSocketAddress
import java.nio.file.Files
import java.util.concurrent.TimeUnit
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient

/**
 * HlsDownloader against a real HLS stream made by ffmpeg: a master playlist with a separate audio
 * rendition and AES-128 segments, served only with the right Referer. The local copy must read
 * back with ffprobe (the same ffmpeg HLS demuxer libmpv uses). Skipped without ffmpeg/ffprobe.
 */
class HlsDownloaderTest {
    private val work: File = Files.createTempDirectory("hls-download-test").toFile()
    private var server: HttpServer? = null

    @AfterTest
    fun cleanUp() {
        server?.stop(0)
        work.deleteRecursively()
    }

    @Test
    fun savesMasterWithAudioRenditionAndDecryptedSegments() = runBlocking {
        if (!hasTool("ffmpeg") || !hasTool("ffprobe")) {
            println("ffmpeg/ffprobe not installed: HlsDownloaderTest skipped")
            return@runBlocking
        }
        val origin = File(work, "origin").apply { mkdirs() }
        File(origin, "enc.key").writeBytes(ByteArray(16) { (it * 7).toByte() })
        File(origin, "keyinfo").writeText("/enc.key\n${File(origin, "enc.key").absolutePath}\n")
        val made = run(
            origin,
            "ffmpeg", "-v", "error", "-y",
            "-f", "lavfi", "-i", "testsrc=size=160x120:rate=25",
            "-f", "lavfi", "-i", "sine=frequency=440:sample_rate=44100",
            "-t", "6", "-map", "0:v", "-map", "1:a",
            "-c:v", "libx264", "-preset", "ultrafast", "-g", "50", "-c:a", "aac",
            "-f", "hls", "-hls_time", "2", "-hls_playlist_type", "vod",
            "-hls_key_info_file", "keyinfo",
            "-var_stream_map", "v:0,agroup:aud a:0,agroup:aud,language:ita,name:Italiano",
            "-master_pl_name", "master.m3u8",
            "-hls_segment_filename", "v%v/seg%d.ts", "v%v/index.m3u8",
        )
        assertTrue(made, "ffmpeg could not make the test stream")

        val referers = mutableListOf<String?>()
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/") { ex ->
                val referer = ex.requestHeaders.getFirst("Referer")
                synchronized(referers) { referers += referer }
                val file = File(origin, ex.requestURI.path.removePrefix("/"))
                if (referer != REFERER || !file.isFile) {
                    ex.sendResponseHeaders(403, -1)
                } else {
                    val body = file.readBytes()
                    ex.sendResponseHeaders(200, body.size.toLong())
                    ex.responseBody.use { it.write(body) }
                }
                ex.close()
            }
            start()
        }
        val url = "http://127.0.0.1:${server!!.address.port}/master.m3u8"
        val out = File(work, "copy")
        var last = Triple(0, 0, 0L)

        val index = HlsDownloader(OkHttpClient()).download(url, mapOf("Referer" to REFERER), out) { done, total, bytes ->
            last = Triple(done, total, bytes)
        }

        assertTrue(index.isFile)
        val (done, total, bytes) = last
        assertEquals(total, done)
        val originSegments = origin.walk().count { it.name.endsWith(".ts") }
        assertEquals(originSegments, total, "every video and audio segment")
        assertTrue(bytes > 0)
        assertTrue(referers.all { it == REFERER })
        val playlists = out.listFiles { f -> f.name.endsWith(".m3u8") }!!.map { it.name }.sorted()
        assertEquals(listOf("audio-0.m3u8", "index.m3u8", "video.m3u8"), playlists)
        out.listFiles { f -> f.name.endsWith(".m3u8") }!!.forEach { playlist ->
            val text = playlist.readText()
            assertFalse(text.contains("EXT-X-KEY"), "${playlist.name} still has a key")
            assertFalse(text.contains("http"), "${playlist.name} still points online")
        }
        assertTrue(index.readText().contains("URI=\"audio-0.m3u8\""))

        val probe = output(out, "ffprobe", "-v", "error", "-show_entries", "stream=codec_type:format=duration", "-of", "default=nw=1", index.name)
        assertTrue(probe.contains("codec_type=video"), probe)
        assertTrue(probe.contains("codec_type=audio"), probe)
        val duration = Regex("duration=([0-9.]+)").find(probe)?.groupValues?.get(1)?.toDouble() ?: 0.0
        assertTrue(duration in 5.0..7.5, "duration $duration")

        val before = referers.size
        HlsDownloader(OkHttpClient()).download(url, mapOf("Referer" to REFERER), out) { _, _, _ -> }
        assertEquals(3, referers.size - before)
    }

    private fun hasTool(name: String) = runCatching { run(work, name, "-version") }.getOrDefault(false)

    private fun run(dir: File, vararg command: String): Boolean {
        val process = ProcessBuilder(*command).directory(dir).redirectErrorStream(true).start()
        process.inputStream.readBytes()
        return process.waitFor(60, TimeUnit.SECONDS) && process.exitValue() == 0
    }

    private fun output(dir: File, vararg command: String): String {
        val process = ProcessBuilder(*command).directory(dir).redirectErrorStream(true).start()
        val text = process.inputStream.readBytes().decodeToString()
        process.waitFor(60, TimeUnit.SECONDS)
        return text
    }

    private companion object {
        const val REFERER = "https://example.org/"
    }
}
