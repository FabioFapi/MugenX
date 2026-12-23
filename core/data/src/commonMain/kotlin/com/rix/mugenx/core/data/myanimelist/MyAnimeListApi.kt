package com.rix.mugenx.core.data.myanimelist

import com.rix.mugenx.core.common.ioDispatcher
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.resources.UiText
import com.rix.mugenx.core.resources.UiTextException
import io.ktor.client.HttpClient
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.delete
import io.ktor.client.request.forms.FormDataContent
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.Parameters
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okio.IOException
import org.jetbrains.compose.resources.StringResource

/**
 * REST client for MyAnimeList API v2 (https://api.myanimelist.net/v2): OAuth tokens (PKCE),
 * the linked user, an anime with the user's list status, editing and removing list entries,
 * the user's whole anime list and, without an account (client id only), an anime's public
 * score. Errors are raised as MyAnimeListException carrying a user-facing message.
 */

class MyAnimeListException(
    override val uiText: UiText,
    val unauthorized: Boolean = false,
    val notFound: Boolean = false,
) : IOException((uiText as? UiText.Raw)?.text ?: uiText.toString()), UiTextException {
    constructor(message: StringResource, unauthorized: Boolean = false) : this(UiText.Res(message), unauthorized)
}

class MyAnimeListApi(
    private val client: HttpClient,
    private val json: Json,
    private val config: MyAnimeListConfig,
) {
    val enabled: Boolean get() = config.clientId.isNotBlank()

    val clientId: String get() = config.clientId

    internal suspend fun exchangeCode(code: String, verifier: String, redirectUri: String): MalTokenDto = token(
        "grant_type" to "authorization_code",
        "code" to code,
        "code_verifier" to verifier,
        "redirect_uri" to redirectUri,
    )

    internal suspend fun refresh(refreshToken: String): MalTokenDto = token(
        "grant_type" to "refresh_token",
        "refresh_token" to refreshToken,
    )

    private suspend fun token(vararg params: Pair<String, String>): MalTokenDto = withContext(ioDispatcher) {
        val response = client.post(TOKEN_URL) {
            setBody(form("client_id" to config.clientId, *params))
        }
        val text = response.bodyAsText()
        when (response.status.value) {
            in 200..299 -> runCatching { json.decodeFromString<MalTokenDto>(text) }.getOrElse {
                throw MyAnimeListException(Res.string.mal_error_missing_token)
            }
            400, 401 -> throw MyAnimeListException(Res.string.mal_error_expired, unauthorized = true)
            else -> throw MyAnimeListException(UiText.Res(Res.string.mal_error_invalid_response, response.status.value))
        }
    }

    suspend fun viewer(token: String): MyAnimeListUser {
        val dto = request<MalUserDto>(token) { client.get("$BASE_URL/users/@me?fields=picture") { it() } }
        return MyAnimeListUser(dto.id, dto.name, dto.picture)
    }

    suspend fun media(token: String, id: Int): MyAnimeListMedia =
        request<MalAnimeDto>(token) { client.get("$BASE_URL/anime/$id?fields=$MEDIA_FIELDS,my_list_status") { it() } }.toMedia()

    suspend fun saveEntry(
        token: String,
        id: Int,
        status: MyAnimeListStatus?,
        progress: Int?,
        score: Int?,
        rewatching: Boolean? = null,
    ): MyAnimeListEntry {
        val params = listOfNotNull(
            status?.let { "status" to it.apiName },
            progress?.let { "num_watched_episodes" to it.toString() },
            score?.let { "score" to it.coerceIn(0, 10).toString() },
            rewatching?.let { "is_rewatching" to it.toString() },
        )
        return request<MalListStatusDto>(token) {
            client.patch("$BASE_URL/anime/$id/my_list_status") {
                it()
                setBody(form(*params.toTypedArray()))
            }
        }.toEntry()
    }

    suspend fun deleteEntry(token: String, id: Int) {
        withContext(ioDispatcher) {
            val response = client.delete("$BASE_URL/anime/$id/my_list_status") { bearer(token) }
            if (response.status.value != 404) ensureOk(response)
        }
    }

    suspend fun animeList(token: String): List<MyAnimeListListItem> {
        val items = mutableListOf<MyAnimeListListItem>()
        var url: String? = "$BASE_URL/users/@me/animelist?fields=list_status,num_episodes&limit=$PAGE_SIZE&nsfw=true"
        var pages = 0
        while (url != null && pages < MAX_PAGES) {
            val pageUrl = url
            val page = request<MalListPageDto>(token) { client.get(pageUrl) { it() } }
            page.data.forEach { node ->
                val status = node.listStatus ?: return@forEach
                val entry = status.toEntry()
                items += MyAnimeListListItem(
                    media = node.node.toMedia().copy(entry = entry),
                    status = entry.status ?: return@forEach,
                    progress = entry.progress,
                    score = entry.score,
                )
            }
            url = page.paging?.next
            pages++
        }
        return items.distinctBy { it.media.id }
    }

    suspend fun score(id: Int): MyAnimeListScore? {
        val dto = try {
            request<MalAnimeDto>(null) { client.get("$BASE_URL/anime/$id?fields=mean,num_scoring_users") { it() } }
        } catch (e: MyAnimeListException) {
            if (e.notFound) return null
            throw e
        }
        return MyAnimeListScore(dto.id, dto.mean?.takeIf { it > 0 }, dto.numScoringUsers ?: 0)
    }

    private suspend inline fun <reified T> request(
        token: String?,
        crossinline send: suspend (HttpRequestBuilder.() -> Unit) -> HttpResponse,
    ): T = withContext(ioDispatcher) {
        val response = send { if (token != null) bearer(token) else header(CLIENT_ID_HEADER, config.clientId) }
        val text = ensureOk(response)
        runCatching { json.decodeFromString<T>(text) }.getOrElse {
            throw MyAnimeListException(UiText.Res(Res.string.mal_error_invalid_response, response.status.value))
        }
    }

    private fun HttpRequestBuilder.bearer(token: String) {
        header("Authorization", "Bearer $token")
    }

    private suspend fun ensureOk(response: HttpResponse): String {
        val code = response.status.value
        val text = response.bodyAsText()
        when {
            code == 401 -> throw MyAnimeListException(Res.string.mal_error_expired, unauthorized = true)
            code == 404 -> throw MyAnimeListException(UiText.Res(Res.string.mal_error_not_found), notFound = true)
            code == 429 -> throw MyAnimeListException(Res.string.mal_error_rate_limited)
            code !in 200..299 -> throw MyAnimeListException(UiText.Res(Res.string.mal_error_invalid_response, code))
        }
        return text
    }

    private fun form(vararg params: Pair<String, String>) =
        FormDataContent(Parameters.build { params.forEach { (key, value) -> append(key, value) } })

    private companion object {
        const val BASE_URL = "https://api.myanimelist.net/v2"
        const val TOKEN_URL = "https://myanimelist.net/v1/oauth2/token"
        const val CLIENT_ID_HEADER = "X-MAL-CLIENT-ID"
        const val MEDIA_FIELDS = "id,title,main_picture,num_episodes,mean,num_scoring_users"
        const val PAGE_SIZE = 1000
        const val MAX_PAGES = 20
    }
}
