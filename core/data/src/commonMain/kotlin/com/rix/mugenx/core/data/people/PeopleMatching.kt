package com.rix.mugenx.core.data.people

import com.rix.mugenx.core.data.tmdb.TmdbMatching
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.model.MediaType
import com.rix.mugenx.core.model.PersonCredit
import com.rix.mugenx.core.model.PersonRole
import kotlin.math.abs

/**
 * Pure rules for people: which names answer a query, which roles a credit stands for, how the
 * filmographies of two services become one, and which title of a source is the one of a credit.
 */
internal object PeopleMatching {

    enum class NameMatch { NONE, PARTIAL, SURNAME, FULL }

    private const val MIN_QUERY = 3
    private const val SAME_NAME = 0.98
    private const val CONTAINED = 0.85
    private const val CLEANED = 0.95
    private const val SAME_YEAR = 0.1
    private const val WRONG_KIND = 0.2
    private const val ACCEPT = 0.8
    private const val MAX_PER_SOURCE = 3
    private const val MIN_SHARED_WORD = 4
    private const val MAX_NAMES = 4

    private val SELF = Regex("""^(self|himself|herself|themselves)\b""", RegexOption.IGNORE_CASE)
    private val VOICE = Regex("""\(.*voice.*\)""", RegexOption.IGNORE_CASE)
    private val ANILIST_DIRECTOR = Regex("""^(chief |series |co-)?director\b""", RegexOption.IGNORE_CASE)
    private val ANILIST_WRITER = Regex("""^(script|screenplay|series composition|original story)\b""", RegexOption.IGNORE_CASE)
    private val ANILIST_CREATOR = Regex("""^original creator\b""", RegexOption.IGNORE_CASE)

    fun isLatin(text: String): Boolean = text.any { it in 'a'..'z' || it in 'A'..'Z' }

    fun nameKey(name: String): String = words(name).sorted().joinToString(" ")

    fun matchName(query: String, name: String): NameMatch {
        val asked = words(query)
        val known = words(name)
        if (asked.isEmpty() || known.isEmpty() || asked.sumOf { it.length } < MIN_QUERY) return NameMatch.NONE
        return when {
            asked.sorted() == known.sorted() -> NameMatch.FULL
            known.size > 1 && asked == listOf(known.last()) -> NameMatch.SURNAME
            asked.all { it in known } -> NameMatch.PARTIAL
            asked.size > 1 && asked.dropLast(1).all { it in known } && known.any { it.startsWith(asked.last()) } -> NameMatch.PARTIAL
            else -> NameMatch.NONE
        }
    }

    fun tmdbCastRole(character: String?): PersonRole? {
        val text = character?.trim().orEmpty()
        return when {
            SELF.containsMatchIn(text) -> null
            VOICE.containsMatchIn(text) -> PersonRole.VOICE
            else -> PersonRole.ACTING
        }
    }

    fun tmdbCrewRole(department: String?, job: String?): PersonRole? = when {
        job == "Thanks" -> null
        job == "Director" || job == "Co-Director" -> PersonRole.DIRECTING
        job == "Creator" -> PersonRole.CREATING
        department == "Writing" -> PersonRole.WRITING
        else -> PersonRole.OTHER
    }

    fun aniListRole(staffRole: String): PersonRole = when {
        ANILIST_DIRECTOR.containsMatchIn(staffRole) -> PersonRole.DIRECTING
        ANILIST_CREATOR.containsMatchIn(staffRole) -> PersonRole.CREATING
        ANILIST_WRITER.containsMatchIn(staffRole) -> PersonRole.WRITING
        else -> PersonRole.OTHER
    }

