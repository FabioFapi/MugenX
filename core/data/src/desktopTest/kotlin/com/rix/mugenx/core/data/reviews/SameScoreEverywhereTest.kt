package com.rix.mugenx.core.data.reviews

import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.rix.mugenx.core.data.anilist.AniListApi
import com.rix.mugenx.core.data.myanimelist.JikanApi
import com.rix.mugenx.core.data.myanimelist.MyAnimeListApi
import com.rix.mugenx.core.data.myanimelist.MyAnimeListConfig
import com.rix.mugenx.core.data.tmdb.TmdbApi
import com.rix.mugenx.core.data.tmdb.TmdbConfig
import com.rix.mugenx.core.model.ExternalIds
import com.rix.mugenx.core.model.MediaDetails
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.model.MediaType
import com.rix.mugenx.core.network.AnimeRatingOption
import com.rix.mugenx.core.network.SettingsRepository
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * The score of a title in lists and on its page is the same number before and
 * after the page is opened. The platforms are answered by an interceptor, without network: the
 * title has 8.0 on AniList, 9.0 on MyAnimeList and 7.0 on TMDB.
 */
class SameScoreEverywhereTest {
    private val calls = CopyOnWriteArrayList<String>()
    private var tmdbVotes = 500
    private val json = Json { ignoreUnknownKeys = true }
    @Volatile private var reviewsFail = false
    private val client = HttpClient(OkHttp) {
        expectSuccess = false
        engine {
            addInterceptor { chain ->
                val url = chain.request().url
                calls += url.host + url.encodedPath
                val code = if (reviewsFail && url.host.contains("themoviedb") && url.encodedPath.endsWith("/reviews")) 401 else 200
                Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(code).message("")
                    .body(answer(url.host, url.encodedPath, chain.request().body).toResponseBody("application/json".toMediaType()))
                    .build()
            }
        }
    }

    private fun answer(host: String, path: String, body: okhttp3.RequestBody?): String = when {
        "anilist" in host -> {
            val query = okio.Buffer().also { body?.writeTo(it) }.readUtf8()
            val media = """{"id":1,"idMal":2,"averageScore":80,"seasonYear":2020,"title":{"romaji":"Titolo Prova"},"synonyms":[]}"""
            if ("a0" in query) """{"data":{"a0":{"media":[$media]}}}""" else """{"data":{"Media":$media}}"""
        }
        "myanimelist" in host -> """{"id":2,"title":"Titolo Prova","mean":9.0,"num_scoring_users":10}"""
        "jikan" in host -> """{"data":[]}"""
        path.endsWith("/reviews") -> """{"results":[{"id":"r","author":"Autore","content":"Una recensione."}],"total_results":1}"""
        "/images" in path -> """{"results":[]}"""
        else -> {
            val title = """"id":3,"title":"Titolo Prova","name":"Titolo Prova","release_date":"2020-01-01","first_air_date":"2020-01-01","vote_average":7.0,"vote_count":$tmdbVotes,"genre_ids":[16]"""
            """{$title,"results":[{$title}],"movie_results":[],"tv_results":[]}"""
        }
    }

    private val settings = SettingsRepository(MemoryStore())
    private val tmdb = TmdbApi(client, json, TmdbConfig("test"))
    private val aniList = AniListApi(client, json)
    private val myAnimeList = MyAnimeListApi(client, json, MyAnimeListConfig("test"))
    private val ratings = RatingsRepository(MemoryStore(), tmdb, aniList, myAnimeList, settings)
    private val reviews = TitleReviewsRepository(tmdb, aniList, myAnimeList, JikanApi(client, json), ratings)

    private fun item(type: MediaType) = MediaItem("id-$type", "test", type, "Titolo Prova", null, null, 2020)

    private suspend fun shown(item: MediaItem): Double = withTimeout(20_000) { ratings.observe(item).first { it != null }!! }

    private suspend fun choose(option: AnimeRatingOption) {
        settings.setAnimeRating(option)
        withTimeout(5_000) { settings.preferences.first { it.animeRating == option } }
    }

    private suspend fun onPage(item: MediaItem, option: AnimeRatingOption): TitleRatings? {
        val details = MediaDetails(item, null, emptyList(), emptyList(), externalIds = ExternalIds(aniList = 1, myAnimeList = 2))
        return reviews.reviews(details, "it-IT").ratings!!.chosen(item.type, option)
    }

    private fun check(type: MediaType, option: AnimeRatingOption, score: Double, source: ReviewSource) = runBlocking {
        choose(option)
        val item = item(type)
        ratings.request(item)
        assertEquals(score, shown(item), "in lists")
        val page = onPage(item, option)!!
        assertEquals(source, page.main.source)
        assertEquals(score, page.main.score, "on the page")
        val offered = if (type == MediaType.MOVIE) listOf(7.0) else listOf(8.5, 8.0, 9.0)
        assertEquals(offered, page.ratings.map { it.score })
        delay(500)
        assertEquals(score, shown(item), "in lists, after the page")
    }

    @Test
    fun animeUseAniList() = check(MediaType.ANIME, AnimeRatingOption.ANILIST, 8.0, ReviewSource.ANILIST)

