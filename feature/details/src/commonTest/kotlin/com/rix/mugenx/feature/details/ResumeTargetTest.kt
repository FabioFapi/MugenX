package com.rix.mugenx.feature.details

import com.rix.mugenx.core.data.WatchProgress
import com.rix.mugenx.core.model.Episode
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.model.MediaType
import com.rix.mugenx.core.model.Season
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.Test

/**
 * JVM tests for the episode the Play button of a series starts from.
 */

class ResumeTargetTest {

    private fun episode(season: Int, number: Int) = Episode(
        item = MediaItem("s${season}e$number", "p", MediaType.EPISODE, "Ep $number", null, null, null),
        seasonNumber = season,
        episodeNumber = number,
    )

    private val s1 = Season(1, (1..3).map { episode(1, it) })
    private val s2 = Season(2, (1..2).map { episode(2, it) })
    private val seasons = listOf(s1, s2)

    private fun watched(at: Long) = WatchProgress(1_000, 1_000, at)
    private fun partial(at: Long) = WatchProgress(300, 1_000, at)

    @Test
    fun `senza progressi parte dal primo episodio della stagione selezionata`() {
        val target = resumeTarget(seasons, emptyMap(), fallbackSeason = 1)!!
        assertEquals("s2e1", target.episode.item.id)
        assertFalse(target.resuming)
    }

    @Test
    fun `riprende l'ultimo episodio non finito`() {
        val progress = mapOf("s1e1" to watched(10), "s1e2" to partial(20))
        val target = resumeTarget(seasons, progress, fallbackSeason = 0)!!
        assertEquals("s1e2", target.episode.item.id)
        assertTrue(target.resuming)
    }

    @Test
    fun `dopo un episodio finito passa al successivo anche in un'altra stagione`() {
        val progress = mapOf("s1e3" to watched(30), "s1e1" to partial(5))
        val target = resumeTarget(seasons, progress, fallbackSeason = 0)!!
        assertEquals("s2e1", target.episode.item.id)
        assertEquals(s2, target.season)
    }

    @Test
    fun `a parita di orario vince l'episodio piu avanti`() {
        val progress = mapOf("s1e1" to watched(7), "s1e2" to watched(7))
        assertEquals("s1e3", resumeTarget(seasons, progress, fallbackSeason = 0)!!.episode.item.id)
    }

    @Test
    fun `finita l'ultima puntata ricomincia quella`() {
        val target = resumeTarget(seasons, mapOf("s2e2" to watched(1)), fallbackSeason = 0)!!
        assertEquals("s2e2", target.episode.item.id)
        assertFalse(target.resuming)
    }

    private val sub = Season(1, listOf(episode(1, 1)), label = "SUB")
    private val ita = Season(1, listOf(episode(1, 1).let { it.copy(item = it.item.copy(id = "ita")) }), label = "ITA")
    private val film = listOf(sub, ita)

    @Test
    fun `un film in due versioni parte dalla prima, poi dall'ultima guardata`() {
        assertEquals(ResumeTarget(sub.episodes[0], sub, false), singleEpisodeTarget(film, emptyMap(), null))
        assertEquals(ResumeTarget(ita.episodes[0], ita, true), singleEpisodeTarget(film, mapOf("ita" to partial(5)), null))
        assertEquals(sub, singleEpisodeTarget(film, mapOf("ita" to partial(5)), 0)!!.season)
    }

    @Test
    fun `finito un film non si continua con l'altra versione`() {
        assertEquals(ResumeTarget(sub.episodes[0], sub, false), singleEpisodeTarget(film, mapOf("s1e1" to watched(5)), null))
    }

    @Test
    fun `con piu episodi o piu stagioni resta la lista`() {
        assertNull(singleEpisodeTarget(listOf(s1), emptyMap(), null))
        assertNull(singleEpisodeTarget(listOf(sub, s1), emptyMap(), null))
        assertNull(singleEpisodeTarget(listOf(sub, Season(2, listOf(episode(2, 1)))), emptyMap(), null))
        assertNull(singleEpisodeTarget(emptyList(), emptyMap(), null))
    }

    @Test
    fun `senza episodi non c'e target`() {
        assertNull(resumeTarget(emptyList(), emptyMap(), fallbackSeason = 0))
    }
}
