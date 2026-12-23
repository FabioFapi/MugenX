package com.rix.mugenx.core.data.aniskip

import com.rix.mugenx.core.common.ioDispatcher
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okio.IOException

/**
 * Client for the public AniSkip v2 API (https://api.aniskip.com/v2), no key required:
 * opening, ending and recap skip times of an episode identified by its MyAnimeList id and number.
 * A 404 means AniSkip has no data for that episode and yields an empty list.
 */

class AniSkipApi(
    private val httpClient: HttpClient,
    private val json: Json,
) {
    suspend fun skipTimes(malId: Int, episode: Int): List<SkipInterval> =
        withContext(ioDispatcher) {
            val response = httpClient.get("https://api.aniskip.com/v2/skip-times/$malId/$episode") {
                listOf("op", "ed", "mixed-op", "mixed-ed", "recap").forEach { parameter("types", it) }
                parameter("episodeLength", "0")
                header("Accept", "application/json")
            }
            if (response.status.value == 404) return@withContext emptyList()
            if (!response.status.isSuccess()) throw IOException("AniSkip HTTP ${response.status.value}")
            SkipIntervals.parse(json, response.bodyAsText())
        }
}
