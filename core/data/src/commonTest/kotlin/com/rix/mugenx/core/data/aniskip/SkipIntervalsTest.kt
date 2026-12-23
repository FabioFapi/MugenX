package com.rix.mugenx.core.data.aniskip

import kotlinx.serialization.json.Json
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.Test

/**
 * JVM tests for the skip-interval logic: parsing of AniSkip responses and the interval that
 * is active at a given playback position.
 */

class SkipIntervalsTest {

    private val json = Json { ignoreUnknownKeys = true }

    private val opening = SkipInterval(SkipType.OPENING, 47_000, 137_000)
    private val ending = SkipInterval(SkipType.ENDING, 1_342_000, 1_430_000)

    @Test
    fun `parse converte secondi in millisecondi e ordina`() {
        val body = """
            {"found":true,"results":[
              {"interval":{"startTime":1342.795,"endTime":1430.616},"skipType":"ed","skipId":"b","episodeLength":1446.9},
              {"interval":{"startTime":47.365,"endTime":137.365},"skipType":"op","skipId":"a","episodeLength":1540.0}
            ],"message":"ok","statusCode":200}
        """
        val parsed = SkipIntervals.parse(json, body)
        assertEquals(
            listOf(SkipInterval(SkipType.OPENING, 47_365, 137_365), SkipInterval(SkipType.ENDING, 1_342_795, 1_430_616)),
            parsed,
        )
    }

    @Test
    fun `parse senza risultati o non valido restituisce lista vuota`() {
        assertTrue(SkipIntervals.parse(json, """{"found":false,"results":[],"statusCode":404}""").isEmpty())
        assertTrue(SkipIntervals.parse(json, "not json").isEmpty())
        val unknownAndInverted = """
            {"found":true,"results":[
              {"interval":{"startTime":10,"endTime":20},"skipType":"unknown"},
              {"interval":{"startTime":90,"endTime":30},"skipType":"op"}
            ]}
        """
        assertTrue(SkipIntervals.parse(json, unknownAndInverted).isEmpty())
    }

    @Test
    fun `parse riconosce il riassunto`() {
        val body = """
            {"found":true,"results":[
              {"interval":{"startTime":0,"endTime":45.5},"skipType":"recap"},
              {"interval":{"startTime":47.0,"endTime":137.0},"skipType":"mixed-op"}
            ]}
        """
        assertEquals(
            listOf(SkipInterval(SkipType.RECAP, 0, 45_500), SkipInterval(SkipType.OPENING, 47_000, 137_000)),
            SkipIntervals.parse(json, body),
        )
    }

    @Test
    fun `activeAt trova l'intervallo che contiene la posizione`() {
        val intervals = listOf(opening, ending)
        assertNull(SkipIntervals.activeAt(intervals, 46_999, 1_440_000))
        assertEquals(opening, SkipIntervals.activeAt(intervals, 47_000, 1_440_000))
        assertEquals(opening, SkipIntervals.activeAt(intervals, 100_000, 1_440_000))
        assertNull(SkipIntervals.activeAt(intervals, 500_000, 1_440_000))
        assertEquals(ending, SkipIntervals.activeAt(intervals, 1_400_000, 1_440_000))
    }

    @Test
    fun `activeAt ignora l'ultimo secondo dell'intervallo`() {
        val intervals = listOf(opening)
        assertEquals(opening, SkipIntervals.activeAt(intervals, 135_999, 0))
        assertNull(SkipIntervals.activeAt(intervals, 136_000, 0))
        assertNull(SkipIntervals.activeAt(intervals, 137_000, 0))
    }

    @Test
    fun `la fine viene limitata alla durata reale del video`() {
        val longEnding = SkipInterval(SkipType.ENDING, 1_342_000, 1_500_000)
        assertEquals(1_420_000, SkipIntervals.effectiveEnd(longEnding, 1_420_000))
        assertEquals(longEnding, SkipIntervals.activeAt(listOf(longEnding), 1_418_000, 1_420_000))
        assertNull(SkipIntervals.activeAt(listOf(longEnding), 1_419_500, 1_420_000))
    }

    @Test
    fun `normalize scarta duplicati per tipo e intervalli vuoti`() {
        val normalized = SkipIntervals.normalize(
            listOf(ending, opening, SkipInterval(SkipType.OPENING, 10, 20), SkipInterval(SkipType.ENDING, 5, 5)),
        )
        assertEquals(listOf(opening, ending), normalized)
    }
}
