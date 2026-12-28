package com.rix.mugenx.feature.settings.about

import androidx.compose.material3.Surface
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runDesktopComposeUiTest
import com.rix.mugenx.core.data.update.UpdateConfig
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.ui.theme.MugenXTheme
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import com.rix.mugenx.feature.settings.resources.Res as DocumentRes

/** The changelog and the privacy policy packed with the app: their sections and their pages. */
@OptIn(ExperimentalTestApi::class)
class AppDocumentTest {
    private val config = UpdateConfig("https://example.com", 2, "0.2.0", isDebugBuild = false)

    private fun read(file: String) = runBlocking { parseDocument(DocumentRes.readBytes(file).decodeToString()) }

    @Test
    fun splitsSectionsAndLists() {
        val sections = parseDocument("# Title\n\nIntro\n\n## One\n- a\n- b\n\ntext\n## Two\n")
        assertEquals(listOf(null, "One", "Two"), sections.map { it.title })
        assertEquals(listOf(DocumentLine("a", true), DocumentLine("b", true), DocumentLine("text", false)), sections[1].lines)
    }

    @Test
    fun thePolicyHasTheSameSectionsInEveryLanguage() {
        val shapes = PRIVACY_LANGUAGES.associateWith { language ->
            read("files/privacy/$language.md").map { section -> section.lines.map { it.bullet } }
        }
        assertEquals(1, shapes.values.distinct().size, "$shapes")
        assertEquals("files/privacy/it.md", privacyPolicyFile("it-IT"))
        assertEquals("files/privacy/en.md", privacyPolicyFile("ja-JP"))
    }

    @Test
    fun theChangelogOpensFromAbout() = runDesktopComposeUiTest(width = 400, height = 1000) {
        val changelog = runBlocking { getString(Res.string.settings_changelog) }
        val privacy = runBlocking { getString(Res.string.settings_privacy_policy) }
        val newest = read(CHANGELOG_FILE).first()
        assertTrue(newest.lines.isNotEmpty())
        setContent { MugenXTheme { Surface { AboutSettingsScreen(onBack = {}, config = config) } } }
        shot("about")
        onNodeWithText(changelog).performClick()
        waitUntil(timeoutMillis = 5_000) { runCatching { onNodeWithText(newest.title!!).assertExists() }.isSuccess }
        onNodeWithText(newest.lines.first().text).assertIsDisplayed()
        shot("changelog")
        onNodeWithText(privacy).assertDoesNotExist()
    }

    @Test
    fun thePrivacyPolicyOpensFromAbout() = runDesktopComposeUiTest(width = 400, height = 1000) {
        val privacy = runBlocking { getString(Res.string.settings_privacy_policy) }
        val policy = read(privacyPolicyFile(java.util.Locale.getDefault().toLanguageTag()))
        setContent { MugenXTheme { Surface { AboutSettingsScreen(onBack = {}, config = config) } } }
        onNodeWithText(privacy).performClick()
        waitUntil(timeoutMillis = 5_000) { runCatching { onNodeWithText(policy[1].title!!).assertExists() }.isSuccess }
        shot("privacy")
    }

    private fun androidx.compose.ui.test.ComposeUiTest.shot(name: String) {
        waitForIdle()
        System.getenv("ABOUT_SHOTS")?.let { ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", File(it, "$name.png")) }
    }
}
