package com.rix.mugenx.core.data.simkl

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import com.rix.mugenx.core.model.ExternalIds
import com.rix.mugenx.core.model.MediaType
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import java.net.URLDecoder
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody

/**
 * Simkl sign-in with a code, token refresh, the list downloaded once and then only by changes, and
 * the writes, with answers shaped like the documented ones and no network.
 */
class SimklRepositoryTest {
    private class Call(val method: String, val url: String, val path: String, val auth: String?, val agent: String?, val body: String)

    private val store = object : DataStore<Preferences> {
        private val state = MutableStateFlow(emptyPreferences())
        override val data = state
        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
            transform(state.value).also { state.value = it }
    }
    private val calls = CopyOnWriteArrayList<Call>()
    private val json = Json { ignoreUnknownKeys = true }
    private var pending = 0
    private var expiresIn = 604_800L
    private var scope = "media:read media:write"
    private var refused: String? = null
    private var refreshable = true
    private var clock = 1
    private var moved = mutableMapOf<String, Int>()
    private var changes = "{}"
    private var ratings = "{}"
    private var listed = """{"shows":[{"show":{"ids":{"simkl":2090}}}],"anime":[{"show":{"ids":{"simkl":37089}}}]}"""
    private var write: (Call) -> String = { """{"added":{},"not_found":{"movies":[],"shows":[]}}""" }

    private val client = HttpClient(OkHttp) {
        expectSuccess = false
        engine {
            addInterceptor { chain ->
                val request = chain.request()
                val body = okio.Buffer().also { request.body?.writeTo(it) }.readUtf8()
                val call = Call(
                    request.method, URLDecoder.decode(request.url.toString(), "UTF-8"), request.url.encodedPath.trim('/'),
                    request.header("Authorization"), request.header("User-Agent"), URLDecoder.decode(body, "UTF-8"),
                )
                calls += call
                val (code, text) = answer(call)
                Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(code).message("x")
                    .body(text.toResponseBody("application/json".toMediaType())).build()
            }
        }
    }
    private val repository = SimklRepository(store, SimklApi(client, json, SimklConfig("app-id", "1.1.0")), json)

    private fun show(watched: Int, next: String?, rating: Int? = null) =
        """{"status":"watching","user_rating":$rating,"watched_episodes_count":$watched,"total_episodes_count":177,""" +
            """"next_to_watch":${next?.let { "\"$it\"" }},"last_watched":"S02E03","show":{"title":"The Walking Dead","poster":"16/169",""" +
            """"ids":{"simkl":2090,"slug":"the-walking-dead","imdb":"tt1520211","tmdb":"1402"}}}"""

    private val anime = """{"status":"completed","user_rating":9,"watched_episodes_count":26,"total_episodes_count":26,"next_to_watch":null,""" +
        """"last_watched":null,"show":{"title":"Cowboy Bebop","poster":null,"ids":{"simkl":37089,"mal":"1","anilist":"1"}},"anime_type":"tv"}"""

    private fun answer(call: Call): Pair<Int, String> = when {
        call.path == "oauth2/device" -> 200 to """{"device_code":"dev","user_code":"BDWP-HQPK","verification_uri":"https://simkl.com/pin",""" +
            """"verification_uri_complete":"https://simkl.com/pin?user_code=BDWP-HQPK","expires_in":900,"interval":0}"""
        call.path == "oauth2/token" && "refresh_token" in call.body && !refreshable -> 400 to """{"error":"invalid_grant"}"""
        call.path == "oauth2/token" && "refresh_token" in call.body ->
            200 to """{"access_token":"second","refresh_token":"r","expires_in":604800,"scope":"$scope"}"""
        call.path == "oauth2/token" && pending-- > 0 -> 400 to """{"error":"authorization_pending"}"""
        call.path == "oauth2/token" -> 200 to """{"access_token":"first","refresh_token":"r","expires_in":$expiresIn,"scope":"$scope"}"""
        call.path == "oauth2/revoke" -> 200 to "{}"
        refused != null && call.auth == "Bearer $refused" -> 401 to """{"error":"invalid_token"}"""
        call.path == "users/settings" -> 200 to """{"user":{"name":"Ana","avatar":null},"account":{"id":9,"type":"free"}}"""
        call.path == "sync/activities" -> 200 to """{"all":"t$clock","tv_shows":{"all":"t$clock","watching":"${moved["watching"]}",""" +
            """"rated_at":"${moved["rated"]}","removed_from_list":"${moved["removed"]}"},"movies":{"all":null}}"""
        "simkl_ids_only" in call.url -> 200 to listed
        "date_from" in call.url && call.path == "sync/ratings" -> 200 to ratings
        "date_from" in call.url -> 200 to changes
        call.path == "sync/all-items/shows" -> 200 to """{"shows":[${show(9, "S02E04")}]}"""
        call.path == "sync/all-items/anime" -> 200 to """{"anime":[$anime]}"""
        call.path == "sync/all-items/movies" -> 200 to "null"
        else -> 201 to write(call)
    }

    private fun move(bucket: String) {
        clock++
        moved[bucket] = clock
    }

    private suspend fun link() = repository.awaitApproval(repository.requestCode())
    private fun written() = calls.last { it.method == "POST" }
    private val walkingDead = SimklRef(SimklKind.SHOW, tmdb = 1402)

