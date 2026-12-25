package com.rix.mugenx.feature.home.layout

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import com.rix.mugenx.core.data.CategoryStep
import com.rix.mugenx.core.data.HomeLayoutRow
import com.rix.mugenx.core.data.OwnRow
import com.rix.mugenx.core.model.HomeSectionDef
import com.rix.mugenx.core.resources.Res
import com.rix.mugenx.core.resources.allStringResources
import com.rix.mugenx.core.resources.common_remove
import com.rix.mugenx.core.resources.home_customize_move_down
import com.rix.mugenx.core.resources.home_customize_reorder
import com.rix.mugenx.core.ui.component.SourceOption
import com.rix.mugenx.core.ui.device.LocalIsDesktop
import com.rix.mugenx.core.ui.device.LocalIsTv
import com.rix.mugenx.core.ui.theme.MugenXTheme
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString

/** The "Customize Home" page: rows dragged with a finger, moved with the remote, hidden and removed. */
@OptIn(ExperimentalTestApi::class)
class HomeLayoutContentTest {
    private fun section(name: String) = HomeLayoutRow.Section("section:$name", name, def = HomeSectionDef(name, name))

    private val first = listOf(
        HomeLayoutRow.Own(OwnRow.CONTINUE_WATCHING, true),
        section("Popular"),
        HomeLayoutRow.Own(OwnRow.AIRING_TODAY, false),
        section("Action").copy(customTitle = "Fights"),
        section("Comedy"),
        HomeLayoutRow.Section("category:Genre/Horror", "Horror", category = listOf(CategoryStep("g", "Genre"), CategoryStep("1", "Horror"))),
    )

    private var rows by mutableStateOf<List<HomeLayoutRow>>(first)
    private var saves = 0

    private fun show(tv: Boolean, width: Int, height: Int, block: ComposeUiTest.() -> Unit) = runDesktopComposeUiTest(width, height) {
        Res.allStringResources.filterKeys { key -> listOf("home_", "common_", "settings_reset", "library_status_").any { key.startsWith(it) } }
            .values.forEach { runBlocking { getString(it) } }
        setContent {
            CompositionLocalProvider(LocalIsTv provides tv, LocalIsDesktop provides false) {
                MugenXTheme {
                    Surface {
                        Box(Modifier.size(width.dp, height.dp)) {
                            HomeLayoutContent(
                                state = HomeLayoutUiState(listOf(SourceOption("a", "Source A"), SourceOption("b", "Source B")), SourceOption("a", "Source A"), rows),
                                onBack = {},
                                onAddSection = {},
                                onSelectSource = {},
                                onSetShown = { row, shown -> rows = rows.map { if (it.key == row.key && it is HomeLayoutRow.Section) it.copy(enabled = shown) else it } },
                                onRename = { _, _ -> },
                                onRemove = { row -> rows = rows.filterNot { it.key == row.key } },
                                onReorder = {
                                    saves++
                                    rows = rows.inOrder(it)
                                },
                                onReset = {},
                            )
                        }
                    }
                }
            }
        }
        waitForIdle()
        block()
    }

    private fun ComposeUiTest.save(name: String) {
        val folder = System.getenv("HOME_SHOTS")?.takeIf { it.isNotBlank() } ?: return
        ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", File(folder, "$name.png"))
    }

    private fun text(resource: org.jetbrains.compose.resources.StringResource) = runBlocking { getString(resource) }

    private fun names() = rows.map { it.key.substringAfter(':') }

    @Test
    fun aRowIsDraggedAndSavedOnceWhenReleased() = show(tv = false, width = 412, height = 800) {
        save("layout-phone")
        val handle = onAllNodesWithContentDescription(text(Res.string.home_customize_reorder))[1]
        handle.performTouchInput {
            down(center)
            repeat(20) { moveBy(Offset(0f, 9f)) }
        }
        waitForIdle()
        save("layout-phone-drag")
        assertEquals(0, saves)
        handle.performTouchInput { up() }
        waitForIdle()
        assertEquals(1, saves)
        assertEquals(listOf("continue-watching", "airing-today", "Action", "Popular", "Comedy", "Genre/Horror"), names())
    }

    @Test
    fun theFirstRowCanBeDraggedAndTheMouseWorksToo() = show(tv = false, width = 412, height = 800) {
        onAllNodesWithContentDescription(text(Res.string.home_customize_reorder))[0].performMouseInput {
            moveTo(center)
            press()
            repeat(12) { moveBy(Offset(0f, 8f)) }
            release()
        }
        waitForIdle()
        assertEquals("Popular", names().first())
        assertEquals(1, saves)
    }

    @Test
    fun aRowHeldAtTheBottomScrollsTheList() {
        rows = (1..20).map { section("Row $it") }
        show(tv = false, width = 412, height = 500) {
            val handle = onAllNodesWithContentDescription(text(Res.string.home_customize_reorder))[0]
            mainClock.autoAdvance = false
            handle.performTouchInput {
                down(center)
                repeat(45) { moveBy(Offset(0f, 10f)) }
            }
            repeat(120) { mainClock.advanceTimeByFrame() }
            onNodeWithText("Row 1").assertExists()
            handle.performTouchInput { up() }
            mainClock.autoAdvance = true
            waitForIdle()
            assert(names().indexOf("Row 1") > 10) { "the list did not scroll: ${names()}" }
            assertEquals(20, names().toSet().size)
        }
    }

    @Test
    fun aRowThrownBelowTheListGoesLast() = show(tv = false, width = 412, height = 800) {
        onAllNodesWithContentDescription(text(Res.string.home_customize_reorder))[1].performTouchInput {
            down(center)
            repeat(4) { moveBy(Offset(0f, 160f)) }
            up()
        }
        waitForIdle()
        assertEquals("Popular", names().last())
    }

    @Test
    fun theRemoteMovesHidesAndRemoves() = show(tv = true, width = 960, height = 540) {
        save("layout-tv")
        onNodeWithContentDescription(text(Res.string.home_customize_move_down) + ": Popular").performClick()
        waitForIdle()
        assertEquals(listOf("continue-watching", "airing-today", "Popular"), names().take(3))
        onNodeWithText("Comedy").performClick()
        waitForIdle()
        assertEquals(false, rows.first { it.key == "section:Comedy" }.enabled)
        onNodeWithContentDescription(text(Res.string.common_remove) + ": Horror").performClick()
        waitForIdle()
        assertEquals(5, rows.size)
    }

    @Test
    fun rowsThatAreNotListedKeepTheirPlace() {
        val a = section("a")
        val gone = section("gone")
        val b = section("b")
        val c = section("c")
        assertEquals(listOf(c, gone, a, b), listOf(a, gone, b, c).inOrder(listOf(c.key, a.key, b.key)))
    }
}
