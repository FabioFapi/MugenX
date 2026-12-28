package com.rix.mugenx.feature.settings.guide

import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.runDesktopComposeUiTest
import com.rix.mugenx.core.ui.theme.MugenXTheme
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image

/**
 * The cloud sync guide covers every service, on a computer (with the contents on the left) and on a
 * phone. With GUIDE_SHOTS set it also saves the pictures.
 */
@OptIn(ExperimentalTestApi::class)
class CloudSyncGuideTest {
    @Test
    fun `every service has its section`() {
        listOf("wide" to (1200 to 1500), "phone" to (400 to 2600)).forEach { (name, size) ->
            runDesktopComposeUiTest(width = size.first, height = size.second) {
                setContent {
                    MugenXTheme { SetupGuideLayout("Cloud", "sync", cloudSyncGuideSections(), isTv = false, onClose = {}) }
                }
                waitForIdle()
                listOf("Google Drive", "WebDAV", "Supabase · ").forEach { service ->
                    assertTrue(onAllNodesWithText(service, substring = true).fetchSemanticsNodes().isNotEmpty(), service)
                }
                System.getenv("GUIDE_SHOTS")?.let { dir ->
                    val picture = Image.makeFromBitmap(onRoot().captureToImage().asSkiaBitmap())
                    File(dir, "guide-$name.png").writeBytes(picture.encodeToData(EncodedImageFormat.PNG)!!.bytes)
                }
            }
        }
    }
}
