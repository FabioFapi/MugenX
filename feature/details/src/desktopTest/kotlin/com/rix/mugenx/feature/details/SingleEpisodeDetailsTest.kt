package com.rix.mugenx.feature.details

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.rix.mugenx.core.ui.state.LoadState
import com.rix.mugenx.core.model.Episode
import com.rix.mugenx.core.model.MediaDetails
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.model.MediaType
import com.rix.mugenx.core.model.Season
import com.rix.mugenx.core.ui.device.LocalIsDesktop
import com.rix.mugenx.core.ui.theme.MugenXTheme
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * A title with one episode shows no episode list on phones, tablets and desktops: only its
 * versions, when it has more than one. A title with more episodes keeps its list.
 */
@OptIn(ExperimentalTestApi::class)
class SingleEpisodeDetailsTest {
    private val item = MediaItem("film", "test", MediaType.ANIME, "Battaglia all'ultimo rifiuto", null, null, 2024)
    private var selected by mutableIntStateOf(0)
    private val played = mutableListOf<String>()

    private fun version(label: String, episodes: Int) = Season(
        number = 1,
        label = label,
        episodes = (1..episodes).map { n ->
            Episode(item.copy(id = "$label$n", type = MediaType.EPISODE), seasonNumber = 1, episodeNumber = n, title = "Puntata $label $n")
        },
    )

    private fun run(size: DpSize, desktop: Boolean, seasons: List<Season>, block: ComposeUiTest.() -> Unit) =
        runDesktopComposeUiTest(width = size.width.value.toInt(), height = size.height.value.toInt()) {
            setContent {
                CompositionLocalProvider(LocalIsDesktop provides desktop) {
                    MugenXTheme {
                        Box(Modifier.size(size)) {
                            DetailsScreenContent(
                                item = item,
                                uiState = LoadState.Success(MediaDetails(item, "Trama", listOf("Sport"), emptyList(), seasons)),
                                aniListState = TrackerPanelState.Hidden,
                                characters = LoadState.Success(emptyList()),
                                libraryStatus = null,
                                playbackMessage = null,
                                downloads = emptyMap(),
                                selectedSeason = selected,
                                onSelectSeason = { selected = it },
                                onBack = {},
                                onShare = {},
                                onSetLibraryStatus = {},
                                onRemoveFromLibrary = {},
                                onPlay = { target, _ -> played += target?.id.orEmpty() },
                                onDownload = {},
                                onDownloadEpisode = {},
                                onDownloadSeason = {},
                                onRetry = {},
                                onSaveAniList = { _, _, _ -> },
                                onRemoveFromAniList = {},
                            )
                        }
                    }
                }
            }
            waitForIdle()
            block()
        }

    private val phone = DpSize(412.dp, 1400.dp)
    private val tablet = DpSize(1280.dp, 1400.dp)

    @Test
    fun aFilmShowsNoEpisodesOnAnyScreen() = listOf(phone to false, tablet to false, tablet to true).forEach { (size, desktop) ->
        run(size, desktop, listOf(version("SUB", 1))) {
            onNodeWithText("Puntata SUB 1").assertDoesNotExist()
            onNodeWithText("SUB").assertDoesNotExist()
        }
    }

    @Test
    fun aFilmInTwoVersionsShowsOnlyTheirChoice() = listOf(phone to false, tablet to false, tablet to true).forEach { (size, desktop) ->
        selected = 0
        run(size, desktop, listOf(version("SUB", 1), version("ITA", 1))) {
            onNodeWithText("Puntata SUB 1").assertDoesNotExist()
            onNode(hasText("ITA") and hasClickAction()).performClick()
            waitForIdle()
            assertEquals(1, selected)
            onNodeWithText("Puntata ITA 1").assertDoesNotExist()
        }
    }

    @Test
    fun playStartsTheChosenVersion() = run(phone, false, listOf(version("SUB", 1), version("ITA", 1))) {
        onNode(hasText("ITA") and hasClickAction()).performClick()
        waitForIdle()
        onNode((hasText("Play") or hasText("Riproduci") or hasText("Guarda")) and hasClickAction()).performClick()
        assertEquals(listOf("ITA1"), played)
    }

    @Test
    fun aSeriesKeepsItsList() = listOf(phone to false, tablet to false, tablet to true).forEach { (size, desktop) ->
        run(size, desktop, listOf(version("SUB", 2))) {
            onNodeWithText("Puntata SUB 1").assertExists()
        }
    }
}
