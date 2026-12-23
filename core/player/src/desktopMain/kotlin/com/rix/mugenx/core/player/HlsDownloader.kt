package com.rix.mugenx.core.player

import java.io.File
import java.io.IOException
import java.net.URI
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Saves an HLS stream as a local copy that libmpv (ffmpeg's HLS demuxer) plays from disk:
 * `index.m3u8` plus one media playlist per rendition and their segments, all in one folder with
 * relative names.
 *  - Master playlist: the variant with the highest BANDWIDTH and the audio renditions of its group
 *    (separate audio tracks, e.g. the Italian dub). Subtitle renditions and I-frame playlists are
 *    left out.
 *  - AES-128 segments (and initialization sections) are decrypted while saving, so the local
 *    playlists have no keys. SAMPLE-AES (DRM-like) is not supported and fails.
 *  - Byte ranges are fetched with Range requests and saved as separate files.
 *  - Resume: a segment already on disk is not fetched again.
 */
internal class HlsDownloader(private val client: OkHttpClient) {

    fun interface Progress {
        fun report(done: Int, total: Int, bytes: Long)
    }

    private class Job(
        val url: String,
        val fileName: String,
        val range: LongRange?,
        val key: Key?,
        val sequence: Long,
    )

    private class Key(val uri: String, val iv: ByteArray?)

    private class MediaPlaylist(val name: String, val lines: List<String>, val jobs: List<Job>)

    suspend fun download(uri: String, headers: Map<String, String>, folder: File, progress: Progress): File {
        folder.mkdirs()
        val first = fetchText(uri, headers)
        val (masterLines, renditions) = if (first.contains("#EXT-X-STREAM-INF")) {
            rewriteMaster(uri, first)
        } else {
            null to listOf("video" to uri)
        }
        val playlists = renditions.map { (name, url) ->
            val text = if (url == uri) first else fetchText(url, headers)
            if (text.contains("#EXT-X-STREAM-INF")) throw IOException("nested master playlist")
            parseMedia(name, url, text)
        }
        val jobs = playlists.flatMap { it.jobs }
        val keys = mutableMapOf<String, ByteArray>()
        val keyLock = Mutex()
        val counter = Mutex()
        var done = 0
        var bytes = 0L
        progress.report(0, jobs.size, 0L)

        coroutineScope {
            jobs.chunked((jobs.size + PARALLEL - 1) / PARALLEL).map { part ->
                async(Dispatchers.IO) {
                    for (job in part) {
                        ensureActive()
                        val target = File(folder, job.fileName)
                        val size = if (target.isFile && target.length() > 0) {
                            target.length()
                        } else {
                            var data = withRetry { fetchBytes(job.url, headers, job.range) }
                            val key = job.key
                            if (key != null) {
                                val keyBytes = keyLock.withLock { keys.getOrPut(key.uri) { withRetry { fetchBytes(key.uri, headers, null) } } }
                                data = decrypt(data, keyBytes, key.iv ?: sequenceIv(job.sequence))
                            }
                            val tmp = File(folder, job.fileName + ".part")
                            tmp.writeBytes(data)
                            if (!tmp.renameTo(target)) throw IOException("cannot save ${job.fileName}")
                            data.size.toLong()
                        }
                        counter.withLock {
                            done++
                            bytes += size
                            progress.report(done, jobs.size, bytes)
                        }
                    }
                }
            }.awaitAll()
        }

        withContext(Dispatchers.IO) {
            playlists.forEach { File(folder, "${it.name}.m3u8").writeText(it.lines.joinToString("\n", postfix = "\n")) }
            val index = File(folder, INDEX)
            if (masterLines != null) {
                index.writeText(masterLines.joinToString("\n", postfix = "\n"))
            } else {
                File(folder, "video.m3u8").copyTo(index, overwrite = true)
            }
        }
        return File(folder, INDEX)
    }

    private fun rewriteMaster(baseUrl: String, text: String): Pair<List<String>, List<Pair<String, String>>> {
        val lines = text.lines().map { it.trim() }
        data class Variant(val tag: String, val url: String, val bandwidth: Long, val audio: String?)
        val variants = mutableListOf<Variant>()
        lines.forEachIndexed { i, line ->
            if (line.startsWith("#EXT-X-STREAM-INF:")) {
                val url = lines.drop(i + 1).firstOrNull { it.isNotEmpty() && !it.startsWith("#") } ?: return@forEachIndexed
                val attrs = attributes(line.substringAfter(':'))
                variants += Variant(line, resolve(baseUrl, url), attrs["BANDWIDTH"]?.toLongOrNull() ?: 0L, attrs["AUDIO"])
            }
        }
        val best = variants.maxByOrNull { it.bandwidth } ?: throw IOException("no variant in master playlist")
        val renditions = mutableListOf("video" to best.url)
        val out = mutableListOf("#EXTM3U")
        lines.filter { it.startsWith("#EXT-X-MEDIA:") }.forEach { line ->
            val attrs = attributes(line.substringAfter(':'))
            val uri = attrs["URI"] ?: return@forEach
            if (attrs["TYPE"] != "AUDIO" || attrs["GROUP-ID"] != best.audio) return@forEach
            val name = "audio-${renditions.size - 1}"
            renditions += name to resolve(baseUrl, uri)
            out += line.replace(URI_ATTRIBUTE, "URI=\"$name.m3u8\"")
        }
        out += best.tag.replace(SUBTITLES_ATTRIBUTE, "")
        out += "video.m3u8"
        return out to renditions
    }

    private fun parseMedia(name: String, baseUrl: String, text: String): MediaPlaylist {
        val out = mutableListOf<String>()
        val jobs = mutableListOf<Job>()
        val fragmented = text.contains("#EXT-X-MAP")
        var key: Key? = null
        var sequence = 0L
        var rangeSpec: String? = null
        val rangeEnds = mutableMapOf<String, Long>()
        var ended = false

        fun byteRange(spec: String, url: String): LongRange {
            val length = spec.substringBefore('@').trim().toLong()
            val offset = spec.substringAfter('@', "").trim().toLongOrNull() ?: rangeEnds[url] ?: 0L
            rangeEnds[url] = offset + length
            return offset until offset + length
        }

        for (raw in text.lines()) {
            val line = raw.trim()
            when {
                line.isEmpty() -> Unit
                line.startsWith("#EXT-X-MEDIA-SEQUENCE:") -> {
                    sequence = line.substringAfter(':').trim().toLongOrNull() ?: 0L
                    out += line
                }
                line.startsWith("#EXT-X-KEY:") -> {
                    val attrs = attributes(line.substringAfter(':'))
                    key = when (attrs["METHOD"]) {
                        null, "NONE" -> null
                        "AES-128" -> Key(resolve(baseUrl, attrs["URI"] ?: throw IOException("key without URI")), attrs["IV"]?.let(::hexIv))
                        else -> throw IOException("unsupported encryption ${attrs["METHOD"]}")
                    }
                }
                line.startsWith("#EXT-X-MAP:") -> {
                    val attrs = attributes(line.substringAfter(':'))
                    val url = resolve(baseUrl, attrs["URI"] ?: throw IOException("map without URI"))
                    val fileName = "$name-init-${jobs.size}.mp4"
                    jobs += Job(url, fileName, attrs["BYTERANGE"]?.let { byteRange(it, url) }, key, sequence)
                    out += "#EXT-X-MAP:URI=\"$fileName\""
                }
                line.startsWith("#EXT-X-BYTERANGE:") -> rangeSpec = line.substringAfter(':')
                line.startsWith("#EXT-X-ENDLIST") -> {
                    ended = true
                    out += line
                }
                line.startsWith("#") -> out += line
                else -> {
                    val url = resolve(baseUrl, line)
                    val segmentRange = rangeSpec?.let { byteRange(it, url) }
                    rangeSpec = null
                    val fileName = "$name-${jobs.size}.${segmentExtension(url, fragmented)}"
                    jobs += Job(url, fileName, segmentRange, key, sequence)
                    sequence++
                    out += fileName
                }
            }
        }
        if (!ended) out += "#EXT-X-ENDLIST"
        if (jobs.isEmpty()) throw IOException("empty playlist")
        return MediaPlaylist(name, out, jobs)
    }

    private fun fetchText(url: String, headers: Map<String, String>): String =
        withRetry { fetchBytes(url, headers, null) }.decodeToString()

    private fun fetchBytes(url: String, headers: Map<String, String>, range: LongRange?): ByteArray {
        val request = Request.Builder().url(url)
            .apply { headers.forEach { (k, v) -> header(k, v) } }
            .apply { if (range != null) header("Range", "bytes=${range.first}-${range.last}") }
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code} for ${HlsProxy.describe(url)}")
            return response.body.bytes()
        }
    }

    private inline fun <T> withRetry(block: () -> T): T {
        var last: Exception? = null
        repeat(RETRIES) {
            try {
                return block()
            } catch (e: IOException) {
                last = e
            }
        }
        throw last ?: IOException("download failed")
    }

    private fun decrypt(data: ByteArray, key: ByteArray, iv: ByteArray): ByteArray =
        Cipher.getInstance("AES/CBC/PKCS5Padding").run {
            init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(iv))
            doFinal(data)
        }

    private fun sequenceIv(sequence: Long): ByteArray =
        ByteArray(16).also { iv -> for (i in 0 until 8) iv[15 - i] = (sequence shr (8 * i)).toByte() }

    private fun hexIv(value: String): ByteArray {
        val hex = value.removePrefix("0x").removePrefix("0X").padStart(32, '0').takeLast(32)
        return ByteArray(16) { i -> hex.substring(i * 2, i * 2 + 2).toInt(16).toByte() }
    }

    private fun segmentExtension(url: String, fragmented: Boolean): String {
        val ext = url.substringBefore('?').substringAfterLast('/').substringAfterLast('.', "").lowercase()
        return if (ext in SEGMENT_EXTENSIONS) ext else if (fragmented) "m4s" else "ts"
    }

    private fun resolve(base: String, url: String): String = URI(base).resolve(url.trim()).toString()

    private fun attributes(list: String): Map<String, String> =
        ATTRIBUTE.findAll(list).associate { m -> m.groupValues[1] to m.groupValues[2].removeSurrounding("\"") }

    companion object {
        const val INDEX = "index.m3u8"
        private const val PARALLEL = 4
        private const val RETRIES = 3
        private val SEGMENT_EXTENSIONS = setOf("ts", "m4s", "mp4", "m4a", "m4v", "aac", "mp3", "ac3", "eac3")
        private val ATTRIBUTE = Regex("""([A-Z0-9-]+)=("[^"]*"|[^,]*)""")
        private val URI_ATTRIBUTE = Regex("""URI="[^"]*"""")
        private val SUBTITLES_ATTRIBUTE = Regex(""",?SUBTITLES="[^"]*"""")
    }
}
