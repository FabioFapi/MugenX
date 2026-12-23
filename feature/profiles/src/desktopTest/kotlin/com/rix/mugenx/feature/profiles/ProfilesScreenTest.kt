package com.rix.mugenx.feature.profiles

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.rix.mugenx.core.data.profile.Profile
import com.rix.mugenx.core.ui.device.LocalIsTv
import com.rix.mugenx.core.ui.theme.MugenXTheme
import com.rix.mugenx.core.ui.theme.ThemePreferences
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals

/** The profile pages with a remote, on a 960x540 screen (a television's size in dp). */
@OptIn(ExperimentalTestApi::class)
class ProfilesScreenTest {
    private lateinit var focus: FocusManager
    private val log = mutableListOf<String>()
    private val profiles = listOf(Profile("main", null, 0), Profile("a", "Anna", 3), Profile("b", "Luca", 6))

    private fun onTv(shot: String, content: @Composable () -> Unit, test: androidx.compose.ui.test.DesktopComposeUiTest.() -> Unit) =
        runDesktopComposeUiTest(width = 1920, height = 1080) {
            setContent {
                CompositionLocalProvider(LocalIsTv provides true, LocalDensity provides Density(2f)) {
                    focus = LocalFocusManager.current
                    MugenXTheme(ThemePreferences(useDarkTheme = true)) { Surface { Box(Modifier.size(960.dp, 540.dp)) { content() } } }
                }
            }
            waitForIdle()
            System.getenv("PROFILE_SHOTS")?.let { ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", File(it, "$shot.png")) }
            test()
        }

    private fun androidx.compose.ui.test.DesktopComposeUiTest.ok() {
        onRoot().performKeyInput { pressKey(Key.Enter) }
        waitForIdle()
    }

    private fun androidx.compose.ui.test.DesktopComposeUiTest.move(direction: FocusDirection) {
        runOnIdle { focus.moveFocus(direction) }
        waitForIdle()
    }

    @Composable
    private fun Screen(state: ProfilesUiState) = ProfilesScreen(
        uiState = state,
        onSelect = { log += "select ${it.id}" },
        onEdit = { log += "edit ${it.id}" },
        onAdd = { log += "add" },
        onSignIn = { log += "sign in" },
        onBack = { log += "back" },
    )

    @Test
    fun okOpensTheLastProfileUsed() = onTv("1-picker", { Screen(ProfilesUiState(profiles, "a")) }) {
        ok()
        move(FocusDirection.Right)
        ok()
        move(FocusDirection.Right)
        ok()
        move(FocusDirection.Down)
        ok()
        move(FocusDirection.Up)
        ok()
        assertEquals(listOf("select a", "select b", "add"), log.take(3))
        assertEquals(true, log[3] == "add" || log[3].startsWith("edit "), log.toString())
    }

    @Test
    fun aFullHouseFitsTheScreen() = onTv("2-full", {
        Screen(ProfilesUiState(List(ProfilesUiState.MAX_PROFILES) { Profile("p$it", "Profilo ${it + 1}", it) }, "p0", syncing = true))
    }) { ok(); assertEquals(listOf("select p0"), log) }

    @Test
    fun theWelcomeOffersToCreateOrSignIn() = onTv("3-welcome", { Screen(ProfilesUiState(profiles.take(1), "main", welcome = true)) }) {
        ok()
        move(FocusDirection.Down)
        ok()
        assertEquals(listOf("add", "sign in"), log)
    }

    @Test
    fun aProfileIsMadeWithoutTyping() = onTv("4-editor", {
        ProfileEditorScreen(null, "Profilo 2", true, onSave = { name, avatar -> log += "$name/$avatar" }, onDelete = null, onBack = { log += "back" })
    }) {
        move(FocusDirection.Right)
        ok()
        repeat(3) { move(FocusDirection.Down) }
        ok()
        assertEquals(listOf("Profilo 2/1"), log)
    }
}
