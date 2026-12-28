package com.rix.mugenx

import com.rix.mugenx.core.common.AppPaths
import com.rix.mugenx.core.data.AdultContentRepository
import com.rix.mugenx.core.data.AppNotifier
import com.rix.mugenx.core.data.NotificationChannelKind
import com.rix.mugenx.core.data.ReleaseReminderRepository
import com.rix.mugenx.core.data.ReminderAlarms
import com.rix.mugenx.core.data.ReminderKey
import com.rix.mugenx.core.database.ProfileDatabases
import com.rix.mugenx.core.model.ScheduledRelease
import com.rix.mugenx.core.data.BackupRepository
import com.rix.mugenx.core.data.LibraryRepository
import com.rix.mugenx.core.data.LibraryStatus
import com.rix.mugenx.core.data.PlaybackProgressRepository
import com.rix.mugenx.core.data.profile.ProfileDataStores
import com.rix.mugenx.core.data.profile.ProfileRepository
import com.rix.mugenx.core.data.myanimelist.MYANIMELIST_STORE_NAME
import com.rix.mugenx.core.data.update.UpdateConfig
import com.rix.mugenx.core.database.MAIN_PROFILE_ID
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.model.MediaType
import com.rix.mugenx.core.sync.AccountResult
import com.rix.mugenx.core.sync.SupabaseProject
import com.rix.mugenx.core.sync.SyncManager
import com.rix.mugenx.core.sync.SyncException
import com.rix.mugenx.core.sync.SyncPhase
import com.rix.mugenx.core.sync.tv.TvSignIn
import com.rix.mugenx.core.sync.tv.TvSignInCode
import com.rix.mugenx.core.sync.tv.TvSignInReply
import com.rix.mugenx.core.sync.tv.TvSignInRequest
import com.rix.mugenx.core.sync.tv.TvSignInState
import com.rix.mugenx.core.sync.tv.sendTvSignIn
import kotlin.test.assertFailsWith
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import com.rix.mugenx.core.watchparty.WatchPartyConfig
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import java.io.File
import java.net.InetSocketAddress
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import okio.Path.Companion.toOkioPath
import org.koin.core.annotation.KoinInternalApi
import org.koin.core.instance.InstanceFactory
import org.koin.core.instance.SingleInstanceFactory
import org.koin.core.module.Module
import org.koin.dsl.koinApplication
import org.koin.dsl.module

/**
 * Profiles through the app's own object graph, on real databases in temporary folders: what each
 * profile sees, the backup, and two devices signed in to one account (a Supabase stand-in with the
 * rules of proxy/supabase/schema.sql).
 */
class ProfilesTest {
    private val root = Files.createTempDirectory("profiles").toFile()
    private val devices = mutableListOf<Device>()

    private inner class Device(name: String) {
        private val dir = File(root, name).apply { mkdirs() }
        val koin = koinApplication {
            modules(
                fresh(appModules(UpdateConfig("", 1, "1", false), WatchPartyConfig(""))),
                module { single { AppPaths(dir.toOkioPath(), File(dir, "cache").toOkioPath(), File(dir, "downloads").toOkioPath()) } },
            )
        }.koin
        val profiles: ProfileRepository = koin.get()
        val library: LibraryRepository = koin.get()
        val sync: SyncManager = koin.get()

        init { devices += this }

        suspend fun titles() = library.observeWatchlist().first().map { it.item.title }.sorted()
        suspend fun names() = profiles.current().map { it.name }

        suspend fun signIn(server: Server) {
            sync.start()
            assertIs<AccountResult.Success>(sync.signIn(server.project, "home@example.com", "secret"))
        }

        suspend fun syncUntil(what: String, check: suspend () -> Boolean) = runCatching {
            withTimeout(15_000) {
                while (true) {
                    sync.syncNow()
                    delay(150)
                    sync.status.first { it.phase != SyncPhase.SYNCING }
                    if (check()) break
                }
            }
        }.getOrElse { throw AssertionError("$what: ${names()} ${titles()} ${sync.status.value}", it) }
    }

