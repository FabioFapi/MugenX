package com.rix.mugenx.core.player

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotSame

class VideoFrameBuffersTest {
    private val buffers = VideoFrameBuffers()

    private fun frame(level: Int) = buffers.frame(ByteArray(16) { level.toByte() }, 2, 2, 8)!!

    private fun grey(level: Int) = (level shl 16) or (level shl 8) or level

    private fun ImageBitmap.rgb(x: Int, y: Int) = asSkiaBitmap().getColor(x, y) and 0xFFFFFF

    @Test
    fun eachFrameIsANewImageWithItsOwnPixels() {
        repeat(10) { level ->
            assertEquals(grey(level), frame(level).rgb(1, 1))
        }
    }

    @Test
    fun theFrameBeforeIsNotOverwritten() {
        val shown = frame(10)
        val next = frame(20)
        assertNotSame(shown, next)
        assertEquals(grey(10), shown.rgb(0, 0))
    }
}
