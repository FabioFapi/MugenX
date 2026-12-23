package com.rix.mugenx.core.data.metadata

import com.rix.mugenx.core.data.tmdb.TmdbEpisodeDto
import com.rix.mugenx.core.data.tmdb.TmdbEpisodeGroupDto
import com.rix.mugenx.core.data.tmdb.TmdbSeasonSummaryDto
import kotlin.math.abs

/**
 * Pure rules that tie the seasons and episodes of a provider's title to TMDB's.
 *
 * Sites do not agree on seasons: series sites usually follow TMDB (season N, episodes 1..n),
 * anime sites list every season as a title of its own ("Jujutsu Kaisen 2", "... 2nd Season",
 * "... Final Season") numbered 1..n, and some put hundreds of episodes in one list (One Piece).
 * A mapping is used only when it is clearly right: otherwise the provider's episodes stay.
 */
object SeasonMapper {

    sealed interface Mapping {
        data object SameNumbers : Mapping

        data class OneSeason(val tmdbSeason: Int, val offset: Int = 0) : Mapping

        data class SeasonRun(val firstSeason: Int) : Mapping

        data class Specials(val first: Int) : Mapping

        data object Absolute : Mapping

        data object LaterPart : Mapping

        data object None : Mapping
    }

    data class ProviderSeason(val number: Int, val episodes: List<Int>)

    private val ORDINAL = Regex("""(?:^|[\s:\-–])(\d{1,2})(?:st|nd|rd|th)\s+season\b.*$""", RegexOption.IGNORE_CASE)
    private val SEASON_N = Regex("""(?:^|[\s:\-–])(?:season|stagione|saison|temporada|staffel)\s*(\d{1,2})\b.*$""", RegexOption.IGNORE_CASE)
    private val SN = Regex("""\s+s(\d{1,2})$""", RegexOption.IGNORE_CASE)
    private val FINAL = Regex("""(?:^|[\s:\-–])(?:the\s+)?final\s+season\b.*$""", RegexOption.IGNORE_CASE)
    private val PART = Regex("""[\s:\-–]+(?:part|parte|cour)\s*\d{1,2}\s*$""", RegexOption.IGNORE_CASE)
    private val PART_LABEL = Regex("""[\s:\-–]+((?:part|parte|cour)\s*\d{1,2})\s*$""", RegexOption.IGNORE_CASE)
    private val TRAILING_NUMBER = Regex("""\s+(\d{1,2})$""")
    private val SUBTITLED_NUMBER = Regex("""^(.*\D)\s+(\d{1,2})\s*[:\-–]\s+\S.*$""")
    private val ROMAN = Regex("""\s+(II|III|IV|V|VI|VII|VIII|IX|X)$""")
    private val TAGS = Regex("""\s*[\[(][^\])]*[\])]""")
    private val ITA_SUFFIX = Regex("""\s+[-–]?\s*(?:sub\s*)?ita$""", RegexOption.IGNORE_CASE)
    private val NAME_NUMBER_WORDS = setOf("no", "n", "n°", "nº", "vol", "volume", "number", "numero", "episode", "episodio")
    private val ROMAN_VALUES = mapOf("II" to 2, "III" to 3, "IV" to 4, "V" to 5, "VI" to 6, "VII" to 7, "VIII" to 8, "IX" to 9, "X" to 10)

    data class SeasonTitle(val base: String, val season: Int?, val hasMarker: Boolean)

