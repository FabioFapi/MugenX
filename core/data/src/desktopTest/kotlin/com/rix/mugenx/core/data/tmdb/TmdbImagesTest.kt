package com.rix.mugenx.core.data.tmdb

import kotlin.test.Test
import kotlin.test.assertEquals

class TmdbImagesTest {
    private val url = TmdbImages.backdrop("/abc.jpg")!!

    @Test
    fun backgroundsGrowWithTheBanner() {
        assertEquals("https://image.tmdb.org/t/p/w1280/abc.jpg", TmdbImages.backdropFor(url, 1200))
        assertEquals("https://image.tmdb.org/t/p/original/abc.jpg", TmdbImages.backdropFor(url, 2400))
    }

    @Test
    fun otherAddressesStayAsTheyAre() {
        assertEquals("https://example.org/cover.jpg", TmdbImages.backdropFor("https://example.org/cover.jpg", 2400))
    }
}
