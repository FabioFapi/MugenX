package com.rix.mugenx.core.data.myanimelist

import com.rix.mugenx.core.resources.*
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import org.jetbrains.compose.resources.StringResource

/**
 * MyAnimeList domain models (list status, linked user, list entries, media, list items, public
 * score) and the JSON of its API v2.
 */

data class MyAnimeListConfig(val clientId: String = "")

enum class MyAnimeListStatus(val apiName: String, val labelRes: StringResource) {
    WATCHING("watching", Res.string.mal_status_watching),
    PLAN_TO_WATCH("plan_to_watch", Res.string.mal_status_plan_to_watch),
    COMPLETED("completed", Res.string.mal_status_completed),
    ON_HOLD("on_hold", Res.string.mal_status_on_hold),
    DROPPED("dropped", Res.string.mal_status_dropped),
    ;

    companion object {
        fun fromApiName(name: String?): MyAnimeListStatus? = entries.firstOrNull { it.apiName == name }
    }
}

data class MyAnimeListUser(val id: Int, val name: String, val avatarUrl: String?)

data class MyAnimeListEntry(
    val status: MyAnimeListStatus?,
    val progress: Int,
    val score: Int,
    val isRewatching: Boolean = false,
)

data class MyAnimeListMedia(
    val id: Int,
    val title: String,
    val coverUrl: String?,
    val episodes: Int?,
    val entry: MyAnimeListEntry?,
)

data class MyAnimeListListItem(
    val media: MyAnimeListMedia,
    val status: MyAnimeListStatus,
    val progress: Int,
    val score: Int,
)

data class MyAnimeListScore(val id: Int, val mean: Double?, val scoringUsers: Int) {
    val pageUrl: String get() = "https://myanimelist.net/anime/$id"
}

@Serializable
internal data class MalTokenDto(
    @SerialName("access_token") val accessToken: String,
    @SerialName("refresh_token") val refreshToken: String? = null,
    @SerialName("expires_in") val expiresIn: Long? = null,
)

@Serializable
internal data class MalUserDto(val id: Int, val name: String = "", val picture: String? = null)

@Serializable
internal data class MalPictureDto(val medium: String? = null, val large: String? = null)

@Serializable
internal data class MalListStatusDto(
    val status: String? = null,
    val score: Int = 0,
    @SerialName("num_episodes_watched") val episodesWatched: Int = 0,
    @SerialName("is_rewatching") val isRewatching: Boolean = false,
)

@Serializable
internal data class MalAnimeDto(
    val id: Int,
    val title: String = "",
    @SerialName("main_picture") val mainPicture: MalPictureDto? = null,
    @SerialName("num_episodes") val numEpisodes: Int? = null,
    val mean: Double? = null,
    @SerialName("num_scoring_users") val numScoringUsers: Int? = null,
    @SerialName("my_list_status") val myListStatus: MalListStatusDto? = null,
)

@Serializable
internal data class MalListNodeDto(
    val node: MalAnimeDto,
    @SerialName("list_status") val listStatus: MalListStatusDto? = null,
)

@Serializable
internal data class MalPagingDto(val next: String? = null)

@Serializable
internal data class MalListPageDto(
    val data: List<MalListNodeDto> = emptyList(),
    val paging: MalPagingDto? = null,
)

internal fun MalListStatusDto.toEntry() = MyAnimeListEntry(
    status = MyAnimeListStatus.fromApiName(status),
    progress = episodesWatched,
    score = score,
    isRewatching = isRewatching,
)

internal fun MalAnimeDto.toMedia() = MyAnimeListMedia(
    id = id,
    title = title.ifBlank { "Anime $id" },
    coverUrl = mainPicture?.large ?: mainPicture?.medium,
    episodes = numEpisodes?.takeIf { it > 0 },
    entry = myListStatus?.takeIf { it.status != null }?.toEntry(),
)