    fun merge(tmdb: List<PersonCredit>, aniList: List<PersonCredit>): List<PersonCredit> {
        val left = aniList.withIndex().toMutableList()
        fun twins(same: (PersonCredit, PersonCredit) -> Boolean, credits: Iterable<PersonCredit>) = credits
            .filter { it.isAnimation }
            .mapNotNull { credit -> left.firstOrNull { same(credit, it.value) }?.let { left.remove(it); credit to it } }
            .toMap()
        val exact = twins(::sameTitle, tmdb)
        val twins = exact + twins(::sameTitleOfAnotherKind, tmdb - exact.keys)
        val ranked = tmdb.mapIndexed { rank, credit ->
            val twin = twins[credit] ?: return@mapIndexed rank to credit
            val other = twin.value
            minOf(rank, twin.index) to credit.copy(
                titles = (credit.titles + other.titles).distinct(),
                type = MediaType.ANIME,
                posterUrl = credit.posterUrl ?: other.posterUrl,
                roles = credit.roles + other.roles,
                aniListId = other.aniListId,
            )
        }
        return (ranked + left.map { it.index to it.value }).sortedBy { it.first }.map { it.second }
    }

    private fun sameTitle(a: PersonCredit, b: PersonCredit): Boolean =
        a.isMovie == b.isMovie && closeYears(a.year, b.year) && shareAName(a, b)

    private fun sameTitleOfAnotherKind(a: PersonCredit, b: PersonCredit): Boolean =
        a.isMovie != b.isMovie && a.year != null && a.year == b.year && shareAName(a, b)

    private fun shareAName(a: PersonCredit, b: PersonCredit): Boolean =
        a.titles.any { x -> b.titles.any { TmdbMatching.titleSimilarity(x, it) >= SAME_NAME } }

    private fun closeYears(a: Int?, b: Int?): Boolean = a == null || b == null || abs(a - b) <= 1

    fun score(credit: PersonCredit, item: MediaItem): Double {
        if (item.type == MediaType.EPISODE || !closeYears(credit.year, item.year)) return 0.0
        if (item.type == MediaType.ANIME && !credit.isAnimation) return 0.0
        val sameYear = credit.year != null && credit.year == item.year
        val raw = similarity(credit, item.title)
        val name = when {
            raw >= SAME_NAME -> 1.0
            similarity(credit, TmdbMatching.cleanTitle(item.title)) >= SAME_NAME -> CLEANED
            raw >= CONTAINED && sameYear -> CONTAINED
            else -> return 0.0
        }
        val wrongKind = item.type == MediaType.MOVIE && !credit.isMovie || item.type == MediaType.TV_SHOW && credit.isMovie
        return name + (if (sameYear) SAME_YEAR else 0.0) - (if (wrongKind) WRONG_KIND else 0.0)
    }

    fun bestItems(credit: PersonCredit, items: List<MediaItem>): List<MediaItem> {
        val scored = items.distinctBy { it.id }.map { it to score(credit, it) }.filter { it.second >= ACCEPT }
        val best = scored.maxOfOrNull { it.second } ?: return emptyList()
        return scored.filter { it.second == best }.map { it.first }.take(MAX_PER_SOURCE)
    }

    fun onlyItem(credit: PersonCredit, query: String, items: List<MediaItem>): MediaItem? {
        val only = items.distinctBy { it.id }.singleOrNull() ?: return null
        if (words(query).size < 2 || only.type == MediaType.EPISODE || !closeYears(credit.year, only.year)) return null
        if (only.type == MediaType.ANIME && !credit.isAnimation) return null
        val found = words(only.title)
        val known = credit.titles.map(::words)
        val sequel = known.any { it.isNotEmpty() && found.size > it.size && found.take(it.size) == it } ||
            found.any { word -> word.all(Char::isDigit) && known.none { word in it } }
        val shared = found.any { word -> word.length >= MIN_SHARED_WORD && known.any { word in it } }
        return only.takeIf { shared && !sequel }
    }

    fun namesToTry(titles: List<String>): List<String> =
        titles.distinctBy(TmdbMatching::normalize).sortedBy { !isLatin(it) }.take(MAX_NAMES)

    private fun similarity(credit: PersonCredit, title: String): Double =
        credit.titles.maxOf { TmdbMatching.titleSimilarity(it, title) }

    private fun words(text: String): List<String> = TmdbMatching.normalize(text).split(' ').filter { it.isNotEmpty() }
}