    @OptIn(KoinInternalApi::class)
    private fun fresh(modules: List<Module>): Module {
        val copies = mutableMapOf<InstanceFactory<*>, InstanceFactory<*>>()
        fun all(list: List<Module>): List<Module> = list.flatMap { all(it.includedModules) + it }
        return Module().apply {
            all(modules).distinct().flatMap { it.mappings.entries }.forEach { (mapping, factory) ->
                mappings[mapping] = copies.getOrPut(factory) {
                    if (factory is SingleInstanceFactory<*>) SingleInstanceFactory(factory.beanDefinition) else factory
                }
            }
        }
    }

    @AfterTest
    fun close() {
        devices.forEach { it.koin.close() }
        root.deleteRecursively()
    }

    private fun title(name: String) = MediaItem(name.lowercase(), "test", MediaType.ANIME, name, null, null, null)

    @Test
    fun eachProfileHasItsOwnData() = runBlocking {
        val device = Device("a")
        val progress: PlaybackProgressRepository = device.koin.get()
        val tracker = device.koin.get<ProfileDataStores>().create(MYANIMELIST_STORE_NAME)
        val token = stringPreferencesKey("token")
        device.library.setStatus(title("Naruto"), LibraryStatus.WATCHING)
        progress.save(title("Naruto"), 60_000, 1_200_000)
        tracker.edit { it[token] = "user" }
        val anna = device.profiles.create("  Anna   Maria ", 3)
        assertEquals(listOf(null, "Anna Maria"), device.names())
        assertEquals(listOf("Naruto"), device.titles())

        device.profiles.select(anna.id)
        assertEquals(emptyList(), device.titles())
        assertEquals(0L, progress.resumePositionMs(title("Naruto")))
        assertNull(tracker.data.first()[token])
        device.library.setStatus(title("Bleach"), LibraryStatus.WATCHING)
        tracker.edit { it[token] = "anna" }

        device.profiles.select(MAIN_PROFILE_ID)
        assertEquals(listOf("Naruto"), device.titles())
        assertEquals(60_000L, progress.resumePositionMs(title("Naruto")))
        assertEquals("user", tracker.data.first()[token])

        device.profiles.select(anna.id)
        device.profiles.delete(anna.id)
        assertEquals(MAIN_PROFILE_ID, device.profiles.activeProfile.first().id)
        assertEquals(listOf("Naruto"), device.titles())
    }

    @Test
    fun aReminderBelongsToWhoSetItAndRingsForAnyone() = runBlocking {
        val device = Device("a")
        val databases: ProfileDatabases = device.koin.get()
        val scheduled = mutableSetOf<ReminderKey>()
        val notified = mutableListOf<Int>()
        val reminders = ReleaseReminderRepository(
            dao = device.koin.get(),
            alarms = object : ReminderAlarms {
                override fun schedule(key: ReminderKey, atEpochMillis: Long) { scheduled += key }
                override fun cancel(key: ReminderKey) { scheduled -= key }
            },
            notifier = object : AppNotifier {
                override suspend fun notify(channel: NotificationChannelKind, id: Int, title: String, text: String, bigText: String) { notified += id }
            },
        ) { device.profiles.current().map { databases.of(it.id).releaseReminderDao() } }
        val release = ScheduledRelease(title("Naruto"), System.currentTimeMillis() + 3_600_000, episodeNumber = 3)
        reminders.toggle("test", release)
        val anna = device.profiles.create("Anna", 3)
        device.profiles.select(anna.id)
        assertEquals(emptySet(), reminders.observeKeys().first())
        reminders.toggle("test", release)
        reminders.toggle("test", release)
        assertEquals(1, scheduled.size)
        reminders.fire(scheduled.single())
        assertEquals(1, notified.size)
        device.profiles.select(MAIN_PROFILE_ID)
        assertEquals(emptySet(), reminders.observeKeys().first())
    }

