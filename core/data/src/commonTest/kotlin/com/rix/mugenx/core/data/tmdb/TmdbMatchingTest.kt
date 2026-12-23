package com.rix.mugenx.core.data.tmdb

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TmdbMatchingTest {

    @Test
    fun `tmdb ids in the forms extensions send`() {
        assertEquals(TmdbMatching.TmdbRef(550, null), TmdbMatching.parseTmdbRef("550"))
        assertEquals(TmdbMatching.TmdbRef(550, null), TmdbMatching.parseTmdbRef(" tmdb:550 "))
        assertEquals(TmdbMatching.TmdbRef(1399, TmdbKind.TV), TmdbMatching.parseTmdbRef("tv/1399"))
        assertEquals(TmdbMatching.TmdbRef(550, TmdbKind.MOVIE), TmdbMatching.parseTmdbRef("movie:550"))
        assertEquals(
            TmdbMatching.TmdbRef(231003, TmdbKind.TV),
            TmdbMatching.parseTmdbRef("https://www.themoviedb.org/tv/231003-lazarus"),
        )
        assertNull(TmdbMatching.parseTmdbRef(null))
        assertNull(TmdbMatching.parseTmdbRef(""))
        assertNull(TmdbMatching.parseTmdbRef("0"))
        assertNull(TmdbMatching.parseTmdbRef("abc"))
    }

    @Test
    fun `imdb ids`() {
        assertEquals("tt0137523", TmdbMatching.normalizeImdb("tt0137523"))
        assertEquals("tt0137523", TmdbMatching.normalizeImdb("https://www.imdb.com/title/tt0137523/"))
        assertEquals("tt0137523", TmdbMatching.normalizeImdb("imdb:TT0137523"))
        assertNull(TmdbMatching.normalizeImdb("0137523"))
        assertNull(TmdbMatching.normalizeImdb(null))
    }

    @Test
    fun `site tags are removed from titles`() {
        assertEquals("One Piece", TmdbMatching.cleanTitle("One Piece (ITA)"))
        assertEquals("Dandadan", TmdbMatching.cleanTitle("Dandadan [SUB ITA]"))
        assertEquals("Dr. Stone", TmdbMatching.cleanTitle("Dr. Stone Season 4"))
        assertEquals("Mushoku Tensei", TmdbMatching.cleanTitle("Mushoku Tensei: 2nd Season"))
        assertEquals("Gomorra", TmdbMatching.cleanTitle("Gomorra - Stagione 3"))
        assertEquals("Dune", TmdbMatching.cleanTitle("Dune (2021)"))
        assertEquals("86", TmdbMatching.cleanTitle("86"))
    }

    @Test
    fun `similar titles`() {
        assertEquals(1.0, TmdbMatching.titleSimilarity("Kaguya-sama: Love Is War!", "kaguya sama love is war"))
        assertEquals(1.0, TmdbMatching.titleSimilarity("Pokémon", "Pokemon"))
        assertTrue(TmdbMatching.titleSimilarity("Lazarus", "Harlan Coben's Lazarus") < 1.0)
        assertTrue(TmdbMatching.titleSimilarity("Naruto", "Boruto") < 0.6)
    }

    private fun tv(id: Int, name: String, date: String?, animation: Boolean = false, votes: Int = 10) =
        TmdbTitleDto(
            id = id,
            name = name,
            originalName = name,
            firstAirDate = date,
            genreIds = if (animation) listOf(16) else emptyList(),
            voteCount = votes,
        )

    @Test
    fun `exact title and year wins over homonyms`() {
        val results = listOf(
            tv(245827, "Harlan Coben's Lazarus", "2025-10-22"),
            tv(231003, "Lazarus", "2025-04-06", animation = true),
            tv(287473, "Biara: Proyecto Lázarus", "2025-03-27"),
        )
        val wanted = TmdbMatching.Wanted(listOf("Lazarus"), 2025, animation = true)
        assertEquals(231003, TmdbMatching.best(results, wanted)?.first?.id)
    }

    @Test
    fun `a wrong year or a different title is not accepted`() {
        val wanted = TmdbMatching.Wanted(listOf("Lazarus"), 1998, animation = false)
        assertNull(TmdbMatching.best(listOf(tv(1, "Lazarus", "2025-04-06")), wanted))
        val other = TmdbMatching.Wanted(listOf("Frieren"), null, animation = true)
        assertNull(TmdbMatching.best(listOf(tv(2, "Lazarus", "2025-04-06", animation = true)), other))
    }

    @Test
    fun `anime prefer animated results`() {
        val results = listOf(
            tv(1, "Monster", "2004-04-07", animation = false, votes = 500),
            tv(2, "Monster", "2004-04-07", animation = true, votes = 300),
        )
        val wanted = TmdbMatching.Wanted(listOf("Monster"), 2004, animation = true)
        assertEquals(2, TmdbMatching.best(results, wanted)?.first?.id)
    }

    @Test
    fun `a romaji long vowel written once or twice`() {
        assertTrue(TmdbMatching.titleSimilarity("Naruto: Shippuuden", "Naruto Shippuden") >= TmdbMatching.ACCEPT)
        assertTrue(TmdbMatching.titleSimilarity("Moon", "Mon") < TmdbMatching.ACCEPT)
    }

    @Test
    fun `an alternative title counts only when it is the whole title`() {
        val conan = tv(30983, "Detective Conan", "1996-01-08", animation = true)
        val wanted = TmdbMatching.Wanted(listOf("Meitantei Conan"), null, animation = true)
        assertTrue(TmdbMatching.alternativeScore(conan, listOf("Case Closed", "Meitantei Conan"), wanted) >= TmdbMatching.ACCEPT)
        assertEquals(0.0, TmdbMatching.alternativeScore(conan, listOf("Meitantei Conan: Zero's Tea Time"), wanted))
    }

    @Test
    fun `an arc belongs to the only series that started before it`() {
        val query = TmdbMatching.withoutArcSubtitle("Bleach: Sennen Kessen-hen - Soukoku-tan")
        assertEquals("Bleach: Sennen Kessen-hen", query)
        assertNull(TmdbMatching.withoutArcSubtitle("Bleach: Sennen Kessen-hen"))
        val bleach = listOf(tv(30984, "Bleach", "2004-10-05", animation = true))
        fun wanted(year: Int?) = TmdbMatching.Wanted(listOf("Bleach: Sennen Kessen-hen - Soukoku-tan"), year, animation = true)
        assertEquals(30984, TmdbMatching.seriesOfArc(bleach, query!!, wanted(2024))?.id)
        assertNull(TmdbMatching.seriesOfArc(bleach, query, wanted(2000)))
        assertNull(TmdbMatching.seriesOfArc(bleach + tv(1, "Bleacher", "2021-01-01", animation = true), query, wanted(2024)))
    }
}
