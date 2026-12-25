package com.rix.mugenx.core.data.people

import com.rix.mugenx.core.data.people.PeopleMatching.NameMatch
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.model.MediaType
import com.rix.mugenx.core.model.PersonCredit
import com.rix.mugenx.core.model.PersonRole
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Names, roles, joined filmographies and the choice of a source's title. */
class PeopleMatchingTest {

    private fun credit(
        vararg titles: String,
        year: Int? = null,
        movie: Boolean = true,
        animation: Boolean = false,
        roles: Set<PersonRole> = setOf(PersonRole.DIRECTING),
        tmdb: Int? = null,
        aniList: Int? = null,
    ) = PersonCredit(
        titles.toList(), year, if (animation) MediaType.ANIME else MediaType.MOVIE, movie, animation, null, null, roles, tmdb, aniList,
    )

    private fun item(title: String, year: Int? = null, type: MediaType = MediaType.MOVIE) =
        MediaItem("$title-$year", "source", type, title, null, null, year)

    @Test
    fun aNameIsFoundInAnyOrderAndBySurname() {
        assertEquals(NameMatch.FULL, PeopleMatching.matchName("miyazaki hayao", "Hayao Miyazaki"))
        assertEquals(NameMatch.SURNAME, PeopleMatching.matchName("nolan", "Christopher Nolan"))
        assertEquals(NameMatch.PARTIAL, PeopleMatching.matchName("nolan", "Nolan North"))
        assertEquals(NameMatch.PARTIAL, PeopleMatching.matchName("hayao miya", "Hayao Miyazaki"))
        assertEquals(NameMatch.NONE, PeopleMatching.matchName("one piece", "Hayao Miyazaki"))
        assertEquals(NameMatch.NONE, PeopleMatching.matchName("it", "It"))
    }

    @Test
    fun rolesSetDirectorsApartFromOtherDirections() {
        assertEquals(PersonRole.DIRECTING, PeopleMatching.aniListRole("Director (eps 8, 10)"))
        assertEquals(PersonRole.OTHER, PeopleMatching.aniListRole("Episode Director (eps 1-26)"))
        assertEquals(PersonRole.OTHER, PeopleMatching.aniListRole("Animation Director"))
        assertEquals(PersonRole.OTHER, PeopleMatching.tmdbCrewRole("Production", "Director of Operations"))
        assertEquals(PersonRole.CREATING, PeopleMatching.tmdbCrewRole("Creator", "Creator"))
        assertEquals(PersonRole.VOICE, PeopleMatching.tmdbCastRole("Totoro (voice)"))
        assertNull(PeopleMatching.tmdbCastRole("Self - Commentator"))
    }

    @Test
    fun theSameAnimeOfTwoServicesIsOneCredit() {
        val merged = PeopleMatching.merge(
            tmdb = listOf(
                credit("La città incantata", "千と千尋の神隠し", year = 2001, animation = true, tmdb = 129),
                credit("Un film", year = 1990, tmdb = 1),
            ),
            aniList = listOf(
                credit("Spirited Away", "千と千尋の神隠し", year = 2001, animation = true, roles = setOf(PersonRole.WRITING), aniList = 199),
                credit("Un film", year = 1990, animation = true, aniList = 2),
            ),
        )
        assertEquals(3, merged.size)
        val first = merged.first()
        assertEquals("La città incantata", first.title)
        assertEquals(listOf<Any?>(129, 199), listOf(first.tmdbId, first.aniListId))
        assertEquals(setOf(PersonRole.DIRECTING, PersonRole.WRITING), first.roles)
    }

    @Test
    fun aSequelOrARemakeIsNotTheTitle() {
        val matrix = credit("Matrix", "The Matrix", year = 1999)
        val items = listOf(item("Matrix Reloaded", 2003), item("The Matrix", 1999), item("Matrix", 2021), item("Matrix Resurrections"))
        assertEquals(listOf("The Matrix"), PeopleMatching.bestItems(matrix, items).map { it.title })
        assertEquals(emptyList(), PeopleMatching.bestItems(matrix, listOf(item("Matrix Reloaded"))))
    }

    @Test
    fun theExactNameWinsOverASeasonOrADub() {
        val series = credit("Attack on Titan", "Shingeki no Kyojin", year = 2013, movie = false, animation = true)
        val anime = MediaType.ANIME
        val items = listOf(item("Shingeki no Kyojin Season 2", type = anime), item("Shingeki no Kyojin", type = anime))
        assertEquals(listOf("Shingeki no Kyojin"), PeopleMatching.bestItems(series, items).map { it.title })
        assertEquals(1, PeopleMatching.bestItems(series, listOf(item("Shingeki no Kyojin (ITA)", type = anime))).size)
        assertEquals(emptyList(), PeopleMatching.bestItems(credit("Attack on Titan", year = 2015), listOf(item("Attack on Titan", type = anime))))
    }

    @Test
    fun theOnlyAnswerToAFullNameMayBeWrittenDifferently() {
        val anime = MediaType.ANIME
        val mononoke = credit("Princess Mononoke", "もののけ姫", "Mononoke-hime", year = 1997, animation = true)
        fun only(credit: PersonCredit, query: String, vararg titles: String) =
            PeopleMatching.onlyItem(credit, query, titles.map { item(it, type = anime) })?.title
        assertEquals("Principessa Mononoke", only(mononoke, "Princess Mononoke", "Principessa Mononoke"))
        assertNull(only(mononoke, "Princess Mononoke", "Principessa Mononoke", "The Morose Mononokean"))
        assertNull(only(mononoke, "Princess Mononoke", "Un altro anime"))
        val titan = credit("Attack on Titan", year = 2013, movie = false, animation = true)
        assertNull(only(titan, "Attack on Titan", "Attack on Titan: Final Season"))
        assertNull(only(titan, "Attack on Titan", "L'attacco Titan 2"))
        assertEquals(listOf("Princess Mononoke", "Mononoke-hime", "もののけ姫"), PeopleMatching.namesToTry(mononoke.titles))
    }

    @Test
    fun wideDigitsAreTheSameDigits() {
        val local = credit("5 cm al secondo", "秒速5センチメートル", year = 2007, animation = true)
        val anime = credit("5 Centimeters per Second", "秒速５センチメートル", year = 2007, animation = true)
        assertEquals(1, PeopleMatching.merge(listOf(local), listOf(anime)).size)
    }

    @Test
    fun aShortFilmMayBeAnEpisodeForTheOtherService() {
        val film = credit("Local name", "ほしのこえ", year = 2002, animation = true)
        val special = credit("Hoshi no Koe", "ほしのこえ", year = 2002, movie = false, animation = true)
        assertEquals(1, PeopleMatching.merge(listOf(film), listOf(special)).size)
        val sameKind = credit("Other", "ほしのこえ", year = 2002, animation = true)
        val merged = PeopleMatching.merge(listOf(film), listOf(special, sameKind))
        assertEquals(2, merged.size)
        assertEquals(listOf("Local name", "ほしのこえ", "Other"), merged.first().titles)
    }
}
