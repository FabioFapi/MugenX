package com.rix.mugenx.feature.search

import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.model.MediaType
import com.rix.mugenx.core.model.Person
import com.rix.mugenx.core.model.PersonRole
import com.rix.mugenx.core.network.SearchResultsViewOption
import com.rix.mugenx.core.resources.Res
import com.rix.mugenx.core.resources.allStringResources
import com.rix.mugenx.core.ui.device.LocalIsDesktop
import com.rix.mugenx.core.ui.theme.MugenXTheme
import com.rix.mugenx.core.ui.theme.ThemePreferences
import com.rix.mugenx.feature.search.components.SearchActions
import org.jetbrains.compose.resources.getString
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

/** People in every view of the search results. SEARCH_SCREENSHOTS is a folder where to save pictures. */
@OptIn(ExperimentalTestApi::class)
class PeopleInResultsTest {
    private val director = Person("Ada Rossi", tmdbId = 1, role = PersonRole.DIRECTING)
    private val items = (1..8).map { MediaItem("$it", "a", MediaType.MOVIE, "Rossi e altri $it", null, null, 2010) }

    private fun state(view: SearchResultsViewOption) = SearchUiState(
        query = "rossi",
        run = RunningSearch("rossi", SubmitOrigin.FIELD, serial = 1, fetching = false),
        providers = listOf(ProviderResults("a", "Alpha", ProviderStatus.Loaded, listOf(items))),
        filters = SearchFilters(view = view),
        peopleFirst = true,
        people = listOf(director, Person("Bruno Rossi", tmdbId = 2, role = PersonRole.ACTING)),
    )

    @Test
    fun peopleOpenFromEveryView() = SearchResultsViewOption.entries.forEach { view ->
        runComposeUiTest {
            Res.allStringResources.filterKeys { it.startsWith("person_") || it.startsWith("search_") || it.startsWith("common_") }
                .values.forEach { getString(it) }
            val people = mutableListOf<String>()
            setContent {
                MugenXTheme(ThemePreferences(useDarkTheme = true)) {
                    Surface(modifier = Modifier.requiredSize(400.dp, 760.dp)) {
                        SearchContent(
                            state = state(view),
                            actions = SearchActions.Preview.copy(onOpenPerson = { people += it.name }),
                            field = rememberTextFieldState("rossi"),
                        )
                    }
                }
            }
            waitForIdle()
            System.getenv("SEARCH_SCREENSHOTS")?.let { folder ->
                val image = Image.makeFromBitmap(onRoot().captureToImage().asSkiaBitmap())
                File(folder, "search-$view.png").writeBytes(image.encodeToData(EncodedImageFormat.PNG)!!.bytes)
            }
            onNodeWithText("Bruno Rossi").performClick()
            assertEquals(listOf("Bruno Rossi"), people)
        }
    }

    @Test
    fun peopleThatComeLateAreInViewAndAnswerTheMouse() = SearchResultsViewOption.entries.forEach { view ->
        runDesktopComposeUiTest(width = 1280, height = 800) {
            val opened = mutableListOf<String>()
            val found = state(view)
            var shown by mutableStateOf(found.copy(people = emptyList(), peopleFirst = false))
            setContent {
                CompositionLocalProvider(LocalIsDesktop provides true) {
                    MugenXTheme(ThemePreferences(useDarkTheme = true)) {
                        SearchContent(
                            state = shown,
                            actions = SearchActions.Preview.copy(onOpenPerson = { opened += it.name }),
                            field = rememberTextFieldState("rossi"),
                        )
                    }
                }
            }
            waitForIdle()
            shown = found
            waitForIdle()
            onNodeWithText("Bruno Rossi").assertIsDisplayed().performMouseInput { click() }
            assertEquals(listOf("Bruno Rossi"), opened)
        }
    }
}
