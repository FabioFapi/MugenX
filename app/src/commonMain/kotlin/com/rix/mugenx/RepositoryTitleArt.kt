package com.rix.mugenx

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import com.rix.mugenx.core.data.metadata.TitleMetadataRepository
import com.rix.mugenx.core.data.metadata.withCardArt
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.ui.component.TitleArtSource

/**
 * Titles and pictures of the cards from TMDB ([TitleMetadataRepository]): the first card that
 * shows a title ties it to TMDB, then every list shows TMDB's name and background. The cover is
 * the provider's own; TMDB's poster only stands in for a title the provider gives none for
 * ([withCardArt]).
 */
class RepositoryTitleArt(private val repository: TitleMetadataRepository) : TitleArtSource {
    @Composable
    override fun artOf(item: MediaItem): MediaItem {
        if (!repository.enabled) return item
        val flow = remember(item.sourceProviderId, item.id) { repository.observeCardArt(item) }
        val art by flow.collectAsState(initial = repository.cachedCardArt(item))
        return art?.let(item::withCardArt) ?: item
    }
}
