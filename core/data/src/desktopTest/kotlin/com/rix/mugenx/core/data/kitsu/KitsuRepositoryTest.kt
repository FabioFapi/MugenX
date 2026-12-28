package com.rix.mugenx.core.data.kitsu

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Kitsu login, token refresh, reading and editing of the list, with answers shaped like the real
 * ones and no network. With KITSU_LIVE set, the public pages of Kitsu are also read for real.
 */
class KitsuRepositoryTest {
    private class Call(val method: String, val url: String, val auth: String?, val body: String)
    private class Answer(val code: Int, val body: String)

    private val store = object : DataStore<Preferences> {
        private val state = MutableStateFlow(emptyPreferences())
        override val data = state
        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
            transform(state.value).also { state.value = it }
    }
    private val calls = CopyOnWriteArrayList<Call>()
    private val json = Json { ignoreUnknownKeys = true }
    private var expiresIn = 2_592_000L
    private var entry: String? = null
    private var write = Answer(200, """{"data":${entryJson("current", 5, null)}}""")
    private val client = HttpClient(OkHttp) {
        expectSuccess = false
        engine {
            addInterceptor { chain ->
                val request = chain.request()
                val body = okio.Buffer().also { request.body?.writeTo(it) }.readUtf8()
                val call = Call(request.method, java.net.URLDecoder.decode(request.url.toString(), "UTF-8"), request.header("Authorization"), body)
                calls += call
                val answer = answer(call)
                Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(answer.code).message("x")
                    .body(answer.body.toResponseBody("application/vnd.api+json".toMediaType())).build()
            }
        }
    }
    private val repository = KitsuRepository(store, KitsuApi(client, json))

    private fun entryJson(status: String, progress: Int, rating: Int?, rewatching: Boolean = false) =
        """{"id":"77","type":"libraryEntries","attributes":{"status":"$status","progress":$progress,"ratingTwenty":$rating,"reconsuming":$rewatching},""" +
            """"relationships":{"anime":{"data":{"type":"anime","id":"46474"}},"user":{"links":{}}}}"""

    private val anime = """{"id":"46474","type":"anime","attributes":{"canonicalTitle":"Frieren","episodeCount":28,""" +
        """"posterImage":{"medium":"poster","meta":{"dimensions":{}}}}}"""

    private fun answer(call: Call): Answer = when {
        "/oauth/token" in call.url && "wrong" in call.body -> Answer(400, """{"error":"invalid_grant"}""")
        "/oauth/token" in call.url -> {
            val name = if ("refresh_token" in call.body.substringBefore(",")) "second" else "first"
            Answer(200, """{"access_token":"$name","refresh_token":"r-$name","expires_in":$expiresIn,"scope":"all"}""")
        }
        "/users?" in call.url -> Answer(200, """{"data":[{"id":"9","type":"users","attributes":{"name":"Ana","avatar":null}}]}""")
        "/mappings?" in call.url && "=52991&" in call.url -> Answer(200, """{"data":[],"included":[$anime]}""")
        "/mappings?" in call.url -> Answer(200, """{"data":[]}""")
        call.method == "GET" -> Answer(200, """{"data":[${entry.orEmpty()}],"included":[$anime]}""")
        else -> write
    }

    private fun sent(): JsonObject = json.parseToJsonElement(calls.last { it.method in listOf("POST", "PATCH") }.body).jsonObject.getValue("data").jsonObject
    private fun attributes() = sent().getValue("attributes").jsonObject

    @Test
    fun `the login keeps tokens and user but never the password`() = runBlocking {
        val user = repository.login(" ana@example.com ", "s3cr&t+ç")
        assertEquals(KitsuUser(9, "Ana", null), user)
        assertEquals("s3cr&t+ç", json.parseToJsonElement(calls.first().body).jsonObject.getValue("password").jsonPrimitive.content)
        assertEquals("ana@example.com", json.parseToJsonElement(calls.first().body).jsonObject.getValue("username").jsonPrimitive.content)
        assertFalse(store.data.first().asMap().values.any { "s3cr" in it.toString() })
        assertTrue(calls.all { it.url.startsWith("https://kitsu.io/") })
    }

    @Test
    fun `a refused login links nothing`() = runBlocking {
        assertFailsWith<KitsuException> { repository.login("ana@example.com", "wrong") }
        assertTrue(store.data.first().asMap().isEmpty())
    }

