package com.rix.mugenx.core.data.people

import com.rix.mugenx.core.common.currentLocaleTag
import com.rix.mugenx.core.data.anilist.AniListApi
import com.rix.mugenx.core.data.anilist.AniListStaffCredit
import com.rix.mugenx.core.data.anilist.AniListStaffProfile
import com.rix.mugenx.core.data.metadata.LruCache
import com.rix.mugenx.core.data.people.PeopleMatching.NameMatch
import com.rix.mugenx.core.data.reviews.MIN_TMDB_VOTES
import com.rix.mugenx.core.data.tmdb.TmdbApi
import com.rix.mugenx.core.data.tmdb.TmdbImages
import com.rix.mugenx.core.data.tmdb.TmdbPersonCreditDto
import com.rix.mugenx.core.data.tmdb.TmdbPersonDto
import com.rix.mugenx.core.model.MediaType
import com.rix.mugenx.core.model.Person
import com.rix.mugenx.core.model.PersonCredit
import com.rix.mugenx.core.model.PersonRole
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * People and their filmographies, from TMDB (films and series) and AniList (anime), joined when
 * both know the same person. Without a TMDB key only AniList answers. A search never fails: a
 * service that does not answer, or not in time, only leaves its people out. Little known people are shown only
 * when their full name was typed, so the search of a title is not covered by namesakes. The
 * people of a search and the credits of a person come sorted from the best known.
 */

