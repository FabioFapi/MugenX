package com.rix.mugenx.core.player

import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.net.URI
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import okhttp3.OkHttpClient
import okhttp3.Request

class HlsProxyTest {
    private val key = ByteArray(16) { it.toByte() }
    private val plain = ByteArray(1000) { (it % 251).toByte() }
    private val seenHeaders = mutableListOf<String?>()

    private val origin = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        createContext("/") { ex ->
            seenHeaders += ex.requestHeaders.getFirst("X-Token")
            val path = ex.requestURI.path
            val body: ByteArray = when {
                path == "/master" -> "#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=1\nvideo/720.m3u8?t=1\n".toByteArray()
                path == "/multi" -> """
                    #EXTM3U
                    #EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID="aud",NAME="ita",URI="audio/ita.m3u8"
                    #EXT-X-STREAM-INF:BANDWIDTH=800000,AVERAGE-BANDWIDTH=700000,RESOLUTION=854x480,AUDIO="aud"
                    480p/playlist.m3u8
                    #EXT-X-STREAM-INF:BANDWIDTH=1500000,RESOLUTION=1280x720,AUDIO="aud"
                    720p/playlist.m3u8
                    #EXT-X-STREAM-INF:BANDWIDTH=3000000,RESOLUTION=1920x1080,AUDIO="aud"
                    1080p/playlist.m3u8
                """.trimIndent().toByteArray()
                path == "/video/720.m3u8" -> """
                    #EXTM3U
                    #EXT-X-MEDIA-SEQUENCE:5
                    #EXT-X-KEY:METHOD=AES-128,URI="/enc.key"
                    #EXTINF:4,
                    seg0.ts
                    #EXT-X-KEY:METHOD=AES-128,URI="/enc.key",IV=0x000000000000000000000000000000AA
                    #EXTINF:4,
                    https://other.example/seg1.ts
                    #EXT-X-ENDLIST
                """.trimIndent().toByteArray()
                path == "/enc.key" -> key
                path == "/video/seg0.ts" -> encrypt(plain, ivOf(5))
                else -> ByteArray(0)
            }
            ex.sendResponseHeaders(200, body.size.toLong())
            ex.responseBody.use { it.write(body) }
        }
        start()
    }
    private val originUrl = "http://127.0.0.1:${origin.address.port}"
    private val client = OkHttpClient()
    private val proxy = HlsProxy(client)

    @AfterTest
    fun stop() = origin.stop(0)

    private fun get(url: String) = client.newCall(Request.Builder().url(url).build()).execute().use { it.body.bytes() }

    @Test
    fun decryptsAes128SegmentsAndForwardsHeaders() {
        val master = String(get(proxy.urlFor("$originUrl/master", mapOf("X-Token" to "abc"))))
        val variant = master.lines().first { it.startsWith("http") }
        val media = String(get(variant))
        assertFalse(media.contains("#EXT-X-KEY"), media)
        val segments = media.lines().filter { it.startsWith("http") }
        assertEquals(2, segments.size)
        assertTrue(segments[0].contains("iv=" + "5".padStart(32, '0')), segments[0])
        assertTrue(segments[1].contains("iv=000000000000000000000000000000AA"), segments[1])
        assertContentEquals(plain, get(segments[0]))
        assertTrue(seenHeaders.all { it == "abc" }, "every origin request carries the source headers: $seenHeaders")
    }

    @Test
    fun masterWithManyRenditionsShowsHlsTagsWithin512Bytes() {
        val master = buildString {
            appendLine("#EXTM3U")
            repeat(45) { appendLine("#EXT-X-MEDIA:TYPE=SUBTITLES,GROUP-ID=\"subs\",LANGUAGE=\"l$it\",URI=\"https://cdn.example/playlist/1?type=subtitle&rendition=l$it&token=abcdefghij\"") }
            appendLine("#EXT-X-STREAM-INF:BANDWIDTH=1000,CODECS=\"avc1.64001f,mp4a.40.2\",RESOLUTION=1280x720,SUBTITLES=\"subs\"")
            appendLine("https://cdn.example/playlist/1?type=video&rendition=720p")
        }
        val rewritten = proxy.rewrite(master, "https://cdn.example/playlist/1", "s", emptyMap())
        val head = rewritten.take(512)
        assertTrue(head.startsWith("#EXTM3U"), head)
        assertTrue("#EXT-X-STREAM-INF" in head && "#EXT-X-VERSION" in head, head)
        val lines = rewritten.lines()
        assertEquals(45, lines.count { it.startsWith("#EXT-X-MEDIA:") })
        val variant = lines.indexOfFirst { it.startsWith("#EXT-X-STREAM-INF") }
        assertTrue(lines[variant + 1].startsWith("http://127.0.0.1"), lines[variant + 1])
    }

    @Test
    fun labelsDecryptedSegmentsByContent() {
        assertEquals("video/mp2t", HlsProxy.segmentType(byteArrayOf(0x47, 0x40, 0x00, 0x10)))
        assertEquals("video/mp4", HlsProxy.segmentType(byteArrayOf(0, 0, 0, 24) + "moof".toByteArray()))
        assertEquals("video/mp4", HlsProxy.segmentType(byteArrayOf(0, 0, 0, 24) + "ftyp".toByteArray()))
        assertEquals("audio/aac", HlsProxy.segmentType("ID3".toByteArray() + byteArrayOf(4, 0)))
        assertEquals("application/octet-stream", HlsProxy.segmentType(byteArrayOf(1, 2, 3)))
    }

    @Test
    fun playlistUrlsEndInM3u8AndStillResolve() {
        val url = proxy.urlFor("$originUrl/master", mapOf("X-Token" to "abc"), isPlaylist = true)
        assertTrue(URI(url).path.endsWith(".m3u8"), url)
        val master = String(get(url))
        assertTrue(master.startsWith("#EXTM3U"), master)
        val variant = master.lines().first { it.startsWith("http") }
        assertTrue(URI(variant).path.endsWith(".m3u8"), variant)
    }

    @Test
    fun rewritesPlaylistsRequestedWithRangeFromStart() {
        val request = Request.Builder().url(proxy.urlFor("$originUrl/master", emptyMap())).header("Range", "bytes=0-").build()
        val master = client.newCall(request).execute().use { it.body.string() }
        assertTrue(master.lines().any { it.startsWith("http://127.0.0.1") && "/m/" in it }, master)
    }

    @Test
    fun leavesLocalAndNonHttpUris() {
        assertEquals("/home/me/video.mp4", proxy.urlFor("/home/me/video.mp4", emptyMap()))
        assertEquals("file:///tmp/a.mp4", proxy.urlFor("file:///tmp/a.mp4", emptyMap()))
        assertEquals("127.0.0.1", URI(proxy.urlFor("$originUrl/x.mp4", emptyMap())).host)
    }

    @Test
    fun listsTheVariantsOfAMasterPlaylist() {
        val url = proxy.urlFor("$originUrl/multi", emptyMap())
        assertTrue(proxy.variants(url).isEmpty(), "nothing before VLC fetched the master")
        val master = String(get(url))
        assertEquals(
            listOf(HlsVariant(0, 854, 480, 800000), HlsVariant(1, 1280, 720, 1500000), HlsVariant(2, 1920, 1080, 3000000)),
            proxy.variants(url),
        )
        assertEquals(3, master.lines().count { it.startsWith("#EXT-X-STREAM-INF") }, master)
    }

    @Test
    fun fetchesTheVariantsForPlayersThatOpenTheStreamThemselves() {
        assertEquals(listOf(480, 720, 1080), proxy.fetchVariants("$originUrl/multi", emptyMap()).map { it.height })
        assertTrue(proxy.fetchVariants("$originUrl/video/720.m3u8", emptyMap()).isEmpty())
    }

    @Test
    fun forcedVariantKeepsOnlyThatQuality() {
        val url = proxy.urlFor("$originUrl/multi", emptyMap(), variant = 1)
        val master = String(get(url))
        val infos = master.lines().filter { it.startsWith("#EXT-X-STREAM-INF") }
        assertEquals(1, infos.size, master)
        assertTrue("RESOLUTION=1280x720" in infos[0], master)
        val uris = master.lines().filter { it.startsWith("http") }
        assertEquals(1, uris.size, master)
        assertTrue("720p" in java.net.URLDecoder.decode(uris[0], Charsets.UTF_8), uris[0])
        assertTrue(master.lines().any { it.startsWith("#EXT-X-MEDIA:") && "/m/" in it }, master)
        assertEquals(3, proxy.variants(url).size)
    }

    @Test
    fun parsesAttributes() {
        val line = "#EXT-X-KEY:METHOD=AES-128,URI=\"/storage/enc.key\",IV=0x43A6"
        assertEquals("AES-128", HlsProxy.attribute(line, "METHOD"))
        assertEquals("/storage/enc.key", HlsProxy.attribute(line, "URI"))
        assertEquals("0x43A6", HlsProxy.attribute(line, "IV"))
    }

    private fun ivOf(sequence: Long) = ByteArray(16).also { bytes ->
        var value = sequence
        for (i in 15 downTo 8) { bytes[i] = (value and 0xFF).toByte(); value = value shr 8 }
    }

    private fun encrypt(data: ByteArray, iv: ByteArray): ByteArray = Cipher.getInstance("AES/CBC/PKCS5Padding").run {
        init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(iv))
        doFinal(data)
    }
}
