package com.rix.mugenx.core.player

import com.rix.mugenx.core.data.EpisodeDownloader
import com.rix.mugenx.core.data.ProviderAggregator
import com.rix.mugenx.core.model.Episode
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.providerapi.PlaybackSource

/**
 * Downloads a new episode found by the new episodes check: its first source that can be
 * downloaded, as the "Download" button of the details page does. An episode already downloaded
 * or downloading is left alone.
 */
class ProviderEpisodeDownloader(
    private val aggregator: ProviderAggregator,
    private val downloads: DownloadRepository,
) : EpisodeDownloader {

    override suspend fun download(series: MediaItem, episode: Episode): Boolean {
        val item = episode.item
        val key = DownloadMetadata.idFor(item.sourceProviderId, item.id)
        if (downloads.downloads.value.any { it.key == key && it.state != DownloadState.FAILED }) return true
        val playable = runCatching { aggregator.loadLinks(item) }.getOrDefault(emptyList())
            .filterIsInstance<PlaybackSource.Media3Playable>()
            .firstOrNull() ?: return false
        val code = "S${episode.seasonNumber}E${episode.episodeNumber}"
        downloads.download(
            providerId = item.sourceProviderId,
            itemId = item.id,
            uri = playable.uri,
            title = listOfNotNull("${series.title} · $code", episode.title).joinToString(" – "),
            mimeType = playable.mimeType,
            headers = playable.headers,
            posterUrl = item.posterUrl ?: series.posterUrl,
        )
        return true
    }
}
