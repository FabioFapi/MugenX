package com.rix.mugenx.feature.library

import com.rix.mugenx.core.data.LibraryEntry
import com.rix.mugenx.core.data.LibraryStatus
import com.rix.mugenx.core.network.LibrarySortOption
import com.rix.mugenx.core.common.normalizeForSearch as platformNormalize
import kotlin.random.Random

/**
 * Pure sorting and filtering of the local library, kept free of Android so it can be unit
 * tested. The status filter and the search text (case and accent insensitive, every word must
 * appear in the title) are applied first, then the chosen order: most recently added first,
 * title A–Z, or by status (watching, plan to watch, on hold, completed, dropped) with the title
 * as tie-breaker. The search text and the A–Z order use the title the cards show ([title], the
 * TMDB name when known); the search also matches the provider's own title. Also picks a random
 * entry for the "random title" action.
 */

private val StatusOrder = listOf(
    LibraryStatus.WATCHING,
    LibraryStatus.PLAN_TO_WATCH,
    LibraryStatus.ON_HOLD,
    LibraryStatus.COMPLETED,
    LibraryStatus.DROPPED,
)

internal fun normalizeForSearch(text: String): String = platformNormalize(text).trim()

private fun titleComparator(title: (LibraryEntry) -> String): Comparator<LibraryEntry> =
    compareBy<LibraryEntry> { normalizeForSearch(title(it)) }.thenBy { title(it) }

internal fun List<LibraryEntry>.filterAndSort(
    sort: LibrarySortOption,
    query: String = "",
    status: LibraryStatus? = null,
    title: (LibraryEntry) -> String = { it.item.title },
): List<LibraryEntry> {
    val words = normalizeForSearch(query).split(' ').filter { it.isNotEmpty() }
    val filtered = filter { entry ->
        (status == null || entry.status == status) &&
            (words.isEmpty() || entry.matches(words, title))
    }
    val byTitle = titleComparator(title)
    return when (sort) {
        LibrarySortOption.RECENTLY_ADDED -> filtered.sortedByDescending { it.addedAtEpochMillis }
        LibrarySortOption.TITLE -> filtered.sortedWith(byTitle)
        LibrarySortOption.STATUS -> filtered.sortedWith(
            compareBy<LibraryEntry> { StatusOrder.indexOf(it.status) }.then(byTitle),
        )
    }
}

private fun LibraryEntry.matches(words: List<String>, title: (LibraryEntry) -> String): Boolean =
    listOf(title(this), item.title).distinct().any { candidate ->
        normalizeForSearch(candidate).let { text -> words.all { it in text } }
    }

internal fun List<LibraryEntry>.randomEntry(random: Random = Random.Default): LibraryEntry? =
    if (isEmpty()) null else this[random.nextInt(size)]
