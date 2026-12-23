package com.rix.mugenx.core.data

import com.rix.mugenx.core.common.currentTimeMillis

import com.rix.mugenx.core.database.WatchlistDao
import com.rix.mugenx.core.database.WatchlistEntity
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.model.MediaType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Local library: titles saved by the user with a watch status (plan to watch, watching,
 * on hold, completed, dropped), persisted in the watchlist table.
 */

enum class LibraryStatus { PLAN_TO_WATCH, WATCHING, ON_HOLD, COMPLETED, DROPPED }

data class LibraryEntry(val item: MediaItem, val status: LibraryStatus, val addedAtEpochMillis: Long = 0L)

class LibraryRepository(
    private val watchlistDao: WatchlistDao,
) {
    fun observeWatchlist(): Flow<List<LibraryEntry>> = watchlistDao.observeAll().map { entities ->
        entities.map { it.toLibraryEntry() }
    }

    fun observeEntry(item: MediaItem): Flow<LibraryEntry?> =
        watchlistDao.observeOne(item.sourceProviderId, item.id).map { it?.toLibraryEntry() }

    fun observeIsSaved(item: MediaItem): Flow<Boolean> =
        watchlistDao.observeIsSaved(item.sourceProviderId, item.id)

    suspend fun setStatus(item: MediaItem, status: LibraryStatus) {
        watchlistDao.upsert(
            WatchlistEntity(
                providerId = item.sourceProviderId,
                itemId = item.id,
                title = item.title,
                posterUrl = item.posterUrl,
                type = item.type.name,
                status = status.name,
                addedAtEpochMillis = currentTimeMillis(),
            ),
        )
    }

    suspend fun remove(item: MediaItem) {
        watchlistDao.delete(
            WatchlistEntity(
                providerId = item.sourceProviderId,
                itemId = item.id,
                title = item.title,
                posterUrl = item.posterUrl,
                type = item.type.name,
                status = LibraryStatus.PLAN_TO_WATCH.name,
                addedAtEpochMillis = 0,
            ),
        )
    }

    private fun WatchlistEntity.toLibraryEntry() = LibraryEntry(
        item = MediaItem(
            id = itemId,
            sourceProviderId = providerId,
            type = runCatching { MediaType.valueOf(type) }.getOrDefault(MediaType.MOVIE),
            title = title,
            posterUrl = posterUrl,
            backdropUrl = null,
            year = null,
        ),
        status = runCatching { LibraryStatus.valueOf(status) }.getOrDefault(LibraryStatus.PLAN_TO_WATCH),
        addedAtEpochMillis = addedAtEpochMillis,
    )
}
