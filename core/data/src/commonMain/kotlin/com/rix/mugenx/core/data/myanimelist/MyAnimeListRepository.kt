package com.rix.mugenx.core.data.myanimelist

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.rix.mugenx.core.common.currentTimeMillis
import com.rix.mugenx.core.common.decodeUrlComponent
import com.rix.mugenx.core.common.encodeUrlComponent
import com.rix.mugenx.core.common.ioDispatcher
import com.rix.mugenx.core.common.runBlockingCompat
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.resources.UiText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/**
 * MyAnimeList account, the counterpart of AniListRepository: OAuth 2 login with PKCE (client
 * id only, no secret) opened in the browser and completed by the app redirect
 * (mugenx://myanimelist?code=…; on desktop the user can paste the redirect address), tokens
 * stored in DataStore and refreshed when they expire, reading and editing the user's anime list.
 */

const val MYANIMELIST_STORE_NAME = "myanimelist"

private object MalKeys {
    val TOKEN = stringPreferencesKey("token")
    val REFRESH_TOKEN = stringPreferencesKey("refresh_token")
    val EXPIRES_AT = longPreferencesKey("expires_at")
    val USER_ID = intPreferencesKey("user_id")
    val USER_NAME = stringPreferencesKey("user_name")
    val USER_AVATAR = stringPreferencesKey("user_avatar")
    val PENDING_VERIFIER = stringPreferencesKey("pending_verifier")
    val PENDING_STATE = stringPreferencesKey("pending_state")
}

