package com.rix.mugenx.core.player

import com.rix.mugenx.core.network.SUBTITLES_OFF
import com.rix.mugenx.core.providerapi.SubtitleTrack
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Track languages as sources label them, matched to the preferred languages of the settings. */
class LanguageCodesTest {

    @Test
    fun codesAndRegionsGiveTheLanguage() {
        assertEquals("en", LanguageCodes.normalize("en"))
        assertEquals("en", LanguageCodes.normalize("en-US"))
        assertEquals("pt", LanguageCodes.normalize("pt_BR"))
        assertEquals("ja", LanguageCodes.normalize("JPN"))
    }

    @Test
    fun labelsWithANameGiveTheLanguage() {
        assertEquals("en", LanguageCodes.normalize("English (CC)"))
        assertEquals("it", LanguageCodes.normalize("Sub ITA"))
        assertEquals("it", LanguageCodes.normalize("Italiano [Forced]"))
        assertEquals("es", LanguageCodes.normalize("Español (Latino)"))
    }

    @Test
    fun twoLettersInsideALabelAreNotALanguage() {
        assertNull(LanguageCodes.normalize("No subs"))
        assertNull(LanguageCodes.normalize(""))
        assertNull(LanguageCodes.normalize(null))
    }

    @Test
    fun initialSubtitleFollowsThePreference() {
        val english = SubtitleTrack(uri = "https://example.com/en.vtt", mimeType = "text/vtt", label = "English")
        val italian = SubtitleTrack(uri = "https://example.com/it.vtt", mimeType = "text/vtt", language = "ita")
        fun request(preferred: String?) = MediaRequest(
            uri = "https://example.com/video.m3u8",
            mimeType = null,
            title = "Episode 1",
            headers = emptyMap(),
            subtitles = listOf(english, italian),
            trackPreferences = TrackPreferences(subtitleLanguage = preferred),
        )
        assertEquals(italian, request("it").initialSubtitle())
        assertEquals(english, request(null).initialSubtitle())
        assertEquals(english, request("ja").initialSubtitle())
        assertNull(request(SUBTITLES_OFF).initialSubtitle())
    }
}
