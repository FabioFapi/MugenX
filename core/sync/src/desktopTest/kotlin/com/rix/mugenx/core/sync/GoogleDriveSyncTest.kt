package com.rix.mugenx.core.sync

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.rix.mugenx.core.common.AppPaths
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import io.ktor.client.HttpClient
import java.io.File
import java.net.InetSocketAddress
import java.net.URLDecoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import okio.Path.Companion.toOkioPath

/**
 * Sync through Google Drive with the real engine and a local server that answers as documented:
 * sign-in with a code, refused and lost accesses, tokens that expire, files of two devices, files
 * with the same name.
 */
class GoogleDriveSyncTest {
    private val dir: File = createTempDirectory("drive-test").toFile()
    private val drive = FakeDrive()
    private val client = HttpClient()
    private val api = GoogleDriveApi(client, GoogleDriveConfig("id", "secret"), drive.url, drive.url)

    @AfterTest
    fun cleanUp() {
        client.close()
        drive.stop()
        dir.deleteRecursively()
    }

    @Test
    fun `two devices share changes and deletions`() = runBlocking {
        drive.answers += listOf(428 to """{"error":"authorization_pending"}""", 428 to """{"error":"authorization_pending"}""")
        val phone = Device("phone", "a" to 1L, "b" to 1L)
        val computer = Device("computer", "c" to 1L)
        phone.signIn()
        phone.sync()
        computer.signIn()
        computer.sync()
        phone.sync()
        assertEquals(setOf("a", "b", "c"), phone.records.keys)
        phone.records.remove("a")
        phone.records["b"] = 4L
        phone.sync()
        computer.sync()
        assertEquals(mapOf("b" to 4L, "c" to 1L), computer.records.toMap())
        assertEquals(2, drive.files.size)
        assertEquals(1, drive.folders)

        phone.sync()
        drive.calls.clear()
        phone.sync()
        computer.sync()
        assertEquals(setOf("GET /drive/v3/files"), drive.calls.toSet())
    }

    @Test
    fun `an expired token is replaced and a lost access asks to sign in`() = runBlocking {
        val phone = Device("phone", "a" to 1L)
        phone.signIn()
        phone.sync()
        drive.token = "second"
        phone.records["a"] = 2L
        phone.sync()
        assertTrue("POST /token refresh_token" in drive.calls)

        drive.token = "third"
        drive.revoked = true
        phone.manager.syncNow()
        withTimeout(5_000) { phone.manager.accounts.first { it.single().needsSignIn } }
        assertEquals(SyncException.Kind.SESSION_EXPIRED, phone.manager.status.first { it.error != null }.error)
        assertEquals(1, phone.records.size)

        drive.revoked = false
        phone.signIn()
        phone.sync()
        assertEquals(1, phone.manager.accounts.value.size)
    }

    @Test
    fun `refusals and expired codes are told apart`() = runBlocking {
        val phone = Device("phone")
        drive.answers += 403 to """{"error":"access_denied"}"""
        assertEquals(SyncException.Kind.NOT_ALLOWED, phone.failure())
        drive.answers += 200 to """{"access_token":"first","expires_in":3600,"refresh_token":"r","scope":"openid"}"""
        assertEquals(SyncException.Kind.NOT_ALLOWED, phone.failure())
        drive.answers += 400 to """{"error":"expired_token"}"""
        assertEquals(SyncException.Kind.CODE_EXPIRED, phone.failure())
        assertTrue(phone.manager.accounts.value.isEmpty())
    }

    @Test
    fun `files with the same name are all read`() = runBlocking {
        val phone = Device("phone", "a" to 1L)
        phone.signIn()
        phone.sync()
        val tablet = Device("tablet", "b" to 1L)
        tablet.signIn()
        tablet.sync()
        val names = drive.files.values.map { it.name }.distinct()
        drive.files.values.forEach { it.name = names.first() }
        val computer = Device("computer")
        computer.signIn()
        computer.sync()
        assertEquals(setOf("a", "b"), computer.records.keys)
    }

    @Test
    fun `a full Drive is reported`() = runBlocking {
        val phone = Device("phone", "a" to 1L)
        phone.signIn()
        drive.full = true
        phone.manager.syncNow()
        assertEquals(SyncException.Kind.STORAGE_FULL, withTimeout(5_000) { phone.manager.status.first { it.error != null } }.error)
    }

