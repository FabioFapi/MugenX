package com.rix.mugenx.core.player

import com.rix.mugenx.core.common.AppLog
import com.rix.mugenx.core.common.AppPaths
import com.rix.mugenx.core.network.SettingsRepository
import java.io.File
import java.io.RandomAccessFile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Desktop downloads, stored in the folder chosen in the settings (AppPaths.downloads by default)
 * with the stream headers; the list is kept in a JSON index in AppPaths.downloads. Each download
 * remembers its folder, so changing the setting only moves the next ones.
 *  - Progressive files (mp4, mkv…): one file over HTTP, resumable with Range requests.
 *  - HLS (.m3u8, or an HLS mime type, or a response that turns out to be a playlist): a local
 *    copy in its own folder ([HlsDownloader]: best variant, its audio tracks, AES-128 decrypted),
 *    played by libmpv from `index.m3u8`; resumable segment by segment.
 *  - DASH (.mpd) is not supported and fails (on Android Media3 downloads it).
 */
class DesktopDownloadRepository(
    private val client: OkHttpClient,
    private val paths: AppPaths,
    private val streamHeaders: StreamHeaders,
    private val settings: SettingsRepository,
) : DownloadRepository {

    @Serializable
    private data class Entry(
        val id: String,
        val uri: String,
        val mimeType: String?,
        val metadata: DownloadMetadata?,
        val state: DownloadState,
        val bytes: Long = 0,
        val totalBytes: Long = -1,
        val fileName: String,
        val startedAtEpochMillis: Long,
        val segments: Int = 0,
        val segmentsTotal: Int = 0,
        val folder: String? = null,
    )

    private val json = Json { ignoreUnknownKeys = true }
    private val dir: File get() = paths.downloads.toFile().apply { mkdirs() }
    private val indexFile: File get() = File(dir, "index.json")

    private fun targetFolder(): String? = settings.preferences.value.downloadFolder
        ?.let(::File)
        ?.takeIf { (it.isDirectory || it.mkdirs()) && it.canWrite() && it.absoluteFile != dir.absoluteFile }
        ?.absolutePath

    private fun fileOf(entry: Entry): File = File(entry.folder?.let(::File) ?: dir, entry.fileName)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val running = mutableMapOf<String, Job>()
    private val semaphore = Semaphore(settings.preferences.value.maxParallelDownloads.coerceIn(1, 5))
    private val hls = HlsDownloader(client)

    private val entries = MutableStateFlow(loadIndex())
    private val _downloads = MutableStateFlow(entries.value.toInfos())
    override val downloads: StateFlow<List<DownloadInfo>> = _downloads.asStateFlow()

    init {
        entries.value.filter { it.state == DownloadState.DOWNLOADING || it.state == DownloadState.QUEUED }
            .forEach { start(it.copy(state = DownloadState.QUEUED)) }
    }

    fun localFileFor(uri: String): String? =
        entries.value.firstOrNull { it.uri == uri && it.state == DownloadState.COMPLETED }
            ?.let(::fileOf)?.takeIf { it.exists() }?.absolutePath

    override fun download(
        providerId: String,
        itemId: String,
        uri: String,
        title: String,
        mimeType: String?,
        headers: Map<String, String>,
        posterUrl: String?,
    ) {
        streamHeaders.register(uri, headers)
        val id = DownloadMetadata.idFor(providerId, itemId)
        val entry = Entry(
            id = id,
            uri = uri,
            mimeType = mimeType,
            metadata = DownloadMetadata(providerId, itemId, title, posterUrl, headers),
            state = DownloadState.QUEUED,
            fileName = if (isHls(uri, mimeType)) hlsFileName(id) else progressiveFileName(id, uri),
            startedAtEpochMillis = System.currentTimeMillis(),
            folder = targetFolder(),
        )
        start(entry)
    }

    override fun pause(id: String) {
        running.remove(id)?.cancel()
        modify(id) { it.copy(state = DownloadState.PAUSED) }
    }

    override fun resume(id: String) {
        entries.value.firstOrNull { it.id == id }?.let { start(it.copy(state = DownloadState.QUEUED)) }
    }

    override fun retry(id: String) = resume(id)

    override fun remove(id: String) {
        running.remove(id)?.cancel()
        val entry = entries.value.firstOrNull { it.id == id } ?: return
        val file = fileOf(entry)
        if (entry.isHlsCopy) file.parentFile.deleteRecursively() else file.delete()
        entries.update { list -> list.filterNot { it.id == id } }
        persist()
    }

    override fun freeBytes(): Long = runCatching { (targetFolder()?.let(::File) ?: dir).usableSpace }.getOrDefault(0L)

    private fun start(entry: Entry) {
        running.remove(entry.id)?.cancel()
        entries.update { list -> list.filterNot { it.id == entry.id } + entry }
        persist()
        running[entry.id] = scope.launch {
            semaphore.withPermit { transfer(entry.id) }
        }
    }

    private suspend fun transfer(id: String) {
        val entry = entries.value.firstOrNull { it.id == id } ?: return
        val dash = entry.mimeType?.contains("dash", ignoreCase = true) == true ||
            entry.uri.substringBefore('?').endsWith(".mpd")
        if (dash) {
            AppLog.w(TAG, "download $id: DASH is not supported on desktop")
            modify(id) { it.copy(state = DownloadState.FAILED) }
            running.remove(id)
            return
        }
        if (entry.isHlsCopy) {
            transferHls(entry)
            return
        }
        val file = fileOf(entry)
        val existing = if (file.exists()) file.length() else 0L
        modify(id) { it.copy(state = DownloadState.DOWNLOADING, bytes = existing) }
        runCatching {
            val headers = entry.metadata?.headers.orEmpty() + streamHeaders.headersFor(entry.uri)
            val request = Request.Builder().url(entry.uri)
                .apply { headers.forEach { (k, v) -> header(k, v) } }
                .apply { if (existing > 0) header("Range", "bytes=$existing-") }
                .build()
            val isPlaylist = client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw IllegalStateException("HTTP ${response.code}")
                if (response.header("Content-Type").orEmpty().contains("mpegurl", ignoreCase = true)) return@use true
                val append = existing > 0 && response.code == 206
                val body = response.body
                val total = body.contentLength().takeIf { it > 0 }?.let { if (append) it + existing else it } ?: -1L
                var done = if (append) existing else 0L
                RandomAccessFile(file, "rw").use { out ->
                    if (!append) out.setLength(0)
                    out.seek(done)
                    body.byteStream().use { input ->
                        val buffer = ByteArray(64 * 1024)
                        var lastReport = 0L
                        while (true) {
                            kotlin.coroutines.coroutineContext.ensureActive()
                            val n = input.read(buffer)
                            if (n < 0) break
                            out.write(buffer, 0, n)
                            done += n
                            if (done - lastReport > 512 * 1024) {
                                lastReport = done
                                val current = done
                                modify(id, persist = false) { it.copy(bytes = current, totalBytes = total) }
                            }
                        }
                    }
                }
                modify(id) { it.copy(state = DownloadState.COMPLETED, bytes = done, totalBytes = done) }
                false
            }
            if (isPlaylist) {
                file.delete()
                modify(id) { it.copy(fileName = hlsFileName(id), bytes = 0, totalBytes = -1) }
                entries.value.firstOrNull { it.id == id }?.let { transferHls(it) }
                return
            }
        }.onFailure { error ->
            if (error is kotlinx.coroutines.CancellationException) throw error
            AppLog.w(TAG, "download $id failed", error)
            modify(id) { it.copy(state = DownloadState.FAILED) }
        }
        running.remove(id)
    }

    private suspend fun transferHls(entry: Entry) {
        val id = entry.id
        val folder = fileOf(entry).parentFile
        modify(id) { it.copy(state = DownloadState.DOWNLOADING) }
        runCatching {
            val headers = entry.metadata?.headers.orEmpty() + streamHeaders.headersFor(entry.uri)
            var lastReport = 0
            hls.download(entry.uri, headers, folder) { done, total, bytes ->
                if (done == total || done - lastReport >= HLS_REPORT_EVERY) {
                    lastReport = done
                    modify(id, persist = false) { it.copy(segments = done, segmentsTotal = total, bytes = bytes) }
                }
            }
            modify(id) { it.copy(state = DownloadState.COMPLETED, totalBytes = it.bytes) }
        }.onFailure { error ->
            if (error is kotlinx.coroutines.CancellationException) throw error
            AppLog.w(TAG, "HLS download $id failed", error)
            modify(id) { it.copy(state = DownloadState.FAILED) }
        }
        running.remove(id)
    }

    private val Entry.isHlsCopy: Boolean get() = fileName.endsWith("/" + HlsDownloader.INDEX)

    private fun safeName(id: String) = id.replace(Regex("[^A-Za-z0-9._-]"), "_")

    private fun hlsFileName(id: String) = safeName(id) + "/" + HlsDownloader.INDEX

    private fun progressiveFileName(id: String, uri: String): String {
        val extension = uri.substringBefore('?').substringBefore('#').substringAfterLast('/')
            .substringAfterLast('.', "").lowercase()
            .takeIf { it.length in 2..4 && it.all(Char::isLetterOrDigit) } ?: "mp4"
        return safeName(id) + "." + extension
    }

    private fun isHls(uri: String, mimeType: String?): Boolean =
        mimeType?.contains("mpegurl", ignoreCase = true) == true ||
            uri.substringBefore('?').endsWith(".m3u8", ignoreCase = true)

    private fun modify(id: String, persist: Boolean = true, change: (Entry) -> Entry) {
        entries.update { list -> list.map { if (it.id == id) change(it) else it } }
        _downloads.value = entries.value.toInfos()
        if (persist) persist()
    }

    private fun List<Entry>.toInfos(): List<DownloadInfo> = sortedByDescending { it.startedAtEpochMillis }.map { e ->
        DownloadInfo(
            id = e.id,
            uri = e.uri,
            mimeType = e.mimeType,
            metadata = e.metadata,
            state = e.state,
            percent = when {
                e.state == DownloadState.COMPLETED -> 100
                e.segmentsTotal > 0 -> ((e.segments * 100L) / e.segmentsTotal).toInt().coerceIn(0, 100)
                e.totalBytes > 0 -> ((e.bytes * 100) / e.totalBytes).toInt().coerceIn(0, 100)
                else -> 0
            },
            bytes = e.bytes,
        )
    }

    @Synchronized
    private fun persist() {
        _downloads.value = entries.value.toInfos()
        runCatching { indexFile.writeText(json.encodeToString(entries.value)) }
            .onFailure { AppLog.w(TAG, "download index not saved", it) }
    }

    private fun loadIndex(): List<Entry> =
        runCatching { json.decodeFromString<List<Entry>>(indexFile.readText()) }.getOrDefault(emptyList())

    private companion object {
        const val TAG = "DesktopDownloads"
        const val HLS_REPORT_EVERY = 5
    }
}

class NoStreamCacheRepository : CacheRepository {
    override fun sizeBytes(): Long = 0L
    override fun clear() = Unit
}
