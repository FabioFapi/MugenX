package com.rix.mugenx.core.player

import kotlinx.coroutines.flow.StateFlow

/**
 * A download as the app shows it: title data, simplified state, progress and size. Downloads
 * being removed are left out. [key] identifies the title (provider and item) also for downloads
 * saved by older versions, whose id is the stream URL.
 */

enum class DownloadState { QUEUED, DOWNLOADING, PAUSED, COMPLETED, FAILED }

data class DownloadInfo(
    val id: String,
    val uri: String,
    val mimeType: String?,
    val metadata: DownloadMetadata?,
    val state: DownloadState,
    val percent: Int,
    val bytes: Long,
) {
    val key: String get() = metadata?.let { DownloadMetadata.idFor(it.providerId, it.itemId) } ?: id
    val title: String get() = metadata?.title ?: uri
}

interface DownloadRepository {
    val downloads: StateFlow<List<DownloadInfo>>

    fun download(
        providerId: String,
        itemId: String,
        uri: String,
        title: String,
        mimeType: String? = null,
        headers: Map<String, String> = emptyMap(),
        posterUrl: String? = null,
    )

    fun pause(id: String)

    fun resume(id: String)

    fun retry(id: String)

    fun remove(id: String)

    fun freeBytes(): Long
}

interface CacheRepository {
    fun sizeBytes(): Long

    fun clear()
}
