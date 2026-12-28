package com.rix.mugenx.core.sync

import com.rix.mugenx.core.common.currentTimeMillis
import com.rix.mugenx.core.common.encodeUrlComponent
import com.rix.mugenx.core.common.ioDispatcher
import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.client.statement.readRawBytes
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.content.ByteArrayContent
import io.ktor.http.content.OutgoingContent
import io.ktor.http.content.TextContent
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import okio.Buffer

/**
 * Google Drive as a place for the sync files: sign-in with a code approved on google.com (the flow
 * for TVs, the same on every device), then list, read and write files in a "MugenX" folder. The only
 * permission asked is on the files made by the app: the user's own stay out of reach. The hidden folder
 * Drive has for apps would be tidier, but Google refuses it to this sign-in. The files are found
 * wherever the user moves them; the ones in the trash count as deleted. Google wants
 * the secret of the client too, although an app cannot keep one. Drive allows two files with the same
 * name: the most recent is the one written, the others are still read. The access is never revoked
 * from here, since that would sign out all the devices of the user.
 */

data class GoogleDriveConfig(val clientId: String = "", val clientSecret: String = "") {
    val enabled: Boolean get() = clientId.isNotBlank() && clientSecret.isNotBlank()
}

@Serializable
data class GoogleDriveLogin(val refreshToken: String? = null, val accessToken: String? = null, val expiresAtEpochMillis: Long = 0L) {
    override fun toString(): String = "GoogleDriveLogin"
}

class GoogleDriveCode internal constructor(
    val userCode: String,
    val url: String,
    internal val deviceCode: String,
    internal val intervalSeconds: Int,
    internal val expiresInSeconds: Int,
)

internal data class GoogleDriveUser(val id: String, val email: String)