    fun seasonTitle(raw: String): SeasonTitle {
        val source = cleaned(raw)
        ORDINAL.find(source)?.let { return SeasonTitle(strip(source, it), it.groupValues[1].toInt(), true) }
        SEASON_N.find(source)?.let { return SeasonTitle(strip(source, it), it.groupValues[1].toInt(), true) }
        SN.find(source)?.let { return SeasonTitle(strip(source, it), it.groupValues[1].toInt(), true) }
        FINAL.find(source)?.let { return SeasonTitle(strip(source, it), null, true) }
        var base = source
        var marker = false
        PART.find(base)?.let { base = strip(base, it); marker = true }
        SUBTITLED_NUMBER.find(base)?.let { m ->
            val n = m.groupValues[2].toInt()
            val before = m.groupValues[1].trim().substringAfterLast(' ').lowercase()
            if (n in 2..MAX_SEASON && before !in NAME_NUMBER_WORDS && !before.endsWith('.') && !before.endsWith('#')) {
                return SeasonTitle(m.groupValues[1].trim(), n, true)
            }
        }
        TRAILING_NUMBER.find(base)?.let { m ->
            val n = m.groupValues[1].toInt()
            val before = base.substring(0, m.range.first).trim().substringAfterLast(' ').lowercase()
            if (n in 2..MAX_SEASON && before !in NAME_NUMBER_WORDS && !before.endsWith('.') && !before.endsWith('#')) {
                return SeasonTitle(strip(base, m), n, true)
            }
        }
        ROMAN.find(base)?.let { m -> return SeasonTitle(strip(base, m), ROMAN_VALUES.getValue(m.groupValues[1]), true) }
        return SeasonTitle(base, null, marker)
    }

    private fun cleaned(raw: String): String = raw.trim()
        .replace(TAGS, " ")
        .replace(ITA_SUFFIX, "")
        .replace(Regex("""\s+"""), " ")
        .trim()
        .ifEmpty { raw.trim() }

    fun partLabel(raw: String): String? = PART_LABEL.find(cleaned(raw))?.groupValues?.get(1)?.replace(Regex("""\s+"""), " ")?.trim()

    fun partNumber(raw: String): Int? = partLabel(raw)?.filter { it.isDigit() }?.toIntOrNull()

    private fun strip(text: String, match: MatchResult): String =
        text.substring(0, match.range.first).trim().trim(':', '-', '–', ' ').ifEmpty { text }

    fun map(provider: List<ProviderSeason>, tmdb: List<TmdbSeasonSummaryDto>, hint: Int?, year: Int?, hasMarker: Boolean = hint != null): Mapping {
        val seasons = tmdb.filter { it.seasonNumber >= 1 && it.episodeCount > 0 }.sortedBy { it.seasonNumber }
        val withEpisodes = provider.filter { it.episodes.isNotEmpty() }
        if (seasons.isEmpty() || withEpisodes.isEmpty()) return Mapping.None
        val byNumber = seasons.associateBy { it.seasonNumber }

        if (withEpisodes.size >= 2) {
            val fits = withEpisodes.all { p ->
                val s = byNumber[p.number] ?: return@all false
                p.episodes.max() <= s.episodeCount + SLACK
            }
            return if (fits) Mapping.SameNumbers else if (fitsAbsolute(withEpisodes.flatMap { it.episodes }, seasons)) Mapping.Absolute else Mapping.None
        }

        val only = withEpisodes.single()
        val count = only.episodes.size
        val maxEpisode = only.episodes.max()

        if (hint != null) {
            val s = byNumber[hint]
            val offset = s?.let { seasonOffset(only, it, seasons) } ?: return seasonRun(only, seasons, year) ?: Mapping.None
            return Mapping.OneSeason(hint, offset)
        }
        if (only.number > 1) {
            val s = byNumber[only.number]
            val offset = s?.let { seasonOffset(only, it, seasons) } ?: return Mapping.None
            return Mapping.OneSeason(only.number, offset)
        }
        if (seasons.size == 1) {
            val whole = seasons[0]
            if (maxEpisode > whole.episodeCount + SLACK) return Mapping.None
            val began = whole.year
            if (year != null && began != null && year - began > 1 && count + SLACK < whole.episodeCount) return Mapping.LaterPart
            return Mapping.OneSeason(whole.seasonNumber)
        }
        seasonRun(only, seasons, year)?.let { return it }
        if (maxEpisode > seasons[0].episodeCount + SLACK && only.episodes.min() <= 1) {
            return if (fitsAbsolute(only.episodes, seasons)) Mapping.Absolute else Mapping.None
        }
        if (year != null) {
            val sameYear = seasons.filter { it.year != null && abs(it.year!! - year) <= 0 }
                .ifEmpty { seasons.filter { it.year != null && abs(it.year!! - year) <= 1 } }
                .filter { count <= it.episodeCount + SLACK }
            if (sameYear.isNotEmpty()) {
                val pick = sameYear.minBy { abs(it.episodeCount - count) }
                if (!hasMarker && pick.seasonNumber != seasons[0].seasonNumber && seasons[0].year == year) {
                    return Mapping.OneSeason(seasons[0].seasonNumber)
                }
                return Mapping.OneSeason(pick.seasonNumber)
            }
            return Mapping.None
        }
        return if (!hasMarker && maxEpisode <= seasons[0].episodeCount + SLACK) Mapping.OneSeason(seasons[0].seasonNumber) else Mapping.None
    }

