package com.rix.mugenx.core.data

import com.rix.mugenx.core.common.startOfDayEpochMillis
import com.rix.mugenx.core.data.anilist.AniListApi
import com.rix.mugenx.core.data.tmdb.TmdbConfig
import com.rix.mugenx.core.data.tmdb.TmdbApi
import com.rix.mugenx.core.model.ExternalIds
import com.rix.mugenx.core.model.MediaDetails
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.model.MediaType
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Calendar from TMDB and AniList for titles of sources without a calendar, against canned answers. */
class ExternalScheduleTest {
    private val zone = TimeZone.of("Europe/Rome")
    private val weekStart = LocalDate(2026, 11, 30)
    private val from = weekStart.startOfDayEpochMillis(zone)
    private val to = LocalDate(2026, 12, 7).startOfDayEpochMillis(zone)
    private val requests = mutableListOf<String>()
    @Volatile private var failing: String? = null
    @Volatile private var fifthName = "Five"

    private val client = HttpClient(OkHttp) {
        expectSuccess = false
        engine {
            addInterceptor { chain ->
                val request = chain.request()
                val path = request.url.encodedPath
                val body = Buffer().also { request.body?.writeTo(it) }.readUtf8()
                synchronized(requests) { requests += path + if (body.isEmpty()) "" else " " + body.take(60) }
                val answer = when {
                    path == "/3/tv/100" -> """{"id":100,"name":"Show","first_air_date":"2024-01-10",
                        "next_episode_to_air":{"air_date":"2026-12-02","episode_number":5,"season_number":2},
                        "last_episode_to_air":{"air_date":"2026-11-25","episode_number":4,"season_number":2}}"""
                    path == "/3/tv/100/season/2" -> """{"episodes":[
                        {"air_date":"2026-11-25","episode_number":4,"name":"Four"},
                        {"air_date":"2026-12-02","episode_number":5,"name":"$fifthName"},
                        {"air_date":"2026-12-09","episode_number":6,"name":"Six"}]}"""
                    request.url.host == "graphql.anilist.co" && "idMal_in" in body ->
                        """{"data":{"Page":{"media":[{"id":21,"idMal":30}]}}}"""
                    request.url.host == "graphql.anilist.co" && "isAdult" in body ->
                        """{"data":{"Page":{"pageInfo":{"hasNextPage":false},"airingSchedules":[
                            {"airingAt":${(from / 1000) + 86_400},"episode":7,"media":{"id":50,"isAdult":false,"popularity":9,"seasonYear":2024,
                                "title":{"english":"Title n","romaji":"Rei","native":null},"synonyms":[]}},
                            {"airingAt":${(from / 1000) + 86_400},"episode":8,"media":{"id":51,"isAdult":true,"popularity":9,"seasonYear":2024,
                                "title":{"english":"Title n","romaji":null,"native":null},"synonyms":[]}}]}}}"""
                    request.url.host == "graphql.anilist.co" ->
                        """{"data":{"Page":{"pageInfo":{"hasNextPage":false},"airingSchedules":[
                            {"mediaId":21,"airingAt":${(from / 1000) + 3 * 86_400 + 3600},"episode":1100}]}}}"""
                    else -> null
                }
                Response.Builder()
                    .request(request).protocol(Protocol.HTTP_1_1)
                    .code(if (path == failing) 503 else if (answer == null) 404 else 200).message("")
                    .body((answer ?: "{}").toResponseBody("application/json".toMediaType()))
                    .build()
            }
        }
    }
    private val json = Json { ignoreUnknownKeys = true }
    private val repo = ExternalScheduleRepository(TmdbApi(client, json, TmdbConfig("key")), AniListApi(client, json))

    private fun details(id: String, type: MediaType, ids: ExternalIds) = MediaDetails(
        item = MediaItem(id, "sc", type, "Title $id", null, null, 2024),
        synopsis = null, genres = emptyList(), cast = emptyList(), externalIds = ids,
    )

    @Test
    fun seriesGetTheTmdbEpisodesOfTheWeek() = runBlocking {
        val releases = repo.releases(listOf(details("s", MediaType.TV_SHOW, ExternalIds(tmdb = "tv/100"))), from, to, zone, "it-IT")
        assertEquals(listOf(5), releases.map { it.episodeNumber })
        assertFalse(releases.single().hasTime)
        assertTrue(releases.single().airingAtEpochMillis in from until to)
        assertEquals("S2 · Five", releases.single().note)
    }

    @Test
    fun aFailureIsAskedAgainNextTime() = runBlocking {
        val titles = listOf(details("s", MediaType.TV_SHOW, ExternalIds(tmdb = "tv/100")))
        failing = "/3/tv/100/season/2"
        assertEquals("S2", repo.releases(titles, from, to, zone, "it-IT").single().note)
        failing = null
        assertEquals("S2 · Five", repo.releases(titles, from, to, zone, "it-IT").single().note)
    }

    @Test
    fun animeGetAniListAiringTimesByMalId() = runBlocking {
        val releases = repo.releases(listOf(details("a", MediaType.ANIME, ExternalIds(myAnimeList = 30))), from, to, zone, "it-IT")
        assertEquals(listOf(1100), releases.map { it.episodeNumber })
        assertTrue(releases.single().hasTime)
        assertEquals("a", releases.single().item.id)
        assertTrue(requests.none { it.startsWith("/3/") }, "anime with an id do not hit TMDB: $requests")
    }

    @Test
    fun animeWithoutIdsGetAniListAiringTimesByName() = runBlocking {
        val releases = repo.releases(listOf(details("n", MediaType.ANIME, ExternalIds())), from, to, zone, "it-IT")
        assertEquals(listOf(7), releases.map { it.episodeNumber })
        assertTrue(releases.single().hasTime)
        assertTrue(requests.none { it.startsWith("/3/") }, "found by name, TMDB is not needed: $requests")
    }

    @Test
    fun aNameThatOnlyRepeatsTheNumberIsLeftOut() = runBlocking {
        fifthName = "Episodio 5"
        val releases = repo.releases(listOf(details("s", MediaType.TV_SHOW, ExternalIds(tmdb = "tv/100"))), from, to, zone, "it-IT")
        assertEquals("S2", releases.single().note)
    }

    @Test
    fun filmsAreSkipped() = runBlocking {
        val releases = repo.releases(listOf(details("m", MediaType.MOVIE, ExternalIds(tmdb = "tv/100"))), from, to, zone, "it-IT")
        assertTrue(releases.isEmpty())
        assertTrue(requests.isEmpty())
    }
}
