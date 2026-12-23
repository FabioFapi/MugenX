package com.rix.mugenx.core.data.metadata

import com.rix.mugenx.core.data.tmdb.TmdbLogoDto
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class TitleLogoTest {
    private fun logo(path: String, language: String?, votes: Double = 5.0, width: Int = 500) =
        TmdbLogoDto(filePath = path, language = language, voteAverage = votes, voteCount = 3, width = width)

    private fun pick(vararg logos: TmdbLogoDto, language: String = "it-IT", original: String? = "ja") =
        TitleLogo.pick(logos.toList(), language, original)

    @Test
    fun `the app language comes before the original one`() {
        assertEquals(
            "https://image.tmdb.org/t/p/original/it.png",
            pick(logo("/ja.png", "ja"), logo("/en.png", "en"), logo("/it.png", "it")),
        )
    }

    @Test
    fun `without the app language the original one wins over English`() {
        assertEquals("https://image.tmdb.org/t/p/original/ja.png", pick(logo("/en.png", "en"), logo("/ja.png", "ja")))
    }

    @Test
    fun `English then logos with no language`() {
        assertEquals("https://image.tmdb.org/t/p/original/en.png", pick(logo("/none.png", null), logo("/en.png", "en")))
        assertEquals("https://image.tmdb.org/t/p/original/none.png", pick(logo("/none.png", null), logo("/de.png", "de")))
    }

    @Test
    fun `other languages are never used`() {
        assertNull(pick(logo("/de.png", "de"), logo("/ko.png", "ko")))
    }

    @Test
    fun `same language - the best voted, then the widest`() {
        assertEquals("https://image.tmdb.org/t/p/original/b.png", pick(logo("/a.png", "en", votes = 4.0), logo("/b.png", "en", votes = 6.0)))
        assertEquals("https://image.tmdb.org/t/p/original/wide.png", pick(logo("/small.png", "en", width = 300), logo("/wide.png", "en", width = 900)))
    }

    @Test
    fun `vector files are skipped - the image loader cannot draw them`() {
        assertEquals("https://image.tmdb.org/t/p/original/b.png", pick(logo("/a.svg", "it"), logo("/b.png", "en")))
        assertNull(pick(logo("/a.SVG", "it")))
    }

    @Test
    fun `nothing in, nothing out`() {
        assertNull(pick())
        assertNull(pick(logo("", "it")))
    }
}