class PeopleRepository(
    private val tmdb: TmdbApi,
    private val aniList: AniListApi,
) {
    private val knownCredits = LruCache<String, List<PersonCredit>>(MAX_KNOWN)

    private class Found(val person: Person, val match: NameMatch, val fame: Double)

    suspend fun search(query: String): List<Person> = coroutineScope {
        if (PeopleMatching.matchName(query, query) == NameMatch.NONE) return@coroutineScope emptyList()
        val fromTmdb = async { attempt { searchTmdb(query) }.getOrDefault(emptyList()) }
        val fromAniList = async { attempt { searchAniList(query) }.getOrDefault(emptyList()) }
        val known = fromTmdb.await()
        val patience = if (known.any { it.match == NameMatch.FULL || it.match == NameMatch.SURNAME }) SHORT_WAIT_MS else LONG_WAIT_MS
        val anime = withTimeoutOrNull(patience) { fromAniList.await() }.orEmpty().toMutableList()
        fromAniList.cancel()
        val joined = known.map { found ->
            val twin = anime.firstOrNull { PeopleMatching.nameKey(it.person.name) == PeopleMatching.nameKey(found.person.name) }
                ?: return@map found
            anime.remove(twin)
            Found(
                person = found.person.copy(
                    aniListId = twin.person.aniListId,
                    photoUrl = found.person.photoUrl ?: twin.person.photoUrl,
                    role = twin.person.role.takeIf { it == PersonRole.VOICE || found.person.role == null } ?: found.person.role,
                ),
                match = found.match,
                fame = maxOf(found.fame, twin.fame),
            )
        }
        (joined + anime)
            .filter { it.fame >= if (it.match == NameMatch.FULL) MIN_FAME_FULL_NAME else MIN_FAME }
            .sortedWith(compareByDescending<Found> { it.match == NameMatch.FULL }.thenByDescending { it.fame })
            .withoutUnknownNamesakes()
            .take(MAX_PEOPLE)
            .map { it.person }
    }

    private fun List<Found>.withoutUnknownNamesakes(): List<Found> = filterIndexed { index, found ->
        found.person.photoUrl != null ||
            take(index).none { PeopleMatching.nameKey(it.person.name) == PeopleMatching.nameKey(found.person.name) }
    }

    suspend fun warmUp(query: String) {
        if (tmdb.enabled && PeopleMatching.matchName(query, query) != NameMatch.NONE) attempt { findOnTmdb(query) }
    }

    suspend fun credits(person: Person): List<PersonCredit> = withContext(Dispatchers.Default) { loadCredits(person) }

    private suspend fun loadCredits(person: Person): List<PersonCredit> {
        val cacheKey = "${currentLocaleTag()}/${person.key}"
        knownCredits.get(cacheKey)?.let { return it }
        val (fromTmdb, fromAniList) = coroutineScope {
            val films = async { attempt { tmdbCredits(person) } }
            val anime = async { attempt { aniListCredits(person) } }
            val known = films.await()
            val found = if (known.getOrNull().isNullOrEmpty()) anime.await() else withTimeoutOrNull(LONG_WAIT_MS) { anime.await() }
            anime.cancel()
            known to (found ?: Result.failure(IllegalStateException("AniList too slow")))
        }
        val merged = PeopleMatching.merge(fromTmdb.getOrDefault(emptyList()), fromAniList.getOrDefault(emptyList()))
        val error = fromTmdb.exceptionOrNull() ?: fromAniList.exceptionOrNull()
        if (merged.isEmpty() && error != null) throw error
        if (error == null) knownCredits.put(cacheKey, merged)
        return merged
    }

    private suspend fun searchTmdb(query: String): List<Found> {
        if (!tmdb.enabled) return emptyList()
        return findOnTmdb(query)
            .map { Found(it.toPerson(), PeopleMatching.matchName(query, it.name), it.popularity) }
            .filter { it.match != NameMatch.NONE }
    }

    private suspend fun findOnTmdb(query: String): List<TmdbPersonDto> {
        val found = tmdb.searchPeople(query, currentLocaleTag())
        if (!PeopleMatching.isLatin(query) || found.all { PeopleMatching.isLatin(it.name) }) return found
        val names = attempt { tmdb.searchPeople(query, ENGLISH) }.getOrDefault(emptyList()).associate { it.id to it.name }
        return found.map { if (PeopleMatching.isLatin(it.name)) it else it.copy(name = names[it.id] ?: it.name) }
    }

    private suspend fun searchAniList(query: String): List<Found> =
        aniList.searchStaff(query)
            .map { Found(it.toPerson(), PeopleMatching.matchName(query, it.name), it.favourites / FAVOURITES_PER_FAME) }
            .filter { it.match != NameMatch.NONE }

    private suspend fun tmdbCredits(person: Person): List<PersonCredit> {
        if (!tmdb.enabled) return emptyList()
        val language = currentLocaleTag()
        val id = person.tmdbId ?: findOnTmdb(person.name)
            .filter { PeopleMatching.nameKey(it.name) == PeopleMatching.nameKey(person.name) }
            .maxByOrNull { it.popularity }?.id ?: return emptyList()
        val answer = tmdb.personCredits(id, language)
        val roles = answer.cast.map { it to PeopleMatching.tmdbCastRole(it.character) } +
            answer.crew.map { it to PeopleMatching.tmdbCrewRole(it.department, it.job) }
        return roles.filter { (credit, role) -> role != null && !credit.isTalk && credit.names.isNotEmpty() }
            .groupBy { (credit, _) -> credit.mediaType to credit.id }
            .values
            .map { same -> same.first().first to same.mapNotNull { it.second }.toSet() }
            .sortedByDescending { it.first.voteCount }
            .map { (credit, found) -> credit.toCredit(found) }
    }

    private suspend fun aniListCredits(person: Person): List<PersonCredit> {
        val id = person.aniListId ?: aniList.searchStaff(person.name)
            .filter { PeopleMatching.nameKey(it.name) == PeopleMatching.nameKey(person.name) }
            .maxByOrNull { it.favourites }?.id ?: return emptyList()
        return aniList.staffCredits(id)
            .filter { it.titles.isNotEmpty() }
            .sortedByDescending { it.popularity }
            .map { it.toCredit() }
    }

    private fun TmdbPersonDto.toPerson() = Person(
        name = name,
        photoUrl = TmdbImages.profile(profilePath),
        tmdbId = id,
        role = when (department) {
            "Directing" -> PersonRole.DIRECTING
            "Acting" -> PersonRole.ACTING
            "Writing" -> PersonRole.WRITING
            "Creator" -> PersonRole.CREATING
            else -> null
        },
    )

    private fun AniListStaffProfile.toPerson() = Person(
        name = name,
        photoUrl = imageUrl,
        aniListId = id,
        role = occupations.firstNotNullOfOrNull { occupation ->
            when (occupation) {
                "Director" -> PersonRole.DIRECTING
                "Voice Actor" -> PersonRole.VOICE
                "Writer" -> PersonRole.WRITING
                "Mangaka" -> PersonRole.CREATING
                else -> null
            }
        },
    )

    private fun TmdbPersonCreditDto.toCredit(roles: Set<PersonRole>) = PersonCredit(
        titles = names,
        year = year,
        type = when {
            isAnimation && originalLanguage == "ja" -> MediaType.ANIME
            mediaType == "movie" -> MediaType.MOVIE
            else -> MediaType.TV_SHOW
        },
        isMovie = mediaType == "movie",
        isAnimation = isAnimation,
        posterUrl = TmdbImages.poster(posterPath),
        score = voteAverage?.takeIf { it > 0 && voteCount >= MIN_TMDB_VOTES },
        roles = roles,
        tmdbId = id,
    )

    private fun AniListStaffCredit.toCredit() = PersonCredit(
        titles = titles,
        year = year,
        type = MediaType.ANIME,
        isMovie = isMovie,
        isAnimation = true,
        posterUrl = coverUrl,
        score = averageScore?.let { it / 10.0 },
        roles = staffRoles.map(PeopleMatching::aniListRole).toSet() + if (voiced) setOf(PersonRole.VOICE) else emptySet(),
        aniListId = mediaId,
    )

    private suspend fun <T> attempt(block: suspend () -> T): Result<T> =
        runCatching { block() }.onFailure { if (it is CancellationException) throw it }

    private companion object {
        const val ENGLISH = "en-US"
        const val SHORT_WAIT_MS = 500L
        const val LONG_WAIT_MS = 4_000L
        const val MAX_PEOPLE = 10
        const val MAX_KNOWN = 24
        const val MIN_FAME = 1.0
        const val MIN_FAME_FULL_NAME = 0.2
        const val FAVOURITES_PER_FAME = 100.0
    }
}
