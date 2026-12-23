package com.rix.mugenx.feature.settings.updates

import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runDesktopComposeUiTest
import com.rix.mugenx.core.data.update.UpdateConfig
import com.rix.mugenx.core.data.update.UpdateInfo
import com.rix.mugenx.core.data.update.UpdateState
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.resources.UiText
import com.rix.mugenx.core.ui.theme.MugenXTheme
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString

/** The update dialog: offer, download that can be hidden, error with a retry. */
@OptIn(ExperimentalTestApi::class)
class UpdateDialogTest {
    private val config = UpdateConfig("https://example.com", 2, "0.2.0", isDebugBuild = false)
    private val info = UpdateInfo(3, "0.3.0", "mugenx.apk", "", 1, "- First note\n- Second note")

    @Test
    fun offersDownloadsAndRetries() = runDesktopComposeUiTest(width = 400, height = 800) {
        fun text(resource: StringResource) = runBlocking { getString(resource) }
        val update = text(Res.string.update_dialog_update)
        val later = text(Res.string.update_dialog_later)
        val hide = text(Res.string.update_dialog_hide)
        val retry = text(Res.string.common_retry)
        var updates = 0
        var dismissals = 0
        var state by mutableStateOf<UpdateState>(UpdateState.Available(info))
        setContent { MugenXTheme { Surface { UpdateDialog(state, config, { updates++ }, { dismissals++ }) } } }

        onNodeWithText(info.changelog).assertIsDisplayed()
        System.getenv("UPDATE_SHOTS")?.let { ImageIO.write(onNode(isDialog()).captureToImage().toAwtImage(), "png", File(it, "dialog.png")) }
        onNodeWithText(update).performClick()
        onNodeWithText(later).performClick()
        assertEquals(1 to 1, updates to dismissals)

        state = UpdateState.Downloading(info, 0.4f)
        waitForIdle()
        onNodeWithText(update).assertDoesNotExist()
        System.getenv("UPDATE_SHOTS")?.let { ImageIO.write(onNode(isDialog()).captureToImage().toAwtImage(), "png", File(it, "downloading.png")) }
        onNodeWithText(hide).performClick()
        assertEquals(2, dismissals)

        state = UpdateState.Error(UiText.Res(Res.string.update_error_checksum), info)
        waitForIdle()
        onNodeWithText(text(Res.string.update_error_checksum)).assertIsDisplayed()
        onNodeWithText(retry).performClick()
        assertEquals(2, updates)
    }
}
