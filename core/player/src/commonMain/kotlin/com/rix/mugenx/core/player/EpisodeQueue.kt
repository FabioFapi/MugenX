package com.rix.mugenx.core.player

import com.rix.mugenx.core.model.isGenericEpisodeTitle
import com.rix.mugenx.core.model.MediaDetails
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.model.Season
import com.rix.mugenx.core.resources.*
import org.jetbrains.compose.resources.getString

/**
 * Episodes the player can move through (next / previous / autoplay) when it starts [item]: every
 * season of the same version (SUB, ITA...) as [season], so playback can continue into the next
 * season; each entry keeps the label of its season. With no [season] (a movie) the queue is empty.
 */
data class EpisodeQueue(
    val queue: List<MediaItem>,
    val queueIndex: Int,
    val tracking: Tracking?,
    val titles: List<String>,
    val seasons: List<String>,
    val labels: List<String>,
    val series: MediaItem?,
    val version: String?,
) {
    companion object {
        suspend fun build(item: MediaItem, details: MediaDetails?, season: Season?): EpisodeQueue {
            val seasons = season?.let { current ->
                details?.seasons.orEmpty()
                    .filter { it.label == current.label && it.episodes.isNotEmpty() }
                    .ifEmpty { listOf(current) }
            }.orEmpty()
            val episodes = seasons.flatMap { it.episodes }
            val queue = episodes.map { it.item }
            val multiSeason = seasons.size > 1
            return EpisodeQueue(
                queue = queue,
                queueIndex = queue.indexOfFirst { it.id == item.id },
                tracking = Tracking.from(
                    details?.externalIds,
                    episodes.associate { it.item.id to it.episodeNumber }.ifEmpty { mapOf(item.id to 1) },
                    episodes.associate { it.item.id to it.seasonNumber },
                ),
                titles = episodes.map { episode ->
                    val number = getString(Res.string.details_episode, episode.episodeNumber)
                    episode.title
                        ?.takeIf { it.isNotBlank() && !isGenericEpisodeTitle(it, episode.episodeNumber) }
                        ?.let { "$number · $it" }
                        ?: number
                },
                seasons = if (multiSeason) {
                    seasons.flatMap { s -> List(s.episodes.size) { getString(Res.string.details_season, s.number) } }
                } else {
                    emptyList()
                },
                labels = seasons.flatMap { s ->
                    s.episodes.map { episode ->
                        val number = getString(Res.string.details_episode, episode.episodeNumber)
                        if (multiSeason) "${getString(Res.string.details_season, s.number)} · $number" else number
                    }
                },
                series = if (season != null) details?.item else null,
                version = season?.label,
            )
        }

        suspend fun forEpisode(item: MediaItem, details: MediaDetails, version: String?): EpisodeQueue? {
            val containing = details.seasons.filter { s -> s.episodes.any { it.item.id == item.id } }
            val season = containing.firstOrNull { it.label == version } ?: containing.firstOrNull() ?: return null
            return build(item, details, season)
        }
    }
}

fun AppPlayerViewModel.playSources(item: MediaItem, sources: List<StreamSource>, queue: EpisodeQueue?, fromStart: Boolean = false) =
    if (queue == null) {
        playSources(item, sources, fromStart = fromStart)
    } else {
        playSources(
            item = item,
            sources = sources,
            queue = queue.queue,
            queueIndex = queue.queueIndex,
            tracking = queue.tracking,
            queueTitles = queue.titles,
            queueSeasons = queue.seasons,
            queueLabels = queue.labels,
            series = queue.series,
            version = queue.version,
            fromStart = fromStart,
        )
    }
