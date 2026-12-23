package com.rix.mugenx.core.data

import com.rix.mugenx.core.database.PlaybackProgressDao
import com.rix.mugenx.core.database.PlaybackProgressEntity
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.model.MediaType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * A card removed from "Continue watching" must stay removed while the player keeps saving the
 * same position (paused, or loaded in the desktop mini player), and come back once it is played.
 */
class PlaybackProgressHideTest {

    private val item = MediaItem(
        id = "ep1",
        sourceProviderId = "p",
        type = MediaType.ANIME,
        title = "Episode 1",
        posterUrl = null,
        backdropUrl = null,
        year = null,
    )

    @Test
    fun `una card rimossa non ricompare se la posizione non cambia`() = runBlocking {
        val repository = PlaybackProgressRepository(FakeProgressDao())
        repository.save(item, positionMs = 60_000, durationMs = 1_200_000)
        val entry = repository.observeContinueWatching().first().single()

        repository.hideFromContinueWatching(entry)
        repeat(3) { repository.save(item, positionMs = 60_000, durationMs = 1_200_000) }

        assertTrue(repository.observeContinueWatching().first().isEmpty())
    }

    @Test
    fun `una card rimossa ricompare quando il titolo viene riprodotto`() = runBlocking {
        val repository = PlaybackProgressRepository(FakeProgressDao())
        repository.save(item, positionMs = 60_000, durationMs = 1_200_000)
        repository.hideFromContinueWatching(repository.observeContinueWatching().first().single())

        repository.save(item, positionMs = 65_000, durationMs = 1_200_000)

        assertEquals(1, repository.observeContinueWatching().first().size)
    }
}

private class FakeProgressDao : PlaybackProgressDao {
    private val rows = MutableStateFlow<Map<Pair<String, String>, PlaybackProgressEntity>>(emptyMap())
    private fun all() = rows.map { it.values.toList() }

    override fun observeRecent(): Flow<List<PlaybackProgressEntity>> =
        all().map { list -> list.filter { it.durationMs > 0 }.sortedByDescending { it.updatedAtEpochMillis } }

    override fun observeAll(): Flow<List<PlaybackProgressEntity>> = all()

    override suspend fun get(providerId: String, itemId: String) = rows.value[providerId to itemId]

    override suspend fun upsert(entity: PlaybackProgressEntity) {
        rows.value = rows.value + ((entity.providerId to entity.itemId) to entity)
    }

    override fun observeByProvider(providerId: String) = all().map { list -> list.filter { it.providerId == providerId } }

    override suspend fun hideFromContinueWatching(providerId: String, itemId: String) {
        rows.value[providerId to itemId]?.let { upsert(it.copy(hiddenFromContinueWatching = true)) }
    }

    override fun observeHistory() = all().map { list -> list.filter { !it.hiddenFromHistory } }

    override suspend fun hideFromHistory(providerId: String, itemId: String) {
        rows.value[providerId to itemId]?.let { upsert(it.copy(hiddenFromHistory = true)) }
    }

    override suspend fun showInHistory(providerId: String, itemId: String) {
        rows.value[providerId to itemId]?.let { upsert(it.copy(hiddenFromHistory = false)) }
    }

    override suspend fun hideAllFromHistory() {
        rows.value = rows.value.mapValues { it.value.copy(hiddenFromHistory = true) }
    }

    override suspend fun delete(providerId: String, itemId: String) {
        rows.value = rows.value - (providerId to itemId)
    }
}
