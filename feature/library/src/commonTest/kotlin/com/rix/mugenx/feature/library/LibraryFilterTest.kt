package com.rix.mugenx.feature.library

import com.rix.mugenx.core.data.LibraryEntry
import com.rix.mugenx.core.data.LibraryStatus
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.model.MediaType
import com.rix.mugenx.core.network.LibrarySortOption
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.Test
import kotlin.random.Random

/**
 * Tests of the local library sorting, status and text filtering, and random pick.
 */

class LibraryFilterTest {

    private fun entry(title: String, status: LibraryStatus, addedAt: Long) = LibraryEntry(
        item = MediaItem(
            id = title,
            sourceProviderId = "test",
            type = MediaType.ANIME,
            title = title,
            posterUrl = null,
            backdropUrl = null,
            year = null,
        ),
        status = status,
        addedAtEpochMillis = addedAt,
    )

    private val entries = listOf(
        entry("one piece", LibraryStatus.COMPLETED, addedAt = 10),
        entry("Bleach", LibraryStatus.WATCHING, addedAt = 30),
        entry("Ãttack on Titan", LibraryStatus.DROPPED, addedAt = 20),
        entry("Naruto", LibraryStatus.PLAN_TO_WATCH, addedAt = 40),
        entry("Akira", LibraryStatus.WATCHING, addedAt = 5),
    )

    private fun List<LibraryEntry>.titles() = map { it.item.title }

    @Test
    fun recentlyAddedPutsNewestFirst() {
        val sorted = entries.filterAndSort(LibrarySortOption.RECENTLY_ADDED)
        assertEquals(listOf("Naruto", "Bleach", "Ãttack on Titan", "one piece", "Akira"), sorted.titles())
    }

    @Test
    fun titleSortIsCaseAndAccentInsensitive() {
        val sorted = entries.filterAndSort(LibrarySortOption.TITLE)
        assertEquals(listOf("Akira", "Ãttack on Titan", "Bleach", "Naruto", "one piece"), sorted.titles())
    }

    @Test
    fun statusSortFollowsWatchingFirstThenTitle() {
        val sorted = entries.filterAndSort(LibrarySortOption.STATUS)
        assertEquals(listOf("Akira", "Bleach", "Naruto", "one piece", "Ãttack on Titan"), sorted.titles())
    }

    @Test
    fun queryMatchesEveryWordIgnoringCaseAndAccents() {
        assertEquals(listOf("Ãttack on Titan"), entries.filterAndSort(LibrarySortOption.TITLE, query = "titan ATTACK").titles())
        assertEquals(listOf("one piece"), entries.filterAndSort(LibrarySortOption.TITLE, query = "  PIECE ").titles())
        assertTrue(entries.filterAndSort(LibrarySortOption.TITLE, query = "dragon").isEmpty())
    }

    @Test
    fun blankQueryKeepsEverything() {
        assertEquals(entries.size, entries.filterAndSort(LibrarySortOption.TITLE, query = "   ").size)
    }

    @Test
    fun statusFilterCombinesWithQuery() {
        assertEquals(listOf("Akira", "Bleach"), entries.filterAndSort(LibrarySortOption.TITLE, status = LibraryStatus.WATCHING).titles())
        assertEquals(listOf("Bleach"), entries.filterAndSort(LibrarySortOption.TITLE, query = "ble", status = LibraryStatus.WATCHING).titles())
        assertTrue(entries.filterAndSort(LibrarySortOption.TITLE, query = "naruto", status = LibraryStatus.WATCHING).isEmpty())
    }

    @Test
    fun randomEntryPicksFromTheListOrNothing() {
        assertNull(emptyList<LibraryEntry>().randomEntry())
        val picked = entries.randomEntry(Random(42))
        assertTrue(picked in entries)
        val all = (0 until 200).mapNotNull { entries.randomEntry(Random(it)) }.toSet()
        assertEquals(entries.toSet(), all)
    }

    private val shownTitles = mapOf("Ao no Hako" to "Blue Box", "Naruto" to "Naruto", "Bleach" to "Bleach")
    private val shown: (LibraryEntry) -> String = { shownTitles[it.item.title] ?: it.item.title }
    private val renamed = listOf(
        entry("Ao no Hako", LibraryStatus.WATCHING, addedAt = 1),
        entry("Naruto", LibraryStatus.WATCHING, addedAt = 2),
        entry("Bleach", LibraryStatus.WATCHING, addedAt = 3),
    )

    @Test
    fun searchMatchesTheShownTitle() {
        val result = renamed.filterAndSort(LibrarySortOption.TITLE, query = "blue", title = shown)
        assertEquals(listOf("Ao no Hako"), result.map { it.item.title })
    }

    @Test
    fun searchStillMatchesTheProviderTitle() {
        val result = renamed.filterAndSort(LibrarySortOption.TITLE, query = "hako", title = shown)
        assertEquals(listOf("Ao no Hako"), result.map { it.item.title })
    }

    @Test
    fun titleOrderFollowsTheShownTitle() {
        val result = renamed.filterAndSort(LibrarySortOption.TITLE, title = shown)
        assertEquals(listOf("Bleach", "Blue Box", "Naruto"), result.map(shown))
    }
}
