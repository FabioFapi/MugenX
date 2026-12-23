package com.rix.mugenx.core.common

import kotlinx.coroutines.CoroutineDispatcher
import okio.Path

/**
 * Platform services that have no multiplatform library equivalent: which platform the app runs
 * on, wall-clock time, a dispatcher for blocking I/O, logging, locale-aware formatting and text
 * normalization. Android and desktop (Linux, Windows, macOS) both run on a JVM, so the actuals
 * use the same Java APIs; they stay separate so that commonMain never depends on the JVM.
 */

enum class PlatformKind { ANDROID, DESKTOP }

expect val currentPlatform: PlatformKind

val isAndroid: Boolean get() = currentPlatform == PlatformKind.ANDROID
val isDesktop: Boolean get() = currentPlatform == PlatformKind.DESKTOP

expect fun currentTimeMillis(): Long

expect val ioDispatcher: CoroutineDispatcher

expect fun formatDecimal(value: Double, decimals: Int): String

expect fun formatSignedDecimal(value: Double, decimals: Int): String

expect fun normalizeForSearch(text: String): String

expect fun currentLocaleTag(): String

expect fun applyLocaleTag(tag: String?)

expect fun languageDisplayName(languageCode: String): String

expect fun sha256Hex(bytes: ByteArray): String

expect fun hostOf(url: String): String?

expect fun encodeUrlComponent(value: String): String

expect fun decodeUrlComponent(value: String): String

expect object AppLog {
    fun d(tag: String, message: String)
    fun w(tag: String, message: String, error: Throwable? = null)
}

data class AppPaths(val files: Path, val cache: Path, val downloads: Path)

expect fun <T> runBlockingCompat(block: suspend kotlinx.coroutines.CoroutineScope.() -> T): T

expect val systemFileSystem: okio.FileSystem

fun formatFileSize(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    val units = listOf("KB", "MB", "GB", "TB")
    var value = bytes / 1024.0
    var unit = 0
    while (value >= 1024 && unit < units.lastIndex) {
        value /= 1024
        unit++
    }
    return "${formatDecimal(value, if (value < 10) 1 else 0)} ${units[unit]}"
}
