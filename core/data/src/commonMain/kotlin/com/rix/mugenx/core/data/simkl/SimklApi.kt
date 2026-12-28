package com.rix.mugenx.core.data.simkl

import com.rix.mugenx.core.common.currentTimeMillis
import com.rix.mugenx.core.common.encodeUrlComponent
import com.rix.mugenx.core.common.ioDispatcher
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.resources.UiText
import com.rix.mugenx.core.resources.UiTextException
import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.content.TextContent
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import okio.IOException
import org.jetbrains.compose.resources.StringResource

/**
 * Client for the Simkl API (https://api.simkl.org): sign-in with a code approved on simkl.com (no
 * app secret), token refresh, the user, the user's list with what changed since a moment, and the
 * writes: status, episodes, score, removal. Every request names the app, as Simkl asks, and writes
 * are spaced out because it accepts one per second. A title Simkl does not know is not an HTTP
 * error: it is listed under "not_found" in the answer. Errors are raised as SimklException carrying
 * a user-facing message.
 */

class SimklException(
    override val uiText: UiText,
    val unauthorized: Boolean = false,
) : IOException((uiText as? UiText.Raw)?.text ?: uiText.toString()), UiTextException {
    constructor(message: StringResource, unauthorized: Boolean = false) : this(UiText.Res(message), unauthorized)
}

internal sealed interface SimklPoll {
    data class Approved(val token: SimklTokenDto) : SimklPoll
    data object Pending : SimklPoll
    data object SlowDown : SimklPoll
}

