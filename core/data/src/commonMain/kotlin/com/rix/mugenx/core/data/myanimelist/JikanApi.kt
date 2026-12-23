package com.rix.mugenx.core.data.myanimelist

import com.rix.mugenx.core.common.ioDispatcher
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okio.IOException

/**
 * MyAnimeList's reviews through Jikan (https://api.jikan.moe/v4), a public REST API: MyAnimeList's
 * own API (MyAnimeListApi) has none. It needs no key and no account, so reviews show even in a
 * build without a MyAnimeList client id. Jikan answers 3 requests a second at most; the details
 * ask once per title, and the repository keeps the answer for the session.
 */
class JikanApi(
    private val client: HttpClient,
    private val json: Json,
) {
    suspend fun reviews(malId: Int): JikanReviews? = withContext(ioDispatcher) {
        val response = client.get("$BASE_URL/anime/$malId/reviews?page=1")
        val code = response.status.value
        when {
            code == 404 -> null
            code !in 200..299 -> throw IOException("Jikan answered $code")
            else -> parseReviews(json, response.bodyAsText())
        }
    }

    private companion object {
        const val BASE_URL = "https://api.jikan.moe/v4"
    }
}

data class JikanReview(
    val id: Int,
    val author: String,
    val avatarUrl: String?,
    val score: Int?,
    val text: String,
    val dateIso: String?,
    val url: String?,
)

data class JikanReviews(val total: Int, val reviews: List<JikanReview>)

internal fun parseReviews(json: Json, text: String): JikanReviews {
    val page = json.decodeFromString<JikanReviewPageDto>(text)
    val reviews = page.data
        .filter { !it.isSpoiler && it.review.isNotBlank() }
        .map { dto ->
            JikanReview(
                id = dto.id,
                author = dto.user?.username.orEmpty(),
                avatarUrl = dto.user?.images?.jpg?.imageUrl?.takeIf { it.isNotBlank() },
                score = dto.score?.takeIf { it > 0 },
                text = dto.review,
                dateIso = dto.date,
                url = dto.url,
            )
        }
    return JikanReviews(total = maxOf(page.pagination?.items?.total ?: 0, reviews.size), reviews = reviews)
}

@Serializable
internal data class JikanReviewPageDto(
    val data: List<JikanReviewDto> = emptyList(),
    val pagination: JikanPaginationDto? = null,
)

@Serializable
internal data class JikanPaginationDto(val items: JikanItemsDto? = null)

@Serializable
internal data class JikanItemsDto(val total: Int = 0)

@Serializable
internal data class JikanReviewDto(
    @SerialName("mal_id") val id: Int = 0,
    val url: String? = null,
    val date: String? = null,
    val review: String = "",
    val score: Int? = null,
    @SerialName("is_spoiler") val isSpoiler: Boolean = false,
    val user: JikanUserDto? = null,
)

@Serializable
internal data class JikanUserDto(
    val username: String = "",
    val images: JikanImagesDto? = null,
)

@Serializable
internal data class JikanImagesDto(val jpg: JikanImageDto? = null)

@Serializable
internal data class JikanImageDto(@SerialName("image_url") val imageUrl: String? = null)
