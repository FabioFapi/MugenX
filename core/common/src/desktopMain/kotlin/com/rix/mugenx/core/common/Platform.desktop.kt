package com.rix.mugenx.core.common

import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.MessageDigest
import java.text.Normalizer
import java.util.Locale
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

actual val currentPlatform: PlatformKind = PlatformKind.DESKTOP

actual fun currentTimeMillis(): Long = System.currentTimeMillis()

actual val ioDispatcher: CoroutineDispatcher get() = Dispatchers.IO

actual fun formatDecimal(value: Double, decimals: Int): String =
    String.format(Locale.getDefault(), "%.${decimals}f", value)

actual fun formatSignedDecimal(value: Double, decimals: Int): String =
    String.format(Locale.getDefault(), "%+.${decimals}f", value)

private val combiningMarks = Regex("\\p{Mn}+")

actual fun normalizeForSearch(text: String): String =
    Normalizer.normalize(text, Normalizer.Form.NFD).replace(combiningMarks, "").lowercase(Locale.ROOT)

actual fun currentLocaleTag(): String = Locale.getDefault().toLanguageTag()

actual fun languageDisplayName(languageCode: String): String =
    Locale.forLanguageTag(languageCode).getDisplayLanguage(Locale.getDefault())
        .replaceFirstChar { it.titlecase(Locale.getDefault()) }
        .ifBlank { languageCode }

actual fun sha256Hex(bytes: ByteArray): String =
    MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

actual fun hostOf(url: String): String? = runCatching { URI(url).host }.getOrNull()

actual fun encodeUrlComponent(value: String): String = URLEncoder.encode(value, Charsets.UTF_8.name())

actual fun decodeUrlComponent(value: String): String = URLDecoder.decode(value, Charsets.UTF_8.name())

private val systemLocale: Locale = Locale.getDefault()

/** Desktop language setting: changes the JVM default locale, read by Compose resources and the formatters. */
actual fun applyLocaleTag(tag: String?) {
    Locale.setDefault(if (tag.isNullOrBlank()) systemLocale else Locale.forLanguageTag(tag))
}

actual object AppLog {
    actual fun d(tag: String, message: String) {
        val line = "D/$tag: $message"
        println(line)
        DesktopLogBuffer.add(line)
    }

    actual fun w(tag: String, message: String, error: Throwable?) {
        val line = "W/$tag: $message" + (error?.let { " (${it::class.simpleName}: ${it.message})" } ?: "")
        System.err.println(line)
        error?.printStackTrace()
        DesktopLogBuffer.add(line)
    }
}

object DesktopLogBuffer {
    private const val MAX_LINES = 500
    private val lines = ArrayDeque<String>()

    @Synchronized
    fun add(line: String) {
        lines.addLast(line)
        while (lines.size > MAX_LINES) lines.removeFirst()
    }

    @Synchronized
    fun text(): String = lines.joinToString("\n")
}

actual fun <T> runBlockingCompat(block: suspend kotlinx.coroutines.CoroutineScope.() -> T): T =
    kotlinx.coroutines.runBlocking(block = block)

actual val systemFileSystem: okio.FileSystem get() = okio.FileSystem.SYSTEM
