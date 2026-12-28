package com.rix.mugenx.core.sync

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.rix.mugenx.core.common.AppPaths
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.request
import io.ktor.http.HttpMethod
import io.ktor.http.isSuccess
import java.io.File
import java.net.InetSocketAddress
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import okio.ByteString.Companion.encodeUtf8
import okio.Path.Companion.toOkioPath

/**
 * Sync through a WebDAV server with the real engine: changes, deletions and conflicts between two
 * devices that write one file each, no useless downloads, and a server that loses its files. With
 * WEBDAV_URL (login user / secret) the same checks run against a real server instead of the local one.
 */
class WebDavSyncTest {
    private val dir: File = createTempDirectory("webdav-test").toFile()
    private val server = FakeWebDav()
    private val address = System.getenv("WEBDAV_URL")?.let { "$it/${dir.name}" } ?: server.url
    private val client = HttpClient()
    private val login = WebDavServer(address, "user", "secret")

    init {
        if (System.getenv("WEBDAV_URL") != null) {
            val auth = "Basic " + "user:secret".encodeUtf8().base64()
            val status = runBlocking { client.request("$address/") { method = HttpMethod("MKCOL"); header("Authorization", auth) }.status }
            check(status.isSuccess()) { "MKCOL $status" }
        }
    }

    @AfterTest
    fun cleanUp() {
        client.close()
        server.stop()
        dir.deleteRecursively()
    }

    @Test
    fun `changes and deletions reach the other device`() = runBlocking {
        val phone = Device("phone", "a" to 1L, "b" to 1L)
        val computer = Device("computer", "c" to 1L)
        phone.signIn()
        phone.sync()
        computer.signIn()
        computer.sync()
        phone.sync()
        assertEquals(setOf("a", "b", "c"), phone.records.keys)
        assertEquals(phone.records, computer.records)

        computer.records.remove("a")
        computer.records["b"] = 5L
        computer.sync()
        phone.sync()
        assertEquals(mapOf("b" to 5L, "c" to 1L), phone.records.toMap())
        repeat(2) { computer.sync(); phone.sync() }
        assertEquals(phone.records, computer.records)
    }

    @Test
    fun `the most recent change wins whoever syncs last`() = runBlocking {
        val phone = Device("phone", "a" to 1L)
        val computer = Device("computer")
        phone.signIn()
        phone.sync()
        computer.signIn()
        computer.sync()
        phone.records["a"] = 9L
        computer.records["a"] = 7L
        phone.sync()
        computer.sync()
        phone.sync()
        assertEquals(9L, phone.records["a"])
        assertEquals(9L, computer.records["a"])
    }

    @Test
    fun `a device added again finds its own data`() = runBlocking {
        val phone = Device("phone", "a" to 1L)
        phone.signIn()
        phone.sync()
        phone.remove()
        phone.records.clear()
        phone.signIn()
        phone.sync()
        assertEquals(mapOf("a" to 1L), phone.records.toMap())
    }

    @Test
    fun `nothing is downloaded or sent when nothing changed`() = runBlocking {
        if (System.getenv("WEBDAV_URL") != null) return@runBlocking
        val phone = Device("phone", "a" to 1L)
        val computer = Device("computer", "b" to 1L)
        phone.signIn()
        phone.sync()
        computer.signIn()
        repeat(3) { computer.sync(); phone.sync() }
        server.calls.clear()
        repeat(2) { computer.sync(); phone.sync() }
        assertEquals(setOf("PROPFIND"), server.calls.toSet())
    }

    @Test
    fun `files lost by the server are written again and delete nothing`() = runBlocking {
        if (System.getenv("WEBDAV_URL") != null) return@runBlocking
        val phone = Device("phone", "a" to 1L)
        val computer = Device("computer", "b" to 1L)
        phone.signIn()
        phone.sync()
        computer.signIn()
        computer.sync()
        phone.sync()
        server.files.clear()
        server.folder = false
        phone.sync()
        computer.sync()
        phone.sync()
        assertEquals(2, server.files.size)
        assertEquals(setOf("a", "b"), phone.records.keys)
        val television = Device("television")
        television.signIn()
        television.sync()
        assertEquals(setOf("a", "b"), television.records.keys)
    }

    @Test
    fun `a file cut short is ignored until it is whole`() = runBlocking {
        if (System.getenv("WEBDAV_URL") != null) return@runBlocking
        val phone = Device("phone", "a" to 1L)
        val computer = Device("computer")
        phone.signIn()
        phone.sync()
        val (name, whole) = server.files.entries.single().toPair()
        server.files[name] = whole.copyOf(whole.size / 2)
        computer.signIn()
        computer.sync()
        assertTrue(computer.records.isEmpty())
        server.files[name] = whole
        computer.sync()
        assertEquals(setOf("a"), computer.records.keys)
    }

    @Test
    fun `wrong passwords and addresses are told apart`() = runBlocking {
        val phone = Device("phone")
        assertEquals(SyncException.Kind.INVALID_LOGIN, phone.failure(login.copy(password = "wrong")))
        assertEquals(SyncException.Kind.INVALID_SERVER, phone.failure(login.copy(url = "http://127.0.0.1:1")))
        assertEquals(SyncException.Kind.INVALID_SERVER, phone.failure(login.copy(url = "$address/nothing/here")))
    }

    @Test
    fun `the address of a Nextcloud site is enough`() = runBlocking {
        if (System.getenv("WEBDAV_URL") != null) return@runBlocking
        server.root = "/remote.php/dav/files/user"
        val found = WebDavApi(client).signIn(login.copy(url = server.site))
        assertEquals(server.site + "/remote.php/dav/files/user", found.url)
    }

