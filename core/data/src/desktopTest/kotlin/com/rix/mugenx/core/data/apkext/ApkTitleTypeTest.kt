package com.rix.mugenx.core.data.apkext

import com.rix.mugenx.core.model.MediaType.ANIME
import com.rix.mugenx.core.model.MediaType.MOVIE
import com.rix.mugenx.core.model.MediaType.TV_SHOW
import kotlin.test.Test
import kotlin.test.assertEquals

/** Film, series or anime, read from what extensions write. */
class ApkTitleTypeTest {

    @Test
    fun theFolderOfTheAddressSaysTheType() {
        assertEquals(MOVIE, titleType("Site", "/movie/1003596", emptyList()))
        assertEquals(MOVIE, titleType("Site", "https://host/movies/some-title?x=/tv/1", listOf("Action")))
        assertEquals(TV_SHOW, titleType("Site", "/tv/1396", listOf("Drama", "Crime")))
        assertEquals(ANIME, titleType("Site", "/anime/movie/12", emptyList()))
    }

    @Test
    fun aSiteSplitInTwoSaysItInItsName() {
        assertEquals(MOVIE, titleType("Site (Movie)", "1234-some-title", emptyList()))
        assertEquals(TV_SHOW, titleType("Site (Tv)", "1234-some-title", emptyList()))
    }

    @Test
    fun animeStaysAnime() {
        assertEquals(ANIME, titleType("Site", "/tv/46260", listOf("Animation", "Action & Adventure")))
        assertEquals(ANIME, titleType("Site (Tv)", "12-naruto", listOf("Animazione")))
        assertEquals(ANIME, titleType("AniSite", "/movie/12", emptyList()))
        assertEquals(ANIME, titleType("Example Anime TV", "/tv/12", emptyList()))
    }

    @Test
    fun withoutAClearClueItIsAnime() {
        assertEquals(ANIME, titleType("Site", "9925674919159249", listOf("Action")))
        assertEquals(ANIME, titleType("Site TV", "/series/some-title", emptyList()))
        assertEquals(ANIME, titleType("Site", "/watch/movie", emptyList()))
    }
}
