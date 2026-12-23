package com.rix.mugenx.desktop

import com.sun.jna.NativeLibrary
import com.sun.jna.Pointer
import java.awt.Cursor
import java.awt.Point
import java.awt.Toolkit
import java.awt.image.BaseMultiResolutionImage
import java.awt.image.BufferedImage
import javax.imageio.ImageIO

/**
 * The diagonal resize cursors of macOS: Java shows two old corner brackets instead. Their images
 * are taken from NSCursor (private methods, so asked for first); null when not available.
 */
internal object MacResizeCursors {
    val northWestSouthEast: Cursor? by lazy { load("_windowResizeNorthWestSouthEastCursor") }
    val northEastSouthWest: Cursor? by lazy { load("_windowResizeNorthEastSouthWestCursor") }

    private fun load(name: String): Cursor? = runCatching {
        val objc = NativeLibrary.getInstance("objc")
        val send = objc.getFunction("objc_msgSend")
        fun Pointer.call(method: String): Pointer = send.invokePointer(arrayOf<Any?>(this, selector(method)))

        val type = objc.getFunction("objc_getClass").invokePointer(arrayOf<Any?>("NSCursor"))
        val responds = send.invokeInt(arrayOf<Any?>(type, selector("respondsToSelector:"), selector(name)))
        if (responds and 0xFF == 0) return null
        val data = type.call(name).call("image").call("TIFFRepresentation")
        val length = send.invokeLong(arrayOf<Any?>(data, selector("length"))).toInt()
        val images = readImages(data.call("bytes").getByteArray(0, length)).sortedBy { it.width }
        val smallest = images.first()
        Toolkit.getDefaultToolkit().createCustomCursor(
            BaseMultiResolutionImage(*images.toTypedArray()),
            Point(smallest.width / 2, smallest.height / 2),
            name,
        )
    }.getOrNull()

    private fun readImages(tiff: ByteArray): List<BufferedImage> =
        ImageIO.createImageInputStream(tiff.inputStream()).use { stream ->
            val reader = ImageIO.getImageReaders(stream).next()
            reader.input = stream
            List(reader.getNumImages(true), reader::read).also { reader.dispose() }
        }
}
