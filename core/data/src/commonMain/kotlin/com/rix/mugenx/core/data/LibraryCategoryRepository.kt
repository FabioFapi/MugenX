package com.rix.mugenx.core.data

import com.rix.mugenx.core.database.LibraryCategoryDao
import com.rix.mugenx.core.database.LibraryCategoryEntity
import com.rix.mugenx.core.model.MediaItem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * User-defined library categories : created, renamed and deleted from the library,
 * assigned to saved titles from the details screen. A title can be in any number of categories.
 */

data class LibraryCategory(val id: Long, val name: String)

class LibraryCategoryRepository(private val dao: LibraryCategoryDao) {
    fun observeCategories(): Flow<List<LibraryCategory>> =
        dao.observeCategories().map { list -> list.map { LibraryCategory(it.id, it.name) } }

    fun observeAssignments(): Flow<Map<String, Set<Long>>> = dao.observeAssignments().map { list ->
        list.groupBy({ key(it.providerId, it.itemId) }, { it.categoryId }).mapValues { it.value.toSet() }
    }

    suspend fun create(name: String): Long =
        dao.insert(LibraryCategoryEntity(name = name.trim(), position = dao.nextPosition()))

    suspend fun rename(id: Long, name: String) = dao.rename(id, name.trim())

    suspend fun delete(id: Long) = dao.delete(id)

    suspend fun setCategories(item: MediaItem, categoryIds: Set<Long>) =
        dao.setCategories(item.sourceProviderId, item.id, categoryIds)

    suspend fun clear(item: MediaItem) = dao.setCategories(item.sourceProviderId, item.id, emptySet())

    companion object {
        fun key(providerId: String, itemId: String) = "$providerId/$itemId"
        fun key(item: MediaItem) = key(item.sourceProviderId, item.id)
    }
}