    @Test
    fun `addresses and listings of different servers`() {
        assertEquals("https://cloud.example.com", WebDavServer.normalizeUrl(" cloud.example.com/ "))
        assertEquals("http://192.168.1.5:5005/dav", WebDavServer.normalizeUrl("http://192.168.1.5:5005/dav/"))
        assertNull(WebDavServer.normalizeUrl("https://user:secret@cloud.example.com"))
        assertNull(WebDavServer.normalizeUrl("ftp://cloud.example.com"))
        val listing = """<?xml version="1.0"?><D:multistatus xmlns:D="DAV:"><D:response xmlns:lp1="DAV:"><D:href>/dav/MugenX/</D:href>
            <D:propstat><D:prop/></D:propstat></D:response><D:response><D:href>/dav/MugenX/ab.json.gz</D:href><D:propstat><D:prop>
            <lp1:getetag>"1-2"</lp1:getetag><lp1:getcontentlength>12</lp1:getcontentlength></D:prop></D:propstat></D:response></D:multistatus>"""
        assertEquals(mapOf("ab.json.gz" to "\"1-2\"||12"), WebDavApi.parseListing(listing))
        assertEquals(mapOf("x.json.gz" to "|now|"), WebDavApi.parseListing("<response><href>x.json.gz</href><getlastmodified>now</getlastmodified></response>"))
    }

    private inner class Device(name: String, vararg initial: Pair<String, Long>) {
        val records = java.util.concurrent.ConcurrentHashMap(mapOf(*initial))
        private val files = File(dir, name).apply { mkdirs() }.toOkioPath()
        private val store = SyncAccountStore(
            PreferenceDataStoreFactory.create { File(dir, "$name.preferences_pb") },
            AppPaths(files, files, files),
        )
        private val manager = SyncManager(SupabaseApi(client), WebDavApi(client), GoogleDriveApi(client, GoogleDriveConfig()), store, Records(records))

        suspend fun signIn() {
            assertIs<AccountResult.Success>(manager.signInWebDav(login))
        }

        suspend fun failure(server: WebDavServer) = assertIs<AccountResult.Failure>(manager.signInWebDav(server)).kind

        suspend fun remove() = manager.remove(manager.activeAccountId.first { it != null }!!)

        suspend fun sync() = withTimeout(10_000) {
            val id = manager.activeAccountId.first { it != null }!!
            val before = store.account(id)?.lastSyncAtEpochMillis
            delay(2)
            manager.syncNow()
            while (store.account(id)?.lastSyncAtEpochMillis == before) {
                assertEquals(null, manager.status.value.error, manager.status.value.errorMessage)
                delay(5)
            }
        }
    }

    private class Records(private val values: MutableMap<String, Long>) : SyncAdapterSource, SyncAdapter {
        override val kind = "record"
        override val changes: Flow<Any?> = emptyFlow()
        override suspend fun all() = listOf(this)
        override suspend fun localRecords() = values.map { LocalRecord(it.key, JsonPrimitive(it.value), it.value) }
        override suspend fun apply(key: String, payload: JsonElement) {
            values[key] = (payload as JsonPrimitive).content.toLong()
        }
        override suspend fun delete(key: String) {
            values.remove(key)
        }
    }
}

private class FakeWebDav {
    val files = java.util.concurrent.ConcurrentHashMap<String, ByteArray>()
    val calls = CopyOnWriteArrayList<String>()

    @Volatile var folder = false
    @Volatile var root = "/dav"

    private val http = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        createContext("/", ::handle)
        start()
    }
    val site = "http://127.0.0.1:${http.address.port}"
    val url = "$site/dav"

    fun stop() = http.stop(0)

    private fun handle(exchange: HttpExchange) {
        val body = exchange.requestBody.readBytes()
        val path = exchange.requestURI.path.trimEnd('/')
        val name = path.substringAfterLast('/')
        calls += exchange.requestMethod
        when {
            exchange.requestHeaders.getFirst("Authorization") != "Basic " + "user:secret".encodeUtf8().base64() -> exchange.reply(401)
            path == root && exchange.requestMethod == "PROPFIND" -> exchange.reply(207, listing(emptyMap()))
            !path.startsWith("$root/MugenX") -> exchange.reply(404)
            exchange.requestMethod == "MKCOL" -> exchange.reply(if (folder) 405 else 201).also { folder = true }
            !folder -> exchange.reply(404)
            exchange.requestMethod == "PROPFIND" -> exchange.reply(207, listing(files))
            exchange.requestMethod == "PUT" -> exchange.reply(if (files.put(name, body) == null) 201 else 204)
            else -> files[name]?.let { exchange.reply(200, it) } ?: exchange.reply(404)
        }
    }

    private fun listing(files: Map<String, ByteArray>): ByteArray = buildString {
        append("""<?xml version="1.0"?><d:multistatus xmlns:d="DAV:"><d:response><d:href>$root/MugenX/</d:href></d:response>""")
        files.forEach { (name, bytes) ->
            append("<d:response><d:href>$root/MugenX/$name</d:href><d:propstat><d:prop>")
            append("<d:getetag>&quot;${bytes.size}&quot;</d:getetag></d:prop></d:propstat></d:response>")
        }
        append("</d:multistatus>")
    }.toByteArray()

    private fun HttpExchange.reply(code: Int, body: ByteArray = ByteArray(0)) {
        sendResponseHeaders(code, body.size.toLong().takeIf { it > 0 } ?: -1)
        responseBody.use { it.write(body) }
    }
}
