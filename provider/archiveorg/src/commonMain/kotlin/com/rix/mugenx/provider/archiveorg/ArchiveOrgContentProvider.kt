package com.rix.mugenx.provider.archiveorg

import com.rix.mugenx.core.model.HomeSectionDef
import com.rix.mugenx.core.model.MediaDetails
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.model.MediaType
import com.rix.mugenx.core.model.PagedResult
import com.rix.mugenx.core.model.SearchQuery
import com.rix.mugenx.core.providerapi.ContentProvider
import com.rix.mugenx.core.providerapi.PROVIDER_API_VERSION
import com.rix.mugenx.core.providerapi.PlaybackSource
import com.rix.mugenx.core.providerapi.ProviderCapability
import com.rix.mugenx.core.providerapi.ProviderMetadata
import com.rix.mugenx.core.providerapi.SubtitleTrack

/**
 * Content provider for the Internet Archive public API, limited to feature-length public
 * domain films so the player can be exercised end to end with legally playable content.
 */

private const val PROVIDER_ID = "archiveorg"
private const val ROWS_PER_PAGE = 25

class ArchiveOrgContentProvider(
    private val api: ArchiveOrgApi,
) : ContentProvider {

    override val metadata = ProviderMetadata(
        id = PROVIDER_ID,
        displayName = "Internet Archive",
        capabilities = setOf(
            ProviderCapability.METADATA_SEARCH,
            ProviderCapability.DETAILS,
            ProviderCapability.STREAMING_LINKS,
            ProviderCapability.HOME_SECTIONS,
        ),
        apiVersion = PROVIDER_API_VERSION,
    )

    override suspend fun search(query: SearchQuery): PagedResult<MediaItem> {
        val response = api.search(
            query = "mediatype:(movies) AND (${query.text})",
            rows = ROWS_PER_PAGE,
            page = query.page,
        )
        return response.toPagedResult(query.page)
    }

    override suspend fun loadDetails(item: MediaItem): MediaDetails {
        val response = api.metadata(item.id)
        return MediaDetails(
            item = item,
            synopsis = response.metadata?.description,
            genres = emptyList(),
            cast = emptyList(),
        )
    }

    override suspend fun loadLinks(item: MediaItem): List<PlaybackSource> {
        val response = api.metadata(item.id)
        val playable = response.files.firstOrNull { it.name.endsWith(".mp4", ignoreCase = true) }
            ?: response.files.firstOrNull { it.name.endsWith(".ogv", ignoreCase = true) }
            ?: return listOf(PlaybackSource.Unplayable("Nessun file riproducibile trovato per questo titolo"))

        val mimeType = if (playable.name.endsWith(".mp4", ignoreCase = true)) "video/mp4" else "video/ogg"
        val subtitles = response.files
            .filter { it.name.endsWith(".srt", ignoreCase = true) || it.name.endsWith(".vtt", ignoreCase = true) }
            .map { subtitleFile ->
                SubtitleTrack(
                    uri = "https://archive.org/download/${item.id}/${subtitleFile.name}",
                    mimeType = if (subtitleFile.name.endsWith(".vtt", ignoreCase = true)) "text/vtt" else "application/x-subrip",
                    label = subtitleFile.name,
                )
            }
        return listOf(
            PlaybackSource.Media3Playable(
                uri = "https://archive.org/download/${item.id}/${playable.name}",
                mimeType = mimeType,
                subtitles = subtitles,
            ),
        )
    }

    override suspend fun homeSections(): List<HomeSectionDef> =
        listOf(HomeSectionDef(id = "${PROVIDER_ID}_features", title = "Film di pubblico dominio"))

    override suspend fun loadHomeSection(sectionId: String, page: Int): PagedResult<MediaItem> {
        if (sectionId != "${PROVIDER_ID}_features") return PagedResult(emptyList(), page, hasMore = false)
        val response = api.search(
            query = "mediatype:(movies) AND collection:(feature_films)",
            rows = ROWS_PER_PAGE,
            page = page,
        )
        return response.toPagedResult(page)
    }

    private fun ArchiveSearchResponse.toPagedResult(page: Int): PagedResult<MediaItem> {
        val items = response.docs.map { it.toMediaItem() }
        val hasMore = page * ROWS_PER_PAGE < response.numFound
        return PagedResult(items = items, page = page, hasMore = hasMore)
    }

    private fun ArchiveDoc.toMediaItem() = MediaItem(
        id = identifier,
        sourceProviderId = PROVIDER_ID,
        type = MediaType.MOVIE,
        title = title ?: identifier,
        posterUrl = "https://archive.org/services/img/$identifier",
        backdropUrl = null,
        year = year?.toIntOrNull(),
    )
}
