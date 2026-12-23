package com.rix.mugenx.feature.library

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import com.rix.mugenx.core.data.LibraryEntry
import com.rix.mugenx.core.data.LibraryStatus
import com.rix.mugenx.core.data.TitleUpdate
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.model.MediaType
import com.rix.mugenx.core.network.ContentLayoutOption
import com.rix.mugenx.core.network.LibrarySortOption
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.ui.theme.MugenXTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import org.jetbrains.compose.resources.getString

/** The phone library on a 390x780 dp screen: what scrolls away, what comes back, and the search. */
@OptIn(ExperimentalTestApi::class)
class LibraryTitlesTest {
    private val statuses = LibraryStatus.entries
    private val entries = (1..60).map { n ->
        LibraryEntry(MediaItem("$n", "example", MediaType.ANIME, "Example $n", null, null, 2020), statuses[n % statuses.size])
    }
    private val updates = entries.take(3).mapIndexed { i, entry -> TitleUpdate(entry.item, i + 1, null, 0L) }

    @Test
    fun `everything scrolls away and the bar comes back only going up`() = library(ContentLayoutOption.GRID) { texts ->
        onNodeWithText(texts.title).assertIsDisplayed()
        onNodeWithText(texts.newEpisodes).assertIsDisplayed()
        assertEquals(0, bars(texts))

        repeat(3) { grid().performTouchInput { swipeUp(durationMillis = 300) } }
        waitForIdle()
        onNodeWithText(texts.title).assertDoesNotExist()
        onNodeWithText(texts.newEpisodes).assertDoesNotExist()
        assertEquals(0, bars(texts))

        grid().performTouchInput { swipeDown(startY = top + 200, endY = top + 330, durationMillis = 300) }
        waitForIdle()
        assertEquals(1, bars(texts))
        onNodeWithText(texts.all).assertIsDisplayed()

        repeat(6) { grid().performTouchInput { swipeDown(durationMillis = 200) } }
        waitForIdle()
        onNodeWithText(texts.title).assertIsDisplayed()
        assertEquals(0, bars(texts))
    }

    @Test
    fun `the rows scroll with the header too and search narrows them`() = library(ContentLayoutOption.LIST) { texts ->
        onNodeWithContentDescription(texts.search).performClick()
        onNode(hasSetTextAction()).performTextInput("example 42")
        waitForIdle()
        onNodeWithText("Example 42").assertIsDisplayed()
        onNodeWithText("Example 41").assertDoesNotExist()
        onNodeWithText(texts.newEpisodes).assertDoesNotExist()
    }

    private class Texts(val title: String, val newEpisodes: String, val filters: String, val search: String, val all: String)

    private fun SkikoComposeUiTest.grid() = onAllNodes(hasScrollToIndexAction())[0]

    private fun SkikoComposeUiTest.bars(texts: Texts): Int =
        onAllNodes(androidx.compose.ui.test.hasText(texts.all) and androidx.compose.ui.test.hasContentDescription(texts.filters)).fetchSemanticsNodes().size

    private fun library(layout: ContentLayoutOption, block: suspend SkikoComposeUiTest.(Texts) -> Unit) =
        runDesktopComposeUiTest(width = 390, height = 780) {
            Res.allStringResources.filterKeys { it.startsWith("library_") || it.startsWith("common_") || it == "nav_library" }.values.forEach { getString(it) }
            val texts = Texts(
                getString(Res.string.nav_library),
                getString(Res.string.library_new_episodes),
                getString(Res.string.library_filters),
                getString(Res.string.library_search_hint),
                getString(Res.string.library_title_count, getString(Res.string.common_all), entries.size),
            )
            setContent {
                MugenXTheme {
                    Surface {
                        Box(Modifier.size(390.dp, 780.dp)) {
                            var query by remember { mutableStateOf("") }
                            var open by remember { mutableStateOf(false) }
                            val search = LibrarySearch(query, open, { query = it }, { open = it }, {})
                            LibraryTitles(
                                entries = entries.filterAndSort(LibrarySortOption.TITLE, query),
                                counts = entries.groupingBy { it.status }.eachCount(),
                                libraryEmpty = false,
                                updates = updates,
                                filters = LibraryFilters(layout = layout),
                                search = search,
                                header = { LibraryHeader(LibrarySection.SAVED, {}, updates.size, search = search) },
                                onStatus = {},
                                onFilters = {},
                                onOpen = {},
                            ) { entry, new ->
                                SavedCard(entry, emptyList(), emptySet(), {}, {}, {}, {}, { StatusLine(entry.status) }, new)
                            }
                        }
                    }
                }
            }
            waitForIdle()
            block(texts)
        }
}
