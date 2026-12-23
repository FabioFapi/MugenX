package com.rix.mugenx.core.player

import com.rix.mugenx.core.common.AppLog
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Local HTTP proxy between VLC and the stream servers (desktop).
 *
 * - HLS encrypted with AES-128: libVLC builds without libgcrypt (Arch `libvlc`, among
 *   others) cannot decrypt it and play forever without a frame. The proxy rewrites playlists so
 *   every segment goes through it, decrypts the segments with the playlist's key and IV, and hands
 *   VLC plain segments with the EXT-X-KEY tags removed.
 * - Headers: VLC can send only Referer and User-Agent; through the proxy every request carries all
 *   the headers the provider asked for.
 * - Anything that is not a playlist (an mp4, a plain segment) is passed through as is, Range
 *   requests included, so seeking in progressive files keeps working.
 *
 * - Qualities: the variants of a master playlist are read ([variants]) and one can be forced
 *   ([urlFor] with a variant): VLC then gets a master with only that variant, since libVLC does
 *   not expose HLS variants as tracks.
 *
 * It listens on 127.0.0.1 only, under a random path prefix, so other local programs cannot use it.
 * SAMPLE-AES and DRM streams are left untouched (VLC gets them as they are).
 *
 * Master playlists are reordered so libVLC recognises them as HLS ([hlsTagsFirst]).
 *
 * Every playlist served and every failed request is logged (host and path only: the query often
 * carries tokens), so Settings → Diagnostics shows where a stream stops.
 */
class HlsProxy(private val client: OkHttpClient) {

    private val secret = ByteArray(16).also(SecureRandom()::nextBytes).joinToString("") { "%02x".format(it) }
    private val sessions = ConcurrentHashMap<String, Map<String, String>>()
    private val keys = ConcurrentHashMap<String, ByteArray>()
    private val forcedVariants = ConcurrentHashMap<String, Int>()
    private val sessionVariants = ConcurrentHashMap<String, List<HlsVariant>>()

    private val decryptLogged = ConcurrentHashMap.newKeySet<String>()

