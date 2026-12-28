package com.rix.mugenx.core.data.simkl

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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json

/**
 * Simkl account, alongside the AniList, MyAnimeList and Kitsu ones, for films and series too. The
 * user signs in by approving a code on simkl.com; the tokens are kept in DataStore and refreshed
 * when they expire. The list is downloaded whole only once and kept on the device: after that Simkl
 * is asked what moved (its "activities") and only the changes are downloaded, as its rules require.
 * A title's entry is read from that copy, updated again after every change made here.
 */

const val SIMKL_STORE_NAME = "simkl"

private object SimklKeys {
    val TOKEN = stringPreferencesKey("token")
    val REFRESH_TOKEN = stringPreferencesKey("refresh_token")
    val EXPIRES_AT = longPreferencesKey("expires_at")
    val USER_ID = intPreferencesKey("user_id")
    val USER_NAME = stringPreferencesKey("user_name")
    val USER_AVATAR = stringPreferencesKey("user_avatar")
    val LIST = stringPreferencesKey("list")
    val ACTIVITIES = stringPreferencesKey("activities")
}

class SimklRepository(
    private val store: DataStore<Preferences>,
    private val api: SimklApi,
    private val json: Json,
) {
    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)
    private val refreshLock = Mutex()
    private val syncLock = Mutex()

    val enabled: Boolean get() = api.enabled

    val user: StateFlow<SimklUser?> = store.data
        .map { it.toUser() }
        .stateIn(scope, SharingStarted.Eagerly, runBlockingCompat { store.data.first().toUser() })

    suspend fun requestCode(): SimklSignInCode = api.requestCode().let {
        SimklSignInCode(it.userCode, it.url, it.completeUrl ?: it.url, it.deviceCode, it.interval, it.expiresIn)
    }

    suspend fun awaitApproval(code: SimklSignInCode): SimklUser {
        val deadline = currentTimeMillis() + code.expiresInSeconds * 1000L
        var interval = code.intervalSeconds
        while (currentTimeMillis() < deadline) {
            delay(interval * 1000L)
            val answer = try {
                api.poll(code.deviceCode)
            } catch (e: CancellationException) {
                throw e
            } catch (e: SimklException) {
                throw e
            } catch (_: Exception) {
                SimklPoll.Pending
            }
            when (answer) {
                SimklPoll.Pending -> Unit
                SimklPoll.SlowDown -> interval += SLOW_DOWN_S
                is SimklPoll.Approved -> return link(answer.token)
            }
        }
        throw SimklException(Res.string.simkl_error_code_expired)
    }

    private suspend fun link(token: SimklTokenDto): SimklUser {
        if (token.scope != null && SimklApi.WRITE_SCOPE !in token.scope) throw SimklException(Res.string.simkl_error_read_only)
        val viewer = api.viewer(token.accessToken)
        store.edit {
            it.clear()
            it.saveToken(token)
            it[SimklKeys.USER_ID] = viewer.id
            it[SimklKeys.USER_NAME] = viewer.name
            viewer.avatarUrl?.let { url -> it[SimklKeys.USER_AVATAR] = url }
        }
        return viewer
    }

    suspend fun logout() {
        val prefs = store.data.first()
        store.edit { it.clear() }
        (prefs[SimklKeys.REFRESH_TOKEN] ?: prefs[SimklKeys.TOKEN])?.let { token ->
            runCatching { api.revoke(token) }.onFailure { if (it is CancellationException) throw it }
        }
    }

    suspend fun list(): List<SimklItem> = syncLock.withLock { sync() }

    suspend fun media(ref: SimklRef): SimklMedia = SimklMedia(ref, list().firstOrNull { it.matches(ref) })

    suspend fun save(
        media: SimklMedia,
        status: SimklStatus? = null,
        progress: Int? = null,
        score: Int? = null,
    ): SimklMedia = change(media) { token ->
        val entry = media.entry
        val kind = media.ref.kind
        val ids = media.ids()
        status?.let { api.setStatus(token, kind, ids, it) }
        if (progress != null && entry != null && progress != entry.progress) {
            if (progress > entry.progress) {
                entry.forward()?.let { api.addEpisodes(token, kind, ids, listOf(it)) }
            } else {
                entry.backward()?.let { api.removeEpisode(token, kind, ids, it) }
            }
        }
        score?.let { api.setScore(token, kind, ids, it) }
    }

    suspend fun delete(media: SimklMedia): SimklMedia = change(media) { token -> api.remove(token, media.ref.kind, media.ids()) }

    suspend fun markWatched(ref: SimklRef, season: Int?, episode: Int) = withAccount { token ->
        when (ref.kind) {
            SimklKind.MOVIE -> api.addEpisodes(token, ref.kind, SimklApi.ids(ref), emptyList())
            SimklKind.ANIME -> api.addEpisodes(token, ref.kind, SimklApi.ids(ref), listOf(SimklEpisode(null, episode)))
            SimklKind.SHOW -> api.addEpisodes(token, ref.kind, SimklApi.ids(ref), listOf(SimklEpisode(season ?: 1, episode)), tmdbNumbers = true)
        }
    }

    suspend fun import(ref: SimklRef, status: SimklStatus, lastEpisode: Int?): Boolean {
        val entry = media(ref).entry
        if (entry != null && entry.progress >= (lastEpisode ?: 0)) return false
        withAccount { token ->
            if (lastEpisode == null || lastEpisode <= 0 || status == SimklStatus.COMPLETED) {
                api.setStatus(token, ref.kind, SimklApi.ids(ref), status)
            } else {
                api.addEpisodes(token, ref.kind, SimklApi.ids(ref), (1..lastEpisode).map { SimklEpisode(null, it) }, status)
            }
        }
        return true
    }

    private fun SimklMedia.ids() = entry?.let(SimklApi::ids) ?: SimklApi.ids(ref)

    private suspend fun change(media: SimklMedia, write: suspend (token: String) -> Unit): SimklMedia = syncLock.withLock {
        val before = sync()
        withAccount(write)
        val after = sync()
        val known = before.map { it.id }.toSet()
        val entry = after.firstOrNull { it.id == media.entry?.id }
            ?: after.firstOrNull { it.matches(media.ref) }
            ?: after.filter { it.id !in known && it.kind == media.ref.kind }.singleOrNull()
        media.copy(entry = entry)
    }

    private suspend fun sync(): List<SimklItem> = withAccount { token ->
        val prefs = store.data.first()
        val saved = prefs[SimklKeys.LIST]?.let { decode<List<SimklItem>>(it) }
        val seen = prefs[SimklKeys.ACTIVITIES]?.let { decode<Map<String, String>>(it) }
        val now = api.activities(token)
        if (saved != null && seen != null && seen == now) return@withAccount saved
        val since = seen?.get(ALL)
        val list = if (saved == null || since == null) {
            SimklKind.entries.flatMap { api.list(token, it).items() }
        } else {
            update(token, saved, since, seen, now)
        }.distinctBy { it.id }
        store.edit {
            if (it[SimklKeys.USER_ID] != prefs[SimklKeys.USER_ID]) return@edit
            it[SimklKeys.LIST] = json.encodeToString(list)
            it[SimklKeys.ACTIVITIES] = json.encodeToString(now)
        }
        list
    }

    private suspend fun update(
        token: String,
        saved: List<SimklItem>,
        since: String,
        seen: Map<String, String>,
        now: Map<String, String>,
    ): List<SimklItem> {
        fun moved(kind: SimklKind, name: String) = "${kind.activityKey}.$name".let { seen[it] != now[it] }
        var list = saved
        if (SimklKind.entries.any { kind -> SimklStatus.entries.any { moved(kind, it.apiName) } }) {
            val changed = api.changes(token, since).items()
            val ids = changed.map { it.id }.toSet()
            list = changed + list.filter { it.id !in ids }
        }
        if (SimklKind.entries.any { moved(it, "rated_at") }) {
            val rated = api.ratingChanges(token, since)
            val scores = SimklKind.entries.flatMap(rated::of).associate { it.id to (it.rating ?: 0) }
            list = list.map { item -> scores[item.id]?.let { item.copy(score = it) } ?: item }
        }
        if (SimklKind.entries.any { moved(it, "removed_from_list") }) {
            val listed = api.listedIds(token)
            list = list.filter { it.id in listed }
        }
        return list
    }

    private inline fun <reified T> decode(text: String): T? = runCatching { json.decodeFromString<T>(text) }.getOrNull()

    private suspend fun <T> withAccount(block: suspend (token: String) -> T): T {
        val token = validToken() ?: throw SimklException(Res.string.simkl_error_not_connected, unauthorized = true)
        return try {
            block(token)
        } catch (e: SimklException) {
            if (!e.unauthorized) throw e
            block(validToken(rejected = token) ?: throw e)
        }
    }

    private suspend fun validToken(rejected: String? = null): String? = refreshLock.withLock {
        val prefs = store.data.first()
        val token = prefs[SimklKeys.TOKEN] ?: return@withLock null
        val expiresAt = prefs[SimklKeys.EXPIRES_AT] ?: 0L
        if (token != rejected && expiresAt - REFRESH_MARGIN_MS > currentTimeMillis()) return@withLock token
        val refresh = prefs[SimklKeys.REFRESH_TOKEN] ?: return@withLock token.takeIf { it != rejected && expiresAt > currentTimeMillis() }
        val fresh = try {
            api.refresh(refresh)
        } catch (e: SimklException) {
            if (e.unauthorized) store.edit { it.clear() }
            throw e
        }
        store.edit { it.saveToken(fresh) }
        fresh.accessToken
    }

    private fun MutablePreferences.saveToken(token: SimklTokenDto) {
        this[SimklKeys.TOKEN] = token.accessToken
        token.refreshToken?.let { this[SimklKeys.REFRESH_TOKEN] = it }
        this[SimklKeys.EXPIRES_AT] = currentTimeMillis() + (token.expiresIn ?: DEFAULT_EXPIRES_IN_S) * 1000
    }

    private fun Preferences.toUser(): SimklUser? {
        this[SimklKeys.TOKEN] ?: return null
        val id = this[SimklKeys.USER_ID] ?: return null
        return SimklUser(id, this[SimklKeys.USER_NAME].orEmpty(), this[SimklKeys.USER_AVATAR])
    }

    private companion object {
        const val ALL = "all"
        const val SLOW_DOWN_S = 5
        const val REFRESH_MARGIN_MS = 60_000L
        const val DEFAULT_EXPIRES_IN_S = 7L * 24 * 3600
    }
}
