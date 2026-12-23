package com.rix.mugenx.core.sync

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SyncConflictsTest {
    private val synced = SyncedEntry(hash = "h1", updatedAt = 100)

    @Test
    fun serverWinsWhenLocalUnchanged() {
        assertTrue(remoteWins(synced, currentHash = "h1", currentTimestamp = 500, remoteUpdatedAt = 50))
        assertTrue(remoteWins(null, currentHash = null, currentTimestamp = null, remoteUpdatedAt = 1))
    }

    @Test
    fun firstMergeKeepsNewerLocalRecords() {
        assertTrue(remoteWins(null, currentHash = "x", currentTimestamp = null, remoteUpdatedAt = 1))
        assertTrue(remoteWins(null, currentHash = "x", currentTimestamp = 100, remoteUpdatedAt = 100))
        assertFalse(remoteWins(null, currentHash = "x", currentTimestamp = 200, remoteUpdatedAt = 100))
    }

    @Test
    fun bothChangedNewerWins() {
        assertTrue(remoteWins(synced, currentHash = "h2", currentTimestamp = 150, remoteUpdatedAt = 200))
        assertFalse(remoteWins(synced, currentHash = "h2", currentTimestamp = 300, remoteUpdatedAt = 200))
        assertFalse(remoteWins(synced, currentHash = "h2", currentTimestamp = null, remoteUpdatedAt = 900))
    }

    @Test
    fun projectUrlIsNormalized() {
        assertEquals("https://abc.supabase.co", SupabaseProject.normalizeUrl(" https://abc.supabase.co/ "))
        assertEquals(null, SupabaseProject.normalizeUrl("abc.supabase.co"))
        assertEquals(null, SupabaseProject.normalizeUrl("https://"))
    }
}
