package com.rix.mugenx.feature.search

import com.rix.mugenx.core.data.SearchableProvider
import com.rix.mugenx.core.data.ProviderSearchResult
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.model.MediaType
import com.rix.mugenx.core.model.PagedResult
import com.rix.mugenx.core.model.PersonRole
import com.rix.mugenx.core.model.Person
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.Test

/**
 * Unit tests for the pure search logic.
 */

class SearchLogicTest {

    private fun item(provider: String, id: String, title: String = id, type: MediaType = MediaType.MOVIE) =
        MediaItem(id = id, sourceProviderId = provider, type = type, title = title, posterUrl = null, backdropUrl = null, year = null)

    private fun loaded(provider: String, vararg pages: List<MediaItem>, hasMore: Boolean = false) =
        ProviderResults(provider, provider, ProviderStatus.Loaded, pages.toList(), hasMore)

    private fun submitted(origin: SubmitOrigin = SubmitOrigin.FIELD, serial: Long = 1) =
        SearchUiState(lastSerial = serial - 1).launching("abc", origin, expected = emptyList(), fetching = false)

    @Test
    fun `stage follows the field and the submitted search`() {
        assertEquals(SearchStage.LANDING, SearchUiState().stage)
        assertEquals(SearchStage.TYPING, SearchUiState().typing("ab").stage)
        assertEquals(SearchStage.RESULTS, submitted().stage)
        assertEquals(SearchStage.TYPING, submitted().typing("abcd").stage)
    }

    @Test
    fun `every new search gets a higher serial`() {
        val first = SearchUiState().launching("a", SubmitOrigin.FIELD, emptyList(), fetching = true)
        val second = first.typing("b").launching("b", SubmitOrigin.FIELD, emptyList(), fetching = true)
        assertTrue(second.run!!.serial > first.run!!.serial)
    }

    @Test
    fun `round robin alternates lists of different length`() {
        assertEquals(listOf(1, 10, 2, 20, 3), roundRobin(listOf(listOf(1, 2, 3), listOf(10, 20))))
        assertEquals(emptyList<Int>(), roundRobin(emptyList<List<Int>>()))
    }

    @Test
    fun `interleave keeps earlier pages in place when a page is appended`() {
        val a1 = listOf(item("a", "1"), item("a", "2"))
        val b1 = listOf(item("b", "1"))
        val before = interleavePages(listOf(loaded("a", a1), loaded("b", b1)))
        val after = interleavePages(listOf(loaded("a", a1, listOf(item("a", "3"))), loaded("b", b1)))
        assertEquals(before, after.take(before.size))
        assertEquals("a/3", after.last().key)
    }

    @Test
    fun `top result prefers exact then prefix then contains`() {
        val items = listOf(item("a", "1", "The Matrix Reloaded"), item("a", "2", "Matrix"), item("a", "3", "Matrix 4"))
        assertEquals("2", pickTopResult(" matrix ", items)?.id)
        assertEquals("3", pickTopResult("matrix 4", items)?.id)
        assertEquals("1", pickTopResult("reloaded", items)?.id)
        assertEquals("1", pickTopResult("zzz", items)?.id)
        assertNull(pickTopResult("x", emptyList()))
    }

    @Test
    fun `suggestion texts merge history and titles without duplicates`() {
        val texts = buildSuggestionTexts("ma", listOf("Matrix", "batman"), listOf(item("a", "1", "matrix"), item("a", "2", "Madagascar")))
        assertEquals(listOf("Matrix", "Madagascar"), texts)
        assertEquals(listOf("zz"), buildSuggestionTexts("zz", emptyList(), emptyList()))
    }

    @Test
    fun `appending a page drops duplicates and stops when nothing is new`() {
        val start = loaded("a", listOf(item("a", "1")), hasMore = true)
        val same = start.withPage(PagedResult(listOf(item("a", "1")), page = 2, hasMore = true))
        assertEquals(1, same.items.size)
        assertFalse(same.hasMore)
        val more = start.withPage(PagedResult(listOf(item("a", "2")), page = 2, hasMore = true))
        assertEquals(listOf("1", "2"), more.items.map { it.id })
        assertTrue(more.hasMore)
    }

    @Test
    fun `first page result updates the provider or appends a new one`() {
        val list = listOf(ProviderResults("a", "A"))
        val ok = list.withFirstPage(ProviderSearchResult("a", "A", Result.success(PagedResult(listOf(item("a", "1")), 1, true))))
        assertEquals(ProviderStatus.Loaded, ok.single().status)
        val failed = ok.withFirstPage(ProviderSearchResult("b", "B", Result.failure(RuntimeException("boom"))))
        assertEquals(2, failed.size)
        assertTrue(failed[1].status is ProviderStatus.Failed)
    }

