package com.rix.mugenx.core.player

import androidx.compose.ui.graphics.ImageBitmap
import java.io.ByteArrayInputStream
import java.io.File
import java.nio.file.Files
import javax.imageio.ImageIO
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking

/** Screenshots on desktop: the picture of a frame, its name and the folder it is saved in. */
class ScreenshotTest {
    private val root = Files.createTempDirectory("screenshots").toFile()

    @AfterTest
    fun tearDown() {
        root.deleteRecursively()
    }

    private class Frames(first: ImageBitmap?) : VideoFrameSource {
        override val frame = MutableStateFlow(first)
    }

    private fun VideoFrameBuffers.filled(blue: Int, green: Int, red: Int, width: Int = 640, height: Int = 360): ImageBitmap {
        val pixel = byteArrayOf(blue.toByte(), green.toByte(), red.toByte(), -1)
        return assertNotNull(frame(ByteArray(width * height * 4) { pixel[it % 4] }, width, height, width * 4))
    }

    @Test
    fun thePictureIsTheFrameOnScreenEvenIfTheVideoGoesOn() = runBlocking {
        val buffers = VideoFrameBuffers()
        val source = Frames(buffers.filled(blue = 10, green = 20, red = 200))
        val png = async(Dispatchers.Default, CoroutineStart.UNDISPATCHED) { source.framePng() }
        repeat(9) { source.frame.value = buffers.filled(blue = 255, green = 255, red = 255) }
        val picture = ImageIO.read(ByteArrayInputStream(assertNotNull(png.await())))
        assertEquals(640 to 360, picture.width to picture.height)
        listOf(0 to 0, 320 to 180, 639 to 359).forEach { (x, y) ->
            assertEquals(0xC8140A, picture.getRGB(x, y) and 0xFFFFFF)
        }
    }

    @Test
    fun withoutAFrameThereIsNoPicture() = runBlocking { assertNull(Frames(null).framePng()) }

    @Test
    fun theNameIsAFileNameOnEverySystem() {
        assertEquals("Title Season 1 Episode 2 01-02-03", screenshotName("Title", "Season 1 Episode 2", 3_723_900))
        assertEquals("Who What Why 00-00-00", screenshotName("..Who: What/Why?", null, -5))
        assertEquals("Title Episode 2 00-00-09", screenshotName("Title Episode 2", "episode 2", 9_000))
        assertEquals("MugenX 00-00-00", screenshotName("???", null, 0))
        val long = screenshotName("a" + "\uD83D\uDE00".repeat(100), null, 0)
        assertTrue(long.toByteArray().size < 200, long)
        assertEquals(long, String(long.toByteArray()))
    }

    @Test
    fun aPictureNeverReplacesAnother() = runBlocking {
        val repository = PicturesFolderScreenshotRepository { root }
        val folder = File(root, "MugenX")
        assertEquals(folder.path, repository.save(byteArrayOf(1), "Title 00-00-01"))
        repository.save(byteArrayOf(2), "Title 00-00-01")
        assertContentEquals(byteArrayOf(1), File(folder, "Title 00-00-01.png").readBytes())
        assertContentEquals(byteArrayOf(2), File(folder, "Title 00-00-01 (2).png").readBytes())
    }

    @Test
    fun thePicturesFolderFollowsTheDesktop() {
        val home = File("/home/someone")
        fun read(vararg lines: String) = xdgPicturesFolder(lines.toList(), home)
        assertEquals(File(home, "Immagini"), read("# comment", "XDG_PICTURES_DIR=\"\$HOME/Immagini\""))
        assertEquals(File("/data/photos"), read("XDG_PICTURES_DIR=\"/data/photos\""))
        assertNull(read("XDG_MUSIC_DIR=\"\$HOME/Music\""))
    }
}
