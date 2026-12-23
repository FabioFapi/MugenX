package com.rix.mugenx.core.data

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** "Mark as watched at X%": the share chosen in the settings decides when a title is watched. */
class WatchProgressTest {

    @Test
    fun defaultThresholdIsNinetyPercent() {
        assertTrue(WatchProgress(positionMs = 900, durationMs = 1_000).isWatched)
        assertFalse(WatchProgress(positionMs = 899, durationMs = 1_000).isWatched)
    }

    @Test
    fun chosenThresholdIsUsed() {
        assertTrue(WatchProgress(positionMs = 700, durationMs = 1_000, watchedRatio = 0.7f).isWatched)
        assertFalse(WatchProgress(positionMs = 950, durationMs = 1_000, watchedRatio = 1f).isWatched)
        assertTrue(WatchProgress(positionMs = 1_000, durationMs = 1_000, watchedRatio = 1f).isWatched)
    }

    @Test
    fun unknownDurationIsNeverWatched() {
        assertFalse(WatchProgress(positionMs = 500, durationMs = 0, watchedRatio = 0.5f).isWatched)
    }
}
