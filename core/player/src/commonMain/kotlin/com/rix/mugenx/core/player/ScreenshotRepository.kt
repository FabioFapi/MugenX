package com.rix.mugenx.core.player

import okio.FileSystem
import okio.Path

/**
 * Pictures taken from the video. Each platform keeps them where its users look for pictures: the
 * gallery on Android, the pictures folder of the system on desktop, always in a folder of the app.
 *
 * [ScreenshotRepository.save] takes a PNG and answers with the place it was saved in, to be shown
 * to the user; it throws when the picture cannot be written. A picture never replaces another one.
 */
interface ScreenshotRepository {
    suspend fun save(png: ByteArray, name: String): String
}

internal const val SCREENSHOT_FOLDER = "MugenX"

private const val MAX_TITLE_LENGTH = 60

private val UnsafeInFileNames = Regex("""[\\/:*?"<>|\p{Cntrl}]+""")

internal fun screenshotName(title: String, episode: String?, positionMs: Long): String {
    val seconds = positionMs.coerceAtLeast(0L) / 1000
    val time = listOf(seconds / 3600, seconds / 60 % 60, seconds % 60).joinToString("-") { it.toString().padStart(2, '0') }
    val label = listOfNotNull(title, episode?.takeUnless { title.contains(it, ignoreCase = true) })
        .joinToString(" ")
        .replace(UnsafeInFileNames, " ")
        .replace(Regex("""\s+"""), " ")
        .trim(' ', '.')
        .take(MAX_TITLE_LENGTH)
        .dropLastWhile { it.isHighSurrogate() || it == ' ' }
        .ifEmpty { SCREENSHOT_FOLDER }
    return "$label $time"
}

internal fun FileSystem.freePngPath(folder: Path, name: String): Path =
    generateSequence(1) { it + 1 }
        .map { folder / if (it == 1) "$name.png" else "$name ($it).png" }
        .first { !exists(it) }
