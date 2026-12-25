package com.rix.mugenx.core.data.people

import com.rix.mugenx.core.data.ProviderSearchResult
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.model.MediaType
import com.rix.mugenx.core.model.PagedResult
import com.rix.mugenx.core.model.PersonCredit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTimedValue

/** Every source is asked for a title until it has it, and a slow one does not hold the others. */
class SourceTitleFinderTest {
    private val credit = PersonCredit(
        listOf("La città incantata", "Spirited Away"), 2001, MediaType.ANIME, true, true, null, null, emptySet(),
    )
    private val asked = mutableListOf<Pair<String, Set<String>>>()

    private fun search(catalogs: Map<String, List<String>?>) = runBlocking {
        findTitle(
            credit = credit,
            sources = { catalogs.keys },
            withMoreNames = { it },
            ask = { title, sources ->
                asked += title to sources
                sources.map { source ->
                    val titles = catalogs[source]
                    val items = titles.orEmpty().filter { it.contains(title) }
                        .map { MediaItem(it, source, MediaType.ANIME, it, null, null, null) }
                    val result = if (titles == null) Result.failure(IllegalStateException()) else Result.success(PagedResult(items, 1, false))
                    ProviderSearchResult(source, source, result)
                }.asFlow()
            },
        ).toList()
    }

    @Test
    fun everySourceIsFoundUnderItsOwnName() {
        val steps = search(mapOf("it" to listOf("La città incantata"), "en" to listOf("Spirited Away"), "down" to null))
        assertTrue(steps.first().searching)
        val last = steps.last()
        assertEquals(setOf("it", "en"), last.matches.map { it.item.sourceProviderId }.toSet())
        assertEquals(1, last.failedSources)
        assertNull(last.onlyMatch)
        assertEquals(1, asked.count { "it" in it.second })
        assertEquals(2, asked.count { "en" in it.second })
    }

    @Test
    fun aSingleMatchOpensOnlyWhenTheSearchIsOver() {
        val steps = search(mapOf("en" to listOf("Spirited Away"), "other" to listOf("Something else")))
        assertTrue(steps.dropLast(1).all { it.onlyMatch == null })
        assertEquals("Spirited Away", steps.last().onlyMatch?.title)
    }

    @Test
    fun aSlowSourceDoesNotHoldTheOneThatHasTheTitle() = runBlocking {
        val (last, time) = measureTimedValue {
            findTitle(credit, { setOf("fast", "stuck") }, { it }) { title, sources ->
                flow {
                    if ("stuck" in sources) withContext(Dispatchers.IO) { Thread.sleep(8_000) }
                    val item = MediaItem("1", "fast", MediaType.ANIME, title, null, null, null)
                    emit(ProviderSearchResult("fast", "Fast", Result.success(PagedResult(listOf(item), 1, false))))
                }
            }.last()
        }
        assertEquals("La città incantata", last.onlyMatch?.title)
        assertEquals(1, last.failedSources)
        assertTrue(time < 6.seconds, "$time")
    }

    @Test
    fun withoutSourcesNothingIsAsked() {
        assertTrue(search(emptyMap()).last().noSources)
        assertTrue(asked.isEmpty())
    }
}