    @Test
    fun `the code is approved after a while and every request names the app`() = runBlocking {
        pending = 2
        val code = repository.requestCode()
        assertEquals("BDWP-HQPK", code.userCode)
        assertEquals(SimklUser(9, "Ana", null), repository.awaitApproval(code))
        assertEquals(3, calls.count { it.path == "oauth2/token" })
        assertTrue(calls.all { "client_id=app-id&app-name=mugenx&app-version=1.1.0" in it.url && it.agent == "mugenx/1.1.0" })
        assertTrue("scope=media:read media:write" in calls.first().body)
    }

    @Test
    fun `an access that cannot write links nothing`() = runBlocking {
        scope = "media:read"
        assertFailsWith<SimklException> { link() }
        assertTrue(store.data.first().asMap().isEmpty())
    }

    @Test
    fun `the list is downloaded whole only once`() = runBlocking {
        link()
        assertEquals(listOf(2090, 37089), repository.list().map { it.id })
        repository.list()
        assertEquals(3, calls.count { it.path.startsWith("sync/all-items") })
        assertEquals(2, calls.count { it.path == "sync/activities" })
    }

    @Test
    fun `changes, scores and removals are merged`() = runBlocking {
        link()
        repository.list()
        changes = """{"shows":[${show(10, "S02E05")}]}"""
        move("watching")
        assertEquals(10, repository.media(walkingDead).entry?.progress)
        assertTrue(calls.any { "date_from=t1" in it.url })

        ratings = """{"anime":[${anime.replace("\"user_rating\":9", "\"user_rating\":null")}]}"""
        move("rated")
        assertEquals(0, repository.list().first { it.id == 37089 }.score)

        listed = """{"anime":[{"show":{"ids":{"simkl":37089}}}]}"""
        move("removed")
        assertEquals(listOf(37089), repository.list().map { it.id })
        assertEquals(3, calls.count { it.path.startsWith("sync/all-items/") })
    }

    @Test
    fun `one more episode of a series is the next one Simkl gives`() = runBlocking {
        link()
        write = {
            changes = """{"shows":[${show(10, "S02E05")}]}"""
            move("watching")
            """{"added":{"episodes":1},"not_found":{"shows":[]}}"""
        }
        val media = repository.media(walkingDead)
        val saved = repository.save(media, progress = 10)
        assertEquals("""{"shows":[{"ids":{"simkl":2090},"seasons":[{"number":2,"episodes":[{"number":4}]}]}]}""", written().body)
        assertEquals(10, saved.entry?.progress)
        repository.save(saved, progress = 9)
        assertEquals("sync/history/remove", written().path)
        assertTrue(""""number":3""" in written().body)
    }

    @Test
    fun `a score of zero removes it`() = runBlocking {
        link()
        val media = repository.media(SimklRef(SimklKind.ANIME, mal = 1))
        repository.save(media, score = 7)
        assertEquals("""{"anime":[{"ids":{"simkl":37089},"rating":7}]}""", written().body)
        repository.save(media, score = 0)
        assertEquals("sync/ratings/remove", written().path)
    }

    @Test
    fun `watched films, series and anime are sent with their own numbers`() = runBlocking {
        link()
        repository.markWatched(SimklRef(SimklKind.MOVIE, tmdb = 296, imdb = "tt0181852"), null, 1)
        assertEquals("""{"movies":[{"ids":{"tmdb":"296","imdb":"tt0181852"}}]}""", written().body)
        repository.markWatched(walkingDead, 3, 4)
        assertEquals("""{"shows":[{"ids":{"tmdb":"1402"},"use_tmdb_seasons":true,"seasons":[{"number":3,"episodes":[{"number":4}]}]}]}""", written().body)
        repository.markWatched(SimklRef(SimklKind.ANIME, mal = 1), 1, 5)
        assertEquals("""{"anime":[{"ids":{"mal":"1"},"episodes":[{"number":5}]}]}""", written().body)
    }

    @Test
    fun `a title Simkl does not know is an error`() = runBlocking {
        link()
        write = { """{"added":{},"not_found":{"movies":[],"shows":[{"ids":{"tmdb":"1"}}]}}""" }
        assertFailsWith<SimklException> { repository.markWatched(SimklRef(SimklKind.SHOW, tmdb = 1), 1, 1) }
        Unit
    }

    @Test
    fun `a refused token is refreshed once, a lost access disconnects`() = runBlocking {
        link()
        refused = "first"
        assertEquals(2, repository.list().size)
        assertEquals("Bearer second", calls.last().auth)
        refused = "second"
        refreshable = false
        assertFailsWith<SimklException> { repository.list() }
        assertTrue(store.data.first().asMap().isEmpty())
    }

    @Test
    fun `disconnecting revokes the access`() = runBlocking {
        link()
        repository.logout()
        assertEquals("oauth2/revoke", calls.last().path)
        assertTrue(store.data.first().asMap().isEmpty())
    }

    @Test
    fun `titles are named by the right ids`() {
        assertEquals(SimklRef(SimklKind.ANIME, mal = 2, aniList = 1), SimklRef.from(ExternalIds(1, 2, "tv/5"), MediaType.ANIME))
        assertEquals(SimklRef(SimklKind.MOVIE, tmdb = 5), SimklRef.from(ExternalIds(tmdb = "movie/5"), MediaType.MOVIE))
        assertEquals(SimklRef(SimklKind.SHOW, tmdb = 5, imdb = "tt1520211"), SimklRef.from(ExternalIds(tmdb = "5", imdb = "tt1520211"), MediaType.TV_SHOW))
        assertNull(SimklRef.from(ExternalIds(tmdb = "tv/5"), MediaType.ANIME))
        assertNull(SimklRef.from(ExternalIds(), MediaType.MOVIE))
    }
}
