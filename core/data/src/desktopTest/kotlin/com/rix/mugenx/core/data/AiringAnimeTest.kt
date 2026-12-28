package com.rix.mugenx.core.data

import com.rix.mugenx.core.data.anilist.AniListApi
import com.rix.mugenx.core.data.anilist.AniListScheduled
import com.rix.mugenx.core.data.reviews.MemoryStore
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.model.MediaType
import com.rix.mugenx.core.model.SearchQuery
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Which title of a source is an anime that airs, and how often the source is searched for it. */
class AiringAnimeTest {
    private fun anime(vararg titles: String, id: Int = 1, year: Int? = 2026, synonyms: List<String> = emptyList(), popularity: Int = 1) =
        AniListScheduled(id, titles.toList(), synonyms, year, popularity, 1_000, 5)

    private fun item(title: String, year: Int? = null) = MediaItem(title, "s", MediaType.ANIME, title, null, null, year)

    private fun best(anime: AniListScheduled, vararg titles: String) = AiringAnimeMatching.best(anime, titles.map { item(it) })?.title

    @Test
    fun theSeasonIsTheSameHoweverItIsWritten() {
        val second = anime("The Example Season 2", "Rei 2nd Season", synonyms = listOf("The Example"))
        assertEquals("The Example 2", best(second, "The Example", "The Example 2", "The Example 3"))
        assertNull(best(second, "The Example"))
        assertNull(best(anime("The Example"), "The Example 2"))
        assertNull(best(anime("The Example Season 2 Part 2"), "The Example 2"))
    }

    @Test
    fun aRemakeIsNotTheOldSeries() {
        val remake = anime("Example Knight")
        assertEquals("Example Knight (2026)", best(remake, "Example Knight", "Example Knight (2026)"))
        assertNull(best(remake, "Example Knight (1994)"))
        assertNull(AiringAnimeMatching.best(remake, listOf(item("Example Knight", 1994))))
    }

    @Test
    fun aSearchIsDoneOnceUnlessItFails() = runBlocking {
        val repository = AiringAnimeRepository(AniListApi(HttpClient(OkHttp), Json))
        val searched = mutableListOf<String>()
        var broken = true
        val week = listOf(anime("Known", id = 1), anime("Found", id = 2, popularity = 9), anime("Absent", id = 3), anime("Broken", id = 4))
        suspend fun look() = repository.inSource("s", week, listOf(item("Known"))) { query: SearchQuery ->
            synchronized(searched) { searched += query.text }
            if (query.text == "Broken" && broken) error("no answer")
            if (query.text == "Absent") emptyList() else listOf(item("Other"), item(query.text))
        }.toList().last().map { it.second.title }

        assertEquals(listOf("Known", "Found"), look())
        assertEquals(setOf("Found", "Absent", "Broken"), searched.toSet())
        searched.clear()
        broken = false
        assertEquals(setOf("Known", "Found", "Broken"), look().toSet())
        assertEquals(listOf("Broken"), searched)
    }

    @Test
    fun whatWasFoundIsKeptOnDiskAndLooksAgainForTheRestAfterADay() = runBlocking {
        val store = MemoryStore()
        val searched = mutableListOf<String>()
        var time = 1_000L
        val week = listOf(anime("Found", id = 2), anime("Absent", id = 3))
        suspend fun look() = AiringAnimeRepository(AniListApi(HttpClient(OkHttp), Json), store) { time }.inSource("s", week, emptyList()) { query ->
            synchronized(searched) { searched += query.text }
            if (query.text == "Found") listOf(item("Found")) else emptyList()
        }.toList().last().map { it.second.title }

        assertEquals(listOf("Found"), look())
        searched.clear()
        assertEquals(listOf("Found"), look())
        assertEquals(emptyList(), searched)
        time += 25 * 3_600_000L
        assertEquals(listOf("Found"), look())
        assertEquals(listOf("Absent"), searched)
    }
}
