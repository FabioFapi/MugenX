package com.rix.mugenx.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** DAO for library categories and the titles assigned to them. */
@Dao
interface LibraryCategoryDao {
    @Query("SELECT * FROM library_category ORDER BY position, id")
    fun observeCategories(): Flow<List<LibraryCategoryEntity>>

    @Query("SELECT * FROM watchlist_category")
    fun observeAssignments(): Flow<List<WatchlistCategoryEntity>>

    @Query("SELECT COALESCE(MAX(position), -1) + 1 FROM library_category")
    suspend fun nextPosition(): Int

    @Insert
    suspend fun insert(category: LibraryCategoryEntity): Long

    @Upsert
    suspend fun upsertCategories(categories: List<LibraryCategoryEntity>)

    @Upsert
    suspend fun upsertAssignments(assignments: List<WatchlistCategoryEntity>)

    @Query("UPDATE library_category SET name = :name WHERE id = :id")
    suspend fun rename(id: Long, name: String)

    @Query("DELETE FROM library_category WHERE id = :id")
    suspend fun deleteCategory(id: Long)

    @Query("DELETE FROM watchlist_category WHERE categoryId = :categoryId")
    suspend fun deleteAssignmentsOfCategory(categoryId: Long)

    @Query("DELETE FROM watchlist_category WHERE providerId = :providerId AND itemId = :itemId")
    suspend fun deleteAssignmentsOfTitle(providerId: String, itemId: String)

    @Query("DELETE FROM watchlist_category WHERE providerId = :providerId AND itemId = :itemId AND categoryId = :categoryId")
    suspend fun deleteAssignment(providerId: String, itemId: String, categoryId: Long)

    @Transaction
    suspend fun delete(categoryId: Long) {
        deleteAssignmentsOfCategory(categoryId)
        deleteCategory(categoryId)
    }

    @Transaction
    suspend fun setCategories(providerId: String, itemId: String, categoryIds: Set<Long>) {
        deleteAssignmentsOfTitle(providerId, itemId)
        upsertAssignments(categoryIds.map { WatchlistCategoryEntity(providerId, itemId, it) })
    }
}
