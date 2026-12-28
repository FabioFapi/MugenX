package com.rix.mugenx.core.player

import com.rix.mugenx.core.common.ioDispatcher
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.win32.StdCallLibrary
import java.io.File
import kotlinx.coroutines.withContext
import okio.FileSystem
import okio.Path.Companion.toOkioPath

/**
 * Saves the screenshots in the pictures folder of the user, which is not always ~/Pictures: Linux
 * desktops name it in the language of the user (user-dirs.dirs), Windows can move it, for example
 * to OneDrive, and is asked where it is.
 */
internal class PicturesFolderScreenshotRepository(
    private val picturesFolder: () -> File = ::systemPicturesFolder,
) : ScreenshotRepository {
    override suspend fun save(png: ByteArray, name: String): String = withContext(ioDispatcher) {
        val folder = File(picturesFolder(), SCREENSHOT_FOLDER).toOkioPath()
        val files = FileSystem.SYSTEM
        files.createDirectories(folder)
        files.write(files.freePngPath(folder, name), mustCreate = true) { write(png) }
        folder.toString()
    }
}

private fun systemPicturesFolder(): File {
    val os = System.getProperty("os.name").orEmpty().lowercase()
    val home = File(System.getProperty("user.home"))
    val found = when {
        os.contains("win") -> runCatching { windowsPicturesFolder() }.getOrNull()
        os.contains("mac") -> null
        else -> {
            val config = System.getenv("XDG_CONFIG_HOME")?.takeIf { it.isNotBlank() }?.let(::File) ?: File(home, ".config")
            runCatching { xdgPicturesFolder(File(config, "user-dirs.dirs").readLines(), home) }.getOrNull()
        }
    }
    return found ?: File(home, "Pictures")
}

internal fun xdgPicturesFolder(userDirs: List<String>, home: File): File? =
    userDirs.firstOrNull { it.trim().startsWith("XDG_PICTURES_DIR=") }
        ?.substringAfter('=')?.trim()?.trim('"')
        ?.replace("\$HOME", home.path)
        ?.let(::File)
        ?.takeIf { it.isAbsolute }

internal interface ShellFolders : StdCallLibrary {
    fun SHGetFolderPathW(window: Pointer?, folder: Int, token: Pointer?, flags: Int, path: CharArray): Int
}

private const val CSIDL_MYPICTURES = 0x27
private const val WINDOWS_MAX_PATH = 260

private fun windowsPicturesFolder(): File? {
    val path = CharArray(WINDOWS_MAX_PATH)
    val result = Native.load("shell32", ShellFolders::class.java).SHGetFolderPathW(null, CSIDL_MYPICTURES, null, 0, path)
    return Native.toString(path).takeIf { result == 0 && it.isNotBlank() }?.let(::File)
}
