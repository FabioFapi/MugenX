package com.rix.mugenx.core.database

import kotlinx.coroutines.flow.Flow

/**
 * The personal DAOs of the active profile: every query goes to the database of the profile chosen now,
 * and the observed ones start again on the new profile's when it changes ([ProfileDatabases]).
 */

internal class ProfileWatchlistDao(private val databases: ProfileDatabases) : WatchlistDao {
    override fun observeAll(): Flow<List<WatchlistEntity>> = databases.observe { it.watchlistDao().observeAll() }
    override fun observeOne(providerId: String, itemId: String): Flow<WatchlistEntity?> = databases.observe { it.watchlistDao().observeOne(providerId, itemId) }
    override fun observeIsSaved(providerId: String, itemId: String): Flow<Boolean> = databases.observe { it.watchlistDao().observeIsSaved(providerId, itemId) }
    override suspend fun upsert(entity: WatchlistEntity) = databases.run { it.watchlistDao().upsert(entity) }
    override suspend fun delete(entity: WatchlistEntity) = databases.run { it.watchlistDao().delete(entity) }
}

internal class ProfileLibraryCategoryDao(private val databases: ProfileDatabases) : LibraryCategoryDao {
    override fun observeCategories(): Flow<List<LibraryCategoryEntity>> = databases.observe { it.libraryCategoryDao().observeCategories() }
    override fun observeAssignments(): Flow<List<WatchlistCategoryEntity>> = databases.observe { it.libraryCategoryDao().observeAssignments() }
    override suspend fun nextPosition(): Int = databases.run { it.libraryCategoryDao().nextPosition() }
    override suspend fun insert(category: LibraryCategoryEntity): Long = databases.run { it.libraryCategoryDao().insert(category) }
    override suspend fun upsertCategories(categories: List<LibraryCategoryEntity>) = databases.run { it.libraryCategoryDao().upsertCategories(categories) }
    override suspend fun upsertAssignments(assignments: List<WatchlistCategoryEntity>) = databases.run { it.libraryCategoryDao().upsertAssignments(assignments) }
    override suspend fun rename(id: Long, name: String) = databases.run { it.libraryCategoryDao().rename(id, name) }
    override suspend fun deleteCategory(id: Long) = databases.run { it.libraryCategoryDao().deleteCategory(id) }
    override suspend fun deleteAssignmentsOfCategory(categoryId: Long) = databases.run { it.libraryCategoryDao().deleteAssignmentsOfCategory(categoryId) }
    override suspend fun deleteAssignmentsOfTitle(providerId: String, itemId: String) = databases.run { it.libraryCategoryDao().deleteAssignmentsOfTitle(providerId, itemId) }
    override suspend fun deleteAssignment(providerId: String, itemId: String, categoryId: Long) = databases.run { it.libraryCategoryDao().deleteAssignment(providerId, itemId, categoryId) }
    override suspend fun delete(categoryId: Long) = databases.run { it.libraryCategoryDao().delete(categoryId) }
    override suspend fun setCategories(providerId: String, itemId: String, categoryIds: Set<Long>) = databases.run { it.libraryCategoryDao().setCategories(providerId, itemId, categoryIds) }
}

internal class ProfilePlaybackProgressDao(private val databases: ProfileDatabases) : PlaybackProgressDao {
    override fun observeRecent(): Flow<List<PlaybackProgressEntity>> = databases.observe { it.playbackProgressDao().observeRecent() }
    override fun observeAll(): Flow<List<PlaybackProgressEntity>> = databases.observe { it.playbackProgressDao().observeAll() }
    override suspend fun get(providerId: String, itemId: String): PlaybackProgressEntity? = databases.run { it.playbackProgressDao().get(providerId, itemId) }
    override suspend fun upsert(entity: PlaybackProgressEntity) = databases.run { it.playbackProgressDao().upsert(entity) }
    override fun observeByProvider(providerId: String): Flow<List<PlaybackProgressEntity>> = databases.observe { it.playbackProgressDao().observeByProvider(providerId) }
    override suspend fun hideFromContinueWatching(providerId: String, itemId: String) = databases.run { it.playbackProgressDao().hideFromContinueWatching(providerId, itemId) }
    override fun observeHistory(): Flow<List<PlaybackProgressEntity>> = databases.observe { it.playbackProgressDao().observeHistory() }
    override suspend fun hideFromHistory(providerId: String, itemId: String) = databases.run { it.playbackProgressDao().hideFromHistory(providerId, itemId) }
    override suspend fun hideAllFromHistory() = databases.run { it.playbackProgressDao().hideAllFromHistory() }
    override suspend fun showInHistory(providerId: String, itemId: String) = databases.run { it.playbackProgressDao().showInHistory(providerId, itemId) }
    override suspend fun delete(providerId: String, itemId: String) = databases.run { it.playbackProgressDao().delete(providerId, itemId) }
}

