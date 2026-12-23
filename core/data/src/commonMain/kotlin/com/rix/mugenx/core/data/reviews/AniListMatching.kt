package com.rix.mugenx.core.data.reviews

import com.rix.mugenx.core.data.anilist.AniListScoreCandidate
import com.rix.mugenx.core.data.tmdb.TmdbMatching
import kotlin.math.abs

/** Picks the AniList entry a title search means, with the title rules used for TMDB. */
object AniListMatching {
    private const val TIE_MARGIN = 0.1

    fun best(candidates: List<AniListScoreCandidate>, query: String, wanted: TmdbMatching.Wanted): AniListScoreCandidate? {
        val scored = candidates.map { it to TmdbMatching.score(it.titles, it.year, isAnimation = true, wanted = wanted) }
        val accepted = scored.filter { it.second >= TmdbMatching.ACCEPT }
        accepted.maxOfOrNull { it.second }?.let { top ->
            return accepted.filter { it.second >= top - TIE_MARGIN }.maxBy { it.first.popularity }.first
        }
        val only = candidates.singleOrNull() ?: return null
        if (TmdbMatching.normalize(query).split(' ').size < 3) return null
        val year = only.year
        if (wanted.year != null && year != null && abs(wanted.year - year) > 1) return null
        return only
    }
}
