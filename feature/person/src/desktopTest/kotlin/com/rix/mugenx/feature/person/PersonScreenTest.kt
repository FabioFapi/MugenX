package com.rix.mugenx.feature.person

import androidx.compose.foundation.layout.requiredSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import com.rix.mugenx.core.model.PersonCredit
import com.rix.mugenx.core.model.PersonRole
import com.rix.mugenx.core.resources.Res
import com.rix.mugenx.core.resources.allStringResources
import com.rix.mugenx.core.ui.device.LocalIsDesktop
import com.rix.mugenx.core.ui.state.dataOrNull
import com.rix.mugenx.core.ui.theme.MugenXTheme
import com.rix.mugenx.core.ui.theme.ThemePreferences
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import org.jetbrains.compose.resources.getString
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image

/** The page of a person: role filter and choice of a title. PERSON_SCREENSHOT saves a picture of it. */
@OptIn(ExperimentalTestApi::class)
class PersonScreenTest {

    @Test
    fun aTitleAndARoleAreChosen() = runComposeUiTest {
        Res.allStringResources.filterKeys { it.startsWith("person_") || it.startsWith("common_") }.values.forEach { getString(it) }
        val opened = mutableListOf<PersonCredit>()
        val roles = mutableListOf<PersonRole?>()
        setContent {
            MugenXTheme(ThemePreferences(useDarkTheme = true)) {
                Surface(modifier = Modifier.requiredSize(400.dp, 760.dp)) {
                    PersonScreen(previewPersonState, onSelectRole = { roles += it }, onOpenCredit = { opened += it }, onRetry = {}, onBack = {})
                }
            }
        }
        waitForIdle()
        System.getenv("PERSON_SCREENSHOT")?.let { path ->
            val image = Image.makeFromBitmap(onRoot().captureToImage().asSkiaBitmap())
            File(path).writeBytes(image.encodeToData(EncodedImageFormat.PNG)!!.bytes)
        }
        onNodeWithText("Titolo 1").performClick()
        onNodeWithText(getString(Res.allStringResources.getValue("person_role_writing"))).performClick()
        assertEquals(listOf("Titolo 1"), opened.map { it.title })
        assertEquals(listOf<PersonRole?>(PersonRole.WRITING), roles)
    }

    @Test
    fun thePageOpensOnTheKnownRole() {
        val credits = previewPersonState.credits.dataOrNull.orEmpty()
        assertEquals(PersonRole.DIRECTING, mainRole(previewPersonState.person, credits))
        assertEquals(PersonRole.DIRECTING, mainRole(previewPersonState.person.copy(role = PersonRole.VOICE), credits))
        assertEquals(6, previewPersonState.shownCredits.size)
    }

    @Test
    fun rolesAndTitlesAnswerTheMouse() = runDesktopComposeUiTest(width = 1280, height = 800) {
        val roles = mutableListOf<PersonRole?>()
        val titles = mutableListOf<String>()
        var backs = 0
        setContent {
            CompositionLocalProvider(LocalIsDesktop provides true) {
                MugenXTheme {
                    PersonScreen(previewPersonState, { roles += it }, { titles += it.title }, onRetry = {}, onBack = { backs++ })
                }
            }
        }
        waitForIdle()
        onAllNodes(hasClickAction()).onFirst().performMouseInput { click() }
        onNodeWithText("Titolo 1").performMouseInput { click() }
        onAllNodes(hasClickAction() and isSelectable()).onLast().performMouseInput { click() }
        assertEquals(1, backs)
        assertEquals(listOf("Titolo 1"), titles)
        assertEquals(1, roles.size)
    }
}
