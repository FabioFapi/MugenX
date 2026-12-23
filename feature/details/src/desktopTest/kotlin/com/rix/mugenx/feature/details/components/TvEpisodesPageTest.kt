package com.rix.mugenx.feature.details.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.rix.mugenx.core.model.Episode
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.model.MediaType
import com.rix.mugenx.core.model.Season
import com.rix.mugenx.core.ui.device.LocalIsTv
import com.rix.mugenx.core.ui.theme.MugenXTheme
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * The TV episodes page walked with the D-pad, on a 960x540 screen (a television's size in dp):
 * it opens on the episode to resume, Left from the episodes goes back to the season they belong
 * to (not to the one at the same height) and moving over a season shows its episodes.
 */
@OptIn(ExperimentalTestApi::class)
class TvEpisodesPageTest {
    private lateinit var focus: FocusManager
    private var selected by mutableIntStateOf(0)

    private val seasons = (1..3).map { season ->
        Season(
            number = season,
            label = "Stagione $season",
            episodes = (1..8).map { episode ->
                Episode(
                    item = MediaItem(
                        id = "s${season}e$episode",
                        sourceProviderId = "test",
                        type = MediaType.EPISODE,
                        title = "S$season E$episode",
                        posterUrl = null,
                        backdropUrl = null,
                        year = null,
                    ),
                    seasonNumber = season,
                    episodeNumber = episode,
                    title = "Puntata $season.$episode",
                )
            },
        )
    }

    private fun ComposeUiTest.move(direction: FocusDirection) {
        runOnIdle { focus.moveFocus(direction) }
        waitForIdle()
    }

    private fun runTv(selectedSeason: Int, resumeEpisodeId: String?, block: ComposeUiTest.() -> Unit) = runComposeUiTest {
        selected = selectedSeason
        setContent {
            CompositionLocalProvider(LocalIsTv provides true) {
                MugenXTheme {
                    focus = LocalFocusManager.current
                    Box(modifier = Modifier.size(960.dp, 540.dp)) {
                        TvEpisodesPage(
                            title = "Suits",
                            logoUrl = null,
                            seasons = seasons,
                            selected = selected,
                            onSelectSeason = { selected = it },
                            downloads = emptyMap(),
                            watchProgress = emptyMap(),
                            onPlayEpisode = { _, _ -> },
                            onDownloadEpisode = {},
                            onDownloadSeason = {},
                            onSetWatched = { _, _ -> },
                            onMarkPreviousWatched = { _, _ -> },
                            resumeEpisodeId = resumeEpisodeId,
                        )
                    }
                }
            }
        }
        waitForIdle()
        block()
    }

    @Test
    fun opensOnTheEpisodeToResume() = runTv(selectedSeason = 1, resumeEpisodeId = "s2e5") {
        onNodeWithText("Puntata 2.5").assertIsFocused()
    }

    @Test
    fun opensOnTheFirstEpisodeWithoutOneToResume() = runTv(selectedSeason = 0, resumeEpisodeId = null) {
        onNodeWithText("Puntata 1.1").assertIsFocused()
    }

    @Test
    fun leftFromTheEpisodesGoesToTheirSeason() = runTv(selectedSeason = 0, resumeEpisodeId = "s1e3") {
        move(FocusDirection.Down)
        move(FocusDirection.Down)
        move(FocusDirection.Left)
        onNodeWithText("Stagione 1").assertIsFocused()
        assertEquals(0, selected)
    }

    @Test
    fun movingOverASeasonShowsItsEpisodes() = runTv(selectedSeason = 0, resumeEpisodeId = null) {
        move(FocusDirection.Left)
        move(FocusDirection.Down)
        onNodeWithText("Stagione 2").assertIsFocused()
        assertEquals(1, selected)
        onNodeWithText("Puntata 2.1").assertExists()
        onNodeWithText("Puntata 1.1").assertDoesNotExist()
    }
}