internal class ProfileSearchHistoryDao(private val databases: ProfileDatabases) : SearchHistoryDao {
    override fun observeRecent(): Flow<List<SearchHistoryEntity>> = databases.observe { it.searchHistoryDao().observeRecent() }
    override suspend fun upsert(entity: SearchHistoryEntity) = databases.run { it.searchHistoryDao().upsert(entity) }
    override suspend fun delete(query: String) = databases.run { it.searchHistoryDao().delete(query) }
    override suspend fun clear() = databases.run { it.searchHistoryDao().clear() }
}

internal class ProfileRecentSearchItemDao(private val databases: ProfileDatabases) : RecentSearchItemDao {
    override fun observeRecent(): Flow<List<RecentSearchItemEntity>> = databases.observe { it.recentSearchItemDao().observeRecent() }
    override suspend fun upsert(entity: RecentSearchItemEntity) = databases.run { it.recentSearchItemDao().upsert(entity) }
    override suspend fun trim() = databases.run { it.recentSearchItemDao().trim() }
    override suspend fun record(entity: RecentSearchItemEntity) = databases.run { it.recentSearchItemDao().record(entity) }
    override suspend fun delete(providerId: String, itemId: String) = databases.run { it.recentSearchItemDao().delete(providerId, itemId) }
    override suspend fun clear() = databases.run { it.recentSearchItemDao().clear() }
}

internal class ProfileTitleUpdateDao(private val databases: ProfileDatabases) : TitleUpdateDao {
    override fun observeWithNewEpisodes(): Flow<List<TitleUpdateEntity>> = databases.observe { it.titleUpdateDao().observeWithNewEpisodes() }
    override suspend fun get(providerId: String, itemId: String): TitleUpdateEntity? = databases.run { it.titleUpdateDao().get(providerId, itemId) }
    override suspend fun upsert(entity: TitleUpdateEntity) = databases.run { it.titleUpdateDao().upsert(entity) }
    override suspend fun markSeen(providerId: String, itemId: String) = databases.run { it.titleUpdateDao().markSeen(providerId, itemId) }
    override suspend fun markAllSeen() = databases.run { it.titleUpdateDao().markAllSeen() }
    override suspend fun delete(providerId: String, itemId: String) = databases.run { it.titleUpdateDao().delete(providerId, itemId) }
}

internal class ProfileReleaseReminderDao(private val databases: ProfileDatabases) : ReleaseReminderDao {
    override fun observeAll(): Flow<List<ReleaseReminderEntity>> = databases.observe { it.releaseReminderDao().observeAll() }
    override suspend fun getAll(): List<ReleaseReminderEntity> = databases.run { it.releaseReminderDao().getAll() }
    override suspend fun get(providerId: String, itemId: String, episodeNumber: Int): ReleaseReminderEntity? = databases.run { it.releaseReminderDao().get(providerId, itemId, episodeNumber) }
    override suspend fun upsert(entity: ReleaseReminderEntity) = databases.run { it.releaseReminderDao().upsert(entity) }
    override suspend fun delete(providerId: String, itemId: String, episodeNumber: Int) = databases.run { it.releaseReminderDao().delete(providerId, itemId, episodeNumber) }
}

internal class ProfileWatchActivityDao(private val databases: ProfileDatabases) : WatchActivityDao {
    override fun observeAll(): Flow<List<WatchActivityEntity>> = databases.observe { it.watchActivityDao().observeAll() }
    override suspend fun get(day: Int, hour: Int, providerId: String, titleId: String): WatchActivityEntity? = databases.run { it.watchActivityDao().get(day, hour, providerId, titleId) }
    override suspend fun count(): Int = databases.run { it.watchActivityDao().count() }
    override suspend fun upsert(entity: WatchActivityEntity) = databases.run { it.watchActivityDao().upsert(entity) }
    override suspend fun upsertAll(entities: List<WatchActivityEntity>) = databases.run { it.watchActivityDao().upsertAll(entities) }
    override suspend fun delete(day: Int, hour: Int, providerId: String, titleId: String) = databases.run { it.watchActivityDao().delete(day, hour, providerId, titleId) }
}
