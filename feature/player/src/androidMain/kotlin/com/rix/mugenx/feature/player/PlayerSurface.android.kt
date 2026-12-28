package com.rix.mugenx.feature.player

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.view.ContextThemeWrapper
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.app.PictureInPictureModeChangedInfo
import androidx.core.util.Consumer
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.cast.MediaRouteButtonFactory
import androidx.media3.common.text.Cue
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import androidx.mediarouter.app.MediaRouteButton
import com.rix.mugenx.core.network.ResizeModeOption
import com.rix.mugenx.core.network.SubtitleEdgeOption
import com.rix.mugenx.core.network.SubtitleStyle
import androidx.compose.ui.input.pointer.PointerIcon
import com.rix.mugenx.core.player.AppPlayer
import com.rix.mugenx.core.player.PlayerEngine
import com.rix.mugenx.core.player.media3

/**
 * Android player pieces: Media3's PlayerView without its own controls, window brightness,
 * Picture-in-Picture state, immersive mode, the Cast button and, before Android 10, the permission
 * needed to save a screenshot.
 */

fun ResizeModeOption.toMedia3() = when (this) {
    ResizeModeOption.FIT -> AspectRatioFrameLayout.RESIZE_MODE_FIT
    ResizeModeOption.FILL -> AspectRatioFrameLayout.RESIZE_MODE_FILL
    ResizeModeOption.ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
}

private const val BASE_SUBTITLE_SP = 18f

private fun SubtitleStyle.toCaptionStyle() = CaptionStyleCompat(
    color.argb.toInt(),
    android.graphics.Color.argb((background.alpha * 255).toInt(), 0, 0, 0),
    android.graphics.Color.TRANSPARENT,
    when (edge) {
        SubtitleEdgeOption.NONE -> CaptionStyleCompat.EDGE_TYPE_NONE
        SubtitleEdgeOption.OUTLINE -> CaptionStyleCompat.EDGE_TYPE_OUTLINE
        SubtitleEdgeOption.SHADOW -> CaptionStyleCompat.EDGE_TYPE_DROP_SHADOW
    },
    android.graphics.Color.BLACK,
    if (bold) android.graphics.Typeface.DEFAULT_BOLD else null,
)

@Composable
actual fun PlayerSurface(
    player: AppPlayer,
    modifier: Modifier,
    resizeMode: ResizeModeOption,
    subtitleStyle: SubtitleStyle,
    capture: VideoFrameCapture?,
) {
    val media3 = (player as PlayerEngine).media3()
    AndroidView(
        modifier = modifier.fillMaxSize(),
        factory = { ctx ->
            PlayerView(ctx).apply {
                useController = false
                keepScreenOn = true
            }
        },
        update = { view ->
            view.player = media3
            capture?.source = view::framePng
            view.resizeMode = resizeMode.toMedia3()
            view.subtitleView?.setFixedTextSize(Cue.TEXT_SIZE_TYPE_ABSOLUTE, BASE_SUBTITLE_SP * subtitleStyle.scalePercent / 100f)
            view.subtitleView?.setStyle(subtitleStyle.toCaptionStyle())
        },
        onRelease = { capture?.source = null },
    )
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun Context.systemBrightness(): Float {
    val raw = runCatching { Settings.System.getInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS) }.getOrNull()
    return raw?.let { (it / 255f).coerceIn(0.01f, 1f) } ?: 0.5f
}

@Composable
actual fun rememberPlayerLevels(player: AppPlayer): PlayerLevels {
    val context = LocalContext.current
    return remember(context) {
        val activity = context.findActivity()
        object : PlayerLevels {
            override val brightnessSupported: Boolean = activity != null
            private var current = context.systemBrightness()

            override var brightness: Float
                get() = current
                set(value) {
                    current = value.coerceIn(0.01f, 1f)
                    activity?.window?.let { window -> window.attributes = window.attributes.apply { screenBrightness = current } }
                }
        }
    }
}

@Composable
actual fun rememberIsInPictureInPicture(): Boolean {
    val activity = LocalContext.current.findActivity() as? ComponentActivity ?: return false
    var inPip by remember { mutableStateOf(activity.isInPictureInPictureMode) }
    DisposableEffect(activity) {
        val listener = Consumer<PictureInPictureModeChangedInfo> { inPip = it.isInPictureInPictureMode }
        activity.addOnPictureInPictureModeChangedListener(listener)
        onDispose { activity.removeOnPictureInPictureModeChangedListener(listener) }
    }
    return inPip
}

@Composable
actual fun FullScreenPlayerEffect() {
    val activity = LocalContext.current.findActivity() ?: return
    DisposableEffect(activity) {
        val controller = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
        val previousBehavior = controller.systemBarsBehavior
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
        val previousOrientation = activity.requestedOrientation
        activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        onDispose {
            activity.requestedOrientation = previousOrientation
            controller.show(WindowInsetsCompat.Type.systemBars())
            controller.systemBarsBehavior = previousBehavior
            activity.window.attributes = activity.window.attributes.apply {
                screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
            }
        }
    }
}

@Composable
actual fun rememberScreenshotAction(onScreenshot: () -> Unit): () -> Unit {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) return onScreenshot
    val context = LocalContext.current
    val current by rememberUpdatedState(onScreenshot)
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { current() }
    return {
        if (context.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED) {
            current()
        } else {
            permission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }
    }
}

@Composable
actual fun CastButton() {
    AndroidView(
        factory = { ctx ->
            val themed = ContextThemeWrapper(ctx, androidx.appcompat.R.style.Theme_AppCompat_NoActionBar)
            MediaRouteButton(themed).also { button ->
                runCatching { MediaRouteButtonFactory.setUpMediaRouteButton(ctx, button) }
            }
        },
    )
}

actual val HiddenPointerIcon: PointerIcon = PointerIcon.Default
