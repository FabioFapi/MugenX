package com.rix.mugenx.core.data.kitsu

import com.rix.mugenx.core.common.encodeUrlComponent
import com.rix.mugenx.core.common.ioDispatcher
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.resources.UiText
import com.rix.mugenx.core.resources.UiTextException
import io.ktor.client.HttpClient
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.header
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.content.TextContent
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okio.IOException
import org.jetbrains.compose.resources.StringResource

/**
 * Client for the Kitsu JSON:API (https://kitsu.io/api/edge): tokens from the account's email and
 * password or from a refresh token (Kitsu registers no apps, so there is no client id), the linked
 * user, an anime found by its MyAnimeList or AniList id with the user's list entry, creating,
 * editing and removing entries, and the user's whole anime list. Kitsu answers a write with a
 * rejected token with 403 and a JSON error; the same code without JSON comes from the protection in
 * front of the site and says nothing about the login. Errors are raised as KitsuException carrying
 * a user-facing message.
 */

class KitsuException(
    override val uiText: UiText,
    val unauthorized: Boolean = false,
) : IOException((uiText as? UiText.Raw)?.text ?: uiText.toString()), UiTextException {
    constructor(message: StringResource, unauthorized: Boolean = false) : this(UiText.Res(message), unauthorized)
}

class KitsuApi(
    private val client: HttpClient,
    private val json: Json,
) {
    internal suspend fun signIn(email: String, password: String): KitsuTokenDto = token(Res.string.kitsu_error_credentials) {
        put("grant_type", "password")
        put("username", email)
        put("password", password)
    }

    internal suspend fun refresh(refreshToken: String): KitsuTokenDto = token(Res.string.kitsu_error_expired) {
        put("grant_type", "refresh_token")
        put("refresh_token", refreshToken)
    }

    private suspend fun token(
        rejected: StringResource,
        body: JsonObjectBuilder.() -> Unit,
    ): KitsuTokenDto = withContext(ioDispatcher) {
        val response = client.request(TOKEN_URL) {
            method = HttpMethod.Post
            setBody(TextContent(buildJsonObject(body).toString(), ContentType.Application.Json))
        }
        val text = response.bodyAsText()
        when {
            response.status.value in 200..299 -> parse(text, response)
            response.status.value in 400..401 && "invalid_grant" in text -> throw KitsuException(rejected, unauthorized = true)
            else -> throw error(response, text)
        }
    }

    suspend fun viewer(token: String): KitsuUser {
        val user = get<KitsuListDto>(token, "users?filter[self]=true&fields[users]=name,avatar").data.firstOrNull()
        val id = user?.id?.toIntOrNull() ?: throw KitsuException(Res.string.kitsu_error_expired, unauthorized = true)
        return KitsuUser(id, user.attributes.name.orEmpty(), user.attributes.avatar?.let { it.medium ?: it.large ?: it.small })
    }

    suspend fun media(token: String, userId: Int, malId: Int?, aniListId: Int?): KitsuMedia? {
        val anime = malId?.let { anime(token, "myanimelist/anime", it) } ?: aniListId?.let { anime(token, "anilist/anime", it) } ?: return null
        val entry = get<KitsuListDto>(
            token,
            "library-entries?filter[userId]=$userId&filter[animeId]=${anime.id}&fields[libraryEntries]=$ENTRY_FIELDS",
        ).data.firstOrNull()
        return anime.toMedia(entry?.toEntry())
    }

    private suspend fun anime(token: String, site: String, id: Int): KitsuResourceDto? = get<KitsuListDto>(
        token,
        "mappings?filter[externalSite]=$site&filter[externalId]=$id&include=item&fields[anime]=$ANIME_FIELDS",
    ).included.firstOrNull { it.type == "anime" }

    suspend fun createEntry(
        token: String,
        userId: Int,
        animeId: Int,
        status: KitsuStatus,
        progress: Int?,
        score: Double?,
    ): KitsuEntry = send<KitsuSingleDto>(token, HttpMethod.Post, "library-entries") {
        put("type", "libraryEntries")
        putJsonObject("attributes") { attributes(status, progress, score, null) }
        putJsonObject("relationships") {
            relation("user", "users", userId)
            relation("anime", "anime", animeId)
        }
    }.data.toEntry()

    suspend fun updateEntry(
        token: String,
        entryId: String,
        status: KitsuStatus?,
        progress: Int?,
        score: Double?,
        rewatching: Boolean?,
    ): KitsuEntry = send<KitsuSingleDto>(token, HttpMethod.Patch, "library-entries/$entryId") {
        put("type", "libraryEntries")
        put("id", entryId)
        putJsonObject("attributes") { attributes(status, progress, score, rewatching) }
    }.data.toEntry()

    suspend fun deleteEntry(token: String, entryId: String) {
        withContext(ioDispatcher) {
            val response = call(token, HttpMethod.Delete, "library-entries/$entryId")
            if (response.status.value != 404) ensureOk(response)
        }
    }

    suspend fun animeList(token: String, userId: Int): List<KitsuListItem> {
        val items = mutableListOf<KitsuListItem>()
        for (page in 0 until MAX_PAGES) {
            val result = get<KitsuListDto>(
                token,
                "library-entries?filter[userId]=$userId&filter[kind]=anime&include=anime&sort=-updatedAt" +
                    "&fields[libraryEntries]=$ENTRY_FIELDS,anime&fields[anime]=$ANIME_FIELDS" +
                    "&page[limit]=$PAGE_SIZE&page[offset]=${page * PAGE_SIZE}",
            )
            val anime = result.included.associateBy { it.id }
            result.data.forEach { resource ->
                val entry = resource.toEntry()
                items += KitsuListItem(
                    media = anime[resource.relatedId("anime")]?.toMedia(entry) ?: return@forEach,
                    status = entry.status ?: return@forEach,
                    progress = entry.progress,
                    score = entry.score,
                )
            }
            if (result.data.size < PAGE_SIZE) break
        }
        return items.distinctBy { it.media.id }
    }

    private fun JsonObjectBuilder.attributes(
        status: KitsuStatus?,
        progress: Int?,
        score: Double?,
        rewatching: Boolean?,
    ) {
        status?.let { put("status", it.apiName) }
        progress?.let { put("progress", it) }
        score?.let { put("ratingTwenty", it.toRatingTwenty()) }
        rewatching?.let { put("reconsuming", it) }
    }

    private fun JsonObjectBuilder.relation(name: String, type: String, id: Int) {
        putJsonObject(name) {
            putJsonObject("data") {
                put("type", type)
                put("id", id.toString())
            }
        }
    }

    private suspend inline fun <reified T> get(token: String, path: String): T = withContext(ioDispatcher) {
        val response = call(token, HttpMethod.Get, path)
        parse(ensureOk(response), response)
    }

    private suspend inline fun <reified T> send(
        token: String,
        method: HttpMethod,
        path: String,
        noinline data: JsonObjectBuilder.() -> Unit,
    ): T = withContext(ioDispatcher) {
        val response = call(token, method, path, buildJsonObject { putJsonObject("data", data) })
        parse(ensureOk(response), response)
    }

    private suspend fun call(token: String, method: HttpMethod, path: String, body: JsonObject? = null): HttpResponse =
        client.request("$BASE_URL/${path.encodeQuery()}") {
            this.method = method
            bearer(token)
            header("Accept", JSON_API)
            body?.let { setBody(TextContent(it.toString(), ContentType.parse(JSON_API))) }
        }

    private fun String.encodeQuery(): String {
        if ('?' !in this) return this
        val query = substringAfter('?').split('&').joinToString("&") { part ->
            part.split('=', limit = 2).joinToString("=") { encodeUrlComponent(it) }
        }
        return "${substringBefore('?')}?$query"
    }

    private fun HttpRequestBuilder.bearer(token: String) {
        header("Authorization", "Bearer $token")
    }

    private inline fun <reified T> parse(text: String, response: HttpResponse): T =
        runCatching { json.decodeFromString<T>(text) }.getOrElse { throw invalid(response) }

    private suspend fun ensureOk(response: HttpResponse): String {
        val text = response.bodyAsText()
        if (response.status.value !in 200..299) throw error(response, text)
        return text
    }

    private fun error(response: HttpResponse, text: String): KitsuException = when (response.status.value) {
        401 -> KitsuException(Res.string.kitsu_error_expired, unauthorized = true)
        403 -> if (text.trimStart().startsWith("{")) KitsuException(Res.string.kitsu_error_expired, unauthorized = true) else invalid(response)
        429 -> KitsuException(Res.string.kitsu_error_rate_limited)
        else -> invalid(response)
    }

    private fun invalid(response: HttpResponse) = KitsuException(UiText.Res(Res.string.kitsu_error_invalid_response, response.status.value))

    private companion object {
        const val BASE_URL = "https://kitsu.io/api/edge"
        const val TOKEN_URL = "https://kitsu.io/api/oauth/token"
        const val JSON_API = "application/vnd.api+json"
        const val ENTRY_FIELDS = "status,progress,ratingTwenty,reconsuming"
        const val ANIME_FIELDS = "canonicalTitle,posterImage,episodeCount"
        const val PAGE_SIZE = 500
        const val MAX_PAGES = 20
    }
}
