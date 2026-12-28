package com.rix.mugenx.core.data.reviews

import com.rix.mugenx.core.model.MediaType
import com.rix.mugenx.core.network.AnimeRatingOption

/**
 * Which platform's score stands for a title, the same in lists and on its page: the first of
 * [ratingOrder] that has one. Anime only use AniList and MyAnimeList, starting from the one
 * chosen in the settings; films and series only use TMDB. When the settings ask for both
 * anime platforms ([averagedSources]), the score is the mean of the two, each with the same
 * weight, or the only one that exists. The page of an anime known to both also offers the three
 * choices, starting from the one of the settings.
 */

internal const val MIN_TMDB_VOTES = 3

internal fun ratingOrder(type: MediaType, anime: AnimeRatingOption): List<ReviewSource> {
    if (type != MediaType.ANIME) return listOf(ReviewSource.TMDB)
    return when (anime) {
        AnimeRatingOption.ANILIST, AnimeRatingOption.BOTH -> listOf(ReviewSource.ANILIST, ReviewSource.MYANIMELIST)
        AnimeRatingOption.MYANIMELIST -> listOf(ReviewSource.MYANIMELIST, ReviewSource.ANILIST)
    }
}

internal fun averagedSources(type: MediaType, anime: AnimeRatingOption): Set<ReviewSource> =
    if (type == MediaType.ANIME && anime == AnimeRatingOption.BOTH) setOf(ReviewSource.ANILIST, ReviewSource.MYANIMELIST) else emptySet()

internal fun chosenScore(type: MediaType, anime: AnimeRatingOption, scores: Map<ReviewSource, Double?>): Double? =
    averagedSources(type, anime).mapNotNull { scores[it] }.takeIf { it.isNotEmpty() }?.average()
        ?: ratingOrder(type, anime).firstNotNullOfOrNull { scores[it] }

internal fun missingSource(order: List<ReviewSource>, averaged: Set<ReviewSource>, scores: Map<ReviewSource, Double?>): ReviewSource? {
    for (source in order) {
        if (source !in averaged && averaged.any { scores[it] != null }) return null
        if (source !in scores) return source
        if (source !in averaged && scores[source] != null) return null
    }
    return null
}

fun TitleRatings.chosen(type: MediaType, anime: AnimeRatingOption): TitleRatings? {
    val order = ratingOrder(type, anime)
    if (type != MediaType.ANIME) return ratings.firstOrNull { it.source in order }?.let { TitleRatings(listOf(it)) }
    val platforms = ratings.filter { it.source in order }.sortedBy { it.source.ordinal }
    if (platforms.size < 2) return platforms.takeIf { it.isNotEmpty() }?.let { TitleRatings(it) }
    val mean = platforms.first().copy(
        score = platforms.map { it.score }.average(),
        voteCount = platforms.sumOf { it.voteCount },
        averagedWith = platforms.last().source,
    )
    val selected = if (anime == AnimeRatingOption.BOTH) 0 else 1 + platforms.indexOfFirst { it.source == order.first() }
    return TitleRatings(listOf(mean) + platforms, selected)
}
