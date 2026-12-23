package com.rix.mugenx.feature.details

import com.rix.mugenx.core.data.WatchProgress
import com.rix.mugenx.core.model.Episode
import com.rix.mugenx.core.model.Season

/**
 * Episode the Play button of a series starts from: the last episode touched (most recent
 * progress, the later one in the list on a tie, as when marking several watched at once). If it
 * is unfinished it is resumed, otherwise playback moves to the episode after it, crossing into
 * the next season; when the last episode of the series is finished it starts again. Without any
 * progress it is the first episode of the fallback season.
 */

internal data class ResumeTarget(val episode: Episode, val season: Season, val resuming: Boolean)

internal fun resumeTarget(seasons: List<Season>, progress: Map<String, WatchProgress>, fallbackSeason: Int): ResumeTarget? {
    val flat = seasons.flatMap { season -> season.episodes.map { it to season } }
    if (flat.isEmpty()) return null
    val last = flat.withIndex()
        .mapNotNull { (index, pair) -> progress[pair.first.item.id]?.let { Triple(index, pair, it) } }
        .maxWithOrNull(compareBy({ it.third.updatedAtEpochMillis }, { it.first }))
    if (last == null) {
        val season = seasons.getOrNull(fallbackSeason) ?: seasons.first()
        val episode = season.episodes.firstOrNull() ?: flat.first().first
        return ResumeTarget(episode, season, resuming = false)
    }
    val (index, pair, watch) = last
    if (!watch.isWatched) return ResumeTarget(pair.first, pair.second, resuming = true)
    val next = flat.getOrNull(index + 1) ?: return ResumeTarget(pair.first, pair.second, resuming = false)
    return ResumeTarget(next.first, next.second, resuming = true)
}

internal fun singleEpisodeTarget(seasons: List<Season>, progress: Map<String, WatchProgress>, selected: Int?): ResumeTarget? {
    if (seasons.isEmpty() || seasons.any { it.episodes.size != 1 } || seasons.distinctBy { it.number }.size != 1) return null
    fun progressOf(season: Season) = progress[season.episodes.single().item.id]
    val season = selected?.let(seasons::getOrNull)
        ?: seasons.filter { progressOf(it) != null }.maxByOrNull { progressOf(it)!!.updatedAtEpochMillis }
        ?: seasons.first()
    val watch = progressOf(season)
    return ResumeTarget(season.episodes.single(), season, resuming = watch != null && !watch.isWatched && watch.positionMs > 0)
}
