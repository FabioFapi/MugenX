package com.rix.mugenx.core.player

import androidx.compose.ui.graphics.ImageBitmap
import kotlinx.coroutines.flow.StateFlow

/** A desktop engine whose video is drawn by Compose: the latest decoded frame, null when none. */
interface VideoFrameSource {
    val frame: StateFlow<ImageBitmap?>
}
