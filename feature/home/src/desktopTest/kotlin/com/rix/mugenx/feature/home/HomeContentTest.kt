package com.rix.mugenx.feature.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.unit.dp
import com.rix.mugenx.core.data.OwnRow
import com.rix.mugenx.core.data.TitleUpdate
import com.rix.mugenx.core.model.HomeSection
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.model.MediaType
import com.rix.mugenx.core.model.ScheduledRelease
import com.rix.mugenx.core.ui.device.LocalIsDesktop
import com.rix.mugenx.core.ui.device.LocalIsTv
import com.rix.mugenx.core.ui.theme.MugenXTheme
import com.rix.mugenx.feature.home.components.ShelfShape
import com.rix.mugenx.feature.home.components.shelfShapes
import com.rix.mugenx.core.resources.Res
import com.rix.mugenx.core.resources.allStringResources
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import org.jetbrains.compose.resources.getString

/**
 * Home rows: their shapes, the order of the user's own ones and the request for the following
 * sections. The clock is moved by hand: the skeleton under the last row never stops moving. With HOME_SHOTS set to a folder, the pages are also saved there as pictures.
 */
@OptIn(ExperimentalTestApi::class)
class HomeContentTest {
    private fun items(prefix: String, count: Int) = (1..count).map { MediaItem("$prefix$it", "s", MediaType.ANIME, "$prefix $it", null, null, 2026) }

    private fun section(name: String, count: Int = 20, ranked: Boolean = false) =
        HomeSection(name, name, items(name, count), "s", hasMore = true, ranked = ranked)

    private val sections = listOf(section("Popular", ranked = true)) + listOf("Latest", "Action", "Comedy", "Drama").map { section(it) }

    private val rows = listOf(HomeRow.Own(OwnRow.NEW_EPISODES), HomeRow.Section(sections.first()), HomeRow.Own(OwnRow.AIRING_TODAY), HomeRow.Own(OwnRow.PLAN_TO_WATCH)) +
        sections.drop(1).map { HomeRow.Section(it) }

    private var data by mutableStateOf(HomeData(featured = null, rows = emptyList()))
    private var asked = 0

    private fun show(tv: Boolean, width: Int, height: Int, block: ComposeUiTest.() -> Unit) = runDesktopComposeUiTest(width, height) {
        mainClock.autoAdvance = false
        Res.allStringResources.filterKeys { key -> TEXTS.any { key.startsWith(it) } }.values.forEach { getString(it) }
        setContent {
            CompositionLocalProvider(LocalIsTv provides tv, LocalIsDesktop provides !tv) {
                MugenXTheme {
                    Surface {
                        Box(Modifier.size(width.dp, height.dp)) {
                            HomeContent(
                                data = data,
                                featuredSaved = false,
                                continueWatching = emptyList(),
                                newEpisodes = items("Followed", 2).map { TitleUpdate(it, 2, "Episode 8", 0L) },
                                airingToday = listOf(ScheduledRelease(items("Airing", 1).single(), 0L, episodeNumber = 5)),
                                planToWatch = items("Planned", 3),
                                onPlay = {},
                                onResume = {},
                                onOpenDetails = {},
                                onRemoveFromContinueWatching = {},
                                onToggleFeaturedSaved = {},
                                onOpenSection = {},
                                onLoadMoreSections = { asked++ },
                                onCustomize = {},
                            )
                        }
                    }
                }
            }
        }
        settle()
        block()
    }

    private fun ComposeUiTest.settle() = repeat(5) {
        mainClock.advanceTimeBy(100)
        waitForIdle()
    }

    private fun ComposeUiTest.save(name: String) {
        val folder = System.getenv("HOME_SHOTS")?.takeIf { it.isNotBlank() } ?: return
        ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", File(folder, "$name.png"))
    }

    @Test
    fun chartsAndShortSectionsAreCarouselsAndOneRowInThreeIsLarge() {
        val short = section("Short", count = 5)
        assertEquals(
            listOf(ShelfShape.CAROUSEL, ShelfShape.POSTERS, ShelfShape.POSTERS, ShelfShape.LARGE_POSTERS, ShelfShape.POSTERS, ShelfShape.CAROUSEL),
            shelfShapes(sections + short, isTv = false),
        )
        assertEquals(ShelfShape.POSTERS, shelfShapes(sections, isTv = true).first())
    }

    @Test
    fun theRowsKeepTheirOrder() {
        data = HomeData(featured = null, rows = rows)
        show(tv = false, width = 1200, height = 2400) {
            val tops = listOf("Followed 1", "Popular", "Airing 1", "Planned 1", "Latest").map { onNodeWithText(it).fetchSemanticsNode().boundsInRoot.top }
            assertEquals(tops.sorted(), tops)
            save("desktop")
        }
    }

    @Test
    fun theFollowingSectionsAreAskedForOnlyNearTheEnd() {
        data = HomeData(featured = null, rows = rows, sectionsAsked = 5, hasMoreSections = true)
        show(tv = true, width = 960, height = 540) {
            save("tv")
            assertEquals(0, asked)
            onAllNodes(hasScrollToIndexAction()).onFirst().performScrollToIndex(7)
            settle()
            assertEquals(1, asked)
            save("tv-end")
            data = data.copy(sectionsAsked = 7)
            settle()
            assertEquals(2, asked, "a group with nothing in it must not stop the following ones")
            data = data.copy(sectionsAsked = 9, hasMoreSections = false)
            settle()
            assertEquals(2, asked)
        }
    }
}

private val TEXTS = listOf("home_", "common_", "updates_", "details_episode", "library_status_", "media_type", "type_")
