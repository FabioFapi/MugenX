package com.rix.mugenx.core.data.metadata

import com.rix.mugenx.core.data.anilist.AniListApi
import com.rix.mugenx.core.data.tmdb.TmdbApi
import com.rix.mugenx.core.data.tmdb.TmdbConfig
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
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Real TMDB calls with titles as sites name them (anime split by season, long-running series,
 * films). Runs only with TMDB_API_KEY set:
 * `TMDB_API_KEY=… ./gradlew :core:data:desktopTest --tests '*MetadataLiveTest*'`.
 */
class MetadataLiveTest {
    private val key = System.getenv("TMDB_API_KEY").orEmpty()
    private val json = Json { ignoreUnknownKeys = true }
    private val client = HttpClient(OkHttp) { expectSuccess = false }

    private fun repo() = TitleMetadataRepository(TmdbApi(client, json, TmdbConfig(key)), AniListApi(client, json), LiveMatchDao())

    private fun details(title: String, type: MediaType, year: Int?, episodes: Int, seasons: Int = 1, ids: ExternalIds = ExternalIds()) = MediaDetails(
        item = MediaItem("id-$title", "live", type, title, null, null, year),
        synopsis = null, genres = emptyList(), cast = emptyList(), externalIds = ids,
        seasons = (1..seasons).map { s ->
            Season(s, (1..episodes).map { e -> Episode(MediaItem("ep-$s-$e", "live", MediaType.EPISODE, "Ep $e", null, null, null), s, e, "Episodio $e") })
        },
    )

    private fun run(d: MediaDetails, check: (MediaDetails) -> Unit) = runBlocking {
        if (key.isBlank()) return@runBlocking
        val previous = Locale.getDefault()
        Locale.setDefault(Locale.forLanguageTag("it-IT"))
        try {
            val e = repo().enrich(d)
            val out = e.details
            println("${d.item.title} -> ${out.item.title} (${out.item.year}) ${e.match}")
            println("   poster=${out.item.posterUrl} status=${out.status} genres=${out.genres}")
            println("   synopsis=${out.synopsis?.take(80)}")
            out.seasons.forEach { s -> s.episodes.take(2).forEach { println("   S${s.number}E${it.episodeNumber}: ${it.title} | ${it.thumbnailUrl != null} | ${it.synopsis?.take(40)}") } }
            out.seasons.firstOrNull()?.episodes?.lastOrNull()?.let { println("   last E${it.episodeNumber}: ${it.title}") }
            println("   extras: trailer=${e.extras?.trailerUrl} age=${e.extras?.ageRating} runtime=${e.extras?.runtimeMinutes} cast=${e.extras?.cast?.take(3)?.map { it.name }}")
            check(out)
        } finally {
            Locale.setDefault(previous)
        }
    }

    @Test fun jujutsuKaisen2() = run(details("Jujutsu Kaisen 2 (ITA)", MediaType.ANIME, 2023, 23)) {
        assertTrue(it.item.title.startsWith("Jujutsu Kaisen"), it.item.title)
        assertTrue(it.seasons[0].episodes[0].thumbnailUrl != null)
    }

    @Test fun jujutsuKaisen2SubAndIta() = run(details("Jujutsu Kaisen 2", MediaType.ANIME, 2023, 23).let { d ->
        d.copy(seasons = listOf(d.seasons[0].copy(label = "SUB"), d.seasons[0].copy(label = "ITA")))
    }) {
        assertTrue(it.item.title.contains("2"), it.item.title)
        assertEquals(listOf("SUB", "ITA"), it.seasons.map { s -> s.label })
        assertTrue(it.seasons.all { s -> s.episodes[0].title != "Ryomen Sukuna" }, "season 2, not season 1")
        assertTrue(it.seasons[1].episodes[0].thumbnailUrl != null)
    }

    @Test fun onePiece() = run(details("One Piece (ITA)", MediaType.ANIME, 1999, 1100)) {
        assertEquals("One Piece", it.item.title)
        assertTrue(it.seasons[0].episodes[1050].thumbnailUrl != null, "episode 1051 found across seasons")
    }

    @Test fun attackOnTitanFinal() = run(details("Shingeki no Kyojin: The Final Season", MediaType.ANIME, 2020, 16)) {
        assertTrue(it.seasons[0].episodes[0].thumbnailUrl != null)
    }

    @Test fun kaijuNo8() = run(details("Kaiju No. 8", MediaType.ANIME, 2024, 12)) {
        assertTrue(it.item.title.contains("8"), it.item.title)
    }

    @Test fun spyFamily2() = run(details("Spy x Family Season 2", MediaType.ANIME, 2023, 12)) {
        assertTrue(it.seasons[0].episodes[0].thumbnailUrl != null)
    }

    @Test fun oppenheimer() = run(details("Oppenheimer", MediaType.MOVIE, 2023, 0, seasons = 0)) {
        assertEquals("Oppenheimer", it.item.title)
    }

    @Test fun breakingBad() = run(details("Breaking Bad", MediaType.TV_SHOW, 2008, 7, seasons = 5)) {
        assertTrue(it.seasons[4].episodes[0].thumbnailUrl != null)
    }

    @Test fun frierenWithAniListId() = run(details("Sousou no Frieren", MediaType.ANIME, 2023, 28, ids = ExternalIds(aniList = 154587))) {
        assertTrue(it.seasons[0].episodes[0].thumbnailUrl != null)
    }
}

private class LiveMatchDao : TmdbMatchDao {
    val rows = MutableStateFlow<Map<Pair<String, String>, TmdbMatchEntity>>(emptyMap())
    override suspend fun get(providerId: String, itemId: String) = rows.value[providerId to itemId]
    override fun observe(providerId: String, itemId: String): Flow<TmdbMatchEntity?> = rows.map { it[providerId to itemId] }
    override suspend fun manual() = rows.value.values.filter { it.manual }
    override suspend fun upsert(entity: TmdbMatchEntity) { rows.value = rows.value + ((entity.providerId to entity.itemId) to entity) }
    override suspend fun delete(providerId: String, itemId: String) { rows.value = rows.value - (providerId to itemId) }
}
