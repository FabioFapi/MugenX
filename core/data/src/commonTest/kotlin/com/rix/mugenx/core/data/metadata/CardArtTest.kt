package com.rix.mugenx.core.data.metadata

import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.model.MediaType
import kotlin.test.Test
import kotlin.test.assertEquals

class CardArtTest {

    private val item = MediaItem(
        id = "jjk",
        sourceProviderId = "examplesource",
        type = MediaType.ANIME,
        title = "Jujutsu Kaisen (ITA)",
        posterUrl = "https://site.example/cover.jpg",
        backdropUrl = "https://site.example/vertical.jpg",
        year = 2020,
    )
    private val art = CardArt(
        title = "Jujutsu Kaisen",
        posterUrl = "https://image.tmdb.org/t/p/w342/poster.jpg",
        backdropUrl = "https://image.tmdb.org/t/p/w1280/back.jpg",
        year = 2021,
    )

    @Test
    fun theProvidersCoverComesFirst() {
        assertEquals("https://site.example/cover.jpg", item.withCardArt(art).posterUrl)
    }

    @Test
    fun tmdbsPosterOnlyStandsInForAMissingCover() {
        assertEquals(art.posterUrl, item.copy(posterUrl = null).withCardArt(art).posterUrl)
        assertEquals(art.posterUrl, item.copy(posterUrl = "").withCardArt(art).posterUrl)
        assertEquals(art.posterUrl, item.copy(posterUrl = "   ").withCardArt(art).posterUrl)
    }

    @Test
    fun noCoverAnywhereStaysNone() {
        assertEquals(null, item.copy(posterUrl = "").withCardArt(art.copy(posterUrl = null)).posterUrl)
    }

    @Test
    fun titleYearAndBackgroundAreTmdbs() {
        val shown = item.withCardArt(art)
        assertEquals("Jujutsu Kaisen", shown.title)
        assertEquals(2021, shown.year)
        assertEquals("https://image.tmdb.org/t/p/w1280/back.jpg", shown.backdropUrl)
    }

    @Test
    fun whatTmdbLacksStaysTheProviders() {
        val shown = item.withCardArt(CardArt(title = null, posterUrl = null, backdropUrl = null, year = null))
        assertEquals(item, shown)
    }

    @Test
    fun idsTypeAndProviderNeverChange() {
        val shown = item.withCardArt(art)
        assertEquals("jjk", shown.id)
        assertEquals("examplesource", shown.sourceProviderId)
        assertEquals(MediaType.ANIME, shown.type)
    }
}
