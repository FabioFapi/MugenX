package com.rix.mugenx.core.data.anilist

import com.rix.mugenx.core.common.ioDispatcher

import com.rix.mugenx.core.common.currentTimeMillis

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.rix.mugenx.core.common.decodeUrlComponent
import com.rix.mugenx.core.common.runBlockingCompat
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.resources.UiText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/**
 * AniList account: implicit OAuth login (client id only, no secret) opened in the browser
 * and completed by the app redirect (mugenx://anilist#access_token=…; on desktop the user
 * pastes the redirect address), token stored in DataStore, reading and editing the user's
 * anime list.
 */

const val ANILIST_STORE_NAME = "anilist"

private object AniListKeys {
    val TOKEN = stringPreferencesKey("token")
    val EXPIRES_AT = longPreferencesKey("expires_at")
    val USER_ID = intPreferencesKey("user_id")
    val USER_NAME = stringPreferencesKey("user_name")
    val USER_AVATAR = stringPreferencesKey("user_avatar")
}

class AniListRepository(
    private val store: DataStore<Preferences>,
    private val api: AniListApi,
) {
    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)

    val user: StateFlow<AniListUser?> = store.data
        .map { it.toUser() }
        .stateIn(scope, SharingStarted.Eagerly, runBlockingCompat { store.data.first().toUser() })

    private val _loginMessage = kotlinx.coroutines.flow.MutableStateFlow<UiText?>(null)

    val loginMessage: StateFlow<UiText?> = _loginMessage

    fun clearLoginMessage() {
        _loginMessage.value = null
    }

    val authorizeUrl: String = "https://anilist.co/api/v2/oauth/authorize?client_id=$CLIENT_ID&response_type=token"

    fun isRedirect(uri: String?): Boolean = redirectPrefix(uri) != null

    private fun redirectPrefix(uri: String?): String? =
        uri?.trim()?.let { u -> REDIRECT_PREFIXES.firstOrNull { u.startsWith(it, ignoreCase = true) } }

    suspend fun handleRedirect(uri: String): Result<AniListUser> = runCatching {
        _loginMessage.value = null
        val rest = uri.trim().substring((redirectPrefix(uri) ?: REDIRECT_PREFIXES.first()).length)
        val fragment = rest.substringAfter('#', "").ifEmpty { rest.substringAfter('?', "") }
        val params = fragment.split('&')
            .mapNotNull { part -> part.split('=', limit = 2).takeIf { it.size == 2 }?.let { it[0] to decodeUrlComponent(it[1]) } }
            .toMap()
        params["error"]?.let { throw AniListException(UiText.Raw(params["error_description"] ?: it)) }
        val token = params["access_token"] ?: throw AniListException(Res.string.anilist_error_missing_token)
        val expiresIn = params["expires_in"]?.toLongOrNull() ?: (365L * 24 * 3600)
        val viewer = api.viewer(token)
        store.edit {
            it[AniListKeys.TOKEN] = token
            it[AniListKeys.EXPIRES_AT] = currentTimeMillis() + expiresIn * 1000
            it[AniListKeys.USER_ID] = viewer.id
            it[AniListKeys.USER_NAME] = viewer.name
            viewer.avatarUrl?.let { url -> it[AniListKeys.USER_AVATAR] = url } ?: it.remove(AniListKeys.USER_AVATAR)
        }
        viewer
    }.onFailure { _loginMessage.value = UiText.from(it, Res.string.anilist_error_login_failed) }

    suspend fun logout() {
        store.edit { it.clear() }
    }

    suspend fun media(mediaId: Int): AniListMedia? = withToken { api.media(it, mediaId) }

    suspend fun characters(mediaId: Int): List<AniListCharacter> =
        api.characters(store.data.first().validToken(), mediaId)

    suspend fun directors(mediaId: Int): List<AniListStaff> = api.directors(mediaId)

    suspend fun save(mediaId: Int, status: AniListStatus? = null, progress: Int? = null, score: Double? = null): AniListEntry =
        withToken { api.saveEntry(it, mediaId, status, progress, score) }

    suspend fun delete(mediaId: Int) = withToken { api.deleteEntry(it, mediaId) }

    suspend fun list(): List<AniListListItem> {
        val userId = user.value?.id ?: throw AniListException(Res.string.anilist_error_not_connected)
        return withToken { api.animeList(it, userId) }
    }

    suspend fun markWatched(mediaId: Int, episode: Int) {
        val media = media(mediaId) ?: return
        val current = media.entry
        if (current != null && current.progress >= episode && current.status != AniListStatus.PLANNING) return
        val total = media.episodes
        val status = when {
            total != null && episode >= total -> AniListStatus.COMPLETED
            current?.status == AniListStatus.REPEATING -> AniListStatus.REPEATING
            else -> AniListStatus.CURRENT
        }
        save(mediaId, status = status, progress = episode)
    }

    private suspend fun <T> withToken(block: suspend (String) -> T): T {
        val prefs = store.data.first()
        val token = prefs.validToken() ?: throw AniListException(Res.string.anilist_error_not_connected, unauthorized = true)
        return try {
            block(token)
        } catch (e: AniListException) {
            if (e.unauthorized) logout()
            throw e
        }
    }

    private fun Preferences.validToken(): String? =
        this[AniListKeys.TOKEN]?.takeIf { (this[AniListKeys.EXPIRES_AT] ?: 0L) > currentTimeMillis() }

    private fun Preferences.toUser(): AniListUser? {
        validToken() ?: return null
        val id = this[AniListKeys.USER_ID] ?: return null
        return AniListUser(id, this[AniListKeys.USER_NAME].orEmpty(), this[AniListKeys.USER_AVATAR])
    }

    companion object {
        const val CLIENT_ID = 57354
        private val REDIRECT_PREFIXES = listOf("mugenx://anilist", "composestream://anilist")
    }
}
