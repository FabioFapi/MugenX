package com.rix.mugenx.core.data.tmdb

import com.rix.mugenx.core.database.TmdbResponseDao
import com.rix.mugenx.core.database.TmdbResponseEntity
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTime

class TmdbApiCacheTest {
    @Volatile private var code = 200
    @Volatile private var name = "Old"
    @Volatile private var body: String? = null
    @Volatile private var answerDelayMs = 0L
    private val calls = AtomicInteger(0)
    private var now = 1_000_000_000_000L

    private val client = HttpClient(OkHttp) {
        expectSuccess = false
        engine {
            addInterceptor { chain ->
                calls.incrementAndGet()
                Thread.sleep(answerDelayMs)
                Response.Builder()
                    .request(chain.request()).protocol(Protocol.HTTP_1_1).code(code).message("")
                    .body((body ?: """{"id":1,"name":"$name"}""").toResponseBody("application/json".toMediaType()))
                    .build()
            }
        }
    }
    private val dao = FakeResponseDao()
    private fun api() = TmdbApi(client, Json { ignoreUnknownKeys = true }, TmdbConfig("secret"), dao) { now }
    private val api = api()

    private suspend fun title(from: TmdbApi = api, language: String = "it-IT") = from.details(TmdbKind.TV, 1, language).name

    @Test
    fun aSeriesAlreadySavedStillHasItsNextEpisode() = runBlocking<Unit> {
        body = """{"id":1,"name":"Old","next_episode_to_air":{"air_date":"2026-12-30","episode_number":5}}"""
        title()
        assertEquals(5, api.tvAiring(1, "it-IT").nextEpisode?.episodeNumber)
        assertEquals("Old", title())
        assertEquals(5, api().tvAiring(1, "it-IT").nextEpisode?.episodeNumber)
        assertEquals(2, calls.get())
    }

    @Test
    fun anAnswerIsNotAskedAgainForADay() = runBlocking<Unit> {
        title()
        now += DAY - 1
        assertEquals("Old", title(api()))
        assertEquals(1, calls.get())
        title(language = "en-US")
        assertEquals(2, calls.get())
        assertTrue(dao.rows.keys.none { "secret" in it }, "${dao.rows.keys}")
    }

    @Test
    fun afterADayTheNewAnswerIsShown() = runBlocking<Unit> {
        title()
        now += DAY
        name = "New"
        assertEquals("New", title())
        assertEquals("New", title())
        assertEquals(2, calls.get())
    }

    @Test
    fun afterADayARefusalShowsTheOldAnswerAndIsRetriedBehind() = runBlocking<Unit> {
        title()
        now += DAY
        name = "New"
        code = 429
        val took = measureTime { assertEquals("Old", title()) }
        assertTrue(took < 450.milliseconds, "the old answer waits for no retry: $took")
        code = 200
        withTimeout(5.seconds) { while (dao.rows.values.single().savedAtEpochMillis != now) delay(20) }
        val before = calls.get()
        assertEquals("New", title())
        assertEquals(before, calls.get())
    }

    @Test
    fun anUnreadableAnswerIsNeverSaved() = runBlocking<Unit> {
        body = "<html>Login to the Wi-Fi</html>"
        assertTrue(runCatching { title() }.isFailure)
        assertTrue(dao.rows.isEmpty())
        body = null
        title()
        now += DAY
        body = "<html>Login to the Wi-Fi</html>"
        assertEquals("Old", title())
    }

    @Test
    fun aSlowAnswerDoesNotKeepTheOldOneWaiting() = runBlocking<Unit> {
        title()
        now += DAY
        name = "New"
        answerDelayMs = 4_000
        assertEquals("Old", title())
    }

    @Test
    fun aMissingTitleIsRemembered() = runBlocking<Unit> {
        code = 404
        repeat(2) { assertFailsWith<TmdbNotFoundException> { title() } }
        assertEquals(1, calls.get())
    }

    @Test
    fun onlyWhatTheAppReadsIsSaved() = runBlocking<Unit> {
        body = """{"season_number":1,"episodes":[{"episode_number":1,"name":"One","vote_average":8.5,"crew":[{"name":"X"}],"guest_stars":[{"name":"Y"}]}]}"""
        val first = api.season(1, 1, "it-IT")
        val saved = dao.rows.values.single().body!!
        assertTrue("crew" !in saved && "guest_stars" !in saved, saved)
        assertEquals("One" to 8.5, first.episodes.single().let { it.name to it.voteAverage })
        assertEquals(first, api().season(1, 1, "it-IT"))
        assertEquals(1, calls.get())
    }

    @Test
    fun theSameRequestAskedTogetherIsMadeOnce() = runBlocking<Unit> {
        answerDelayMs = 100
        assertEquals(List(5) { "Old" }, List(5) { async { title() } }.awaitAll())
        assertEquals(1, calls.get())
    }

    private companion object {
        const val DAY = 24L * 60 * 60 * 1000
    }
}

private class FakeResponseDao : TmdbResponseDao {
    val rows = ConcurrentHashMap<String, TmdbResponseEntity>()
    override suspend fun get(requestKey: String) = rows[requestKey]
    override suspend fun upsert(entity: TmdbResponseEntity) { rows[entity.requestKey] = entity }
    override suspend fun deleteSavedBefore(epochMillis: Long) { rows.values.removeIf { it.savedAtEpochMillis < epochMillis } }
    override suspend fun trimToSize(maxSize: Long) = Unit
}
