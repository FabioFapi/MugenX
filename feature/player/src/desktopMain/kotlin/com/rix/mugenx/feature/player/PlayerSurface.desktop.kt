package com.rix.mugenx.feature.player

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.input.pointer.PointerIcon
import com.rix.mugenx.core.ui.device.LocalWindowFullscreen
import java.awt.Point
import java.awt.Toolkit
import java.awt.image.BufferedImage
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.rix.mugenx.core.network.ResizeModeOption
import com.rix.mugenx.core.network.SubtitleStyle
import com.rix.mugenx.core.player.AppPlayer
import com.rix.mugenx.core.player.VideoFrameSource
import com.rix.mugenx.core.player.framePng
import com.rix.mugenx.core.resources.Res
import com.rix.mugenx.core.resources.player_vlc_missing
import org.jetbrains.compose.resources.stringResource

/**
 * Desktop player pieces: the frames of the engine (libmpv, or VLC) drawn as a Compose image
 * (subtitles are rendered by the engine into the frames, with the style PlayerController gives
 * it: [subtitleStyle] is not used here); no brightness, PiP or Cast.
 */

@Composable
actual fun PlayerSurface(
    player: AppPlayer,
    modifier: Modifier,
    resizeMode: ResizeModeOption,
    subtitleStyle: SubtitleStyle,
    capture: VideoFrameCapture?,
) {
    val engine = player as? VideoFrameSource
    if (capture != null) {
        DisposableEffect(capture, engine) {
            capture.source = engine?.let { it::framePng }
            onDispose { capture.source = null }
        }
    }
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        if (engine == null) {
            Text(
                text = stringResource(Res.string.player_vlc_missing),
                color = Color.White,
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(32.dp),
            )
            return@Box
        }
        val frame by engine.frame.collectAsState()
        frame?.let { bitmap ->
            Image(
                bitmap = bitmap,
                contentDescription = null,
                contentScale = when (resizeMode) {
                    ResizeModeOption.FIT -> ContentScale.Fit
                    ResizeModeOption.FILL -> ContentScale.FillBounds
                    ResizeModeOption.ZOOM -> ContentScale.Crop
                },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
actual fun rememberPlayerLevels(player: AppPlayer): PlayerLevels = remember {
    object : PlayerLevels {
        override val brightnessSupported: Boolean = false
        override var brightness: Float = 1f
    }
}

@Composable
actual fun rememberIsInPictureInPicture(): Boolean = false

@Composable
actual fun FullScreenPlayerEffect() {
    val fullscreen = LocalWindowFullscreen.current
    val wasFullscreen = remember(fullscreen) { fullscreen?.isFullscreen == true }
    DisposableEffect(fullscreen) {
        onDispose { if (!wasFullscreen) fullscreen?.setFullscreen(false) }
    }
}

actual val HiddenPointerIcon: PointerIcon = PointerIcon(
    Toolkit.getDefaultToolkit().createCustomCursor(
        BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB),
        Point(0, 0),
        "hidden",
    ),
)

@Composable
actual fun rememberScreenshotAction(onScreenshot: () -> Unit): () -> Unit = onScreenshot

@Composable
actual fun CastButton() = Unit