    private val server: HttpServer by lazy {
        HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0).apply {
            executor = Executors.newCachedThreadPool { runnable -> Thread(runnable, "hls-proxy").apply { isDaemon = true } }
            createContext("/$secret/") { exchange -> handle(exchange) }
            start()
        }
    }

    private val base: String get() = "http://127.0.0.1:${server.address.port}/$secret"

    fun urlFor(uri: String, headers: Map<String, String>, isPlaylist: Boolean = false, variant: Int? = null): String {
        if (!uri.startsWith("http://", ignoreCase = true) && !uri.startsWith("https://", ignoreCase = true)) return uri
        val session = sessions.size.toString(36) + "-" + System.nanoTime().toString(36)
        if (sessions.size > MAX_SESSIONS) {
            sessions.clear()
            forcedVariants.clear()
            sessionVariants.clear()
        }
        sessions[session] = headers
        variant?.let { forcedVariants[session] = it }
        return "$base/${Kind.STREAM.path}/$session${if (isPlaylist) PLAYLIST_NAME else ""}?u=${encode(uri)}"
    }

    fun variants(proxyUrl: String): List<HlsVariant> =
        sessionVariants[sessionOf(proxyUrl)].orEmpty()

    fun fetchVariants(uri: String, headers: Map<String, String>): List<HlsVariant> = runCatching {
        client.newCall(request(uri, headers).build()).execute().use { response ->
            if (!response.isSuccessful) return@use emptyList()
            parseVariants(response.body.string())
        }
    }.onFailure { AppLog.w(TAG, "variants of ${describe(uri)} not read", it) }.getOrDefault(emptyList())

    private fun sessionOf(proxyUrl: String) = proxyUrl.substringAfter("/${Kind.STREAM.path}/", "").substringBefore('?').substringBefore('/')

    private enum class Kind(val path: String) { STREAM("m"), SEGMENT("s") }

    private fun handle(exchange: HttpExchange) {
        try {
            val parts = exchange.requestURI.rawPath.removePrefix("/$secret/").split('/')
            val kind = Kind.entries.firstOrNull { it.path == parts.getOrNull(0) }
            val headers = parts.getOrNull(1)?.let(sessions::get)
            val query = queryOf(exchange.requestURI.rawQuery)
            val url = query["u"]
            if (kind == null || headers == null || url == null) {
                exchange.sendResponseHeaders(404, -1)
                return
            }
            when (kind) {
                Kind.STREAM -> stream(exchange, parts[1], headers, url)
                Kind.SEGMENT -> segment(exchange, parts[1], headers, url, query["k"], query["iv"])
            }
        } catch (e: Exception) {
            AppLog.w(TAG, "proxy request failed: ${exchange.requestURI.rawPath}", e)
            runCatching { exchange.sendResponseHeaders(502, -1) }
        } finally {
            exchange.close()
        }
    }

    private fun stream(exchange: HttpExchange, session: String, headers: Map<String, String>, url: String) {
        val range = exchange.requestHeaders.getFirst("Range")?.takeUnless { it.replace(" ", "") == "bytes=0-" }
        val request = request(url, headers).apply { if (range != null) header("Range", range) }.build()
        client.newCall(request).execute().use { response ->
            val body = response.body
            val contentType = response.header("Content-Type").orEmpty()
            val finalUrl = response.request.url.toString()
            val looksLikePlaylist = contentType.contains("mpegurl", ignoreCase = true) ||
                finalUrl.substringBefore('?').endsWith(".m3u8", ignoreCase = true)
            if (!response.isSuccessful) AppLog.w(TAG, "HTTP ${response.code} for ${describe(finalUrl)} ($session)")
            if (response.isSuccessful && range == null) {
                val head = body.source().peek().readUtf8Safely(7)
                if (looksLikePlaylist || head == "#EXTM3U") {
                    val text = body.string()
                    val rewritten = rewrite(text, finalUrl, session, headers).toByteArray()
                    AppLog.d(TAG, "playlist ${summarize(text)} ${describe(finalUrl)} ($session)")
                    exchange.responseHeaders.add("Content-Type", "application/vnd.apple.mpegurl")
                    exchange.sendResponseHeaders(200, rewritten.size.toLong())
                    exchange.responseBody.use { it.write(rewritten) }
                    return
                }
            }
            if (response.isSuccessful) {
                AppLog.d(TAG, "pass-through ${describe(finalUrl)} type=$contentType range=${range ?: "-"} ($session)")
            }
            passThrough(exchange, response)
        }
    }

    private fun segment(
        exchange: HttpExchange,
        session: String,
        headers: Map<String, String>,
        url: String,
        keyUrl: String?,
        ivHex: String?,
    ) {
        if (keyUrl == null) {
            client.newCall(request(url, headers).build()).execute().use { response ->
                if (!response.isSuccessful) AppLog.w(TAG, "HTTP ${response.code} for segment ${describe(url)} ($session)")
                passThrough(exchange, response)
            }
            return
        }
        val key = keys.getOrPut(keyUrl) {
            client.newCall(request(keyUrl, headers).build()).execute().use { response ->
                check(response.isSuccessful) { "key HTTP ${response.code} for ${describe(keyUrl)}" }
                response.body.bytes().also { if (it.size != 16) AppLog.w(TAG, "key of ${it.size} bytes from ${describe(keyUrl)}") }
            }
        }
        val encrypted = client.newCall(request(url, headers).build()).execute().use { response ->
            if (!response.isSuccessful) {
                AppLog.w(TAG, "HTTP ${response.code} for segment ${describe(url)} ($session)")
                exchange.sendResponseHeaders(response.code, -1)
                return
            }
            response.body.bytes()
        }
        val iv = ivHex?.let(::hexToBytes) ?: ByteArray(16)
        val plain = Cipher.getInstance("AES/CBC/PKCS5Padding").run {
            init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(iv))
            doFinal(encrypted)
        }
        val type = segmentType(plain)
        exchange.responseHeaders.add("Content-Type", type)
        exchange.sendResponseHeaders(200, plain.size.toLong())
        exchange.responseBody.use { it.write(plain) }
        if (keys.size > MAX_KEYS) keys.clear()
        if (decryptLogged.add(session)) AppLog.d(TAG, "segments decrypted, type $type ($session)")
        if (decryptLogged.size > MAX_SESSIONS) decryptLogged.clear()
    }

    private fun passThrough(exchange: HttpExchange, response: okhttp3.Response) {
        listOf("Content-Type", "Content-Range", "Accept-Ranges").forEach { name ->
            response.header(name)?.let { exchange.responseHeaders.add(name, it) }
        }
        val length = response.body.contentLength()
        exchange.sendResponseHeaders(response.code, if (length >= 0) length else 0)
        exchange.responseBody.use { out -> response.body.byteStream().use { it.copyTo(out) } }
    }

    internal fun rewrite(text: String, playlistUrl: String, session: String, headers: Map<String, String>): String {
        val parent = playlistUrl.toHttpUrlOrNull()
        fun resolve(uri: String) = parent?.resolve(uri)?.toString() ?: uri
        fun stream(uri: String) = "$base/${Kind.STREAM.path}/$session$PLAYLIST_NAME?u=${encode(resolve(uri))}"
        val media = text.contains("#EXTINF")
        var keyUrl: String? = null
        var explicitIv: String? = null
        var sequence = 0L
        var index = 0L
        var variantInfo: String? = null
        val variants = mutableListOf<HlsVariant>()
        val forced = forcedVariants[session]

        fun segment(uri: String, iv: String?): String {
            val params = StringBuilder("u=").append(encode(resolve(uri)))
            keyUrl?.let { params.append("&k=").append(encode(it)).append("&iv=").append(iv) }
            return "$base/${Kind.SEGMENT.path}/$session?$params"
        }

        val out = StringBuilder()
        text.lineSequence().forEach { raw ->
            val line = raw.trimEnd('\r')
            when {
                line.startsWith("#EXT-X-MEDIA-SEQUENCE:") -> {
                    sequence = line.substringAfter(':').trim().toLongOrNull() ?: 0L
                    out.appendLine(line)
                }
                media && line.startsWith("#EXT-X-KEY:") -> {
                    val method = attribute(line, "METHOD")
                    if (method == "AES-128") {
                        keyUrl = attribute(line, "URI")?.let(::resolve)
                        explicitIv = attribute(line, "IV")?.removePrefix("0x")?.removePrefix("0X")
                    } else {
                        keyUrl = null
                        explicitIv = null
                        if (method != "NONE") out.appendLine(line)
                    }
                }
                line.startsWith("#EXT-X-MAP:") -> {
                    val uri = attribute(line, "URI")
                    out.appendLine(if (uri == null) line else line.replace("URI=\"$uri\"", "URI=\"${segment(uri, ivFor(explicitIv, 0))}\""))
                }
                !media && (line.startsWith("#EXT-X-MEDIA:") || line.startsWith("#EXT-X-I-FRAME-STREAM-INF:")) -> {
                    val uri = attribute(line, "URI")
                    out.appendLine(if (uri == null) line else line.replace("URI=\"$uri\"", "URI=\"${stream(uri)}\""))
                }
                !media && line.startsWith("#EXT-X-STREAM-INF:") -> variantInfo = line
                line.isBlank() || line.startsWith("#") -> out.appendLine(line)
                media -> {
                    out.appendLine(segment(line, ivFor(explicitIv, sequence + index)))
                    index++
                }
                variantInfo != null -> {
                    val info = variantInfo!!
                    variantInfo = null
                    val variant = HlsVariant.of(variants.size, info)
                    variants += variant
                    if (forced == null || forced == variant.index) {
                        out.appendLine(info)
                        out.appendLine(stream(line))
                    }
                }
                else -> out.appendLine(stream(line))
            }
        }
        if (variants.isNotEmpty()) sessionVariants.putIfAbsent(session, variants)
        return if (media) out.toString() else hlsTagsFirst(out.toString())
    }

    internal fun hlsTagsFirst(playlist: String): String {
        val lines = playlist.lines()
        val renditions = lines.filter { it.startsWith("#EXT-X-MEDIA:") }
        val rest = lines.filterNot { it.startsWith("#EXT-X-MEDIA:") }.toMutableList()
        if (rest.none { it.startsWith("#EXT-X-VERSION") }) {
            val header = rest.indexOfFirst { it.startsWith("#EXTM3U") }
            rest.add(header + 1, "#EXT-X-VERSION:3")
        }
        val trailing = rest.takeLastWhile { it.isBlank() }
        return (rest.dropLast(trailing.size) + renditions + trailing).joinToString("\n")
    }

    companion object {
        private const val TAG = "HlsProxy"
        private const val MAX_SESSIONS = 32
        private const val MAX_KEYS = 64

        private const val PLAYLIST_NAME = "/index.m3u8"

        private fun request(url: String, headers: Map<String, String>) = Request.Builder().url(url).apply {
            headers.forEach { (name, value) -> header(name, value) }
        }

        private fun encode(value: String) = URLEncoder.encode(value, Charsets.UTF_8)

        internal fun segmentType(data: ByteArray): String {
            fun box(offset: Int) = if (data.size >= offset + 4) String(data, offset, 4, Charsets.ISO_8859_1) else ""
            return when {
                data.isNotEmpty() && data[0] == 0x47.toByte() -> "video/mp2t"
                box(4) in setOf("ftyp", "styp", "moof", "sidx", "moov") -> "video/mp4"
                box(0).startsWith("ID3") -> "audio/aac"
                data.size >= 2 && data[0] == 0xFF.toByte() && (data[1].toInt() and 0xF0) == 0xF0 -> "audio/aac"
                else -> "application/octet-stream"
            }
        }

        fun describe(url: String): String {
            val parsed = url.toHttpUrlOrNull() ?: return url.substringBefore('?').takeLast(120)
            val query = parsed.querySize.takeIf { it > 0 }?.let { "?<$it params>" }.orEmpty()
            return parsed.host + parsed.encodedPath + query
        }

        internal fun summarize(text: String): String {
            val lines = text.lineSequence().map { it.trim() }.toList()
            if (lines.any { it.startsWith("#EXTINF") }) {
                val segments = lines.count { it.startsWith("#EXTINF") }
                val methods = lines.filter { it.startsWith("#EXT-X-KEY:") }.mapNotNull { attribute(it, "METHOD") }.distinct()
                val map = if (lines.any { it.startsWith("#EXT-X-MAP:") }) ", fMP4 init" else ""
                val end = if (lines.any { it.startsWith("#EXT-X-ENDLIST") }) "vod" else "live"
                return "media: $segments segments, key=${methods.ifEmpty { listOf("none") }.joinToString("/")}$map, $end"
            }
            val variants = lines.filter { it.startsWith("#EXT-X-STREAM-INF:") }
            val renditions = lines.filter { it.startsWith("#EXT-X-MEDIA:") }.map { line ->
                listOfNotNull(attribute(line, "TYPE"), attribute(line, "LANGUAGE") ?: attribute(line, "NAME")).joinToString(":")
            }
            val codecs = variants.mapNotNull { attribute(it, "CODECS") }.distinct()
            val resolutions = variants.mapNotNull { attribute(it, "RESOLUTION") }
            return "master: ${variants.size} variants $resolutions, codecs=$codecs, renditions=$renditions"
        }

        private fun queryOf(raw: String?): Map<String, String> = raw.orEmpty().split('&').mapNotNull { pair ->
            val name = pair.substringBefore('=', "").ifEmpty { return@mapNotNull null }
            name to URLDecoder.decode(pair.substringAfter('='), Charsets.UTF_8)
        }.toMap()

        internal fun parseVariants(playlist: String): List<HlsVariant> {
            if (playlist.contains("#EXTINF")) return emptyList()
            val variants = mutableListOf<HlsVariant>()
            var info: String? = null
            playlist.lineSequence().map { it.trimEnd('\r') }.forEach { line ->
                when {
                    line.startsWith("#EXT-X-STREAM-INF:") -> info = line
                    line.isBlank() || line.startsWith("#") -> Unit
                    else -> info?.let {
                        variants += HlsVariant.of(variants.size, it)
                        info = null
                    }
                }
            }
            return variants
        }

        internal fun attribute(line: String, name: String): String? {
            val match = Regex("""(?:^|[:,])$name=("([^"]*)"|[^,]*)""").find(line) ?: return null
            return match.groups[2]?.value ?: match.groups[1]?.value
        }

        internal fun ivFor(explicit: String?, sequenceNumber: Long): String =
            explicit?.padStart(32, '0') ?: sequenceNumber.toString(16).padStart(32, '0')

        private fun hexToBytes(hex: String): ByteArray =
            ByteArray(hex.length / 2) { ((Character.digit(hex[it * 2], 16) shl 4) + Character.digit(hex[it * 2 + 1], 16)).toByte() }

        private fun okio.BufferedSource.readUtf8Safely(count: Long): String =
            runCatching { if (request(count)) readUtf8(count) else readUtf8() }.getOrDefault("")
    }
}

data class HlsVariant(val index: Int, val width: Int, val height: Int, val bandwidth: Int) {
    companion object {
        internal fun of(index: Int, streamInf: String): HlsVariant {
            val resolution = HlsProxy.attribute(streamInf, "RESOLUTION")?.lowercase()?.split('x')
            return HlsVariant(
                index = index,
                width = resolution?.getOrNull(0)?.trim()?.toIntOrNull() ?: 0,
                height = resolution?.getOrNull(1)?.trim()?.toIntOrNull() ?: 0,
                bandwidth = HlsProxy.attribute(streamInf, "BANDWIDTH")?.trim()?.toIntOrNull() ?: 0,
            )
        }
    }
}
