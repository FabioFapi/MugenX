package com.rix.mugenx.core.data.tmdb

import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.measureTime

class RequestPacerTest {
    @Test
    fun turnsAskedTogetherAreSpaced() {
        val pacer = RequestPacer(20.milliseconds)
        val took = measureTime { runBlocking { repeat(11) { launch { pacer.awaitTurn() } } } }
        assertTrue(took >= 195.milliseconds, "$took")
    }

    @Test
    fun aPauseHoldsEveryoneBack() {
        val pacer = RequestPacer(1.milliseconds)
        val took = measureTime { runBlocking { pacer.pause(200.milliseconds); pacer.awaitTurn() } }
        assertTrue(took >= 195.milliseconds, "$took")
    }
}