    @Test
    fun theBackupHasEveryProfile() = runBlocking {
        val old = Device("old")
        old.profiles.edit(MAIN_PROFILE_ID, "Franco", 1)
        old.library.setStatus(title("Naruto"), LibraryStatus.WATCHING)
        val anna = old.profiles.create("Anna", 3)
        old.profiles.select(anna.id)
        old.library.setStatus(title("Bleach"), LibraryStatus.WATCHING)
        val backup = old.koin.get<BackupRepository>().export()

        val new = Device("new")
        new.koin.get<BackupRepository>().import(backup)
        assertEquals(listOf<String?>("Franco", "Anna"), new.names())
        assertEquals(listOf("Naruto"), new.titles())
        new.profiles.select(anna.id)
        assertEquals(listOf("Bleach"), new.titles())

        val plain = JsonObject(Json.parseToJsonElement(backup).jsonObject - "mainProfile" - "otherProfiles").toString()
        new.koin.get<BackupRepository>().import(plain)
        assertEquals(listOf("Bleach", "Naruto"), new.titles())
    }

    @Test
    fun oneAccountBringsTheProfilesToEveryDevice() = runBlocking {
        val server = Server()
        try {
            val phone = Device("phone")
            phone.profiles.edit(MAIN_PROFILE_ID, "Franco", 1)
            phone.library.setStatus(title("Naruto"), LibraryStatus.WATCHING)
            val anna = phone.profiles.create("Anna", 3)
            phone.profiles.select(anna.id)
            phone.library.setStatus(title("Bleach"), LibraryStatus.WATCHING)
            phone.signIn(server)
            phone.syncUntil("upload") { server.live("profile") == 2 && server.live("watchlist") == 1 && server.live("profile:${anna.id}:watchlist") == 1 }

            val tv = Device("tv")
            tv.signIn(server)
            tv.syncUntil("download") { tv.names() == listOf<String?>("Franco", "Anna") && tv.titles() == listOf("Naruto") }
            tv.profiles.select(anna.id)
            assertEquals(listOf("Bleach"), tv.titles())

            tv.library.setStatus(title("One Piece"), LibraryStatus.WATCHING)
            tv.profiles.edit(anna.id, "Anna R.", 5)
            tv.syncUntil("upload from the TV") { server.live("profile:${anna.id}:watchlist") == 2 }
            phone.profiles.select(MAIN_PROFILE_ID)
            phone.syncUntil("rename") { phone.names() == listOf<String?>("Franco", "Anna R.") }
            assertEquals(listOf("Naruto"), phone.titles())
            phone.profiles.select(anna.id)
            assertEquals(listOf("Bleach", "One Piece"), phone.titles())

            phone.profiles.delete(anna.id)
            phone.syncUntil("delete") { server.live("profile") == 1 && server.live("profile:${anna.id}:watchlist") == 0 }
            tv.syncUntil("deleted on the TV") { tv.names() == listOf<String?>("Franco") }
            assertEquals(listOf("Naruto"), tv.titles())
            tv.syncUntil("nothing comes back") { true }
            assertEquals(1, server.live("profile"))
            assertEquals(1, server.live("watchlist"))
        } finally {
            server.stop()
        }
    }

    @Test
    fun theAdultContentChoiceFollowsTheProfile() = runBlocking {
        val server = Server()
        try {
            val phone = Device("phone")
            phone.koin.get<AdultContentRepository>().setShown(true)
            val restored = Device("restored")
            restored.koin.get<BackupRepository>().import(phone.koin.get<BackupRepository>().export())
            assertTrue(restored.koin.get<AdultContentRepository>().shown.first())

            phone.signIn(server)
            phone.syncUntil("upload") { server.live("profile") == 1 }
            val tv = Device("tv")
            val shown = tv.koin.get<AdultContentRepository>().shown
            tv.signIn(server)
            tv.syncUntil("on") { shown.first() }
            phone.koin.get<AdultContentRepository>().setShown(false)
            phone.syncUntil("off uploaded") { server.live("profile") == 0 }
            tv.syncUntil("off") { !shown.first() }
        } finally {
            server.stop()
        }
    }

