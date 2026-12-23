package com.rix.mugenx.feature.settings.updates

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import com.rix.mugenx.core.data.update.UpdateConfig
import com.rix.mugenx.core.data.update.UpdateInfo
import com.rix.mugenx.core.data.update.UpdateState
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.ui.theme.MugenXTheme
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString

@OptIn(ExperimentalTestApi::class)
class UpdatesSettingsContentTest {
    private val config = UpdateConfig("https://example.com", 2, "0.2.0", isDebugBuild = false)
    private val info = UpdateInfo(3, "0.3.0", "mugenx.apk", "", 1, "- Calendario più veloce\n- Condivisione dell'APK")

    @Test
    fun showsTheNewVersionAndSharesOnlyWhereThereIsAnApk() = runDesktopComposeUiTest(width = 400, height = 800) {
        val install = runBlocking { getString(Res.string.settings_updates_install) }
        val share = runBlocking { getString(Res.string.settings_share_apk) }
        val failed = runBlocking { getString(Res.string.settings_share_apk_failed) }
        var clicks = 0
        var state by mutableStateOf<UpdateState>(UpdateState.Idle)
        var shareApp by mutableStateOf<(suspend () -> Boolean)?>(null)
        setContent {
            MugenXTheme {
                Surface {
                    Box(Modifier.size(400.dp, 800.dp)) {
                        UpdatesSettingsContent(state, config, true, { clicks++ }, {}, shareApp, {})
                    }
                }
            }
        }
        onNodeWithText(install).assertDoesNotExist()
        onNodeWithText(share).assertDoesNotExist()

        state = UpdateState.Available(info)
        shareApp = { false }
        waitForIdle()
        onNodeWithText(info.changelog).assertIsDisplayed()
        onNodeWithText(install).performClick()
        assertEquals(1, clicks)
        System.getenv("UPDATE_SHOTS")?.let { ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", File(it, "updates.png")) }

        onNodeWithText(share).performClick()
        waitForIdle()
        onNodeWithText(failed).assertIsDisplayed()
    }
}