class MyAnimeListRepository(
    private val store: DataStore<Preferences>,
    private val api: MyAnimeListApi,
) {
    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)
    private val refreshLock = Mutex()

    val enabled: Boolean get() = api.enabled

    val user: StateFlow<MyAnimeListUser?> = store.data
        .map { it.toUser() }
        .stateIn(scope, SharingStarted.Eagerly, runBlockingCompat { store.data.first().toUser() })

    private val _loginMessage = MutableStateFlow<UiText?>(null)
    val loginMessage: StateFlow<UiText?> = _loginMessage

    fun clearLoginMessage() {
        _loginMessage.value = null
    }

    @OptIn(ExperimentalUuidApi::class)
    suspend fun authorizeUrl(): String {
        val verifier = Uuid.random().toHexString() + Uuid.random().toHexString()
        val state = Uuid.random().toHexString()
        store.edit {
            it[MalKeys.PENDING_VERIFIER] = verifier
            it[MalKeys.PENDING_STATE] = state
        }
        return "https://myanimelist.net/v1/oauth2/authorize?response_type=code" +
            "&client_id=${encodeUrlComponent(api.clientId)}" +
            "&code_challenge=$verifier&code_challenge_method=plain" +
            "&state=$state&redirect_uri=${encodeUrlComponent(REDIRECT_URI)}"
    }

    fun isRedirect(uri: String?): Boolean = redirectPrefix(uri) != null

    private fun redirectPrefix(uri: String?): String? =
        uri?.trim()?.let { u -> REDIRECT_PREFIXES.firstOrNull { u.startsWith(it, ignoreCase = true) } }

    suspend fun handleRedirect(uri: String): Result<MyAnimeListUser> = runCatching {
        _loginMessage.value = null
        val rest = uri.trim().substring((redirectPrefix(uri) ?: REDIRECT_PREFIXES.first()).length)
        val query = rest.substringAfter('?', "").ifEmpty { rest.substringAfter('#', "") }
        val params = query.split('&')
            .mapNotNull { part -> part.split('=', limit = 2).takeIf { it.size == 2 }?.let { it[0] to decodeUrlComponent(it[1]) } }
            .toMap()
        params["error"]?.let { throw MyAnimeListException(UiText.Raw(params["message"] ?: params["hint"] ?: it)) }
        val code = params["code"] ?: throw MyAnimeListException(Res.string.mal_error_missing_token)
        val prefs = store.data.first()
        val verifier = prefs[MalKeys.PENDING_VERIFIER] ?: throw MyAnimeListException(Res.string.mal_error_login_expired)
        if (params["state"] != prefs[MalKeys.PENDING_STATE]) throw MyAnimeListException(Res.string.mal_error_login_expired)
        val token = api.exchangeCode(code, verifier, REDIRECT_URI)
        val viewer = api.viewer(token.accessToken)
        store.edit {
            it.remove(MalKeys.PENDING_VERIFIER)
            it.remove(MalKeys.PENDING_STATE)
            it.saveToken(token)
            it[MalKeys.USER_ID] = viewer.id
            it[MalKeys.USER_NAME] = viewer.name
            viewer.avatarUrl?.let { url -> it[MalKeys.USER_AVATAR] = url } ?: it.remove(MalKeys.USER_AVATAR)
        }
        viewer
    }.onFailure { _loginMessage.value = UiText.from(it, Res.string.mal_error_login_failed) }

    suspend fun logout() {
        store.edit { it.clear() }
    }

    suspend fun media(id: Int): MyAnimeListMedia = withToken { api.media(it, id) }

    suspend fun save(
        id: Int,
        status: MyAnimeListStatus? = null,
        progress: Int? = null,
        score: Int? = null,
        rewatching: Boolean? = null,
    ): MyAnimeListEntry = withToken { api.saveEntry(it, id, status, progress, score, rewatching) }

    suspend fun delete(id: Int) = withToken { api.deleteEntry(it, id) }

    suspend fun list(): List<MyAnimeListListItem> = withToken { api.animeList(it) }

    suspend fun markWatched(id: Int, episode: Int) {
        val media = media(id)
        val current = media.entry
        if (current != null && current.progress >= episode && current.status != MyAnimeListStatus.PLAN_TO_WATCH) return
        val total = media.episodes
        val finished = total != null && episode >= total
        val rewatch = current?.isRewatching == true
        save(
            id,
            status = when {
                finished -> MyAnimeListStatus.COMPLETED
                rewatch -> null
                else -> MyAnimeListStatus.WATCHING
            },
            progress = episode,
            rewatching = if (rewatch && finished) false else null,
        )
    }

    private suspend fun <T> withToken(block: suspend (String) -> T): T {
        val token = validToken() ?: throw MyAnimeListException(Res.string.mal_error_not_connected, unauthorized = true)
        return try {
            block(token)
        } catch (e: MyAnimeListException) {
            if (e.unauthorized) logout()
            throw e
        }
    }

    private suspend fun validToken(): String? = refreshLock.withLock {
        val prefs = store.data.first()
        val token = prefs[MalKeys.TOKEN] ?: return@withLock null
        val expiresAt = prefs[MalKeys.EXPIRES_AT] ?: 0L
        if (expiresAt - REFRESH_MARGIN_MS > currentTimeMillis()) return@withLock token
        val refresh = prefs[MalKeys.REFRESH_TOKEN] ?: return@withLock token.takeIf { expiresAt > currentTimeMillis() }
        val fresh = try {
            api.refresh(refresh)
        } catch (e: MyAnimeListException) {
            if (e.unauthorized) logout()
            throw e
        }
        store.edit { it.saveToken(fresh) }
        fresh.accessToken
    }

    private fun androidx.datastore.preferences.core.MutablePreferences.saveToken(token: MalTokenDto) {
        this[MalKeys.TOKEN] = token.accessToken
        token.refreshToken?.let { this[MalKeys.REFRESH_TOKEN] = it }
        this[MalKeys.EXPIRES_AT] = currentTimeMillis() + (token.expiresIn ?: DEFAULT_EXPIRES_IN_S) * 1000
    }

    private fun Preferences.toUser(): MyAnimeListUser? {
        this[MalKeys.TOKEN] ?: return null
        val id = this[MalKeys.USER_ID] ?: return null
        return MyAnimeListUser(id, this[MalKeys.USER_NAME].orEmpty(), this[MalKeys.USER_AVATAR])
    }

    companion object {
        const val REDIRECT_URI = "mugenx://myanimelist"
        private val REDIRECT_PREFIXES = listOf("mugenx://myanimelist", "composestream://myanimelist")
        private const val REFRESH_MARGIN_MS = 60_000L
        private const val DEFAULT_EXPIRES_IN_S = 31L * 24 * 3600
    }
}
