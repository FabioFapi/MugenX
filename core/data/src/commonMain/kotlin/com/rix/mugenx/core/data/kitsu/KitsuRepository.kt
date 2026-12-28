package com.rix.mugenx.core.data.kitsu

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.rix.mugenx.core.common.currentTimeMillis
import com.rix.mugenx.core.common.ioDispatcher
import com.rix.mugenx.core.common.runBlockingCompat
import com.rix.mugenx.core.resources.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Kitsu account, alongside AniListRepository and MyAnimeListRepository: login with the account's
 * email and password, used once to get the tokens and never stored, tokens kept in DataStore and
 * refreshed when they expire, reading and editing the user's anime list. Titles are found by their
 * MyAnimeList or AniList id.
 */

const val KITSU_STORE_NAME = "kitsu"

private object KitsuKeys {
    val TOKEN = stringPreferencesKey("token")
    val REFRESH_TOKEN = stringPreferencesKey("refresh_token")
    val EXPIRES_AT = longPreferencesKey("expires_at")
    val USER_ID = intPreferencesKey("user_id")
    val USER_NAME = stringPreferencesKey("user_name")
    val USER_AVATAR = stringPreferencesKey("user_avatar")
}

class KitsuRepository(
    private val store: DataStore<Preferences>,
    private val api: KitsuApi,
) {
    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)
    private val refreshLock = Mutex()

    val user: StateFlow<KitsuUser?> = store.data
        .map { it.toUser() }
        .stateIn(scope, SharingStarted.Eagerly, runBlockingCompat { store.data.first().toUser() })

    suspend fun login(email: String, password: String): KitsuUser {
        val token = api.signIn(email.trim(), password)
        val viewer = api.viewer(token.accessToken)
        store.edit {
            it.clear()
            it.saveToken(token)
            it[KitsuKeys.USER_ID] = viewer.id
            it[KitsuKeys.USER_NAME] = viewer.name
            viewer.avatarUrl?.let { url -> it[KitsuKeys.USER_AVATAR] = url }
        }
        return viewer
    }

    suspend fun logout() {
        store.edit { it.clear() }
    }

    suspend fun media(malId: Int?, aniListId: Int?): KitsuMedia? = withAccount { token, userId -> api.media(token, userId, malId, aniListId) }

    suspend fun save(
        media: KitsuMedia,
        status: KitsuStatus? = null,
        progress: Int? = null,
        score: Double? = null,
        rewatching: Boolean? = null,
    ): KitsuEntry = withAccount { token, userId ->
        val entry = media.entry
        if (entry == null) {
            api.createEntry(token, userId, media.id, status ?: KitsuStatus.WATCHING, progress, score)
        } else {
            api.updateEntry(token, entry.id, status, progress, score, rewatching)
        }
    }

    suspend fun delete(media: KitsuMedia) {
        val entry = media.entry ?: return
        withAccount { token, _ -> api.deleteEntry(token, entry.id) }
    }

    suspend fun list(): List<KitsuListItem> = withAccount { token, userId -> api.animeList(token, userId) }

    suspend fun markWatched(malId: Int?, aniListId: Int?, episode: Int) {
        val media = media(malId, aniListId) ?: return
        val current = media.entry
        if (current != null && current.progress >= episode && current.status != KitsuStatus.PLAN_TO_WATCH) return
        val total = media.episodes
        val finished = total != null && episode >= total
        val rewatch = current?.isRewatching == true
        save(
            media,
            status = when {
                finished -> KitsuStatus.COMPLETED
                rewatch -> null
                else -> KitsuStatus.WATCHING
            },
            progress = episode,
            rewatching = if (rewatch && finished) false else null,
        )
    }

    private suspend fun <T> withAccount(block: suspend (token: String, userId: Int) -> T): T {
        val token = validToken()
        val userId = store.data.first()[KitsuKeys.USER_ID]
        if (token == null || userId == null) throw KitsuException(Res.string.kitsu_error_not_connected, unauthorized = true)
        return try {
            block(token, userId)
        } catch (e: KitsuException) {
            if (e.unauthorized) logout()
            throw e
        }
    }

    private suspend fun validToken(): String? = refreshLock.withLock {
        val prefs = store.data.first()
        val token = prefs[KitsuKeys.TOKEN] ?: return@withLock null
        val expiresAt = prefs[KitsuKeys.EXPIRES_AT] ?: 0L
        if (expiresAt - REFRESH_MARGIN_MS > currentTimeMillis()) return@withLock token
        val refresh = prefs[KitsuKeys.REFRESH_TOKEN] ?: return@withLock token.takeIf { expiresAt > currentTimeMillis() }
        val fresh = try {
            api.refresh(refresh)
        } catch (e: KitsuException) {
            if (e.unauthorized) logout()
            throw e
        }
        store.edit { it.saveToken(fresh) }
        fresh.accessToken
    }

    private fun MutablePreferences.saveToken(token: KitsuTokenDto) {
        this[KitsuKeys.TOKEN] = token.accessToken
        token.refreshToken?.let { this[KitsuKeys.REFRESH_TOKEN] = it }
        this[KitsuKeys.EXPIRES_AT] = currentTimeMillis() + (token.expiresIn ?: DEFAULT_EXPIRES_IN_S) * 1000
    }

    private fun Preferences.toUser(): KitsuUser? {
        this[KitsuKeys.TOKEN] ?: return null
        val id = this[KitsuKeys.USER_ID] ?: return null
        return KitsuUser(id, this[KitsuKeys.USER_NAME].orEmpty(), this[KitsuKeys.USER_AVATAR])
    }

    private companion object {
        const val REFRESH_MARGIN_MS = 60_000L
        const val DEFAULT_EXPIRES_IN_S = 30L * 24 * 3600
    }
}
