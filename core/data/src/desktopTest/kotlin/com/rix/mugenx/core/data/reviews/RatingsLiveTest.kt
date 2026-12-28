package com.rix.mugenx.core.data.reviews

import com.rix.mugenx.core.data.myanimelist.JikanApi
import com.rix.mugenx.core.data.myanimelist.MyAnimeListApi
import com.rix.mugenx.core.data.myanimelist.MyAnimeListConfig
import com.rix.mugenx.core.data.anilist.AniListApi
import com.rix.mugenx.core.data.tmdb.TmdbConfig
import com.rix.mugenx.core.data.tmdb.TmdbApi
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.model.MediaType
import com.rix.mugenx.core.network.SettingsRepository
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Scores of list items (title, year and type only, as Home and Search get them from the
 * extensions), looked up for real on AniList and TMDB. Runs only with TMDB_API_KEY set.
 */
class RatingsLiveTest {
    private fun item(title: String, type: MediaType, year: Int?, extensionScore: Double? = null) =
        MediaItem("id-$title", "test.provider", type, title, null, null, year, score = extensionScore)

    @Test
    fun `voti delle liste da AniList e TMDB`() = runBlocking {
        val key = System.getenv("TMDB_API_KEY").orEmpty()
        if (key.isBlank()) return@runBlocking
        val json = Json { ignoreUnknownKeys = true }
        val client = HttpClient(OkHttp) { expectSuccess = false }
        val repo = RatingsRepository(MemoryStore(), TmdbApi(client, json, TmdbConfig(key)), AniListApi(client, json), MyAnimeListApi(client, json, MyAnimeListConfig()), SettingsRepository(MemoryStore()))

        val found = listOf(
            item("Sousou no Frieren", MediaType.ANIME, 2023, 8.0),
            item("One Piece (ITA)", MediaType.ANIME, 1999),
            item("Tensei Goblin Dakedo Shitsumon Aru?", MediaType.ANIME, null, 7.58),
            item("Lazarus", MediaType.ANIME, 2025),
            item("Kimi no Na wa.", MediaType.ANIME, 2016),
            item("Fight Club", MediaType.MOVIE, 1999),
            item("Il Trono di Spade", MediaType.TV_SHOW, 2011),
            item("Piedone - Uno sbirro a Napoli", MediaType.TV_SHOW, 2025),
        )
        val unknown = item("Zxqv Titolo Che Non Esiste", MediaType.TV_SHOW, 2020, 6.5)
        (found + unknown).forEach(repo::request)

        withTimeoutOrNull(90_000) { while (!found.all { repo.cached(it) != null }) delay(500) }
        delay(1_000)
        (found + unknown).forEach { println("${it.title} (${it.type}) estensione=${it.score} → ${repo.cached(it)}") }
        found.forEach { assertNotNull(repo.cached(it), it.title) }
        found.forEach { s -> repo.cached(s)?.let { assertTrue(it in 0.0..10.0, s.title) } }
        assertNull(repo.cached(unknown), "titolo inventato: resta il voto dell'estensione")
    }

    @Test
    fun `la Detail di un anime resta su AniList anche con la Home che carica i voti`() = runBlocking {
        val key = System.getenv("TMDB_API_KEY").orEmpty()
        if (key.isBlank()) return@runBlocking
        val json = Json { ignoreUnknownKeys = true }
        val client = HttpClient(OkHttp) { expectSuccess = false }
        val tmdb = TmdbApi(client, json, TmdbConfig(key))
        val aniList = AniListApi(client, json)
        val ratings = RatingsRepository(MemoryStore(), tmdb, aniList, MyAnimeListApi(client, json, MyAnimeListConfig()), SettingsRepository(MemoryStore()))
        val reviews = TitleReviewsRepository(tmdb, aniList, MyAnimeListApi(client, json, MyAnimeListConfig()), JikanApi(client, json), ratings)

        val homeTitles = listOf(
            "Naruto", "Bleach", "Death Note", "Haikyuu!!", "Monster", "Mushishi", "Trigun", "Hunter x Hunter",
            "Steins;Gate", "Code Geass", "Vinland Saga", "Dorohedoro", "Mob Psycho 100", "Spy x Family", "Chainsaw Man",
            "Jujutsu Kaisen", "Blue Lock", "Dandadan", "Oshi no Ko", "Bocchi the Rock!", "Made in Abyss", "Cowboy Bebop",
            "Akira", "Paprika", "Perfect Blue", "Ping Pong the Animation", "Kaiju No. 8", "Solo Leveling", "Dr. Stone",
            "Fire Force", "Black Clover", "Tokyo Ghoul", "Parasyte", "Erased", "Anohana", "Clannad", "Toradora!",
            "Nana", "Gintama", "Kingdom",
        )
        homeTitles.forEach { ratings.request(item(it, MediaType.ANIME, null)) }

        val frieren = com.rix.mugenx.core.model.MediaDetails(
            item = MediaItem("frieren", "examplesource", MediaType.ANIME, "Sousou no Frieren", null, null, 2023),
            synopsis = null, genres = emptyList(), cast = emptyList(),
            externalIds = com.rix.mugenx.core.model.ExternalIds(aniList = 154587, myAnimeList = 52991),
        )
        repeat(3) { round ->
            delay(4_000)
            val shown = reviews.reviews(frieren.copy(item = frieren.item.copy(id = "frieren-$round")), "it-IT").best
            println("giro $round: Detail Frieren → ${shown?.source} recensioni=${shown?.totalReviews}")
            kotlin.test.assertEquals(ReviewSource.ANILIST, shown?.source, "giro $round")
        }
        val scored = homeTitles.count { ratings.cached(item(it, MediaType.ANIME, null)) != null }
        println("voti della Home trovati finora: $scored/${homeTitles.size}")
    }
}
