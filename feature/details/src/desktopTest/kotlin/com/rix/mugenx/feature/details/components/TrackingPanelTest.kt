package com.rix.mugenx.feature.details.components

import androidx.compose.material3.Surface
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runDesktopComposeUiTest
import com.rix.mugenx.core.data.anilist.AniListMedia
import com.rix.mugenx.core.data.kitsu.KitsuEntry
import com.rix.mugenx.core.data.kitsu.KitsuMedia
import com.rix.mugenx.core.data.kitsu.KitsuStatus
import com.rix.mugenx.core.data.myanimelist.MyAnimeListMedia
import com.rix.mugenx.core.data.simkl.SimklItem
import com.rix.mugenx.core.data.simkl.SimklKind
import com.rix.mugenx.core.data.simkl.SimklMedia
import com.rix.mugenx.core.data.simkl.SimklRef
import com.rix.mugenx.core.data.simkl.SimklStatus
import com.rix.mugenx.core.ui.theme.MugenXTheme
import com.rix.mugenx.feature.details.TrackerPanelState
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * With every account linked, the card of a narrow phone offers all of them and edits the chosen
 * one. With TRACKING_SHOTS set to a folder, the card is also saved there as a picture.
 */
@OptIn(ExperimentalTestApi::class)
class TrackingPanelTest {
    @Test
    fun `every tracker, Kitsu edited`() = runDesktopComposeUiTest(width = 328, height = 420) {
        var removed = 0
        setContent {
            MugenXTheme {
                Surface {
                    TrackingPanel(
                        aniList = TrackerPanelState.Ready(AniListMedia(1, "Frieren", null, 28, null)),
                        myAnimeList = TrackerPanelState.Ready(MyAnimeListMedia(2, "Frieren", null, 28, null)),
                        kitsu = TrackerPanelState.Ready(KitsuMedia(3, "Frieren", null, 28, KitsuEntry("7", KitsuStatus.WATCHING, 12, 8.5))),
                        simkl = TrackerPanelState.Ready(SimklMedia(SimklRef(SimklKind.ANIME, mal = 2), null)),
                        onSaveAniList = { _, _, _ -> },
                        onRemoveFromAniList = {},
                        onSaveMyAnimeList = { _, _, _ -> },
                        onRemoveFromMyAnimeList = {},
                        onSaveKitsu = { _, _, _ -> },
                        onRemoveFromKitsu = { removed++ },
                        onSaveSimkl = { _, _, _ -> },
                        onRemoveFromSimkl = {},
                        onOpenUrl = {},
                    )
                }
            }
        }
        assertEquals(1, onAllNodesWithText("MyAnimeList").fetchSemanticsNodes().size)
        onNodeWithText("Kitsu").performClick()
        waitForIdle()
        System.getenv("TRACKING_SHOTS")?.let { dir ->
            val picture = Image.makeFromBitmap(onRoot().captureToImage().asSkiaBitmap())
            File(dir, "tracking.png").writeBytes(picture.encodeToData(EncodedImageFormat.PNG)!!.bytes)
        }
        onAllNodesWithText("Kitsu", substring = true)[1].performClick()
        assertEquals(1, removed)
    }

    @Test
    fun `a film on Simkl has its own statuses, no episodes and a link`() = runDesktopComposeUiTest(width = 328, height = 420) {
        var opened: String? = null
        val film = SimklItem(53536, SimklKind.MOVIE, "Terminator 3", slug = "terminator-3", status = SimklStatus.COMPLETED, score = 8)
        setContent {
            MugenXTheme {
                Surface {
                    TrackingPanel(
                        aniList = TrackerPanelState.Hidden,
                        myAnimeList = TrackerPanelState.Hidden,
                        kitsu = TrackerPanelState.Hidden,
                        simkl = TrackerPanelState.Ready(SimklMedia(SimklRef(SimklKind.MOVIE, tmdb = 296), film)),
                        onSaveAniList = { _, _, _ -> },
                        onRemoveFromAniList = {},
                        onSaveMyAnimeList = { _, _, _ -> },
                        onRemoveFromMyAnimeList = {},
                        onSaveKitsu = { _, _, _ -> },
                        onRemoveFromKitsu = {},
                        onSaveSimkl = { _, _, _ -> },
                        onRemoveFromSimkl = {},
                        onOpenUrl = { opened = it },
                    )
                }
            }
        }
        waitForIdle()
        System.getenv("TRACKING_SHOTS")?.let { dir ->
            val picture = Image.makeFromBitmap(onRoot().captureToImage().asSkiaBitmap())
            File(dir, "simkl-film.png").writeBytes(picture.encodeToData(EncodedImageFormat.PNG)!!.bytes)
        }
        assertEquals(0, onAllNodesWithText("On hold").fetchSemanticsNodes().size + onAllNodesWithText("In pausa").fetchSemanticsNodes().size)
        onAllNodesWithText("Simkl", substring = true)[2].performClick()
        assertEquals("https://simkl.com/movies/53536/terminator-3", opened)
    }
}