    @Test
    fun theTvSignsInFromThePhone() = runBlocking {
        val server = Server()
        try {
            val phone = Device("phone")
            phone.profiles.edit(MAIN_PROFILE_ID, "Franco", 1)
            phone.profiles.create("Anna", 3)
            phone.signIn(server)
            phone.syncUntil("upload") { server.live("profile") == 2 }

            val tv = Device("tv")
            tv.sync.start()
            val states = mutableListOf<TvSignInState>()
            val waiting = CompletableDeferred<TvSignInCode>()
            val page = launch(Dispatchers.Default) {
                TvSignIn(tv.sync) { listOf("127.0.0.1") }.states().collect {
                    states += it
                    if (it is TvSignInState.Waiting) waiting.complete(it.code)
                }
            }
            val code = withTimeout(5_000) { waiting.await() }
            fun request(password: String) = TvSignInRequest(server.project.url, "key", "home@example.com", password)
            assertEquals(TvSignInReply(false, SyncException.Kind.INVALID_CREDENTIALS, "wrong"), sendTvSignIn(code, request("wrong")))
            assertEquals(TvSignInReply(true), sendTvSignIn(code, request("secret")))
            withTimeout(5_000) { page.join() }
            assertEquals(TvSignInState.Done, states.last())
            tv.syncUntil("profiles") { tv.names() == listOf<String?>("Franco", "Anna") }
            assertFailsWith<java.io.IOException> { sendTvSignIn(code, request("secret")) }
            Unit
        } finally {
            server.stop()
        }
    }

    private class Server {
        private val rows = LinkedHashMap<Pair<String, String>, JsonObject>()
        private var clock = 1L
        private val http = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val project get() = SupabaseProject("http://127.0.0.1:${http.address.port}", "key")

        init {
            http.createContext("/auth/v1/token") {
                if ("wrong" in it.requestBody.readBytes().decodeToString()) return@createContext it.answer("""{"error_code":"invalid_credentials","msg":"wrong"}""", 400)
                it.answer("""{"access_token":"t","refresh_token":"r","expires_in":3600,"user":{"id":"u1","email":"home@example.com"}}""")
            }
            http.createContext("/rest/v1/composestream_sync") { if (it.requestMethod == "GET") pull(it) else upsert(it) }
            http.start()
        }

        fun stop() = http.stop(0)

        @Synchronized
        fun live(kind: String) = rows.count { it.key.first == kind && it.value["deleted"]!!.jsonPrimitive.content == "false" }

        @Synchronized
        private fun pull(exchange: HttpExchange) {
            val query = exchange.requestURI.query.split('&').associate { it.substringBefore('=') to it.substringAfter('=') }
            val since = query.getValue("server_ms").removePrefix("gte.").toLong()
            val page = rows.values.filter { it.time("server_ms") >= since }.sortedBy { it.time("server_ms") }.take(query.getValue("limit").toInt())
            exchange.answer(JsonArray(page).toString())
        }

        @Synchronized
        private fun upsert(exchange: HttpExchange) {
            Json.parseToJsonElement(exchange.requestBody.readBytes().decodeToString()).jsonArray.map { it.jsonObject }.forEach { row ->
                val id = row["kind"]!!.jsonPrimitive.content to row["key"]!!.jsonPrimitive.content
                val old = rows[id]
                if (old == null || row.time("updated_at") >= old.time("updated_at")) rows[id] = JsonObject(row + ("server_ms" to JsonPrimitive(clock++)))
            }
            exchange.answer("")
        }

        private fun JsonObject.time(name: String) = getValue(name).jsonPrimitive.long

        private fun HttpExchange.answer(body: String, status: Int = 200) {
            val bytes = body.encodeToByteArray()
            responseHeaders.add("Content-Type", "application/json")
            sendResponseHeaders(status, if (bytes.isEmpty()) -1 else bytes.size.toLong())
            if (bytes.isNotEmpty()) responseBody.write(bytes)
            close()
        }
    }
}
