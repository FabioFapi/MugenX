package com.rix.mugenx.core.player

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image

/**
 * A desktop engine whose video is drawn by Compose: the latest decoded frame, null when none.
 *
 * [framePng] shares the pixels of the frame before anything else: the engine reuses its bitmaps
 * within a few frames, much sooner than a picture is compressed.
 */
interface VideoFrameSource {
    val frame: StateFlow<ImageBitmap?>
}

suspend fun VideoFrameSource.framePng(): ByteArray? {
    val bitmap = frame.value ?: return null
    val image = Image.makeFromBitmap(bitmap.asSkiaBitmap())
    return withContext(Dispatchers.Default) {
        image.use { it.encodeToData(EncodedImageFormat.PNG)?.use { data -> data.bytes } }
    }
}
