package com.rix.mugenx

import kotlinx.coroutines.delay
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import com.rix.mugenx.core.data.reviews.RatingsRepository
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.ui.component.ItemScores

/**
 * Scores of the app: each card asks [RatingsRepository] for its title when it is composed (so
 * only titles on screen are looked up) and shows the score of the chosen platform as soon as it is
 * known, the extension's until then or when no platform has it. Changing the platform in the
 * settings asks again.
 */
class RepositoryItemScores(private val repository: RatingsRepository) : ItemScores {
    @Composable
    override fun scoreOf(item: MediaItem, fallback: Double?): Double? {
        val key = RatingsRepository.key(item)
        val animeRating by repository.animeRating.collectAsState(initial = null)
        LaunchedEffect(key, animeRating) {
            if (animeRating == null) return@LaunchedEffect
            if (repository.cached(item) == null) delay(SETTLE_MS)
            repository.request(item)
        }
        val flow = remember(key) { repository.observe(item) }
        val score by flow.collectAsState(initial = repository.cached(item))
        return score ?: fallback?.takeIf { it > 0 }
    }

    private companion object {
        const val SETTLE_MS = 300L
    }
}
