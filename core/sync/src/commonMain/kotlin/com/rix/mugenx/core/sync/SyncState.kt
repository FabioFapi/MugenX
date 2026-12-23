package com.rix.mugenx.core.sync

import kotlinx.serialization.Serializable

@Serializable
data class SyncedEntry(val hash: String, val updatedAt: Long)

/** Sync progress of an account: the server cursor and the state of every record. */
@Serializable
data class SyncState(
    val cursorServerMs: Long = 0L,
    val entries: Map<String, SyncedEntry> = emptyMap(),
)

fun remoteWins(synced: SyncedEntry?, currentHash: String?, currentTimestamp: Long?, remoteUpdatedAt: Long): Boolean {
    val localChanged = currentHash != synced?.hash
    return when {
        !localChanged -> true
        synced == null -> currentTimestamp == null || remoteUpdatedAt >= currentTimestamp
        currentTimestamp != null -> remoteUpdatedAt > currentTimestamp
        else -> false
    }
}
