package com.rix.mugenx.core.data.people

import com.rix.mugenx.core.data.anilist.AniListApi
import com.rix.mugenx.core.data.tmdb.TmdbApi
import com.rix.mugenx.core.data.tmdb.TmdbConfig
import com.rix.mugenx.core.model.MediaType
import com.rix.mugenx.core.model.PersonCredit
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** Names that change with the language: people written in another script, titles known only locally. */
class PeopleRepositoryTest {
    private val json = Json { ignoreUnknownKeys = true }
    private val client = HttpClient(OkHttp) {
        expectSuccess = false
        engine {
            addInterceptor { chain ->
                val url = chain.request().url
                val name = if (url.queryParameter("language") == "en-US") "Aoi Mori" else "森葵"
                val body = when (url.encodedPath.removePrefix("/3/")) {
                    "search/person" -> """{"results":[{"id":7,"name":"$name","known_for_department":"Directing","popularity":4.0}]}"""
                    "tv/5/alternative_titles" ->
                        """{"results":[{"iso_3166_1":"IT","title":"Titolo - Sottotitolo"},{"iso_3166_1":"DE","title":"Anderer Titel"}]}"""
                    "tv/5" -> """{"id":5,"name":"English title"}"""
                    else -> null
                }
                Response.Builder()
                    .request(chain.request()).protocol(Protocol.HTTP_1_1).code(if (body == null) 404 else 200).message("")
                    .body((body ?: "{}").toResponseBody("application/json".toMediaType()))
                    .build()
            }
        }
    }
    private val tmdb = TmdbApi(client, json, TmdbConfig("key"))
    private val previous = Locale.getDefault()

    @BeforeTest
    fun italian() = Locale.setDefault(Locale.forLanguageTag("it-IT"))

    @AfterTest
    fun restore() = Locale.setDefault(previous)

    @Test
    fun aNameInAnotherScriptIsReadInEnglish() = runBlocking {
        val found = PeopleRepository(tmdb, AniListApi(client, json)).search("aoi mori")
        assertEquals("Aoi Mori", found.firstOrNull()?.name)
        assertEquals(7, found.firstOrNull()?.tmdbId)
    }

    @Test
    fun aTitleAlsoGetsItsOtherLocalNames() = runBlocking {
        val credit = PersonCredit(listOf("Titolo"), 2008, MediaType.TV_SHOW, false, false, null, null, emptySet(), tmdbId = 5)
        assertEquals(listOf("Titolo", "English title", "Titolo - Sottotitolo"), withOtherNames(tmdb, credit).titles)
    }
}
