package com.rix.mugenx.core.data.tmdb

import com.rix.mugenx.core.model.MediaDetails
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.model.MediaType
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class TmdbTitleMatcherTest {

    private val client = HttpClient(OkHttp) {
        expectSuccess = false
        engine {
            addInterceptor { chain ->
                val url = chain.request().url
                val path = url.encodedPath.removePrefix("/3/")
                val query = url.queryParameter("query")
                val body = when {
                    path == "search/tv" && query == "Meitantei Conan" -> results(
                        series(30983, "Detective Conan", "1996-01-08"),
                        series(195923, "Detective Conan: The Culprit Hanzawa", "2022-10-04"),
                    )
                    path == "search/tv" && query == "Bleach: Sennen Kessen-hen" -> results(series(30984, "Bleach", "2004-10-05"))
                    path == "search/tv" && query == "Attack on Titan" -> results(
                        series(63510, "Attack on Titan: Junior High", "2015-10-04"),
                        series(1429, if (url.queryParameter("language") == "en-US") "Attack on Titan" else "L'attacco dei giganti", "2013-04-07"),
                    )
                    path == "tv/1429" -> series(1429, "L'attacco dei giganti", "2013-04-07")
                    path.startsWith("search/") -> results()
                    path == "tv/30983/alternative_titles" -> """{"results":[{"title":"Meitantei Conan"}]}"""
                    path.endsWith("/alternative_titles") -> """{"results":[]}"""
                    path == "tv/30983" -> series(30983, "Detective Conan", "1996-01-08")
                    path == "tv/30984" -> series(30984, "Bleach", "2004-10-05")
                    else -> null
                }
                Response.Builder()
                    .request(chain.request()).protocol(Protocol.HTTP_1_1).code(if (body == null) 404 else 200).message("")
                    .body((body ?: "{}").toResponseBody("application/json".toMediaType()))
                    .build()
            }
        }
    }
    private val matcher = TmdbTitleMatcher(TmdbApi(client, Json { ignoreUnknownKeys = true }, TmdbConfig("secret")))

    private fun series(id: Int, name: String, date: String) =
        """{"id":$id,"name":"$name","first_air_date":"$date","genre_ids":[16]}"""

    private fun results(vararg titles: String) = """{"results":[${titles.joinToString(",")}]}"""

    private suspend fun match(title: String, year: Int? = null): Int? {
        val item = MediaItem("1", "site", MediaType.ANIME, title, null, null, year)
        return matcher.match(MediaDetails(item, null, emptyList(), emptyList()), "it-IT", null)?.second?.id
    }

    @Test
    fun aRomajiNameIsFoundAmongTheAlternativeTitles() = runBlocking<Unit> {
        assertEquals(30983, match("Meitantei Conan"))
    }

    @Test
    fun anEnglishNameWinsOverASpinOffThatContainsIt() = runBlocking<Unit> {
        assertEquals(1429, match("Attack on Titan"))
        assertEquals(1429, match("Attack on Titan", year = 2013))
    }

    @Test
    fun anArcWithoutAPageOfItsOwnIsItsSeries() = runBlocking<Unit> {
        assertEquals(30984, match("Bleach: Sennen Kessen-hen - Soukoku-tan", year = 2024))
    }

    @Test
    fun anUnknownTitleStaysNotFound() = runBlocking<Unit> {
        assertNull(match("A Will Eternal 4"))
    }
}