class GoogleDriveApi(
    private val client: HttpClient,
    private val config: GoogleDriveConfig,
    private val authUrl: String = "https://oauth2.googleapis.com",
    private val apiUrl: String = "https://www.googleapis.com",
) {
    val enabled: Boolean get() = config.enabled

    private val json = Json { ignoreUnknownKeys = true }

    suspend fun requestCode(): GoogleDriveCode = withContext(ioDispatcher) {
        val response = form("device/code", "scope" to SCOPE)
        if (!response.status.isSuccess()) throw error(response)
        val code = json.decodeFromString<DeviceDto>(response.bodyAsText())
        GoogleDriveCode(code.userCode, code.url, code.deviceCode, code.interval, code.expiresIn)
    }

    internal suspend fun awaitApproval(code: GoogleDriveCode): GoogleDriveLogin = withContext(ioDispatcher) {
        val deadline = currentTimeMillis() + code.expiresInSeconds * 1000L
        var interval = code.intervalSeconds
        while (currentTimeMillis() < deadline) {
            delay(interval * 1000L)
            val response = try {
                form("token", *secret(), "device_code" to code.deviceCode, "grant_type" to DEVICE_GRANT)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                continue
            }
            val text = response.bodyAsText()
            if (response.status.isSuccess()) {
                val token = json.decodeFromString<TokenDto>(text)
                if (SCOPE !in token.scope.orEmpty()) throw SyncException(SyncException.Kind.NOT_ALLOWED, "missing scope")
                return@withContext token.toLogin(null)
            }
            when (errorCode(text)) {
                "authorization_pending" -> Unit
                "slow_down" -> interval += SLOW_DOWN_S
                "access_denied" -> throw SyncException(SyncException.Kind.NOT_ALLOWED, "denied")
                "expired_token" -> break
                else -> if (response.status.value < 500) throw error(response)
            }
        }
        throw SyncException(SyncException.Kind.CODE_EXPIRED, "code expired")
    }

    internal suspend fun refresh(login: GoogleDriveLogin): GoogleDriveLogin = withContext(ioDispatcher) {
        val refreshToken = login.refreshToken ?: throw SyncException(SyncException.Kind.SESSION_EXPIRED, "signed out")
        val response = form("token", *secret(), "refresh_token" to refreshToken, "grant_type" to "refresh_token")
        val text = response.bodyAsText()
        when {
            response.status.isSuccess() -> json.decodeFromString<TokenDto>(text).toLogin(refreshToken)
            errorCode(text) == "invalid_grant" -> throw SyncException(SyncException.Kind.SESSION_EXPIRED, "access expired")
            else -> throw error(response)
        }
    }

    internal suspend fun user(login: GoogleDriveLogin): GoogleDriveUser = withContext(ioDispatcher) {
        val response = call(HttpMethod.Get, "drive/v3/about", login.accessToken.orEmpty(), "fields" to "user(emailAddress,permissionId)")
        if (!response.status.isSuccess()) throw error(response)
        val user = json.parseToJsonElement(response.bodyAsText()).jsonObject["user"]?.jsonObject
        fun field(name: String) = user?.get(name)?.jsonPrimitive?.contentOrNull.orEmpty()
        GoogleDriveUser(field("permissionId").ifBlank { field("emailAddress") }, field("emailAddress"))
    }

    internal fun files(token: suspend (rejected: String?) -> String): SyncFiles = object : SyncFiles {
        private val ids = mutableMapOf<String, String>()
        private var folder: String? = null

        private suspend fun send(method: HttpMethod, path: String, vararg query: Pair<String, String>, body: OutgoingContent? = null): HttpResponse {
            val first = token(null)
            val response = call(method, path, first, *query, body = body)
            return if (response.status.value == 401) call(method, path, token(first), *query, body = body) else response
        }

        override suspend fun list(): Map<String, String> = withContext(ioDispatcher) {
            ids.clear()
            folder = null
            val found = mutableMapOf<String, String>()
            var page: String? = null
            do {
                val query = listOfNotNull(
                    "q" to "trashed = false",
                    "pageSize" to "1000",
                    "orderBy" to "modifiedTime desc",
                    "fields" to "nextPageToken,files(id,name,mimeType,md5Checksum,headRevisionId)",
                    page?.let { "pageToken" to it },
                )
                val response = send(HttpMethod.Get, "drive/v3/files", *query.toTypedArray())
                if (!response.status.isSuccess()) throw error(response)
                val answer = json.decodeFromString<ListDto>(response.bodyAsText())
                answer.files.forEach { file ->
                    if (file.type == FOLDER_TYPE) {
                        folder = folder ?: file.id
                        return@forEach
                    }
                    val name = if (file.name in ids) "${file.id}-${file.name}" else file.name
                    ids[name] = file.id
                    found[name] = "${file.revision}|${file.md5}"
                }
                page = answer.nextPage
            } while (page != null)
            found
        }

        override suspend fun read(name: String): ByteArray? = withContext(ioDispatcher) {
            val id = ids[name] ?: return@withContext null
            val response = send(HttpMethod.Get, "drive/v3/files/$id", "alt" to "media")
            when {
                response.status.isSuccess() -> response.readRawBytes()
                response.status.value == 404 -> null
                else -> throw error(response)
            }
        }

        override suspend fun write(name: String, bytes: ByteArray) = withContext(ioDispatcher) {
            val id = ids[name]
            val response = if (id != null) {
                send(HttpMethod.Patch, "upload/drive/v3/files/$id", "uploadType" to "media", body = ByteArrayContent(bytes, FILE_TYPE))
            } else {
                send(HttpMethod.Post, "upload/drive/v3/files", "uploadType" to "multipart", "fields" to "id", body = newFile(name, bytes, folder ?: createFolder()))
            }
            if (!response.status.isSuccess()) throw error(response)
            if (id == null) ids[name] = json.decodeFromString<FileDto>(response.bodyAsText()).id
        }

        private suspend fun createFolder(): String {
            val about = buildJsonObject {
                put("name", FOLDER_NAME)
                put("mimeType", FOLDER_TYPE)
            }
            val body = TextContent(about.toString(), ContentType.Application.Json)
            val response = send(HttpMethod.Post, "drive/v3/files", "fields" to "id", body = body)
            if (!response.status.isSuccess()) throw error(response)
            return json.decodeFromString<FileDto>(response.bodyAsText()).id.also { folder = it }
        }
    }

    private fun newFile(name: String, bytes: ByteArray, folder: String): OutgoingContent {
        val about = buildJsonObject {
            put("name", name)
            putJsonArray("parents") { add(folder) }
        }
        val body = Buffer()
            .writeUtf8("--$BOUNDARY\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n$about\r\n")
            .writeUtf8("--$BOUNDARY\r\nContent-Type: $FILE_TYPE\r\n\r\n")
            .write(bytes)
            .writeUtf8("\r\n--$BOUNDARY--\r\n")
        return ByteArrayContent(body.readByteArray(), ContentType("multipart", "related").withParameter("boundary", BOUNDARY))
    }

    private fun secret() = arrayOf("client_secret" to config.clientSecret)

    private suspend fun form(path: String, vararg params: Pair<String, String>): HttpResponse {
        val text = (listOf("client_id" to config.clientId) + params).joinToString("&") { (name, value) -> "$name=${encodeUrlComponent(value)}" }
        return client.request("$authUrl/$path") {
            method = HttpMethod.Post
            setBody(TextContent(text, ContentType.Application.FormUrlEncoded))
        }
    }

    private suspend fun call(
        method: HttpMethod,
        path: String,
        token: String,
        vararg query: Pair<String, String>,
        body: OutgoingContent? = null,
    ): HttpResponse = client.request("$apiUrl/$path") {
        this.method = method
        query.forEach { (name, value) -> parameter(name, value) }
        header("Authorization", "Bearer $token")
        body?.let { setBody(it) }
    }

    private fun parsed(text: String): JsonObject? = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull()

    private fun errorCode(text: String): String? = (parsed(text)?.get("error") as? JsonPrimitive)?.contentOrNull

    private suspend fun error(response: HttpResponse): SyncException {
        val status = response.status.value
        val text = response.bodyAsText()
        val detail = parsed(text)?.get("error") as? JsonObject
        val reason = runCatching { detail?.get("errors")?.jsonArray?.first()?.jsonObject?.get("reason")?.jsonPrimitive?.contentOrNull }.getOrNull()
        val message = detail?.get("message")?.jsonPrimitive?.contentOrNull ?: errorCode(text) ?: "HTTP $status"
        val kind = when {
            status == 401 && detail != null -> SyncException.Kind.SESSION_EXPIRED
            status == 429 || reason == "rateLimitExceeded" || reason == "userRateLimitExceeded" -> SyncException.Kind.RATE_LIMITED
            reason == "storageQuotaExceeded" -> SyncException.Kind.STORAGE_FULL
            reason == "insufficientPermissions" -> SyncException.Kind.NOT_ALLOWED
            else -> SyncException.Kind.OTHER
        }
        return SyncException(kind, message)
    }

    private fun TokenDto.toLogin(refresh: String?) =
        GoogleDriveLogin(refreshToken ?: refresh, accessToken, currentTimeMillis() + expiresIn * 1000)

    @Serializable
    private data class DeviceDto(
        @SerialName("device_code") val deviceCode: String,
        @SerialName("user_code") val userCode: String,
        @SerialName("verification_url") val url: String,
        @SerialName("expires_in") val expiresIn: Int = 1800,
        val interval: Int = 5,
    )

    @Serializable
    private data class TokenDto(
        @SerialName("access_token") val accessToken: String,
        @SerialName("refresh_token") val refreshToken: String? = null,
        @SerialName("expires_in") val expiresIn: Long = 3600,
        val scope: String? = null,
    )

    @Serializable
    private data class ListDto(@SerialName("nextPageToken") val nextPage: String? = null, val files: List<FileDto> = emptyList())

    @Serializable
    private data class FileDto(
        val id: String,
        val name: String = "",
        @SerialName("mimeType") val type: String? = null,
        @SerialName("md5Checksum") val md5: String? = null,
        @SerialName("headRevisionId") val revision: String? = null,
    )

    private companion object {
        const val SCOPE = "https://www.googleapis.com/auth/drive.file"
        const val DEVICE_GRANT = "urn:ietf:params:oauth:grant-type:device_code"
        const val FOLDER_NAME = "MugenX"
        const val FOLDER_TYPE = "application/vnd.google-apps.folder"
        const val BOUNDARY = "mugenx-sync-file"
        const val SLOW_DOWN_S = 5
        val FILE_TYPE = ContentType("application", "gzip")
    }
}
