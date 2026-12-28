package com.rix.mugenx.core.data.reviews

import com.rix.mugenx.core.data.myanimelist.JikanApi
import com.rix.mugenx.core.data.myanimelist.MyAnimeListApi
import com.rix.mugenx.core.data.myanimelist.MyAnimeListConfig
import com.rix.mugenx.core.data.tmdb.TmdbConfig
import com.rix.mugenx.core.data.tmdb.TmdbKind
import com.rix.mugenx.core.data.tmdb.TmdbApi

import com.rix.mugenx.core.data.anilist.AniListApi
import com.rix.mugenx.core.model.ExternalIds
import com.rix.mugenx.core.model.MediaDetails
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.model.MediaType
import com.rix.mugenx.core.network.SettingsRepository
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

/**
 * Real TMDB and AniList calls with the data shapes different extensions send. Runs only with
 * TMDB_API_KEY set: `TMDB_API_KEY=… ./gradlew :core:data:desktopTest --tests '*ReviewsLiveTest*'`.
 */
class ReviewsLiveTest {
    private val key = System.getenv("TMDB_API_KEY").orEmpty()
    private val json = Json { ignoreUnknownKeys = true }
    private val client = HttpClient(OkHttp) { expectSuccess = false }
    private val tmdbApi = TmdbApi(client, json, TmdbConfig(key))
    private val aniListApi = AniListApi(client, json)
    private val repo = TitleReviewsRepository(tmdbApi, aniListApi, MyAnimeListApi(client, json, MyAnimeListConfig()), JikanApi(client, json), RatingsRepository(MemoryStore(), tmdbApi, aniListApi, MyAnimeListApi(client, json, MyAnimeListConfig()), SettingsRepository(MemoryStore())))

    private fun details(title: String, type: MediaType, year: Int?, ids: ExternalIds) = MediaDetails(
        item = MediaItem("id-$title", "test.provider", type, title, null, null, year),
        synopsis = null, genres = emptyList(), cast = emptyList(), externalIds = ids,
    )

    private fun check(label: String, d: MediaDetails, expectedId: Int?, kind: TmdbKind? = null) = runBlocking {
        if (key.isBlank()) return@runBlocking
        val r = repo.reviews(d, "it-IT").best
        println(
            "$label → " + (r?.let {
                "${it.source} ${it.pageUrl} \"${it.matchedTitle}\" voto=${it.score} voti=${it.voteCount} " +
                    "recensioni=${it.reviews.size}/${it.totalReviews} prima=\"${it.reviews.firstOrNull()?.let { x -> x.summary ?: x.content }?.take(60)}\""
            } ?: "nessuna fonte"),
        )
        val anime = d.externalIds.aniList != null || d.externalIds.myAnimeList != null
        if (anime) {
            assertEquals(ReviewSource.ANILIST, r?.source, label)
            r!!.reviews.forEach { assert(!it.content.contains("~~~") && !it.content.contains("~!")) { it.content.take(200) } }
        } else {
            assertEquals(expectedId, r?.takeIf { it.source == ReviewSource.TMDB }?.pageUrl?.substringAfterLast('/')?.toIntOrNull(), label)
            if (kind != null) assertEquals(kind.path, r?.pageUrl?.split('/')?.dropLast(1)?.last(), label)
        }
    }

    @Test fun `film con id tmdb`() =
        check("SC film", details("Fight Club", MediaType.MOVIE, 1999, ExternalIds(tmdb = "550", imdb = "tt0137523")), 550, TmdbKind.MOVIE)

    @Test fun `serie con id tmdb e titolo italiano`() =
        check("SC serie", details("Il Trono di Spade", MediaType.TV_SHOW, 2011, ExternalIds(tmdb = "1399")), 1399, TmdbKind.TV)

    @Test fun `id tmdb senza tipo e tipo sbagliato dall'estensione`() =
        check("id ambiguo", details("Il Trono di Spade", MediaType.MOVIE, 2011, ExternalIds(tmdb = "1399")), 1399, TmdbKind.TV)

    @Test fun `solo imdb`() =
        check("solo IMDb", details("Fight Club", MediaType.MOVIE, null, ExternalIds(imdb = "https://www.imdb.com/title/tt0137523/")), 550)

    @Test fun `anime con id AniList`() =
        check("AU Frieren", details("Sousou no Frieren", MediaType.ANIME, 2023, ExternalIds(aniList = 154587, myAnimeList = 52991)), 209867, TmdbKind.TV)

    @Test fun `anime con solo MAL e titolo sporco`() =
        check("solo MAL", details("Sousou no Frieren (ITA)", MediaType.ANIME, null, ExternalIds(myAnimeList = 52991)), 209867)

    @Test fun `anime film da AniList`() =
        check("AU film", details("Kimi no Na wa.", MediaType.ANIME, 2016, ExternalIds(aniList = 21519)), 372058, TmdbKind.MOVIE)

    @Test fun `solo titolo e anno, nessun id`() =
        check("solo titolo", details("Lazarus", MediaType.TV_SHOW, 2025, ExternalIds()), 231003)

    @Test fun `anime senza id, niente TMDB`() =
        check("romaji", details("Tensei Goblin Dakedo Shitsumon Aru?", MediaType.ANIME, null, ExternalIds()), null)

    @Test fun `titolo inventato non abbina niente`() =
        check("inventato", details("Zxqv Titolo Che Non Esiste", MediaType.TV_SHOW, 2020, ExternalIds()), null)

    @Test fun `recensioni pulite`() = runBlocking {
        if (key.isBlank()) return@runBlocking
        val r = assertNotNull(repo.reviews(details("Fight Club", MediaType.MOVIE, 1999, ExternalIds(tmdb = "550")), "it-IT").best)
        r.reviews.forEach { assert(!it.content.contains("<") && !it.content.contains("**")) { it.content.take(200) } }
        println("Fight Club: ${r.reviews.map { "${it.author} ${it.rating} ${it.avatarUrl}" }}")
    }
}
