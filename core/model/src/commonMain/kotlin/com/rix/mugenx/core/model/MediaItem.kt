package com.rix.mugenx.core.model

import kotlinx.serialization.Serializable

/**
 * Core content models shared by providers and UI: MediaItem (a lightweight reference to a
 * title, tied to the provider that produced it), MediaDetails, external ids, seasons, episodes,
 * Home sections, search queries, paged results and release calendar entries.
 */

@Serializable
enum class MediaType { MOVIE, TV_SHOW, EPISODE, ANIME }

@Serializable
data class MediaItem(
    val id: String,
    val sourceProviderId: String,
    val type: MediaType,
    val title: String,
    val posterUrl: String?,
    val backdropUrl: String?,
    val year: Int?,
    val badges: List<String> = emptyList(),
    val score: Double? = null,
)

data class MediaDetails(
    val item: MediaItem,
    val synopsis: String?,
    val genres: List<String>,
    val cast: List<String>,
    val seasons: List<Season> = emptyList(),
    val status: String? = null,
    val score: Double? = null,
    val recommendations: List<MediaItem> = emptyList(),
    val nextEpisodeAtEpochMillis: Long? = null,
    val externalIds: ExternalIds = ExternalIds(),
)

@Serializable
data class ExternalIds(
    val aniList: Int? = null,
    val myAnimeList: Int? = null,
    val tmdb: String? = null,
    val imdb: String? = null,
)

data class Season(
    val number: Int,
    val episodes: List<Episode>,
    val label: String? = null,
)

data class Episode(
    val item: MediaItem,
    val seasonNumber: Int,
    val episodeNumber: Int,
    val title: String? = null,
    val thumbnailUrl: String? = null,
    val synopsis: String? = null,
    val airDateEpochMillis: Long? = null,
    val runtimeMinutes: Int? = null,
    val isFiller: Boolean = false,
)

data class HomeSection(
    val id: String,
    val title: String,
    val items: List<MediaItem>,
    val providerId: String = "",
    val hasMore: Boolean = false,
    val ranked: Boolean = false,
)

data class HomeSectionDef(
    val id: String,
    val title: String,
)

data class SearchQuery(
    val text: String,
    val page: Int = 1,
    val filters: Map<String, Set<String>> = emptyMap(),
)

data class PagedResult<T>(
    val items: List<T>,
    val page: Int,
    val hasMore: Boolean,
)

@Serializable
data class ScheduledRelease(
    val item: MediaItem,
    val airingAtEpochMillis: Long,
    val hasTime: Boolean = true,
    val episodeNumber: Int? = null,
    val totalEpisodes: Int? = null,
    val note: String? = null,
)

fun isGenericEpisodeTitle(title: String, number: Int): Boolean =
    Regex("(episodio|episode|ep\\.?)\\s*0*$number", RegexOption.IGNORE_CASE).matches(title.trim())
