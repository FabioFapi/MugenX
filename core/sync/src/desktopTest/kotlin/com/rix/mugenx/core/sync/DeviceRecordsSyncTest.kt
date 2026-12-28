package com.rix.mugenx.core.sync

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.rix.mugenx.core.common.AppPaths
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import io.ktor.client.HttpClient
import java.io.File
import java.net.InetSocketAddress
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
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import okio.Path.Companion.toOkioPath

/**
 * A setting that stops being synced, with the real engine against a local server: a device with the
 * new version next to one that still syncs it must neither lose its value nor delete the other's,
 * and the two must not keep sending the record to each other.
 */
class DeviceRecordsSyncTest {
    private val dir: File = createTempDirectory("sync-test").toFile()
    private val server = FakeSupabase()
    private val client = HttpClient()

    @AfterTest
    fun cleanUp() {
        client.close()
        server.stop()
        dir.deleteRecursively()
    }

    @Test
    fun aDeviceSettingIsLeftAloneOnBothSides() = runBlocking {
        val phone = Device("phone", mutableMapOf("pip" to "off", "theme" to "dark"))
        val computer = Device("computer", mutableMapOf("pip" to "on"))
        phone.signIn()
        phone.sync()
        computer.signIn()
        computer.sync()
        assertEquals("off", computer.settings["pip"])

        computer.update()
        computer.settings["pip"] = "on"
        computer.settings["theme"] = "light"
        repeat(3) {
            computer.sync()
            phone.sync()
        }

        assertEquals("on", computer.settings["pip"])
        assertEquals("off", phone.settings["pip"])
        assertEquals("light", phone.settings["theme"])
        assertTrue(server.rows.values.none { it.deleted })
        val uploads = server.uploads
        computer.sync()
        phone.sync()
        assertEquals(uploads, server.uploads)
    }

    private inner class Device(name: String, val settings: MutableMap<String, String>) {
        private val files = File(dir, name).apply { mkdirs() }.toOkioPath()
        private val store = SyncAccountStore(
            PreferenceDataStoreFactory.create { File(dir, "$name.preferences_pb") },
            AppPaths(files, files, files),
        )
        private var manager = SyncManager(SupabaseApi(client), WebDavApi(client), GoogleDriveApi(client, GoogleDriveConfig()), store, Settings(settings) { true })

        suspend fun signIn() {
            assertIs<AccountResult.Success>(manager.signIn(server.project, "a@example.com", "password"))
        }

        fun update() {
            manager = SyncManager(SupabaseApi(client), WebDavApi(client), GoogleDriveApi(client, GoogleDriveConfig()), store, Settings(settings) { it != "pip" })
        }

        suspend fun sync() = withTimeout(10_000) {
            manager.activeAccountId.first { it != null }
            val pulls = server.pulls
            manager.syncNow()
            while (server.pulls == pulls || manager.status.value.phase == SyncPhase.SYNCING) delay(5)
            assertEquals(null, manager.status.value.error)
        }
    }

    private class Settings(private val values: MutableMap<String, String>, private val synced: (String) -> Boolean) :
        SyncAdapterSource, SyncAdapter {
        override val kind = "setting"
        override val clearOnSwitch = false
        override val changes: Flow<Any?> = emptyFlow()
        override suspend fun all() = listOf(this)
        override fun syncs(key: String) = synced(key)
        override suspend fun localRecords() = values.filterKeys(synced).map { LocalRecord(it.key, JsonPrimitive(it.value), null) }
        override suspend fun apply(key: String, payload: JsonElement) {
            values[key] = (payload as JsonPrimitive).content
        }
        override suspend fun delete(key: String) = Unit
    }
}

private class FakeSupabase {
    private val json = Json { ignoreUnknownKeys = true }
    private val list = ListSerializer(SyncRow.serializer())
    private var clock = 0L
    val rows = linkedMapOf<String, SyncRow>()

    @Volatile var pulls = 0
    @Volatile var uploads = 0

    private val http = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        createContext("/auth/v1/token") {
            it.reply("""{"access_token":"t","refresh_token":"r","expires_in":3600,"user":{"id":"u","email":"a@example.com"}}""")
        }
        createContext("/rest/v1/$SYNC_TABLE") { if (it.requestMethod == "GET") pull(it) else upload(it) }
        start()
    }
    val project = SupabaseProject("http://127.0.0.1:${http.address.port}", "key")

    fun stop() = http.stop(0)

    @Synchronized
    private fun pull(exchange: HttpExchange) {
        val since = Regex("server_ms=gte\\.(\\d+)").find(exchange.requestURI.query)!!.groupValues[1].toLong()
        val page = rows.values.filter { it.serverMs!! >= since }.sortedBy { it.serverMs }
        pulls++
        exchange.reply(json.encodeToString(list, page))
    }

    @Synchronized
    private fun upload(exchange: HttpExchange) {
        json.decodeFromString(list, exchange.requestBody.readBytes().decodeToString()).forEach { row ->
            uploads++
            val stored = rows[row.key]
            if (stored == null || row.updatedAt >= stored.updatedAt) rows[row.key] = row.copy(serverMs = ++clock)
        }
        exchange.reply("")
    }

    private fun HttpExchange.reply(body: String) {
        val bytes = body.toByteArray()
        sendResponseHeaders(200, bytes.size.toLong().takeIf { it > 0 } ?: -1)
        responseBody.use { it.write(bytes) }
    }
}
