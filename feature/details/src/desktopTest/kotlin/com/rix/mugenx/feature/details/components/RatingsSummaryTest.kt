package com.rix.mugenx.feature.details.components

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Surface
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runDesktopComposeUiTest
import com.rix.mugenx.core.data.reviews.ReviewSource
import com.rix.mugenx.core.data.reviews.TitleRating
import com.rix.mugenx.core.data.reviews.TitleRatings
import com.rix.mugenx.core.data.reviews.TitleReview
import com.rix.mugenx.core.data.reviews.TitleReviews
import com.rix.mugenx.core.ui.theme.MugenXTheme
import com.rix.mugenx.feature.details.ReviewsState
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image

/**
 * The rating block shows one score; an anime known to both platforms can switch between them. With RATING_SHOTS set
 * to a folder, the phone and desktop blocks are also saved there as pictures.
 */
@OptIn(ExperimentalTestApi::class)
class RatingsSummaryTest {
    private val all = TitleRatings(
        listOf(
            TitleRating(ReviewSource.ANILIST, 8.4, 220_792, "page/anilist"),
            TitleRating(ReviewSource.MYANIMELIST, 8.7, 812_455, "page/mal"),
            TitleRating(ReviewSource.TMDB, 7.9, 1_204, "page/tmdb"),
        ),
    )
    private val reviews = TitleReviews(
        ReviewSource.ANILIST, 8.4, 220_792,
        listOf(TitleReview("1", "Autore", null, 9.0, "Bello", "Una recensione di prova.", null, null)), 1, "p", "r",
    )

    private fun show(name: String, ratings: TitleRatings, check: (List<String>, (String) -> Int, (String) -> Unit) -> Unit) =
        runDesktopComposeUiTest(width = 420, height = 560) {
            val opened = mutableListOf<String>()
            setContent {
                MugenXTheme {
                    Surface {
                        Column {
                            RatingsSummary(ReviewsState.Ready(ratings), onOpenUrl = { opened += it })
                            RatingsAndReviewsSection(ReviewsState.Ready(ratings, listOf(reviews)), onOpenUrl = {})
                        }
                    }
                }
            }
            waitForIdle()
            System.getenv("RATING_SHOTS")?.let { dir ->
                val picture = Image.makeFromBitmap(onRoot().captureToImage().asSkiaBitmap())
                File(dir, "$name.png").writeBytes(picture.encodeToData(EncodedImageFormat.PNG)!!.bytes)
            }
            check(opened, { onAllNodesWithText(it).fetchSemanticsNodes().size }, { onAllNodesWithText(it)[0].performClick() })
        }

    @Test
    fun oneScoreByDefault() = show("one", TitleRatings(all.ratings.take(1))) { opened, count, click ->
        assertEquals(2, count("8.4") + count("8,4"))
        assertEquals(0, count("MyAnimeList"))
        assertEquals(0, count("TMDB"))
        click(if (count("8.4") > 0) "8.4" else "8,4")
        assertEquals(listOf("page/anilist"), opened)
    }

    @Test
    fun anAnimeStartsFromTheChosenPlatformAndCanSwitch() {
        val anime = all.ratings.dropLast(1)
        val mean = anime.first().copy(score = 8.6, voteCount = 1_033_247, averagedWith = ReviewSource.MYANIMELIST)
        show("rate_options", TitleRatings(listOf(mean) + anime, selected = 2)) { _, count, click ->
            fun shown(score: String) = count(score) + count(score.replace('.', ','))
            assertEquals(listOf(2, 2, 4), listOf(shown("8.6"), shown("8.4"), shown("8.7")))
            click("AniList")
            assertEquals(listOf(2, 3, 3), listOf(shown("8.6"), shown("8.4"), shown("8.7")))
        }
    }
}
