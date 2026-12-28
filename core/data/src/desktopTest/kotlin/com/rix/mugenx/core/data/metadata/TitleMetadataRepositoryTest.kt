package com.rix.mugenx.core.data.metadata

import com.rix.mugenx.core.data.anilist.AniListApi
import com.rix.mugenx.core.data.tmdb.TmdbApi
import com.rix.mugenx.core.data.tmdb.TmdbConfig
import com.rix.mugenx.core.data.tmdb.TmdbKind
import com.rix.mugenx.core.database.TmdbMatchDao
import com.rix.mugenx.core.database.TmdbMatchEntity
import com.rix.mugenx.core.model.Episode
import com.rix.mugenx.core.model.ExternalIds
import com.rix.mugenx.core.model.MediaDetails
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.model.MediaType
import com.rix.mugenx.core.model.Season
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import java.time.LocalDate
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TitleMetadataRepositoryTest {

    private val requests = mutableListOf<String>()
    private val failures = AtomicInteger(0)
    @Volatile private var failureCode = 429
    @Volatile private var answerDelayMs = 0L
    private var previousLocale: Locale = Locale.getDefault()

    @BeforeTest
    fun italian() {
        previousLocale = Locale.getDefault()
        Locale.setDefault(Locale.forLanguageTag("it-IT"))
    }

    @AfterTest
    fun restore() = Locale.setDefault(previousLocale)

    private val client = HttpClient(OkHttp) {
        expectSuccess = false
        engine {
            addInterceptor { chain ->
                val request = chain.request()
                val path = request.url.encodedPath
                synchronized(requests) { requests += path }
                Thread.sleep(answerDelayMs)
                val refused = failures.getAndUpdate { if (it > 0) it - 1 else 0 } > 0
                val answer = if (refused) null else when (path) {
                    "/3/search/tv" -> when (request.url.queryParameter("query")?.lowercase()) {
                        "jujutsu kaisen" ->
                            """{"results":[{"id":95479,"name":"Jujutsu Kaisen","first_air_date":"2020-10-03","genre_ids":[16],"vote_count":4000,"poster_path":"/series.jpg"}]}"""
                        "fire force" ->
                            """{"results":[{"id":88046,"name":"Fire Force","first_air_date":"2019-07-06","genre_ids":[16],"vote_count":3000,"poster_path":"/ff.jpg"}]}"""
                        else -> """{"results":[]}"""
                    }
                    "/3/search/movie" -> when (request.url.queryParameter("query")?.lowercase()) {
                        "example heroes" ->
                            """{"results":[{"id":500,"title":"Example Heroes","original_language":"en","release_date":"2026-12-16","genre_ids":[28],"vote_count":900}]}"""
                        else -> """{"results":[]}"""
                    }
                    "/3/movie/500" -> """{"id":500,"title":"Example Heroes","original_language":"en","release_date":"2026-12-16","genres":[{"id":28,"name":"Azione"}]}"""
                    "/3/tv/95479" -> """{"id":95479,"name":"Jujutsu Kaisen","first_air_date":"2020-10-03","genres":[{"id":16,"name":"Animazione"}],
                        "overview":"Yuji Itadori…","poster_path":"/series.jpg","backdrop_path":"/back.jpg","status":"Returning Series",
                        "episode_run_time":[24],
                        "seasons":[{"season_number":0,"episode_count":3,"name":"Speciali"},
                                   {"season_number":1,"episode_count":24,"air_date":"2020-10-03","name":"Stagione 1","poster_path":"/s1.jpg"},
                                   {"season_number":2,"episode_count":23,"air_date":"2023-07-06","name":"Stagione 2","poster_path":"/s2.jpg","overview":"Il passato di Gojo."}],
                        "credits":{"cast":[{"id":1,"name":"Junya Enoki","character":"Yuji Itadori","profile_path":"/enoki.jpg"}]},
                        "videos":{"results":[{"key":"abc","site":"YouTube","type":"Trailer","official":true,"iso_639_1":"it"}]},
                        "content_ratings":{"results":[{"iso_3166_1":"IT","rating":"VM14"}]}}"""
                    "/3/tv/95479/season/2" -> """{"season_number":2,"episodes":[
                        {"episode_number":1,"name":"Il tesoro nascosto","overview":"Gojo e Geto.","still_path":"/e1.jpg","runtime":24,"vote_average":8.8},
                        {"episode_number":2,"name":"Episodio 2","overview":"","still_path":"/e2.jpg"}]}"""
                    "/3/tv/88046" -> """{"id":88046,"name":"Fire Force","first_air_date":"2019-07-06","genres":[{"id":16,"name":"Animazione"}],
                        "overview":"Shinra e la Squadra 8.","poster_path":"/ff.jpg","status":"Returning Series",
                        "seasons":[{"season_number":0,"episode_count":5,"name":"Speciali"},
                                   {"season_number":1,"episode_count":24,"air_date":"2019-07-06","name":"Stagione 1"},
                                   {"season_number":2,"episode_count":24,"air_date":"2020-07-03","name":"Stagione 2"},
                                   {"season_number":3,"episode_count":25,"air_date":"2025-04-04","name":"Stagione 3","overview":"Il Sole Nero."}]}"""
                    "/3/tv/88046/season/3" -> fireForceThree()
                    "/3/tv/105009" -> """{"id":105009,"name":"Tokyo Revengers","first_air_date":"2021-04-11","genres":[{"id":16,"name":"Animazione"}],
                        "overview":"Takemichi torna indietro nel tempo.","poster_path":"/tr.jpg","status":"Returning Series",
                        "seasons":[{"season_number":0,"episode_count":44,"name":"Speciali"},
                                   {"season_number":1,"episode_count":63,"air_date":"2021-04-11","name":"Stagione 1"}]}"""
                    "/3/tv/105009/season/1" -> tokyoRevengersSeason()
                    "/3/tv/1429" -> """{"id":1429,"name":"L'attacco dei giganti","first_air_date":"2013-04-07","genres":[{"id":16,"name":"Animazione"}],
                        "seasons":[{"season_number":1,"episode_count":25,"air_date":"2013-04-07","name":"Stagione 1"},
                                   {"season_number":2,"episode_count":12,"air_date":"2017-04-01","name":"Stagione 2"},
                                   {"season_number":3,"episode_count":22,"air_date":"2018-07-23","name":"Stagione 3"},
                                   {"season_number":4,"episode_count":28,"air_date":"2020-12-07","name":"La Stagione Finale"}]}"""
                    "/3/tv/1429/season/4" -> attackOnTitanFinal()
                    "/3/tv/46261" -> """{"id":46261,"name":"Fairy Tail","first_air_date":"2009-10-12","genres":[{"id":16,"name":"Animazione"}],
                        "seasons":[{"season_number":1,"episode_count":4,"air_date":"2009-10-12","name":"Stagione 1"},
                                   {"season_number":2,"episode_count":2,"air_date":"2014-04-05","name":"Stagione 2"},
                                   {"season_number":3,"episode_count":3,"air_date":"2015-04-04","name":"Stagione 3"}]}"""
                    "/3/tv/46261/season/2" -> """{"season_number":2,"episodes":[{"episode_number":1,"name":"Due-1"},{"episode_number":2,"name":"Due-2"}]}"""
                    "/3/tv/46261/season/3" -> """{"season_number":3,"episodes":[{"episode_number":1,"name":"Tre-1"},{"episode_number":2,"name":"Tre-2"},{"episode_number":3,"name":"Tre-3"}]}"""
                    else -> null
                }
                Response.Builder()
                    .request(request).protocol(Protocol.HTTP_1_1)
                    .code(if (refused) failureCode else if (answer == null) 404 else 200).message("")
                    .body((answer ?: "{}").toResponseBody("application/json".toMediaType()))
                    .build()
            }
        }
    }
    private val json = Json { ignoreUnknownKeys = true }
    private val dao = FakeMatchDao()
    private val repo = TitleMetadataRepository(TmdbApi(client, json, TmdbConfig("key")), AniListApi(client, json), dao)

    private val item = MediaItem("jjk2", "examplesource", MediaType.ANIME, "Jujutsu Kaisen 2 (ITA)", "/site.jpg", null, 2023)

    private fun episode(n: Int, title: String?) = Episode(
        item = MediaItem("jjk2-$n", "examplesource", MediaType.EPISODE, "Ep $n", null, null, null),
        seasonNumber = 1, episodeNumber = n, title = title,
    )

    private val details = MediaDetails(
        item = item, synopsis = "Trama del sito", genres = listOf("Azione"), cast = emptyList(),
        seasons = listOf(Season(1, listOf(episode(1, "Episodio 1"), episode(2, "Titolo del sito"), episode(3, null)))),
    )

    private val film = MediaItem("77", "examplesource", MediaType.ANIME, "Example Heroes", null, null, null)
    private val filmDetails = MediaDetails(film, null, listOf("Action"), emptyList(), listOf(Season(1, listOf(episode(1, "Movie")))))

    @Test
    fun aFilmFromASourceThatCallsEverythingAnimeBecomesAFilmOnItsPage() = runBlocking<Unit> {
        assertNull(repo.match(film)?.tmdbId)
        val enriched = repo.enrich(filmDetails)
        assertEquals(MediaType.MOVIE, enriched.details.item.type)
        assertEquals("movie/500", enriched.details.externalIds.tmdb)
    }

    @Test
    fun anAnimeKnownToAniListIsNeverMistakenForAFilm() = runBlocking<Unit> {
        val enriched = repo.enrich(filmDetails.copy(externalIds = ExternalIds(aniList = 1)))
        assertEquals(MediaType.ANIME, enriched.details.item.type)
        assertIs<TmdbMatchInfo.Unmatched>(enriched.match)
        assertEquals(MediaType.ANIME, repo.enrich(details).details.item.type)
    }

    @Test
    fun episodesOfAnAnimeHaveTheirTmdbScore() = runBlocking<Unit> {
        assertEquals(mapOf("jjk2-1" to 8.8), repo.enrich(details).extras?.episodeScores)
    }

    @Test
    fun aSeasonOfASplitAnimeGetsThatSeasonFromTmdb() = runBlocking<Unit> {
        val enriched = repo.enrich(details)
        val d = enriched.details
        assertEquals("Jujutsu Kaisen – Stagione 2", d.item.title)
        assertEquals("/site.jpg", d.item.posterUrl)
        assertEquals(2023, d.item.year)
        assertEquals("Il passato di Gojo.", d.synopsis)
        assertEquals(listOf("Animazione"), d.genres)
        assertEquals("In corso", d.status)
        assertEquals("jjk2", d.item.id)
        assertEquals(listOf("jjk2-1", "jjk2-2", "jjk2-3"), d.seasons.single().episodes.map { it.item.id })
        assertEquals(listOf("Il tesoro nascosto", "Titolo del sito", null), d.seasons.single().episodes.map { it.title })
        assertEquals("https://image.tmdb.org/t/p/w300/e1.jpg", d.seasons.single().episodes[0].thumbnailUrl)
        assertEquals("Gojo e Geto.", d.seasons.single().episodes[0].synopsis)

        val extras = enriched.extras!!
        assertEquals("https://www.youtube.com/watch?v=abc", extras.trailerUrl)
        assertEquals("VM14", extras.ageRating)
        assertEquals(24, extras.runtimeMinutes)
        assertEquals("Junya Enoki", extras.cast.single().name)
        assertEquals(TmdbMatchInfo.Matched(TmdbKind.TV, 95479, "Jujutsu Kaisen", 2020, manual = false), enriched.match)

        val saved = dao.rows.value.values.single()
        assertEquals("Jujutsu Kaisen – Stagione 2", saved.title)
        assertEquals("https://image.tmdb.org/t/p/w342/s2.jpg", saved.posterUrl)
        assertEquals(2, saved.season)
    }

    private fun tokyoRevengersSeason(): String {
        fun run(from: Int, to: Int, start: String) = (from..to).map { n ->
            val name = when (n) { 1 -> "Reborn"; 51 -> "Il ritorno"; else -> "Episodio $n" }
            val aired = LocalDate.parse(start).plusWeeks((n - from).toLong())
            """{"episode_number":$n,"name":"$name","air_date":"$aired","still_path":"/t$n.jpg"}"""
        }
        val all = run(1, 24, "2021-04-11") + run(25, 37, "2023-01-08") + run(38, 50, "2023-10-04") + run(51, 63, "2026-10-03")
        return """{"season_number":1,"episodes":[${all.joinToString(",")}]}"""
    }

    private fun fireForceThree(): String {
        fun run(from: Int, to: Int, start: String) = (from..to).map { n ->
            val aired = LocalDate.parse(start).plusWeeks((n - from).toLong())
            """{"episode_number":$n,"name":"Titolo $n","overview":"Trama $n","air_date":"$aired","still_path":"/f$n.jpg"}"""
        }
        return """{"season_number":3,"episodes":[${(run(1, 12, "2025-04-04") + run(13, 25, "2025-10-03")).joinToString(",")}]}"""
    }

    private fun attackOnTitanFinal(): String {
        fun run(from: Int, to: Int, start: String) = (from..to).map { n ->
            """{"episode_number":$n,"name":"Titolo $n","air_date":"${LocalDate.parse(start).plusWeeks((n - from).toLong())}"}"""
        }
        return """{"season_number":4,"episodes":[${(run(1, 16, "2020-12-07") + run(17, 28, "2022-01-10")).joinToString(",")}]}"""
    }

    private suspend fun matched(tmdbId: Int, title: String, episodes: Int, year: Int): MediaDetails {
        val item = MediaItem("m-$tmdbId", "examplesource", MediaType.ANIME, title, "/site.jpg", null, year)
        dao.upsert(TmdbMatchEntity("examplesource", item.id, "tv", tmdbId, null, false, null, null, null, null, Locale.getDefault().toLanguageTag(), 0))
        return MediaDetails(
            item = item, synopsis = "Trama del sito", genres = emptyList(), cast = emptyList(),
            seasons = listOf(Season(1, (1..episodes).map { n -> episode(n, "Sito $n") })),
        )
    }

    @Test
    fun thePartOfALaterSeasonIsFoundByItsYear() = runBlocking<Unit> {
        val d = repo.enrich(matched(1429, "Attack on Titan: The Final Season Part 2", 12, 2022)).details
        assertEquals("L'attacco dei giganti – La Stagione Finale, Part 2", d.item.title)
        assertEquals(2022, d.item.year)
        assertEquals(listOf("Titolo 17", "Titolo 28"), d.seasons.single().episodes.let { listOf(it.first().title, it.last().title) })
    }

    @Test
    fun anOvaWithoutASpecialKeepsTheSitesData() = runBlocking<Unit> {
        val d = repo.enrich(matched(1429, "Attack on Titan: Lost Girls", 2, 2022)).details
        assertEquals("Attack on Titan: Lost Girls", d.item.title)
        assertEquals(2022, d.item.year)
        assertEquals("Trama del sito", d.synopsis)
        assertEquals(listOf("Sito 1", "Sito 2"), d.seasons.single().episodes.map { it.title })
    }

    @Test
    fun aTitleMadeOfSeveralSeasonsKeepsItsNameAndGetsTheirEpisodes() = runBlocking<Unit> {
        val source = matched(46261, "Fairy Tail 2", 5, 2014)
        repeat(2) {
            val d = repo.enrich(source).details
            assertEquals("Fairy Tail 2", d.item.title)
            assertEquals(2014, d.item.year)
            assertEquals(listOf("Due-1", "Due-2", "Tre-1", "Tre-2", "Tre-3"), d.seasons.single().episodes.map { it.title })
            assertEquals("Fairy Tail 2", repo.match(source.item)?.title)
        }
    }

    private suspend fun fireForceTitle(title: String, episodes: Int, year: Int?): MediaDetails {
        val item = MediaItem("ff-$episodes", "examplesource", MediaType.ANIME, title, "/site.jpg", null, year)
        dao.upsert(TmdbMatchEntity("examplesource", item.id, "tv", 88046, null, false, "Fire Force", null, null, 2019, Locale.getDefault().toLanguageTag(), 0))
        return MediaDetails(
            item = item, synopsis = "Trama del sito", genres = emptyList(), cast = emptyList(),
            seasons = listOf(Season(1, (1..episodes).map { n -> episode(n, "Sito $n") })),
        )
    }

    @Test
    fun thePartOfASeasonIsTheOneTheSiteLists() = runBlocking<Unit> {
        val two = repo.enrich(fireForceTitle("Enen no Shouboutai: San no Shou Part 2", 13, 2025)).details
        assertEquals("Fire Force – Stagione 3, Part 2", two.item.title)
        assertEquals(2025, two.item.year)
        assertEquals("Titolo 13", two.seasons.single().episodes.first().title)
        assertEquals("Titolo 25", two.seasons.single().episodes.last().title)
        assertEquals("https://image.tmdb.org/t/p/w300/f13.jpg", two.seasons.single().episodes.first().thumbnailUrl)
        assertEquals("Fire Force – Stagione 3, Part 2", dao.rows.value.getValue("examplesource" to "ff-13").title)

        val one = repo.enrich(fireForceTitle("Enen no Shouboutai: San no Shou", 12, 2025)).details
        assertEquals("Fire Force – Stagione 3", one.item.title)
        assertEquals(listOf("Titolo 1", "Titolo 12"), one.seasons.single().episodes.let { listOf(it.first().title, it.last().title) })
    }

    @Test
    fun aCardNotYetPlacedInASeasonKeepsTheSitesTitle() = runBlocking<Unit> {
        val card = MediaItem("ff-s2", "examplesource", MediaType.ANIME, "Fire Force", null, null, null)
        val match = repo.match(card)!!
        assertEquals(88046, match.tmdbId)
        assertNull(match.title)
        assertNull(match.year)
        assertNull(match.season)
        val first = fireForceTitle("Fire Force", 24, 2019)
        repo.enrich(first)
        val saved = dao.rows.value.getValue("examplesource" to first.item.id)
        assertEquals("Fire Force", saved.title)
        assertEquals(2019, saved.year)
    }

    private suspend fun arc(title: String, year: Int, episodes: Int): MediaDetails {
        val arc = MediaItem("tr-$year", "examplesource", MediaType.ANIME, title, "/site.jpg", null, year)
        dao.upsert(TmdbMatchEntity("examplesource", arc.id, "tv", 105009, null, false, "Tokyo Revengers", null, null, 2021, Locale.getDefault().toLanguageTag(), 0))
        return MediaDetails(
            item = arc, synopsis = "Trama dell'arco", genres = emptyList(), cast = emptyList(), status = "Concluso",
            seasons = listOf(Season(1, (1..episodes).map { n -> episode(n, "Titolo $n") })),
        )
    }

    @Test
    fun anArcOfOneLongSeasonIsNotShownAsTheFirstSeason() = runBlocking<Unit> {
        val d = repo.enrich(arc("Tokyo Revengers: Tenjiku Arc", 2023, 13)).details
        assertEquals("Tokyo Revengers: Tenjiku Arc", d.item.title)
        assertEquals(2023, d.item.year)
        assertEquals("Trama dell'arco", d.synopsis)
        assertEquals("Concluso", d.status)
        assertEquals((1..13).map { "Titolo $it" }, d.seasons.single().episodes.map { it.title })
        assertTrue(d.seasons.single().episodes.all { it.thumbnailUrl == null })
        assertEquals("Tokyo Revengers: Tenjiku Arc", dao.rows.value.values.single().title)
        assertEquals(listOf("Animazione"), d.genres)
    }

    @Test
    fun anArcWhoseYearTellsItsPartGetsThatPartsEpisodes() = runBlocking<Unit> {
        val d = repo.enrich(arc("Tokyo Revengers: War of the Three Titans Arc", 2026, 13)).details
        assertEquals("Tokyo Revengers – Stagione 4", d.item.title)
        assertEquals(2026, d.item.year)
        assertEquals("Il ritorno", d.seasons.single().episodes[0].title)
        assertEquals("https://image.tmdb.org/t/p/w300/t51.jpg", d.seasons.single().episodes[0].thumbnailUrl)
    }

    @Test
    fun theFirstArcOfOneLongSeasonStaysTheSeries() = runBlocking<Unit> {
        val d = repo.enrich(arc("Tokyo Revengers", 2021, 24)).details
        assertEquals("Tokyo Revengers", d.item.title)
        assertEquals(2021, d.item.year)
        assertEquals("Takemichi torna indietro nel tempo.", d.synopsis)
        assertEquals("Reborn", d.seasons.single().episodes[0].title)
    }

    @Test
    fun aTitleWithoutACoverGetsTmdbsPoster() = runBlocking<Unit> {
        val tmdbPoster = "https://image.tmdb.org/t/p/w342/s2.jpg"
        assertEquals(tmdbPoster, repo.enrich(details.copy(item = item.copy(posterUrl = null))).details.item.posterUrl)
        val blank = TitleMetadataRepository(TmdbApi(client, json, TmdbConfig("key")), AniListApi(client, json), FakeMatchDao())
        assertEquals(tmdbPoster, blank.enrich(details.copy(item = item.copy(posterUrl = "  "))).details.item.posterUrl)
    }

    @Test
    fun theMatchIsSearchedOnce() = runBlocking<Unit> {
        repo.enrich(details)
        val searches = requests.count { it.startsWith("/3/search/") }
        repo.enrich(details)
        assertEquals(searches, requests.count { it.startsWith("/3/search/") })
    }

    @Test
    fun aMatchDeletedByTmdbIsSearchedAgain() = runBlocking<Unit> {
        repo.enrich(details)
        val good = dao.get(item.sourceProviderId, item.id)!!
        dao.upsert(good.copy(tmdbId = 999))
        assertEquals("Il passato di Gojo.", repo.enrich(details).details.synopsis)
        assertEquals(good.tmdbId, dao.get(item.sourceProviderId, item.id)?.tmdbId)
        dao.upsert(good.copy(tmdbId = 999, manual = true))
        repo.enrich(details)
        assertEquals(999, dao.get(item.sourceProviderId, item.id)?.tmdbId)
    }

    @Test
    fun theImagesOfAnOldMatchAreCheckedAgainAndItsNameStays() = runBlocking<Unit> {
        repo.enrich(details)
        val good = dao.get(item.sourceProviderId, item.id)!!
        val month = 31L * 24 * 60 * 60 * 1000
        dao.upsert(good.copy(title = "Shown", backdropUrl = null))
        assertEquals(null, repo.match(item)?.backdropUrl)
        dao.upsert(good.copy(title = "Shown", backdropUrl = null, checkedAtEpochMillis = good.checkedAtEpochMillis - month))
        val updated = repo.match(item)!!
        assertEquals("Shown" to good.backdropUrl, updated.title to updated.backdropUrl)
        assertEquals(good.posterUrl, updated.posterUrl)
    }

    @Test
    fun aShortRefusalIsTriedAgain() = runBlocking<Unit> {
        failures.set(2)
        assertEquals(95479, repo.match(item)?.tmdbId)
    }

    @Test
    fun aRefusedKeyIsNotTriedAgain() = runBlocking<Unit> {
        failureCode = 401
        failures.set(Int.MAX_VALUE)
        assertNull(repo.match(item))
        assertEquals(1, requests.size)
    }

    @Test
    fun aFailureIsNotSavedAsNotFound() = runBlocking<Unit> {
        failures.set(Int.MAX_VALUE)
        assertNull(repo.match(item))
        assertTrue(dao.rows.value.isEmpty())
        failures.set(0)
        assertEquals(95479, repo.match(item)?.tmdbId)
    }

    @Test
    fun aCardLeavingTheScreenDoesNotStopTheDetails() = runBlocking<Unit> {
        answerDelayMs = 300
        val card = launch { repo.match(item) }
        while (synchronized(requests) { requests.isEmpty() }) delay(10)
        val details = async { repo.match(item) }
        delay(50)
        card.cancelAndJoin()
        assertEquals(95479, details.await()?.tmdbId)
        assertEquals(1, requests.count { it == "/3/search/tv" })
    }

    @Test
    fun withTheSourcesDataNothingChanges() = runBlocking<Unit> {
        repo.useSourceData(item)
        val enriched = repo.enrich(details)
        assertEquals(details, enriched.details)
        assertNull(enriched.extras)
        assertEquals(TmdbMatchInfo.Unmatched(manual = true), enriched.match)
        assertTrue(requests.isEmpty())
    }

    @Test
    fun titlesTmdbDoesNotKnowKeepTheSourcesData() = runBlocking<Unit> {
        val other = details.copy(item = item.copy(id = "x", title = "Titolo inventato"))
        val enriched = repo.enrich(other)
        assertEquals(other, enriched.details)
        assertIs<TmdbMatchInfo.Unmatched>(enriched.match)
    }

    @Test
    fun aCardScrolledPastCostsNoSearch() = runBlocking<Unit> {
        val card = launch(Dispatchers.Default) { repo.observeCardArt(item).collect {} }
        delay(100)
        card.cancelAndJoin()
        delay(500)
        assertTrue(requests.isEmpty(), requests.toString())
    }

    @Test
    fun aCardFollowsTheMatchWithoutAskingTheDatabaseAgain() = runBlocking<Unit> {
        val shown = mutableListOf<CardArt?>()
        val card = launch(Dispatchers.Default) { repo.observeCardArt(item).collect { synchronized(shown) { shown += it } } }
        suspend fun until(what: (CardArt?) -> Boolean) = withTimeout(5_000) {
            while (synchronized(shown) { shown.isEmpty() || !what(shown.last()) }) delay(20)
        }
        until { it != null }
        assertEquals(repo.cachedCardArt(item), shown.last())
        repo.setManualMatch(item, TmdbKind.TV, 88046)
        until { it?.title?.startsWith("Fire Force") == true }
        repo.useSourceData(item)
        until { it == null }
        card.cancelAndJoin()
        assertEquals(0, dao.observers)
    }

    @Test
    fun withoutAKeyTmdbIsNeverCalled() = runBlocking<Unit> {
        val off = TitleMetadataRepository(TmdbApi(client, json, TmdbConfig("")), AniListApi(client, json), dao)
        assertEquals(TmdbMatchInfo.Disabled, off.enrich(details).match)
        assertTrue(requests.isEmpty())
    }
}

private class FakeMatchDao : TmdbMatchDao {
    val rows = MutableStateFlow<Map<Pair<String, String>, TmdbMatchEntity>>(emptyMap())
    override suspend fun get(providerId: String, itemId: String) = rows.value[providerId to itemId]
    var observers = 0
    override fun observe(providerId: String, itemId: String): Flow<TmdbMatchEntity?> = rows.also { observers++ }.map { it[providerId to itemId] }
    override suspend fun manual() = rows.value.values.filter { it.manual }
    override suspend fun upsert(entity: TmdbMatchEntity) { rows.value = rows.value + ((entity.providerId to entity.itemId) to entity) }
    override suspend fun delete(providerId: String, itemId: String) { rows.value = rows.value - (providerId to itemId) }
}
