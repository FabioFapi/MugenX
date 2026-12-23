package com.rix.mugenx.core.data.aniskip

import com.rix.mugenx.core.data.anilist.AniListApi
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Skip times for an episode, cached in memory. Resolves the MyAnimeList id from the one the
 * provider gave or, failing that, from the AniList id through AniList (no login needed).
 * Network errors yield an empty list and are not cached, so a later request can retry.
 */

class AniSkipRepository(
    private val api: AniSkipApi,
    private val aniListApi: AniListApi,
) {
    private val mutex = Mutex()
    private val malIds = mutableMapOf<Int, Int>()
    private val cache = mutableMapOf<Pair<Int, Int>, List<SkipInterval>>()

    suspend fun resolveMalId(myAnimeList: Int?, aniList: Int?): Int? {
        if (myAnimeList != null) return myAnimeList
        if (aniList == null) return null
        mutex.withLock { malIds[aniList] }?.let { return it }
        val mal = runCatching { aniListApi.malId(aniList) }.getOrNull() ?: return null
        mutex.withLock { malIds[aniList] = mal }
        return mal
    }

    suspend fun skipTimes(malId: Int, episode: Int): List<SkipInterval> {
        val key = malId to episode
        mutex.withLock { cache[key] }?.let { return it }
        val intervals = runCatching { api.skipTimes(malId, episode) }.getOrElse { return emptyList() }
        mutex.withLock { cache[key] = intervals }
        return intervals
    }
}
