package com.rix.mugenx.core.data.tmdb

import com.rix.mugenx.core.common.normalizeForSearch

/**
 * Pure rules that tie a title from any extension to its TMDB page. Extensions send different
 * data (some a TMDB id, some an IMDb id, some only AniList/MAL ids, some just a title), so every
 * input is read leniently, and a title search is accepted only when the candidate clearly looks
 * like the same title: better no reviews than the reviews of another film.
 */
object TmdbMatching {

    data class TmdbRef(val id: Int, val kind: TmdbKind?)

    private val KIND_AND_ID = Regex("""\b(movie|tv)\s*[/:_-]\s*(\d+)""", RegexOption.IGNORE_CASE)
    private val BARE_ID = Regex("""^(?:tmdb\s*[:/]\s*)?(\d+)$""", RegexOption.IGNORE_CASE)
    private val IMDB_ID = Regex("""tt\d{5,}""", RegexOption.IGNORE_CASE)

    fun parseTmdbRef(raw: String?): TmdbRef? {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return null
        KIND_AND_ID.find(text)?.let { m ->
            val id = m.groupValues[2].toIntOrNull()?.takeIf { it > 0 } ?: return null
            return TmdbRef(id, if (m.groupValues[1].equals("movie", true)) TmdbKind.MOVIE else TmdbKind.TV)
        }
        return BARE_ID.find(text)?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it > 0 }?.let { TmdbRef(it, null) }
    }

    fun normalizeImdb(raw: String?): String? = raw?.let { IMDB_ID.find(it)?.value?.lowercase() }

    private val NOISE = listOf(
        Regex("""\[[^\]]*]"""),
        Regex("""\((?:sub\s*)?ita\)|\((?:sub|dub|eng|jap|uncensored|uncut|hd|4k)\)""", RegexOption.IGNORE_CASE),
        Regex("""\s[-–:]?\s*(?:sub\s*)?ita$""", RegexOption.IGNORE_CASE),
        Regex("""[:\s-]+(?:season|stagione|saison|temporada)\s*\d+.*$""", RegexOption.IGNORE_CASE),
        Regex("""[:\s-]+\d+(?:st|nd|rd|th)\s+season.*$""", RegexOption.IGNORE_CASE),
        Regex("""\s+s\d{1,2}$""", RegexOption.IGNORE_CASE),
    )

    fun cleanTitle(title: String): String {
        var text = title.trim()
        NOISE.forEach { text = it.replace(text, " ").trim() }
        text = Regex("""\(\s*\d{4}\s*\)$""").replace(text, "").trim()
        return text.trim(' ', '-', '–', ':').ifEmpty { title.trim() }
    }

    fun isArcOf(title: String, series: String): Boolean {
        val clean = cleanTitle(title)
        return (':' in clean || " - " in clean) && normalize(clean).startsWith(normalize(series) + " ")
    }

    fun normalize(title: String): String = buildString {
        normalizeForSearch(title.halfWidth()).forEach { c -> append(if (c.isLetterOrDigit()) c else ' ') }
    }.split(' ').filter { it.isNotEmpty() && it != "the" && it != "a" }.joinToString(" ")

    private fun String.halfWidth(): String =
        map { if (it in '\uFF01'..'\uFF5E') it - 0xFEE0 else it }.joinToString("")

    fun titleSimilarity(a: String, b: String): Double {
        val x = normalize(a)
        val y = normalize(b)
        if (x.isEmpty() || y.isEmpty()) return 0.0
        if (x == y) return 1.0
        if (x.replace(" ", "") == y.replace(" ", "")) return 0.98
        if (x.replace("uu", "u") == y.replace("uu", "u")) return 0.98
        val (short, long) = if (x.length <= y.length) x to y else y to x
        if (short.length >= 4 && " $long ".contains(" $short ")) return 0.85
        val wx = x.split(' ').toSet()
        val wy = y.split(' ').toSet()
        return 0.8 * wx.intersect(wy).size / wx.union(wy).size
    }

    data class Wanted(val titles: List<String>, val year: Int?, val animation: Boolean)

    fun hasSameName(candidate: TmdbTitleDto, wanted: Wanted): Boolean =
        candidate.names.any { name -> wanted.titles.any { titleSimilarity(it, name) >= SAME } }

    fun score(candidate: TmdbTitleDto, wanted: Wanted): Double =
        score(candidate.names, candidate.year, candidate.isAnimation, wanted)

    fun score(names: List<String>, year: Int?, isAnimation: Boolean, wanted: Wanted): Double {
        val similarity = wanted.titles.maxOfOrNull { t -> names.maxOfOrNull { titleSimilarity(t, it) } ?: 0.0 } ?: 0.0
        if (similarity < MIN_SIMILARITY) return 0.0
        val yearScore = when {
            wanted.year == null || year == null -> 0.0
            wanted.year == year -> 0.2
            kotlin.math.abs(wanted.year - year) == 1 -> 0.1
            else -> -0.4
        }
        val genreScore = when {
            !wanted.animation -> 0.0
            isAnimation -> 0.1
            else -> -0.3
        }
        return similarity + yearScore + genreScore
    }

    fun best(candidates: List<TmdbTitleDto>, wanted: Wanted, penalty: Double = 0.0): Pair<TmdbTitleDto, Double>? =
        candidates.map { it to score(it, wanted) - penalty }
            .filter { it.second >= ACCEPT }
            .maxWithOrNull(compareBy<Pair<TmdbTitleDto, Double>> { it.second }.thenBy { it.first.voteCount })

    fun alternativeScore(candidate: TmdbTitleDto, alternativeTitles: List<String>, wanted: Wanted): Double {
        val same = alternativeTitles.filter { name -> wanted.titles.any { titleSimilarity(it, name) >= SAME } }
        return if (same.isEmpty()) 0.0 else score(same, candidate.year, candidate.isAnimation, wanted)
    }

    fun withoutArcSubtitle(title: String): String? =
        title.substringBeforeLast(" - ", "").trim().takeIf { it.isNotEmpty() }

    fun seriesOfArc(results: List<TmdbTitleDto>, query: String, wanted: Wanted): TmdbTitleDto? {
        val only = results.singleOrNull() ?: return null
        if (!wanted.animation || !only.isAnimation) return null
        if (normalize(query).split(' ').size < 3) return null
        val year = only.year
        if (wanted.year != null && year != null && year > wanted.year) return null
        return only
    }

    fun onlyResult(results: List<TmdbTitleDto>, query: String, wanted: Wanted): TmdbTitleDto? {
        val only = results.singleOrNull() ?: return null
        if (normalize(query).split(' ').size < 3) return null
        if (wanted.animation && !only.isAnimation) return null
        val year = only.year
        if (wanted.year != null && year != null && kotlin.math.abs(wanted.year - year) > 1) return null
        return only
    }

    const val ACCEPT = 0.9
    private const val SAME = 0.98
    private const val MIN_SIMILARITY = 0.6
}