    private fun seasonRun(p: ProviderSeason, seasons: List<TmdbSeasonSummaryDto>, year: Int?): Mapping.SeasonRun? {
        val count = p.episodes.size
        if (year == null || p.episodes.min() != 1 || p.episodes.max() != count) return null
        val first = seasons.indices.drop(1).firstOrNull { start ->
            seasons[start].year == year && (start + 2..seasons.size).any { end -> seasons.subList(start, end).sumOf { it.episodeCount } == count }
        } ?: return null
        return Mapping.SeasonRun(seasons[first].seasonNumber)
    }

    private fun seasonOffset(p: ProviderSeason, s: TmdbSeasonSummaryDto, all: List<TmdbSeasonSummaryDto>): Int? {
        if (p.episodes.max() <= s.episodeCount + SLACK) return 0
        val before = all.filter { it.seasonNumber < s.seasonNumber }.sumOf { it.episodeCount }
        return before.takeIf { p.episodes.min() > before && p.episodes.max() <= before + s.episodeCount + SLACK }
    }

    private fun fitsAbsolute(episodes: List<Int>, seasons: List<TmdbSeasonSummaryDto>): Boolean =
        episodes.max() <= seasons.sumOf { it.episodeCount } + SLACK

    fun locate(mapping: Mapping, season: Int, episode: Int, tmdb: List<TmdbSeasonSummaryDto>): Pair<Int, Int>? {
        val seasons = tmdb.filter { it.seasonNumber >= 1 && it.episodeCount > 0 }.sortedBy { it.seasonNumber }
        return when (mapping) {
            Mapping.None, Mapping.LaterPart -> null
            Mapping.SameNumbers -> season to episode
            is Mapping.Specials -> 0 to mapping.first + episode - 1
            is Mapping.OneSeason -> {
                val s = seasons.firstOrNull { it.seasonNumber == mapping.tmdbSeason } ?: return null
                (episode - mapping.offset).takeIf { it in 1..s.episodeCount + SLACK }?.let { mapping.tmdbSeason to it }
            }
            Mapping.Absolute -> locateInARow(episode, seasons)
            is Mapping.SeasonRun -> locateInARow(episode, seasons.filter { it.seasonNumber >= mapping.firstSeason })
        }
    }

    private fun locateInARow(episode: Int, seasons: List<TmdbSeasonSummaryDto>): Pair<Int, Int>? {
        var left = episode
        for (s in seasons) {
            if (left <= s.episodeCount) return s.seasonNumber to left
            left -= s.episodeCount
        }
        return null
    }

    fun neededSeasons(mapping: Mapping, provider: List<ProviderSeason>, tmdb: List<TmdbSeasonSummaryDto>): Set<Int> =
        provider.flatMap { p -> p.episodes.mapNotNull { locate(mapping, p.number, it, tmdb)?.first } }.toSet()

    data class Part(val number: Int, val year: Int?, val offset: Int)

