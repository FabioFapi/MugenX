package com.rix.mugenx.feature.settings.account

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.google.zxing.BinaryBitmap
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.rix.mugenx.core.sync.SupabaseException
import com.rix.mugenx.core.sync.tv.TvSignInCode
import com.rix.mugenx.core.sync.tv.TvSignInReply
import com.rix.mugenx.core.sync.tv.TvSignInState
import com.rix.mugenx.core.ui.device.LocalIsTv
import com.rix.mugenx.core.ui.theme.MugenXTheme
import com.rix.mugenx.core.ui.theme.ThemePreferences
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import okio.ByteString.Companion.toByteString

/** The TV's sign-in page on a 960x540 screen (a television's size in dp). */
@OptIn(ExperimentalTestApi::class)
class TvSignInContentTest {
    @Test
    fun theCodeOnTheScreenCanBeRead() = runDesktopComposeUiTest(width = 1920, height = 1080) {
        val code = TvSignInCode(listOf("192.168.1.20", "192.168.100.121", "10.0.0.7"), 43210, ByteArray(TvSignInCode.KEY_BYTES) { (it * 37).toByte() }.toByteString())
        var manual = 0
        setContent {
            CompositionLocalProvider(LocalIsTv provides true, LocalDensity provides Density(2f)) {
                MugenXTheme(ThemePreferences(useDarkTheme = true)) {
                    Surface {
                        Box(Modifier.size(960.dp, 540.dp)) {
                            TvSignInContent(
                                state = TvSignInState.Waiting(code, TvSignInReply(false, SupabaseException.Kind.INVALID_CREDENTIALS)),
                                denied = false,
                                onAskPermission = {},
                                onManual = { manual++ },
                                onDismiss = {},
                            )
                        }
                    }
                }
            }
        }
        waitForIdle()
        val image = onRoot().captureToImage().toAwtImage()
        System.getenv("PROFILE_SHOTS")?.let { ImageIO.write(image, "png", File(it, "5-qr.png")) }
        val pixels = image.getRGB(0, 0, image.width, image.height, null, 0, image.width)
        val read = QRCodeReader().decode(BinaryBitmap(HybridBinarizer(RGBLuminanceSource(image.width, image.height, pixels))))
        assertEquals(code, TvSignInCode.parse(read.text))

        onRoot().performKeyInput { pressKey(Key.Enter) }
        waitForIdle()
        assertEquals(1, manual)
    }
}