    @Test
    fun animeUseMyAnimeListWhenChosen() = check(MediaType.ANIME, AnimeRatingOption.MYANIMELIST, 9.0, ReviewSource.MYANIMELIST)

    @Test
    fun animeUseTheMeanWhenBothAreChosen() = check(MediaType.ANIME, AnimeRatingOption.BOTH, 8.5, ReviewSource.ANILIST)

    @Test
    fun filmsUseTmdbAlsoWithBoth() = check(MediaType.MOVIE, AnimeRatingOption.BOTH, 7.0, ReviewSource.TMDB)

    @Test
    fun theMeanNeedsBothScores() {
        val both = AnimeRatingOption.BOTH
        val ani = TitleRating(ReviewSource.ANILIST, 8.0, 10, "a")
        val mal = TitleRating(ReviewSource.MYANIMELIST, 9.0, 20, "m")
        val tmdb = TitleRating(ReviewSource.TMDB, 7.0, 30, "t")
        val mean = TitleRatings(listOf(tmdb, mal, ani)).chosen(MediaType.ANIME, both)
        assertEquals(ani.copy(score = 8.5, voteCount = 30, averagedWith = ReviewSource.MYANIMELIST), mean?.main)
        assertEquals(mal, TitleRatings(listOf(tmdb, mal)).chosen(MediaType.ANIME, both)?.main)
        assertNull(TitleRatings(listOf(tmdb)).chosen(MediaType.ANIME, both))
        assertEquals(9.0, chosenScore(MediaType.ANIME, both, mapOf(ReviewSource.ANILIST to null, ReviewSource.MYANIMELIST to 9.0, ReviewSource.TMDB to 7.0)))
    }

    @Test
    fun choosingBothOnlyAsksForTheMissingPlatform() = runBlocking {
        val item = item(MediaType.ANIME)
        ratings.request(item)
        assertEquals(8.0, shown(item))
        delay(300)
        choose(AnimeRatingOption.BOTH)
        ratings.request(item)
        withTimeout(10_000) { ratings.observe(item).first { it == 8.5 } }
        assertEquals(listOf(1, 1, 0), listOf("anilist", "myanimelist", "themoviedb").map { host -> calls.count { host in it } })
    }

    @Test
    fun filmsUseTmdbEvenWithAnAnimeId() = check(MediaType.MOVIE, AnimeRatingOption.MYANIMELIST, 7.0, ReviewSource.TMDB)

    @Test
    fun tmdbReviewsAreOnlyForFilmsAndSeries() = runBlocking {
        suspend fun reviewed(type: MediaType) =
            reviews.reviews(MediaDetails(item(type), null, emptyList(), emptyList(), externalIds = ExternalIds(aniList = 1)), "it-IT").sources.map { it.source }
        assertEquals(false, ReviewSource.TMDB in reviewed(MediaType.ANIME))
        assertEquals(0, calls.count { "themoviedb" in it })
        assertEquals(true, ReviewSource.TMDB in reviewed(MediaType.MOVIE))
        assertEquals(true, ReviewSource.TMDB in reviewed(MediaType.TV_SHOW))
    }

    @Test
    fun reviewsThatDidNotArriveAreAskedAgain() = runBlocking {
        val details = MediaDetails(item(MediaType.MOVIE), null, emptyList(), emptyList())
        reviewsFail = true
        val failed = reviews.reviews(details, "it-IT")
        assertEquals(false, failed.complete)
        assertEquals(7.0, failed.ratings?.main?.score)
        reviewsFail = false
        val found = reviews.reviews(details, "it-IT")
        assertEquals(true, found.complete)
        assertEquals(1, found.best?.reviews?.size)
    }

    @Test
    fun expiredScoresAreDeletedFromTheDisk() = runBlocking<Unit> {
        val store = MemoryStore()
        val now = System.currentTimeMillis()
        val day = 24L * 60 * 60 * 1000
        store.edit {
            it[stringPreferencesKey("test/new")] = "2|${now - day}||TMDB=7.0"
            it[stringPreferencesKey("test/old")] = "2|${now - 8 * day}||TMDB=7.0"
            it[stringPreferencesKey("test/unreadable")] = "1|x"
        }
        RatingsRepository(store, tmdb, aniList, myAnimeList, settings)
        withTimeout(5_000) { store.data.first { prefs -> prefs.asMap().keys.map { it.name } == listOf("test/new") } }
    }

    @Test
    fun aFewTmdbVotesDoNotCount() = runBlocking {
        tmdbVotes = 2
        assertNull(onPage(item(MediaType.MOVIE), AnimeRatingOption.ANILIST))
        delay(500)
        assertNull(ratings.cached(item(MediaType.MOVIE)))
    }

    @Test
    fun changingThePlatformOnlyAsksForWhatIsMissing() = runBlocking {
        val item = item(MediaType.ANIME)
        ratings.request(item)
        assertEquals(8.0, shown(item))
        assertEquals(0, calls.count { "myanimelist" in it })
        delay(300)
        choose(AnimeRatingOption.MYANIMELIST)
        ratings.request(item)
        withTimeout(10_000) { ratings.observe(item).first { it == 9.0 } }
        assertEquals(1, calls.count { "anilist" in it })
        choose(AnimeRatingOption.ANILIST)
        assertEquals(8.0, ratings.cached(item))
    }
}
