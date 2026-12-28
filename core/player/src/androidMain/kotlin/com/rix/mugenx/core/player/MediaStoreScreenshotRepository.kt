package com.rix.mugenx.core.player

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.annotation.RequiresApi
import com.rix.mugenx.core.common.ioDispatcher
import java.io.File
import java.io.IOException
import kotlinx.coroutines.withContext
import okio.FileSystem
import okio.Path.Companion.toOkioPath

/**
 * Saves the screenshots in Pictures, where the gallery shows them. From Android 10 the MediaStore
 * takes them without any permission; before, the file is written directly, which needs the storage
 * permission the player asks for.
 */
internal class MediaStoreScreenshotRepository(private val context: Context) : ScreenshotRepository {
    private val location = "${Environment.DIRECTORY_PICTURES}/$SCREENSHOT_FOLDER"

    override suspend fun save(png: ByteArray, name: String): String = withContext(ioDispatcher) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) insert(png, name) else writeFile(png, name)
        location
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun insert(png: ByteArray, name: String) {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "$name.png")
            put(MediaStore.Images.Media.MIME_TYPE, PNG)
            put(MediaStore.Images.Media.RELATIVE_PATH, location)
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri: Uri = resolver.insert(MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), values)
            ?: throw IOException("The gallery did not take the picture")
        try {
            val output = resolver.openOutputStream(uri) ?: throw IOException("The picture cannot be written")
            output.use { it.write(png) }
            resolver.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
        } catch (error: Exception) {
            runCatching { resolver.delete(uri, null, null) }
            throw error
        }
    }

    @Suppress("DEPRECATION")
    private fun writeFile(png: ByteArray, name: String) {
        val folder = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), SCREENSHOT_FOLDER).toOkioPath()
        val files = FileSystem.SYSTEM
        files.createDirectories(folder)
        val file = files.freePngPath(folder, name)
        files.write(file, mustCreate = true) { write(png) }
        MediaScannerConnection.scanFile(context, arrayOf(file.toString()), arrayOf(PNG), null)
    }

    private companion object {
        const val PNG = "image/png"
    }
}
