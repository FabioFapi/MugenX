package com.rix.mugenx.feature.settings.account

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runDesktopComposeUiTest
import com.rix.mugenx.core.ui.device.LocalIsTv
import com.rix.mugenx.core.ui.theme.MugenXTheme
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image

/**
 * The sign-in with a code: on a computer it opens the page, on a TV (960x540) code and QR fit the
 * screen and there is no button to a browser. With CODE_SHOTS set it also saves the pictures.
 */
@OptIn(ExperimentalTestApi::class)
class CodeSignInDialogTest {
    @Test
    fun `the page is opened from a computer`() {
        assertEquals(1, show(tv = false))
    }

    @Test
    fun `a TV only shows the codes`() {
        assertEquals(0, show(tv = true))
    }

    private fun show(tv: Boolean): Int {
        var opened = 0
        runDesktopComposeUiTest(width = 960, height = 540) {
            setContent {
                CompositionLocalProvider(LocalIsTv provides tv) {
                    MugenXTheme {
                        CodeSignInDialog(
                            title = "Google Drive",
                            hint = "Open google.com/device in the browser or on your phone and enter this code. This page closes by itself.",
                            code = "ABCD-EFGH",
                            qrText = "https://www.google.com/device",
                            openLabel = "Open Google",
                            error = null,
                            onOpen = { opened++ },
                            onRetry = {},
                            onDismiss = {},
                        )
                    }
                }
            }
            mainClock.autoAdvance = false
            mainClock.advanceTimeBy(1_000)
            onNodeWithText("ABCD-EFGH").assertExists()
            System.getenv("CODE_SHOTS")?.let { dir ->
                val picture = Image.makeFromBitmap(onNode(isDialog()).captureToImage().asSkiaBitmap())
                File(dir, if (tv) "code-tv.png" else "code.png").writeBytes(picture.encodeToData(EncodedImageFormat.PNG)!!.bytes)
            }
            if (onAllNodesWithText("Open Google").fetchSemanticsNodes().isNotEmpty()) onNodeWithText("Open Google").performClick()
        }
        return opened
    }
}
