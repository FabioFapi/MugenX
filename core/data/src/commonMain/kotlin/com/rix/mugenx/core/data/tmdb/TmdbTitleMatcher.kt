package com.rix.mugenx.core.data.tmdb

import com.rix.mugenx.core.data.anilist.AniListTitles
import com.rix.mugenx.core.model.MediaDetails
import com.rix.mugenx.core.model.MediaType

/**
 * Ties a title of any extension to TMDB with the first piece of data that works: TMDB id, IMDb
 * id, AniList titles, plain title and year. Used by ratings and reviews and by the calendar of
 * sources that publish none.
 */
class TmdbTitleMatcher(private val tmdb: TmdbApi) {

    suspend fun match(details: MediaDetails, language: String, aniTitles: AniListTitles?): Pair<TmdbKind, TmdbTitleDto>? {
        val item = details.item
        val ids = details.externalIds
        val preferred = when {
            aniTitles != null -> if (aniTitles.isMovie) TmdbKind.MOVIE else TmdbKind.TV
            item.type == MediaType.MOVIE -> TmdbKind.MOVIE
            else -> TmdbKind.TV
        }
        val other = if (preferred == TmdbKind.MOVIE) TmdbKind.TV else TmdbKind.MOVIE
        val wanted = TmdbMatching.Wanted(
            titles = (listOf(item.title, TmdbMatching.cleanTitle(item.title)) + aniTitles?.titles.orEmpty()).distinct(),
            year = item.year ?: aniTitles?.year,
            animation = item.type == MediaType.ANIME || aniTitles != null,
        )

        TmdbMatching.parseTmdbRef(ids.tmdb)?.let { ref ->
            if (ref.kind != null) {
                detailsOrNull(ref.kind, ref.id, language)?.let { return ref.kind to it }
            } else {
                val first = detailsOrNull(preferred, ref.id, language)
                if (first != null && looksLike(first, wanted)) return preferred to first
                val second = detailsOrNull(other, ref.id, language)
                if (second != null && looksLike(second, wanted)) return other to second
                (first?.let { preferred to it } ?: second?.let { other to it })?.let { return it }
            }
        }

        TmdbMatching.normalizeImdb(ids.imdb)?.let { imdb ->
            val found = orNull { tmdb.findByImdb(imdb) }
            val hit = found?.let {
                when (preferred) {
                    TmdbKind.MOVIE -> it.movieResults.firstOrNull()?.let { r -> TmdbKind.MOVIE to r }
                        ?: it.tvResults.firstOrNull()?.let { r -> TmdbKind.TV to r }
                    TmdbKind.TV -> it.tvResults.firstOrNull()?.let { r -> TmdbKind.TV to r }
                        ?: it.movieResults.firstOrNull()?.let { r -> TmdbKind.MOVIE to r }
                }
            }
            if (hit != null) return hit.first to (detailsOrNull(hit.first, hit.second.id, language) ?: hit.second)
        }

        val queries = (aniTitles?.titles.orEmpty().take(2) + TmdbMatching.cleanTitle(item.title))
            .map { it.trim() }.filter { it.length >= 2 }.distinctBy { TmdbMatching.normalize(it) }.take(MAX_QUERIES)
        var best: Pair<TmdbKind, Pair<TmdbTitleDto, Double>>? = null
        for (kind in listOf(preferred, other)) {
            val penalty = if (kind == preferred) 0.0 else OTHER_KIND_PENALTY
            for (query in queries) {
                val results = tmdb.search(kind, query, language)
                val candidate = TmdbMatching.best(results, wanted, penalty)
                    ?: TmdbMatching.onlyResult(results, query, wanted)?.let { it to TmdbMatching.ACCEPT - penalty }
                    ?: continue
                if (best == null || candidate.second > best.second.second) best = kind to candidate
                if (candidate.second >= SURE) break
            }
            if (best == null || !TmdbMatching.hasSameName(best.second.first, wanted)) {
                byEnglishName(kind, queries, wanted, language, penalty)?.let { best = kind to it }
            }
            if (best != null) break
        }
        val (kind, hit) = best
            ?: byAlternativeTitle(listOf(preferred, other), queries, wanted, language)
            ?: seriesOfArc(queries, wanted, language)
            ?: return null
        return kind to (detailsOrNull(kind, hit.first.id, language) ?: hit.first)
    }

    private suspend fun byEnglishName(
        kind: TmdbKind,
        queries: List<String>,
        wanted: TmdbMatching.Wanted,
        language: String,
        penalty: Double,
    ): Pair<TmdbTitleDto, Double>? {
        if (language.startsWith("en")) return null
        return queries.firstNotNullOfOrNull { query ->
            TmdbMatching.best(tmdb.search(kind, query, ENGLISH).filter { TmdbMatching.hasSameName(it, wanted) }, wanted, penalty)
        }
    }

    private suspend fun byAlternativeTitle(
        kinds: List<TmdbKind>,
        queries: List<String>,
        wanted: TmdbMatching.Wanted,
        language: String,
    ): Pair<TmdbKind, Pair<TmdbTitleDto, Double>>? {
        for (kind in kinds) {
            for (query in queries) {
                val hit = tmdb.search(kind, query, language)
                    .filter { !wanted.animation || it.isAnimation }
                    .take(MAX_ALTERNATIVE_CANDIDATES)
                    .map { it to TmdbMatching.alternativeScore(it, alternativeTitles(kind, it.id), wanted) }
                    .filter { it.second >= TmdbMatching.ACCEPT }
                    .maxWithOrNull(compareBy<Pair<TmdbTitleDto, Double>> { it.second }.thenBy { it.first.voteCount })
                if (hit != null) return kind to hit
            }
        }
        return null
    }

    private suspend fun seriesOfArc(
        queries: List<String>,
        wanted: TmdbMatching.Wanted,
        language: String,
    ): Pair<TmdbKind, Pair<TmdbTitleDto, Double>>? {
        for (query in queries.mapNotNull(TmdbMatching::withoutArcSubtitle)) {
            val series = TmdbMatching.seriesOfArc(tmdb.search(TmdbKind.TV, query, language), query, wanted)
            if (series != null) return TmdbKind.TV to (series to TmdbMatching.ACCEPT)
        }
        return null
    }

    private suspend fun alternativeTitles(kind: TmdbKind, id: Int): List<String> =
        orNull { tmdb.alternativeTitles(kind, id) }.orEmpty()

    private fun looksLike(title: TmdbTitleDto, wanted: TmdbMatching.Wanted): Boolean =
        TmdbMatching.score(title, wanted) >= TmdbMatching.ACCEPT

    private suspend fun detailsOrNull(kind: TmdbKind, id: Int, language: String): TmdbTitleDto? =
        orNull { tmdb.details(kind, id, language) }

    private inline fun <T> orNull(request: () -> T): T? =
        try {
            request()
        } catch (_: TmdbNotFoundException) {
            null
        }

    private companion object {
        const val ENGLISH = "en-US"
        const val MAX_QUERIES = 3
        const val MAX_ALTERNATIVE_CANDIDATES = 3
        const val OTHER_KIND_PENALTY = 0.1
        const val SURE = 1.15
    }
}