    private inner class Device(name: String, vararg initial: Pair<String, Long>) {
        val records = ConcurrentHashMap(mapOf(*initial))
        private val files = File(dir, name).apply { mkdirs() }.toOkioPath()
        private val store = SyncAccountStore(
            PreferenceDataStoreFactory.create { File(dir, "$name.preferences_pb") },
            AppPaths(files, files, files),
        )
        val manager = SyncManager(SupabaseApi(client), WebDavApi(client), api, store, Records(records))

        suspend fun signIn() {
            val account = assertIs<AccountResult.Success>(manager.signInGoogleDrive(manager.requestGoogleDriveCode())).account
            assertEquals("ana@example.com", account.email)
        }

        suspend fun failure() = assertIs<AccountResult.Failure>(manager.signInGoogleDrive(manager.requestGoogleDriveCode())).kind

        suspend fun sync() = withTimeout(10_000) {
            val id = manager.activeAccountId.first { it != null }!!
            val before = store.account(id)?.lastSyncAtEpochMillis
            delay(2)
            manager.syncNow()
            while (store.account(id)?.lastSyncAtEpochMillis == before) delay(5)
            assertEquals(null, manager.status.value.error, manager.status.value.errorMessage)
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

private class FakeDrive {
    class Stored(var name: String, var bytes: ByteArray)

    val files = ConcurrentHashMap<String, Stored>()
    val calls = CopyOnWriteArrayList<String>()
    val answers = CopyOnWriteArrayList<Pair<Int, String>>()

    @Volatile var token = "first"
    @Volatile var revoked = false
    @Volatile var full = false
    @Volatile var folders = 0
    private var next = 0

    private val http = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        createContext("/", ::handle)
        start()
    }
    val url = "http://127.0.0.1:${http.address.port}"

    fun stop() = http.stop(0)

    private fun handle(exchange: HttpExchange) {
        val body = exchange.requestBody.readBytes()
        val text = body.toString(Charsets.ISO_8859_1)
        val path = exchange.requestURI.path
        val query = URLDecoder.decode(exchange.requestURI.rawQuery.orEmpty(), "UTF-8")
        val id = path.substringAfterLast('/')
        val grant = if (path == "/token") URLDecoder.decode(text, "UTF-8").substringAfter("grant_type=").substringBefore('&') else ""
        calls += "${exchange.requestMethod} $path $grant".trim()
        when {
            path == "/device/code" -> {
                check("drive.file" in text)
                exchange.reply(200, """{"device_code":"d","user_code":"ABCD-EFGH","verification_url":"https://www.google.com/device","expires_in":1800,"interval":0}""")
            }
            path == "/token" && "client_secret=secret" !in text -> exchange.reply(401, """{"error":"invalid_client"}""")
            path == "/token" && grant == "refresh_token" && revoked -> exchange.reply(400, """{"error":"invalid_grant"}""")
            path == "/token" && grant == "refresh_token" -> exchange.reply(200, """{"access_token":"$token","expires_in":3600}""")
            path == "/token" -> {
                val answer = answers.removeFirstOrNull()
                    ?: (200 to """{"access_token":"$token","expires_in":3600,"refresh_token":"r","scope":"https://www.googleapis.com/auth/drive.file"}""")
                exchange.reply(answer.first, answer.second)
            }
            exchange.requestHeaders.getFirst("Authorization") != "Bearer $token" ->
                exchange.reply(401, """{"error":{"code":401,"message":"Invalid Credentials","errors":[{"reason":"authError"}]}}""")
            path == "/drive/v3/about" -> exchange.reply(200, """{"user":{"emailAddress":"ana@example.com","permissionId":"42"}}""")
            path == "/drive/v3/files" && exchange.requestMethod == "POST" -> {
                check("application/vnd.google-apps.folder" in text)
                folders++
                exchange.reply(200, """{"id":"folder"}""")
            }
            path == "/drive/v3/files" -> {
                check("trashed = false" in query)
                val folder = """{"id":"folder","name":"MugenX","mimeType":"application/vnd.google-apps.folder"}""".takeIf { folders > 0 }
                val listed = files.map { (id, file) ->
                    """{"id":"$id","name":"${file.name}","mimeType":"application/gzip","md5Checksum":"${file.bytes.contentHashCode()}"}"""
                }
                exchange.reply(200, (listOfNotNull(folder) + listed).joinToString(",", """{"files":[""", "]}"))
            }
            exchange.requestMethod == "GET" -> exchange.reply(200, files.getValue(id).bytes)
            full -> exchange.reply(403, """{"error":{"code":403,"message":"full","errors":[{"reason":"storageQuotaExceeded"}]}}""")
            exchange.requestMethod == "PATCH" -> {
                files.getValue(id).bytes = body
                exchange.reply(200, """{"id":"$id"}""")
            }
            else -> {
                check("[\"folder\"]" in text && "multipart/related" in exchange.requestHeaders.getFirst("Content-Type"))
                val content = text.substringAfter("application/gzip\r\n\r\n").substringBeforeLast("\r\n--").toByteArray(Charsets.ISO_8859_1)
                val created = "file${next++}"
                files[created] = Stored(text.substringAfter("\"name\":\"").substringBefore('"'), content)
                exchange.reply(200, """{"id":"$created"}""")
            }
        }
    }

    private fun HttpExchange.reply(code: Int, body: String) = reply(code, body.toByteArray())

    private fun HttpExchange.reply(code: Int, body: ByteArray) {
        sendResponseHeaders(code, body.size.toLong().takeIf { it > 0 } ?: -1)
        responseBody.use { it.write(body) }
    }
}
