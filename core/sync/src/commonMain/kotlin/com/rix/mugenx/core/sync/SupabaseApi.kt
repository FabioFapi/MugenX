package com.rix.mugenx.core.sync

import com.rix.mugenx.core.common.currentTimeMillis
import com.rix.mugenx.core.common.ioDispatcher
import io.ktor.client.HttpClient
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.content.TextContent
import io.ktor.http.isSuccess
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okio.IOException

/**
 * Minimal client of a Supabase project's REST APIs: Auth (GoTrue: sign up, password sign in,
 * token refresh, sign out) and PostgREST on the sync table. Every request carries the project's
 * public (anon) key; data requests also the user's access token, so row level security limits
 * them to the user's own rows.
 */

@Serializable
data class SupabaseProject(val url: String, val anonKey: String) {
    companion object {
        fun normalizeUrl(input: String): String? {
            val url = input.trim().trimEnd('/')
            val valid = (url.startsWith("https://") || url.startsWith("http://")) &&
                url.substringAfter("://").isNotBlank() && url.none { it.isWhitespace() }
            return url.takeIf { valid }
        }
    }
}

@Serializable
data class SupabaseSession(
    val userId: String,
    val email: String,
    val accessToken: String,
    val refreshToken: String,
    val expiresAtEpochMillis: Long,
)

sealed interface SignUpResult {
    data class SignedIn(val session: SupabaseSession) : SignUpResult
    data object ConfirmationRequired : SignUpResult
}

@Serializable
data class SyncRow(
    @SerialName("user_id") val userId: String? = null,
    val kind: String,
    val key: String,
    val payload: JsonElement? = null,
    @SerialName("updated_at") val updatedAt: Long,
    val deleted: Boolean = false,
    val device: String? = null,
    @SerialName("server_ms") val serverMs: Long? = null,
)

class SupabaseException(val kind: Kind, message: String) : IOException(message) {
    enum class Kind { INVALID_PROJECT, INVALID_CREDENTIALS, EMAIL_NOT_CONFIRMED, USER_EXISTS, WEAK_PASSWORD, SESSION_EXPIRED, MISSING_TABLE, RATE_LIMITED, OTHER }
}

const val SYNC_TABLE = "composestream_sync"

