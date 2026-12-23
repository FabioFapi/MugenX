package com.rix.mugenx.core.providerapi

import com.rix.mugenx.core.model.HomeSectionDef
import com.rix.mugenx.core.model.ProviderCatalog
import com.rix.mugenx.core.model.MediaDetails
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.model.PagedResult
import com.rix.mugenx.core.model.ScheduledRelease
import com.rix.mugenx.core.model.SearchQuery

/**
 * Contract between the app and content providers (built in or loaded as plugins):
 * metadata and capabilities, search, Home sections, details, playback sources, subtitles and
 * the release calendar. PROVIDER_API_VERSION lets the loader reject plugins compiled against
 * another version.
 *
 * History:
 * - 3: release calendar (RELEASE_CALENDAR, releaseCalendar).
 * - 4: richer episodes (thumbnail, synopsis, runtime, filler), search filters
 *   (searchFilters, SearchQuery.filters), quality on Media3Playable, provider settings
 *   (settings, onSettingsChanged). Every new member
 *   has a default, so adapting a plugin only needs the new API snapshot and version number.
 * - 5: the app became MugenX: every API package moved from com.rix.composestream to
 *   com.rix.mugenx (no other change). Plugins need the new API snapshot and recompiling.
 * - 6: catalog (catalog, ProviderCatalog, CatalogNode). Plugins built for 5 still load: the new
 *   member has a default (a JVM default method), so they simply have no catalog of their own.
 */

const val PROVIDER_API_VERSION = 6

const val MIN_PROVIDER_API_VERSION = 5

fun isSupportedProviderApi(version: Int): Boolean = version in MIN_PROVIDER_API_VERSION..PROVIDER_API_VERSION

enum class ProviderCapability { METADATA_SEARCH, DETAILS, STREAMING_LINKS, HOME_SECTIONS, RELEASE_CALENDAR }

data class ProviderMetadata(
    val id: String,
    val displayName: String,
    val capabilities: Set<ProviderCapability>,
    val requiresApiKey: Boolean = false,
    val apiVersion: Int,
)

data class SubtitleTrack(
    val uri: String,
    val mimeType: String,
    val language: String? = null,
    val label: String? = null,
)

sealed interface PlaybackSource {
    data class Media3Playable(
        val uri: String,
        val mimeType: String?,
        val headers: Map<String, String> = emptyMap(),
        val subtitles: List<SubtitleTrack> = emptyList(),
        val label: String? = null,
        val quality: Int? = null,
        val isDub: Boolean? = null,
    ) : PlaybackSource {
        @Deprecated("Binary compatibility with plugins built without isDub", level = DeprecationLevel.HIDDEN)
        constructor(
            uri: String,
            mimeType: String?,
            headers: Map<String, String> = emptyMap(),
            subtitles: List<SubtitleTrack> = emptyList(),
            label: String? = null,
            quality: Int? = null,
        ) : this(uri, mimeType, headers, subtitles, label, quality, null)

        @Deprecated("Binary compatibility with plugins built without isDub", level = DeprecationLevel.HIDDEN)
        fun copy(
            uri: String = this.uri,
            mimeType: String? = this.mimeType,
            headers: Map<String, String> = this.headers,
            subtitles: List<SubtitleTrack> = this.subtitles,
            label: String? = this.label,
            quality: Int? = this.quality,
        ): Media3Playable = copy(uri, mimeType, headers, subtitles, label, quality, isDub)
    }

    data class ExternalApp(val intentUri: String, val label: String) : PlaybackSource

    data class Unplayable(val reason: String) : PlaybackSource
}

interface ContentProvider {
    val metadata: ProviderMetadata

    fun attach(context: ProviderContext) {}

    suspend fun search(query: SearchQuery): PagedResult<MediaItem>

    suspend fun loadDetails(item: MediaItem): MediaDetails

    suspend fun loadLinks(item: MediaItem): List<PlaybackSource>

    fun searchFilters(): List<SearchFilter> = emptyList()

    fun settings(): List<ProviderSetting> = emptyList()

    fun onSettingsChanged() {}

    suspend fun homeSections(): List<HomeSectionDef> = emptyList()

    suspend fun loadHomeSection(sectionId: String, page: Int): PagedResult<MediaItem> =
        PagedResult(emptyList(), page, hasMore = false)

    suspend fun releaseCalendar(fromEpochMillis: Long, toEpochMillis: Long): List<ScheduledRelease> = emptyList()

    suspend fun catalog(): ProviderCatalog? = null
}