    @Test
    fun `late responses of an old search are not current`() {
        val state = submitted(serial = 3)
        assertTrue(state.owns(3))
        assertFalse(state.owns(2))
        assertFalse(state.typing("abcd").owns(3))
        assertFalse(state.stepBack()!!.owns(3))
    }

    @Test
    fun `provider selection never becomes empty and collapses to all`() {
        val all = listOf("a", "b")
        assertEquals(setOf("b"), toggleProviderSelection(emptySet(), "a", all))
        assertEquals(setOf("b"), toggleProviderSelection(setOf("b"), "b", all))
        assertEquals(emptySet<String>(), toggleProviderSelection(setOf("b"), "a", all))
    }

    @Test
    fun `back goes to the previous stage`() {
        assertEquals(SearchStage.TYPING, submitted(SubmitOrigin.FIELD).stepBack()?.stage)
        assertEquals(SearchStage.LANDING, submitted(SubmitOrigin.HISTORY).stepBack()?.stage)
        assertNull(submitted(SubmitOrigin.EXTERNAL).stepBack())
        assertEquals(SearchStage.LANDING, SearchUiState(query = "abc").stepBack()?.stage)
        assertNull(SearchUiState().stepBack())
    }

    @Test
    fun `back closes see all first, also for a search opened by another screen`() {
        val previous = submitted(SubmitOrigin.EXTERNAL).copy(seeAllProviderId = "p").stepBack()
        assertNull(previous?.seeAllProviderId)
        assertEquals(SearchStage.RESULTS, previous?.stage)
    }

    @Test
    fun `type filter hides other types and keeps the selected chip`() {
        val state = SearchUiState(
            query = "x",
            run = RunningSearch("x", SubmitOrigin.FIELD, serial = 1, fetching = false),
            providers = listOf(loaded("a", listOf(item("a", "1", type = MediaType.MOVIE), item("a", "2", type = MediaType.ANIME)))),
            filters = SearchFilters(type = MediaType.TV_SHOW),
        )
        assertTrue(state.gridItems.isEmpty())
        assertTrue(state.showEmpty)
        assertEquals(listOf(MediaType.MOVIE, MediaType.TV_SHOW, MediaType.ANIME), state.availableTypes)
    }

    private val director = Person("Ada Rossi", role = PersonRole.DIRECTING)

    @Test
    fun `people come after the results only when a title has the searched name`() {
        val found = submitted().withPeople(listOf(director))
        assertTrue(found.peopleFirst)
        val named = submitted().copy(providers = listOf(loaded("a", listOf(item("a", "1", "Abc")))))
        assertFalse(named.withPeople(listOf(director)).peopleFirst)
        assertFalse(submitted().withPeople(emptyList()).peopleFirst)
    }

    @Test
    fun `the results wait for the people of the search`() {
        val ready = submitted().copy(providers = listOf(loaded("a", listOf(item("a", "1", "Abc")))), peopleLoading = true)
        assertTrue(ready.untilPeople().hasAnyItem)
        val waiting = ready.copy(peopleAwaited = true).untilPeople()
        assertTrue(waiting.showSkeleton)
        assertEquals(listOf("a"), waiting.providers.map { it.providerId })
        assertTrue(ready.copy(peopleAwaited = true).withPeople(emptyList()).untilPeople().hasAnyItem)
    }

    @Test
    fun `an empty search waits for people and shows them instead of the message`() {
        val empty = submitted().copy(providers = listOf(loaded("a", emptyList())))
        assertTrue(empty.showEmpty)
        assertFalse(empty.copy(peopleLoading = true).showEmpty)
        assertFalse(empty.copy(people = listOf(director)).showEmpty)
        assertTrue(empty.copy(people = listOf(director)).typing("x").people.isEmpty())
    }

    @Test
    fun resultsOfASourceThatIsGoneAreRemoved() {
        val both = listOf(SearchableProvider("a", "A"), SearchableProvider("b", "B"))
        val state = SearchUiState(providers = listOf(ProviderResults("a", "A"), ProviderResults("b", "B")), seeAllProviderId = "b")
            .withSources(both)
        assertEquals(2, state.providers.size)

        val left = state.withSources(both.take(1))
        assertEquals(listOf("a"), left.providers.map { it.providerId })
        assertEquals(null, left.seeAllProviderId)
    }
}