class SimklApi(
    private val client: HttpClient,
    private val json: Json,
    private val config: SimklConfig,
) {
    val enabled: Boolean get() = config.clientId.isNotBlank()

    private val writeLock = Mutex()
    private var lastWriteAt = 0L

    internal suspend fun requestCode(): SimklDeviceDto = withContext(ioDispatcher) {
        val response = form("oauth2/device", "scope" to SCOPE)
        parse(ensureOk(response), response)
    }

    internal suspend fun poll(deviceCode: String): SimklPoll = withContext(ioDispatcher) {
        val response = form("oauth2/token", "grant_type" to DEVICE_GRANT, "device_code" to deviceCode)
        val text = response.bodyAsText()
        if (response.status.value in 200..299) return@withContext SimklPoll.Approved(parse(text, response))
        when (errorOf(text)) {
            "authorization_pending" -> SimklPoll.Pending
            "slow_down" -> SimklPoll.SlowDown
            "expired_token" -> throw SimklException(Res.string.simkl_error_code_expired)
            else -> throw error(response)
        }
    }

    internal suspend fun refresh(refreshToken: String): SimklTokenDto = withContext(ioDispatcher) {
        val response = form("oauth2/token", "grant_type" to "refresh_token", "refresh_token" to refreshToken)
        val text = response.bodyAsText()
        when {
            response.status.value in 200..299 -> parse(text, response)
            errorOf(text) == "invalid_grant" -> throw SimklException(Res.string.simkl_error_expired, unauthorized = true)
            else -> throw invalid(response)
        }
    }

    internal suspend fun revoke(token: String) {
        withContext(ioDispatcher) { form("oauth2/revoke", "token" to token) }
    }

    internal suspend fun viewer(token: String): SimklUser {
        val settings = get<SimklSettingsDto>(token, "users/settings")
        return SimklUser(settings.account.id, settings.user.name.orEmpty(), settings.user.avatar)
    }

    internal suspend fun activities(token: String): Map<String, String> {
        val answer = get<JsonObject>(token, "sync/activities")
        return buildMap {
            answer.forEach { (group, value) ->
                when (value) {
                    is JsonPrimitive -> value.contentOrNull?.let { put(group, it) }
                    is JsonObject -> value.forEach { (name, at) -> (at as? JsonPrimitive)?.contentOrNull?.let { put("$group.$name", it) } }
                    else -> Unit
                }
            }
        }
    }

    internal suspend fun list(token: String, kind: SimklKind): SimklRowsDto = rows(token, "sync/all-items/${kind.listKey}")

    internal suspend fun changes(token: String, since: String): SimklRowsDto = rows(token, "sync/all-items", "date_from" to since)

    internal suspend fun listedIds(token: String): Set<Int> = rows(token, "sync/all-items", "extended" to "simkl_ids_only").ids

    internal suspend fun ratingChanges(token: String, since: String): SimklRowsDto = rows(token, "sync/ratings", "date_from" to since)

    private suspend fun rows(token: String, path: String, vararg query: Pair<String, String>): SimklRowsDto =
        get<SimklRowsDto?>(token, path, *query) ?: SimklRowsDto()

    internal suspend fun setStatus(token: String, kind: SimklKind, ids: JsonObject, status: SimklStatus) =
        write(token, "sync/add-to-list", kind, ids) { put("to", status.apiName) }

    internal suspend fun setScore(token: String, kind: SimklKind, ids: JsonObject, score: Int) =
        if (score > 0) {
            write(token, "sync/ratings", kind, ids) { put("rating", score.coerceAtMost(MAX_SCORE)) }
        } else {
            write(token, "sync/ratings/remove", kind, ids)
        }

    internal suspend fun addEpisodes(
        token: String,
        kind: SimklKind,
        ids: JsonObject,
        episodes: List<SimklEpisode>,
        status: SimklStatus? = null,
        tmdbNumbers: Boolean = false,
    ) = write(token, "sync/history", kind, ids) {
        status?.let { put("status", it.apiName) }
        if (tmdbNumbers) put("use_tmdb_seasons", true)
        episodes(episodes)
    }

    internal suspend fun removeEpisode(token: String, kind: SimklKind, ids: JsonObject, episode: SimklEpisode) =
        write(token, "sync/history/remove", kind, ids) { episodes(listOf(episode)) }

    internal suspend fun remove(token: String, kind: SimklKind, ids: JsonObject) = write(token, "sync/history/remove", kind, ids)

    private fun JsonObjectBuilder.episodes(episodes: List<SimklEpisode>) {
        val (numbered, seasoned) = episodes.partition { it.season == null }
        if (numbered.isNotEmpty()) {
            putJsonArray("episodes") { numbered.forEach { addJsonObject { put("number", it.number) } } }
        }
        if (seasoned.isNotEmpty()) {
            putJsonArray("seasons") {
                seasoned.groupBy { it.season }.forEach { (season, list) ->
                    addJsonObject {
                        put("number", season)
                        putJsonArray("episodes") { list.forEach { addJsonObject { put("number", it.number) } } }
                    }
                }
            }
        }
    }

    private suspend fun write(
        token: String,
        path: String,
        kind: SimklKind,
        ids: JsonObject,
        fields: JsonObjectBuilder.() -> Unit = {},
    ) {
        val body = buildJsonObject {
            putJsonArray(kind.listKey) {
                addJsonObject {
                    put("ids", ids)
                    fields()
                }
            }
        }
        val answer = withContext(ioDispatcher) {
            writeLock.withLock {
                delay((lastWriteAt + WRITE_SPACING_MS - currentTimeMillis()).coerceIn(0, WRITE_SPACING_MS))
                try {
                    val response = call(HttpMethod.Post, path, token, body = TextContent(body.toString(), ContentType.Application.Json))
                    ensureOk(response)
                } finally {
                    lastWriteAt = currentTimeMillis()
                }
            }
        }
        val missing = runCatching { json.parseToJsonElement(answer) as? JsonObject }.getOrNull()?.get("not_found") as? JsonObject
        if (missing != null && missing.values.any { it is JsonArray && it.isNotEmpty() }) throw SimklException(Res.string.simkl_error_not_found)
    }

    private suspend inline fun <reified T> get(token: String, path: String, vararg query: Pair<String, String>): T = withContext(ioDispatcher) {
        val response = call(HttpMethod.Get, path, token, query.toList())
        parse(ensureOk(response), response)
    }

    private suspend fun form(path: String, vararg params: Pair<String, String>): HttpResponse {
        val text = (listOf("client_id" to config.clientId) + params).joinToString("&") { (name, value) -> "$name=${encodeUrlComponent(value)}" }
        return call(HttpMethod.Post, path, token = null, body = TextContent(text, ContentType.Application.FormUrlEncoded))
    }

    private suspend fun call(
        method: HttpMethod,
        path: String,
        token: String?,
        query: List<Pair<String, String>> = emptyList(),
        body: TextContent? = null,
    ): HttpResponse {
        val all = listOf("client_id" to config.clientId, "app-name" to APP_NAME, "app-version" to config.appVersion) + query
        return client.request("$BASE_URL/$path?" + all.joinToString("&") { (name, value) -> "$name=${encodeUrlComponent(value)}" }) {
            this.method = method
            header("User-Agent", "$APP_NAME/${config.appVersion}")
            token?.let { header("Authorization", "Bearer $it") }
            body?.let { setBody(it) }
        }
    }

    private inline fun <reified T> parse(text: String, response: HttpResponse): T =
        runCatching { json.decodeFromString<T>(text) }.getOrElse { throw invalid(response) }

    private suspend fun ensureOk(response: HttpResponse): String {
        val text = response.bodyAsText()
        if (response.status.value !in 200..299) throw error(response)
        return text
    }

    private fun errorOf(text: String): String? = runCatching { json.decodeFromString<SimklErrorDto>(text).error }.getOrNull()

    private fun error(response: HttpResponse): SimklException = when (response.status.value) {
        401 -> SimklException(Res.string.simkl_error_expired, unauthorized = true)
        429 -> SimklException(Res.string.simkl_error_rate_limited)
        else -> invalid(response)
    }

    private fun invalid(response: HttpResponse) = SimklException(UiText.Res(Res.string.simkl_error_invalid_response, response.status.value))

    internal companion object {
        const val BASE_URL = "https://api.simkl.com"
        const val APP_NAME = "mugenx"
        const val SCOPE = "media:read media:write"
        const val WRITE_SCOPE = "media:write"
        const val DEVICE_GRANT = "urn:ietf:params:oauth:grant-type:device_code"
        const val MAX_SCORE = 10
        const val WRITE_SPACING_MS = 1_100L

        fun ids(ref: SimklRef): JsonObject = buildJsonObject {
            ref.mal?.let { put("mal", it.toString()) }
            ref.aniList?.let { put("anilist", it.toString()) }
            ref.tmdb?.let { put("tmdb", it.toString()) }
            ref.imdb?.let { put("imdb", it) }
        }

        fun ids(item: SimklItem): JsonObject = buildJsonObject { put("simkl", item.id) }
    }
}
