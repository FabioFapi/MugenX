package com.rix.mugenx.core.data

import com.rix.mugenx.core.common.currentTimeMillis

import com.rix.mugenx.core.database.RecentSearchItemDao
import com.rix.mugenx.core.database.RecentSearchItemEntity
import com.rix.mugenx.core.model.MediaItem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json

/**
 * Titles opened from the search screen, most recent first ("Recent items"),
 * stored as serialized MediaItems.
 */

class RecentSearchItemsRepository(
    private val dao: RecentSearchItemDao,
) {
    private val json = Json { ignoreUnknownKeys = true }

    fun observeRecent(): Flow<List<MediaItem>> = dao.observeRecent().map { entities ->
        entities.mapNotNull { runCatching { json.decodeFromString<MediaItem>(it.itemJson) }.getOrNull() }
    }

    suspend fun record(item: MediaItem) = dao.record(
        RecentSearchItemEntity(
            providerId = item.sourceProviderId,
            itemId = item.id,
            itemJson = json.encodeToString(item),
            openedAtEpochMillis = currentTimeMillis(),
        ),
    )

    suspend fun remove(item: MediaItem) = dao.delete(item.sourceProviderId, item.id)

    suspend fun clear() = dao.clear()
}
