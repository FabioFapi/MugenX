package com.rix.mugenx.core.data

import com.rix.mugenx.core.common.currentTimeMillis

import com.rix.mugenx.core.database.SearchHistoryDao
import com.rix.mugenx.core.database.SearchHistoryEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Recent search queries, most recent first, with removal and clearing.
 */

class SearchHistoryRepository(
    private val dao: SearchHistoryDao,
) {
    fun observeRecent(): Flow<List<String>> = dao.observeRecent().map { entities -> entities.map { it.query } }

    suspend fun record(query: String) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return
        dao.upsert(SearchHistoryEntity(query = trimmed, searchedAtEpochMillis = currentTimeMillis()))
    }

    suspend fun remove(query: String) = dao.delete(query)

    suspend fun clear() = dao.clear()
}
