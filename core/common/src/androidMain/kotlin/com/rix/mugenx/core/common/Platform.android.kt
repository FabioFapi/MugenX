package com.rix.mugenx.core.common

import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.MessageDigest
import java.text.Normalizer
import java.util.Locale
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

actual val currentPlatform: PlatformKind = PlatformKind.ANDROID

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

/** On Android the app language goes through AppCompatDelegate (per-app language), not the default locale. */
actual fun applyLocaleTag(tag: String?) = Unit

actual object AppLog {
    actual fun d(tag: String, message: String) {
        android.util.Log.d(tag, message)
    }

    actual fun w(tag: String, message: String, error: Throwable?) {
        android.util.Log.w(tag, message, error)
    }
}

actual fun <T> runBlockingCompat(block: suspend kotlinx.coroutines.CoroutineScope.() -> T): T =
    kotlinx.coroutines.runBlocking(block = block)

actual val systemFileSystem: okio.FileSystem get() = okio.FileSystem.SYSTEM
