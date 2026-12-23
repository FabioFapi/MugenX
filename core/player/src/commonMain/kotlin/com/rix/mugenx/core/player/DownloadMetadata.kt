package com.rix.mugenx.core.player

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Title data stored inside each Media3 download request: what was downloaded, its poster, and the
 * HTTP headers the stream needs, so an unfinished download can resume after the app restarts.
 * Stored as JSON; downloads saved by older versions used three fields separated by \u0001.
 */

@Serializable
data class DownloadMetadata(
    val providerId: String,
    val itemId: String,
    val title: String,
    val posterUrl: String? = null,
    val headers: Map<String, String> = emptyMap(),
) {
    fun encode(): ByteArray = json.encodeToString(serializer(), this).encodeToByteArray()

    companion object {
        private const val LEGACY_SEPARATOR = "\u0001"
        private val json = Json { ignoreUnknownKeys = true }

        fun decode(bytes: ByteArray): DownloadMetadata? {
            val text = bytes.decodeToString()
            if (text.startsWith("{")) return runCatching { json.decodeFromString(serializer(), text) }.getOrNull()
            val parts = text.split(LEGACY_SEPARATOR)
            if (parts.size != 3) return null
            return DownloadMetadata(providerId = parts[0], itemId = parts[1], title = parts[2])
        }

        fun idFor(providerId: String, itemId: String): String = "$providerId:$itemId"
    }
}
