package com.rix.mugenx.core.data.aniskip

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Opening/ending/recap intervals of an episode and the pure logic around them: parsing an AniSkip
 * v2 skip-times response into SkipInterval values (milliseconds, sorted, invalid ones
 * dropped) and finding the interval that is active at a playback position, clamped to the
 * real duration of the video and ignoring the last moments of an interval, where skipping
 * would be pointless.
 */

enum class SkipType { OPENING, ENDING, RECAP }

data class SkipInterval(
    val type: SkipType,
    val startMs: Long,
    val endMs: Long,
)

object SkipIntervals {

    const val END_MARGIN_MS = 1_000L

    fun parse(json: Json, body: String): List<SkipInterval> {
        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return emptyList()
        if (root["found"]?.jsonPrimitive?.booleanOrNull != true) return emptyList()
        val results = root["results"] as? JsonArray ?: return emptyList()
        return results.mapNotNull { element ->
            val result = element as? JsonObject ?: return@mapNotNull null
            val type = when (result["skipType"]?.jsonPrimitive?.contentOrNull) {
                "op", "mixed-op" -> SkipType.OPENING
                "ed", "mixed-ed" -> SkipType.ENDING
                "recap" -> SkipType.RECAP
                else -> return@mapNotNull null
            }
            val interval = result["interval"] as? JsonObject ?: return@mapNotNull null
            val start = interval["startTime"]?.jsonPrimitive?.doubleOrNull ?: return@mapNotNull null
            val end = interval["endTime"]?.jsonPrimitive?.doubleOrNull ?: return@mapNotNull null
            SkipInterval(type, (start * 1000).toLong().coerceAtLeast(0L), (end * 1000).toLong())
        }.let(::normalize)
    }

    fun normalize(intervals: List<SkipInterval>): List<SkipInterval> =
        intervals.filter { it.endMs > it.startMs }
            .distinctBy { it.type }
            .sortedBy { it.startMs }

    fun activeAt(intervals: List<SkipInterval>, positionMs: Long, durationMs: Long): SkipInterval? {
        if (positionMs < 0) return null
        return intervals.firstOrNull { interval ->
            val end = effectiveEnd(interval, durationMs)
            positionMs >= interval.startMs && positionMs < end - END_MARGIN_MS
        }
    }

    fun effectiveEnd(interval: SkipInterval, durationMs: Long): Long =
        if (durationMs > 0) interval.endMs.coerceAtMost(durationMs) else interval.endMs
}
