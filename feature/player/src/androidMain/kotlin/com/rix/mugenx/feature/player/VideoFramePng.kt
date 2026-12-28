package com.rix.mugenx.feature.player

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.SurfaceView
import androidx.media3.ui.PlayerView
import java.io.ByteArrayOutputStream
import kotlin.coroutines.resume
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

/**
 * The frame a PlayerView is showing, as a PNG at the size of the video. The surface of the video
 * is not part of the view, so its pixels are asked to the system; the subtitles are a view laid
 * over the same area, drawn on top. Null when there is no video to copy: nothing on the surface
 * yet, protected content, or a video that plays on a Cast device.
 */
internal suspend fun PlayerView.framePng(): ByteArray? {
    val surface = videoSurfaceView as? SurfaceView ?: return null
    val video = player?.videoSize ?: return null
    val width = (video.width * video.pixelWidthHeightRatio).roundToInt()
    if (width <= 0 || video.height <= 0 || !surface.holder.surface.isValid) return null
    val bitmap = Bitmap.createBitmap(width, video.height, Bitmap.Config.ARGB_8888)
    if (!surface.copyInto(bitmap)) return null
    subtitleView?.takeIf { it.width > 0 && it.height > 0 }?.let { subtitles ->
        val canvas = Canvas(bitmap)
        canvas.scale(bitmap.width / subtitles.width.toFloat(), bitmap.height / subtitles.height.toFloat())
        subtitles.draw(canvas)
    }
    return withContext(Dispatchers.Default) {
        val png = ByteArrayOutputStream()
        val compressed = bitmap.compress(Bitmap.CompressFormat.PNG, 100, png)
        bitmap.recycle()
        if (compressed) png.toByteArray() else null
    }
}

private suspend fun SurfaceView.copyInto(bitmap: Bitmap): Boolean = suspendCancellableCoroutine { continuation ->
    PixelCopy.request(
        this,
        bitmap,
        { result -> continuation.resume(result == PixelCopy.SUCCESS) },
        Handler(Looper.getMainLooper()),
    )
}
