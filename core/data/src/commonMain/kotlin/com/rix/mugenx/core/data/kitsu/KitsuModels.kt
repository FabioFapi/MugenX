package com.rix.mugenx.core.data.kitsu

import com.rix.mugenx.core.resources.*
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.jetbrains.compose.resources.StringResource
import kotlin.math.roundToInt

/**
 * Kitsu domain models (list status, linked user, list entries, media, list items) and the JSON:API
 * documents they come from. Kitsu keeps scores in twentieths (2 to 20, none when not rated); here
 * they are out of 10, in half points, with 0 for no score.
 */

enum class KitsuStatus(val apiName: String, val labelRes: StringResource) {
    WATCHING("current", Res.string.mal_status_watching),
    PLAN_TO_WATCH("planned", Res.string.mal_status_plan_to_watch),
    COMPLETED("completed", Res.string.mal_status_completed),
    ON_HOLD("on_hold", Res.string.mal_status_on_hold),
    DROPPED("dropped", Res.string.mal_status_dropped),
    ;

    companion object {
        fun fromApiName(name: String?): KitsuStatus? = entries.firstOrNull { it.apiName == name }
    }
}

data class KitsuUser(val id: Int, val name: String, val avatarUrl: String?)

data class KitsuEntry(
    val id: String,
    val status: KitsuStatus?,
    val progress: Int,
    val score: Double,
    val isRewatching: Boolean = false,
)

data class KitsuMedia(
    val id: Int,
    val title: String,
    val coverUrl: String?,
    val episodes: Int?,
    val entry: KitsuEntry?,
)

data class KitsuListItem(
    val media: KitsuMedia,
    val status: KitsuStatus,
    val progress: Int,
    val score: Double,
)

@Serializable
internal data class KitsuTokenDto(
    @SerialName("access_token") val accessToken: String,
    @SerialName("refresh_token") val refreshToken: String? = null,
    @SerialName("expires_in") val expiresIn: Long? = null,
)

@Serializable
internal data class KitsuImageDto(val small: String? = null, val medium: String? = null, val large: String? = null)

@Serializable
internal data class KitsuAttributesDto(
    val name: String? = null,
    val avatar: KitsuImageDto? = null,
    val canonicalTitle: String? = null,
    val posterImage: KitsuImageDto? = null,
    val episodeCount: Int? = null,
    val status: String? = null,
    val progress: Int? = null,
    val ratingTwenty: Int? = null,
    val reconsuming: Boolean? = null,
)

@Serializable
internal data class KitsuRelationshipDto(val data: JsonElement? = null)

@Serializable
internal data class KitsuResourceDto(
    val id: String,
    val type: String = "",
    val attributes: KitsuAttributesDto = KitsuAttributesDto(),
    val relationships: Map<String, KitsuRelationshipDto> = emptyMap(),
) {
    fun relatedId(name: String): String? = (relationships[name]?.data as? JsonObject)?.get("id")?.jsonPrimitive?.content
}

@Serializable
internal data class KitsuListDto(
    val data: List<KitsuResourceDto> = emptyList(),
    val included: List<KitsuResourceDto> = emptyList(),
)

@Serializable
internal data class KitsuSingleDto(val data: KitsuResourceDto)

internal fun KitsuResourceDto.toEntry() = KitsuEntry(
    id = id,
    status = KitsuStatus.fromApiName(attributes.status),
    progress = attributes.progress ?: 0,
    score = (attributes.ratingTwenty ?: 0) / 2.0,
    isRewatching = attributes.reconsuming == true,
)

internal fun KitsuResourceDto.toMedia(entry: KitsuEntry?): KitsuMedia? {
    val animeId = id.toIntOrNull() ?: return null
    return KitsuMedia(
        id = animeId,
        title = attributes.canonicalTitle?.ifBlank { null } ?: "Anime $id",
        coverUrl = attributes.posterImage?.let { it.medium ?: it.large ?: it.small },
        episodes = attributes.episodeCount?.takeIf { it > 0 },
        entry = entry,
    )
}

internal fun Double.toRatingTwenty(): Int? = (this * 2).roundToInt().takeIf { it > 0 }?.coerceIn(2, 20)