class SupabaseApi(private val client: HttpClient) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = true
    }

    private val rowsSerializer = ListSerializer(SyncRow.serializer())

    private fun HttpRequestBuilder.project(project: SupabaseProject, accessToken: String? = null) {
        header("apikey", project.anonKey)
        val bearer = accessToken ?: project.anonKey.takeIf { it.startsWith("eyJ") }
        if (bearer != null) header("Authorization", "Bearer $bearer")
        header("Accept", "application/json")
    }

    private fun HttpRequestBuilder.jsonBody(body: String) {
        setBody(TextContent(body, ContentType.Application.Json))
    }

    suspend fun checkProject(project: SupabaseProject) = withContext(ioDispatcher) {
        val response = runCatching { client.get("${project.url}/auth/v1/settings") { project(project) } }
            .getOrElse { throw SupabaseException(SupabaseException.Kind.INVALID_PROJECT, it.message ?: "unreachable") }
        if (!response.status.isSuccess()) {
            throw SupabaseException(SupabaseException.Kind.INVALID_PROJECT, "HTTP ${response.status.value}")
        }
    }

    suspend fun signIn(project: SupabaseProject, email: String, password: String): SupabaseSession = withContext(ioDispatcher) {
        val response = client.post("${project.url}/auth/v1/token") {
            parameter("grant_type", "password")
            project(project)
            jsonBody(buildJsonObject { put("email", email); put("password", password) }.toString())
        }
        parseSession(response)
    }

    suspend fun signUp(project: SupabaseProject, email: String, password: String): SignUpResult = withContext(ioDispatcher) {
        val response = client.post("${project.url}/auth/v1/signup") {
            project(project)
            jsonBody(buildJsonObject { put("email", email); put("password", password) }.toString())
        }
        val text = response.bodyAsText()
        if (!response.status.isSuccess()) throw error(response.status.value, text)
        val body = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull()
        if (body?.get("access_token") != null) SignUpResult.SignedIn(sessionFrom(body)) else SignUpResult.ConfirmationRequired
    }

    suspend fun refresh(project: SupabaseProject, refreshToken: String): SupabaseSession = withContext(ioDispatcher) {
        val response = client.post("${project.url}/auth/v1/token") {
            parameter("grant_type", "refresh_token")
            project(project)
            jsonBody(buildJsonObject { put("refresh_token", refreshToken) }.toString())
        }
        if (response.status.value == 400 || response.status.value == 401) {
            val failure = error(response.status.value, response.bodyAsText())
            throw if (failure.kind == SupabaseException.Kind.INVALID_PROJECT) failure
            else SupabaseException(SupabaseException.Kind.SESSION_EXPIRED, failure.message.orEmpty())
        }
        parseSession(response)
    }

    suspend fun signOut(project: SupabaseProject, accessToken: String) = withContext(ioDispatcher) {
        runCatching { client.post("${project.url}/auth/v1/logout") { project(project, accessToken) } }
        Unit
    }

    suspend fun pull(project: SupabaseProject, session: SupabaseSession, sinceServerMs: Long, limit: Int): List<SyncRow> =
        withContext(ioDispatcher) {
            val response = client.get("${project.url}/rest/v1/$SYNC_TABLE") {
                project(project, session.accessToken)
                parameter("select", "kind,key,payload,updated_at,deleted,device,server_ms")
                parameter("server_ms", "gte.$sinceServerMs")
                parameter("order", "server_ms.asc")
                parameter("limit", limit)
            }
            val text = response.bodyAsText()
            if (!response.status.isSuccess()) throw error(response.status.value, text)
            json.decodeFromString(rowsSerializer, text)
        }

    suspend fun upsert(project: SupabaseProject, session: SupabaseSession, rows: List<SyncRow>) = withContext(ioDispatcher) {
        if (rows.isEmpty()) return@withContext
        val response = client.post("${project.url}/rest/v1/$SYNC_TABLE") {
            project(project, session.accessToken)
            parameter("on_conflict", "user_id,kind,key")
            header("Prefer", "resolution=merge-duplicates,return=minimal")
            val upload = rows.map { SyncUpload(session.userId, it.kind, it.key, it.payload, it.updatedAt, it.deleted, it.device) }
            jsonBody(json.encodeToString(ListSerializer(SyncUpload.serializer()), upload))
        }
        if (!response.status.isSuccess()) throw error(response.status.value, response.bodyAsText())
    }

    private suspend fun parseSession(response: HttpResponse): SupabaseSession {
        val text = response.bodyAsText()
        if (!response.status.isSuccess()) throw error(response.status.value, text)
        return sessionFrom(json.parseToJsonElement(text).jsonObject)
    }

    private fun sessionFrom(body: JsonObject): SupabaseSession {
        val user = body["user"]?.jsonObject
        val expiresIn = body["expires_in"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 3600L
        return SupabaseSession(
            userId = user?.get("id")?.jsonPrimitive?.contentOrNull.orEmpty(),
            email = user?.get("email")?.jsonPrimitive?.contentOrNull.orEmpty(),
            accessToken = body["access_token"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            refreshToken = body["refresh_token"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            expiresAtEpochMillis = currentTimeMillis() + expiresIn * 1000,
        )
    }

    private fun error(status: Int, text: String): SupabaseException {
        val body = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull()
        fun field(name: String) = body?.get(name)?.jsonPrimitive?.contentOrNull
        val code = (field("error_code") ?: field("code") ?: field("error")).orEmpty()
        val message = field("msg") ?: field("error_description") ?: field("message") ?: text.ifBlank { "HTTP $status" }
        val kind = when {
            message.contains("Invalid API key", ignoreCase = true) || code == "no_api_key" -> SupabaseException.Kind.INVALID_PROJECT
            code == "invalid_credentials" || code == "invalid_grant" -> SupabaseException.Kind.INVALID_CREDENTIALS
            code == "email_not_confirmed" -> SupabaseException.Kind.EMAIL_NOT_CONFIRMED
            code == "user_already_exists" || code == "email_exists" -> SupabaseException.Kind.USER_EXISTS
            code == "weak_password" -> SupabaseException.Kind.WEAK_PASSWORD
            code == "42P01" || code == "PGRST205" || code == "PGRST204" -> SupabaseException.Kind.MISSING_TABLE
            code == "over_request_rate_limit" || code == "over_email_send_rate_limit" || status == 429 -> SupabaseException.Kind.RATE_LIMITED
            status == 401 || code == "PGRST301" || code == "PGRST303" || code == "bad_jwt" -> SupabaseException.Kind.SESSION_EXPIRED
            else -> SupabaseException.Kind.OTHER
        }
        return SupabaseException(kind, message)
    }
}

@Serializable
private data class SyncUpload(
    @SerialName("user_id") val userId: String,
    val kind: String,
    val key: String,
    val payload: JsonElement?,
    @SerialName("updated_at") val updatedAt: Long,
    val deleted: Boolean,
    val device: String?,
)
