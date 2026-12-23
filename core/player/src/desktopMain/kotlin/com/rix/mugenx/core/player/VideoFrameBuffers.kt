package com.rix.mugenx.core.player

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.ImageInfo

/**
 * Turns decoded frames into images Compose can draw, keeping the native memory bounded.
 *
 * Skia pixels live outside the Java heap: a new image per frame is only freed once the garbage
 * collector notices its tiny Java object, which lets gigabytes pile up. Here [BUFFERS] bitmaps are
 * reused in turn, and writing into one frees its previous pixels at once. More than one, so the
 * frame on screen is not the one being written.
 *
 * Not thread safe: call it from the thread that renders the frames.
 */
internal class VideoFrameBuffers {
    private val bitmaps = Array(BUFFERS) { Bitmap() }
    private var next = 0

    fun frame(pixels: ByteArray, width: Int, height: Int, rowBytes: Int): ImageBitmap? {
        val bitmap = bitmaps[next]
        next = (next + 1) % BUFFERS
        val info = ImageInfo(width, height, ColorType.BGRA_8888, ColorAlphaType.OPAQUE)
        if (!bitmap.installPixels(info, pixels, rowBytes)) return null
        bitmap.setImmutable()
        return bitmap.asComposeImageBitmap()
    }

    private companion object {
        const val BUFFERS = 3
    }
}