    fun part(episodes: List<TmdbEpisodeDto>, provider: ProviderSeason, hint: Int?, year: Int?, month: Int? = null, starts: List<Int>? = null, today: Long? = null): Part? {
        if (provider.episodes.isEmpty()) return null
        val dated = episodes.sortedBy { it.episodeNumber }
        if (dated.size < 2) return null
        val positions = starts?.map { number -> dated.indexOfFirst { it.episodeNumber == number } }?.takeIf { all -> all.all { it >= 0 } }
            ?: partStarts(dated)
        if (positions.size < 2) return null
        val parts = positions.mapIndexed { index, start ->
            val end = positions.getOrNull(index + 1) ?: dated.size
            Triple(index + 1, start, end - start)
        }
        val min = provider.episodes.min()
        val max = provider.episodes.max()
        val count = provider.episodes.size
        fun offsetOf(start: Int, size: Int): Int? = when {
            max <= size + SLACK -> -start
            min > start && max <= start + size + SLACK -> 0
            else -> null
        }
        val pick = when {
            hint != null -> parts.getOrNull(hint - 1)
            else -> {
                val sameYear = if (year == null) parts else parts.filter { (_, start, _) -> dated[start].airDate?.take(4)?.toIntOrNull() == year }
                val fitting = sameYear.filter { (_, start, size) -> offsetOf(start, size) != null }
                    .filterNot { (_, start, size) -> today != null && isExtra(count, aired(dated.subList(start, start + size), today)) }
                val closest = fitting.minOfOrNull { (_, _, size) -> abs(size - count) }
                val alike = fitting.filter { (_, _, size) -> abs(size - count) == closest }
                alike.singleOrNull()
                    ?: alike.singleOrNull { (_, start, _) -> month != null && dated[start].airDate?.drop(5)?.take(2)?.toIntOrNull() == month }
            }
        } ?: return null
        val (number, start, size) = pick
        val offset = offsetOf(start, size) ?: return null
        return Part(number, dated[start].airDate?.take(4)?.toIntOrNull(), offset)
    }

    fun groupStarts(groups: List<TmdbEpisodeGroupDto>, season: Int): List<Int>? {
        val runs = groups.filter { it.order > 0 }.sortedBy { it.order }
            .map { group -> group.episodes.filter { it.seasonNumber == season }.map { it.episodeNumber }.sorted() }
            .filter { it.isNotEmpty() }
        if (runs.size < 2) return null
        var next = 1
        for (run in runs) {
            if (run.first() != next || run.last() != next + run.size - 1) return null
            next += run.size
        }
        return runs.map { it.first() }
    }

    private fun partStarts(dated: List<TmdbEpisodeDto>): List<Int> {
        val starts = mutableListOf(0)
        for (i in 1 until dated.size) {
            val before = dated[i - 1].airDate?.let(::epochDay)
            val now = dated[i].airDate?.let(::epochDay)
            if (before != null && now != null && now - before > PART_BREAK_DAYS) starts += i
        }
        return starts
    }

    fun splits(episodes: List<TmdbEpisodeDto>): Boolean = partStarts(episodes.sortedBy { it.episodeNumber }).size >= 2

    fun isPartOf(count: Int, season: TmdbSeasonSummaryDto): Boolean = count + SLACK < season.episodeCount

    fun isExtra(count: Int, aired: Int): Boolean = count * EXTRA_RATIO <= aired

    fun aired(episodes: List<TmdbEpisodeDto>, today: Long): Int =
        episodes.count { e -> e.airDate?.let(::epochDay)?.let { it <= today } == true }

    fun specials(specials: List<TmdbEpisodeDto>, provider: ProviderSeason, startDate: String?): Mapping.Specials? {
        val start = startDate?.let(::epochDay) ?: return null
        val count = provider.episodes.size
        if (count == 0 || provider.episodes.min() != 1 || provider.episodes.max() != count) return null
        val near = specials.filter { e -> e.airDate?.let(::epochDay)?.let { abs(it - start) <= SPECIAL_DATE_DAYS } == true }
            .map { it.episodeNumber }.sorted()
        if (near.size != count || near.last() - near.first() != count - 1) return null
        return Mapping.Specials(near.first())
    }

    private fun epochDay(date: String): Long? {
        val parts = date.split('-').mapNotNull { it.toIntOrNull() }
        if (parts.size != 3) return null
        val (y, m, d) = parts
        val yy = if (m <= 2) y - 1 else y
        val era = (if (yy >= 0) yy else yy - 399) / 400
        val yoe = yy - era * 400
        val doy = (153 * (m + (if (m > 2) -3 else 9)) + 2) / 5 + d - 1
        val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
        return era * 146097L + doe - 719468
    }

    private const val PART_BREAK_DAYS = 60

    private const val SLACK = 2
    private const val MAX_SEASON = 20
    private const val EXTRA_RATIO = 3
    private const val SPECIAL_DATE_DAYS = 31
}