    @Test
    fun `an expired token is refreshed before the request`() = runBlocking {
        expiresIn = 0
        repository.login("ana@example.com", "ok")
        expiresIn = 2_592_000L
        repository.media(52991, null)
        assertEquals("Bearer second", calls.last().auth)
        val before = calls.count { "/oauth/token" in it.url }
        repository.media(52991, null)
        assertEquals(before, calls.count { "/oauth/token" in it.url })
    }

    @Test
    fun `a title is found by MyAnimeList id, then by AniList id, or not at all`() = runBlocking {
        repository.login("ana@example.com", "ok")
        assertEquals(KitsuMedia(46474, "Frieren", "poster", 28, null), repository.media(52991, 1))
        entry = entryJson("on_hold", 4, 17)
        assertEquals(KitsuEntry("77", KitsuStatus.ON_HOLD, 4, 8.5), repository.media(1, 52991)?.entry)
        assertNull(repository.media(1, 2))
    }

    @Test
    fun `saving creates the entry, then edits it, and a zero score clears the vote`() = runBlocking {
        repository.login("ana@example.com", "ok")
        val media = assertNotNull(repository.media(52991, null))
        val saved = repository.save(media, progress = 5)
        assertEquals("POST", calls.last().method)
        assertEquals("current", attributes().getValue("status").jsonPrimitive.content)
        assertTrue(""""user":{"data":{"type":"users","id":"9"}}""" in calls.last().body)
        repository.save(media.copy(entry = saved), score = 8.5)
        assertEquals("PATCH", calls.last().method)
        assertTrue(calls.last().url.endsWith("/library-entries/77"))
        assertEquals("17", attributes().getValue("ratingTwenty").jsonPrimitive.content)
        assertEquals(setOf("ratingTwenty"), attributes().keys)
        repository.save(media.copy(entry = saved), score = 0.0)
        assertEquals(JsonNull, attributes()["ratingTwenty"])
    }

    @Test
    fun `watching moves forward only, and the last episode completes the title`() = runBlocking {
        repository.login("ana@example.com", "ok")
        entry = entryJson("current", 12, null)
        repository.markWatched(52991, null, 12)
        assertTrue(calls.none { it.method == "PATCH" })
        repository.markWatched(52991, null, 13)
        assertEquals("current", attributes().getValue("status").jsonPrimitive.content)
        repository.markWatched(52991, null, 28)
        assertEquals("completed", attributes().getValue("status").jsonPrimitive.content)
        entry = entryJson("current", 12, null, rewatching = true)
        repository.markWatched(52991, null, 28)
        assertEquals("false", attributes().getValue("reconsuming").jsonPrimitive.content)
    }

    @Test
    fun `a rejected token disconnects, the protection in front of the site does not`() = runBlocking {
        repository.login("ana@example.com", "ok")
        val media = assertNotNull(repository.media(52991, null))
        write = Answer(403, "<!DOCTYPE html><title>Just a moment...</title>")
        assertFailsWith<KitsuException> { repository.save(media, progress = 1) }
        assertFalse(store.data.first().asMap().isEmpty())
        write = Answer(403, """{"errors":[{"status":"403"}]}""")
        assertFailsWith<KitsuException> { repository.save(media, progress = 1) }
        assertTrue(store.data.first().asMap().isEmpty())
    }

    @Test
    fun `the list carries title, status and score`() = runBlocking {
        repository.login("ana@example.com", "ok")
        entry = entryJson("completed", 28, 20)
        val item = repository.list().single()
        assertEquals("Frieren", item.media.title)
        assertEquals(KitsuStatus.COMPLETED, item.status)
        assertEquals(10.0, item.score)
    }

    @Test
    fun `public pages read for real`() = runBlocking {
        if (System.getenv("KITSU_LIVE").isNullOrBlank()) return@runBlocking
        val api = KitsuApi(HttpClient(OkHttp) { expectSuccess = false }, json)
        val media = assertNotNull(api.media("none", 1, 52991, null))
        println("LIVE $media")
        assertEquals(46474, media.id)
        assertEquals(46474, api.media("none", 1, null, 154587)?.id)
        val list = api.animeList("none", 1)
        println("LIVE ${list.size} titles, first ${list.first()}")
        assertTrue(list.all { it.media.coverUrl != null })
        assertTrue(assertFailsWith<KitsuException> { api.signIn("nobody@example.invalid", "wrong") }.unauthorized)
    }
}
