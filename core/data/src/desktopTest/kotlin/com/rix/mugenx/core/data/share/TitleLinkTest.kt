package com.rix.mugenx.core.data.share

import com.rix.mugenx.core.model.ExternalIds
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.model.MediaType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What a shared link says of a title, and what the app understands of the links it receives. */
class TitleLinkTest {
    private fun item(title: String, type: MediaType, year: Int?) = MediaItem("https://secret.host/1", "secret.provider", type, title, null, null, year)
    private fun opened(link: String) = TitleLink.parse("mugenx://title?" + link.substringAfter('#'))!!

    @Test
    fun aFilmArrivesAsItWasShared() {
        val link = TitleLink.of(item("Dalle 9 alle 5… & (altro) + #1", MediaType.MOVIE, 1980), ExternalIds(tmdb = "movie/19494", imdb = "tt0080319"), "Nine to Five")
        assertTrue(link.startsWith("https://fabiofapi.github.io/MugenX/open/#t=Dalle%209%20alle%205"), link)
        assertFalse("secret" in link || ' ' in link || '+' in link, link)
        val credit = opened(link)
        assertEquals(listOf("Dalle 9 alle 5… & (altro) + #1", "Nine to Five"), credit.titles)
        assertEquals(listOf(1980, 19494, null), listOf(credit.year, credit.tmdbId, credit.aniListId))
        assertEquals(listOf(true, false), listOf(credit.isMovie, credit.isAnimation))
        assertEquals(MediaType.MOVIE, credit.type)
    }

    @Test
    fun anAnimeKeepsItsTypeAndIds() {
        val series = opened(TitleLink.of(item("葬送のフリーレン", MediaType.ANIME, null), ExternalIds(aniList = 154587, tmdb = "209867")))
        assertEquals(listOf("葬送のフリーレン"), series.titles)
        assertEquals(listOf(false, true), listOf(series.isMovie, series.isAnimation))
        assertEquals(listOf(null, 209867, 154587), listOf(series.year, series.tmdbId, series.aniListId))
        assertTrue(opened(TitleLink.of(item("Kimi no Na wa.", MediaType.ANIME, 2016), ExternalIds(tmdb = "movie/372058"))).isMovie)
    }

    @Test
    fun brokenLinksAreIgnored() {
        assertNull(TitleLink.parse("mugenx://title?y=2020"))
        assertNull(TitleLink.parse("mugenx://title?t=%zz"))
        assertNull(TitleLink.parse("mugenx://titles?t=a"))
        assertNull(TitleLink.parse(null))
        assertEquals(200, TitleLink.parse("mugenx://title?t=" + "a".repeat(5000))!!.title.length)
        val requests = SharedTitleRequests()
        assertFalse(requests.handle("mugenx://repo?url=x"))
        assertTrue(requests.handle("mugenx://title/?t=Lazarus&k=tv"))
        assertEquals("Lazarus", requests.pending.value?.title)
        requests.consume()
        assertNull(requests.pending.value)
    }
}
