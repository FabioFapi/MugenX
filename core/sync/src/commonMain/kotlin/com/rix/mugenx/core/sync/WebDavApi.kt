package com.rix.mugenx.core.sync

import com.rix.mugenx.core.common.encodeUrlComponent
import com.rix.mugenx.core.common.ioDispatcher
import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.client.statement.readRawBytes
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.content.ByteArrayContent
import io.ktor.http.content.TextContent
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import okio.ByteString.Companion.encodeUtf8

/**
 * Minimal WebDAV client: checks the address and the login, then lists, reads and writes the sync
 * files in a "MugenX" folder of its own. Login is HTTP Basic, the one every server supports. For an
 * address without a path the usual one of Nextcloud and ownCloud is tried too, so the address of the
 * site is enough. The revision of a file is made of all the marks a server gives (ETag, date, size),
 * since some give only a few.
 */

@Serializable
data class WebDavServer(val url: String, val username: String, val password: String? = null) {
    override fun toString(): String = "WebDavServer($url)"

    companion object {
        fun normalizeUrl(input: String): String? {
            val text = input.trim().trimEnd('/')
            val url = if ("://" in text) text else "https://$text"
            val host = url.substringAfter("://").substringBefore('/')
            val valid = (url.startsWith("https://") || url.startsWith("http://")) && host.isNotBlank() && '@' !in host &&
                url.none { it.isWhitespace() || it == '?' || it == '#' }
            return url.takeIf { valid }
        }
    }
}

class WebDavApi(private val client: HttpClient) {
    suspend fun signIn(server: WebDavServer): WebDavServer = withContext(ioDispatcher) {
        val hasPath = '/' in server.url.substringAfter("://")
        val urls = listOfNotNull(
            server.url,
            "${server.url}/remote.php/dav/files/${encodeUrlComponent(server.username)}".takeIf { !hasPath },
        )
        var refused: SyncException? = null
        val found = urls.map { server.copy(url = it) }.firstOrNull { candidate ->
            val status = call(candidate, PROPFIND, candidate.url, depth = 0).status.value
            if (status == 401 || status == 403) refused = SyncException(SyncException.Kind.INVALID_LOGIN, "HTTP $status")
            status == MULTI_STATUS
        } ?: throw refused ?: SyncException(SyncException.Kind.INVALID_SERVER, "not a WebDAV address")
        createFolder(found)
        found
    }

    internal fun files(server: WebDavServer): SyncFiles = object : SyncFiles {
        override suspend fun list(): Map<String, String> = withContext(ioDispatcher) {
            val response = call(server, PROPFIND, "${server.folder}/", depth = 1)
            if (response.status.value == 404) {
                createFolder(server)
                return@withContext emptyMap()
            }
            if (response.status.value != MULTI_STATUS) throw error(response)
            parseListing(response.bodyAsText())
        }

        override suspend fun read(name: String): ByteArray? = withContext(ioDispatcher) {
            val response = call(server, HttpMethod.Get, "${server.folder}/$name")
            when {
                response.status.isSuccess() -> response.readRawBytes()
                response.status.value == 404 -> null
                else -> throw error(response)
            }
        }

        override suspend fun write(name: String, bytes: ByteArray) = withContext(ioDispatcher) {
            val response = call(server, HttpMethod.Put, "${server.folder}/$name", body = bytes)
            if (!response.status.isSuccess()) throw error(response)
        }
    }

    private val WebDavServer.folder: String get() = "$url/$FOLDER"

    private suspend fun createFolder(server: WebDavServer) {
        val response = call(server, HttpMethod("MKCOL"), "${server.folder}/")
        if (!response.status.isSuccess() && response.status.value != ALREADY_EXISTS) throw error(response)
    }

    private suspend fun call(
        server: WebDavServer,
        method: HttpMethod,
        url: String,
        depth: Int? = null,
        body: ByteArray? = null,
    ): HttpResponse = try {
        client.request(url) {
            this.method = method
            header("Authorization", "Basic " + "${server.username}:${server.password.orEmpty()}".encodeUtf8().base64())
            header("Cache-Control", "no-cache")
            if (depth != null) {
                header("Depth", depth.toString())
                setBody(TextContent(PROPERTIES, ContentType.Application.Xml))
            }
            if (body != null) setBody(ByteArrayContent(body, ContentType.Application.OctetStream))
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        throw SyncException(SyncException.Kind.INVALID_SERVER, e.message ?: "unreachable")
    }

    private fun error(response: HttpResponse): SyncException {
        val status = response.status.value
        val kind = when (status) {
            401 -> SyncException.Kind.SESSION_EXPIRED
            429 -> SyncException.Kind.RATE_LIMITED
            507 -> SyncException.Kind.STORAGE_FULL
            else -> SyncException.Kind.OTHER
        }
        return SyncException(kind, "HTTP $status")
    }

    internal companion object {
        const val FOLDER = "MugenX"
        const val MULTI_STATUS = 207
        const val ALREADY_EXISTS = 405
        val PROPFIND = HttpMethod("PROPFIND")
        const val PROPERTIES = """<?xml version="1.0" encoding="utf-8"?>""" +
            """<d:propfind xmlns:d="DAV:"><d:prop><d:getetag/><d:getlastmodified/><d:getcontentlength/></d:prop></d:propfind>"""

        private val RESPONSE = Regex("""<(?:[\w.-]+:)?response[\s>].*?</(?:[\w.-]+:)?response>""", RegexOption.DOT_MATCHES_ALL)

        private fun value(text: String, tag: String): String =
            Regex("""<(?:[\w.-]+:)?$tag(?:\s[^>]*)?>([^<]*)<""").find(text)?.groupValues?.get(1)?.trim().orEmpty()

        fun parseListing(xml: String): Map<String, String> = RESPONSE.findAll(xml).mapNotNull { match ->
            val href = value(match.value, "href")
            val name = href.substringAfterLast('/')
            val marks = listOf("getetag", "getlastmodified", "getcontentlength").map { value(match.value, it) }
            if (name.isEmpty()) null else name to marks.joinToString("|")
        }.toMap()
    }
}
