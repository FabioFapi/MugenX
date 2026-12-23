package eu.kanade.tachiyomi.torrentutils

import eu.kanade.tachiyomi.torrentutils.model.TorrentInfo

/** Torrent support is not available in this app: torrent sources fail on this call. */
@Suppress("UNUSED_PARAMETER", "unused")
object TorrentUtils {
    suspend fun getTorrentInfo(url: String, title: String): TorrentInfo =
        throw UnsupportedOperationException("Torrents are not supported")
}
