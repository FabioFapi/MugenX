package com.rix.mugenx.feature.home.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import com.rix.mugenx.core.common.formatTime
import com.rix.mugenx.core.data.TitleUpdate
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.model.ScheduledRelease
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.ui.component.MediaCard
import com.rix.mugenx.core.ui.component.withTitleArt
import org.jetbrains.compose.resources.stringResource

/**
 * Home rows made of the user's own titles, the same whichever source is selected: new episodes of
 * saved series (how many, and the last one), what comes out today (episode and time, when known)
 * and the titles planned to watch.
 */

@Composable
internal fun NewEpisodesShelf(updates: List<TitleUpdate>, onItemClick: (MediaItem) -> Unit, modifier: Modifier = Modifier) {
    val byTitle = remember(updates) { updates.associateBy { it.item } }
    HomeShelf(
        title = stringResource(Res.string.home_new_episodes),
        mediaItems = updates.map { it.item },
        onItemClick = onItemClick,
        onSeeAll = null,
        modifier = modifier,
        card = { item, width, focusKey ->
            val update = byTitle.getValue(item)
            CaptionedCard(
                item = item,
                badge = stringResource(Res.string.updates_new_badge, update.newEpisodes),
                caption = update.lastEpisodeLabel.orEmpty(),
                width = width,
                focusKey = focusKey,
                onClick = { onItemClick(item) },
            )
        },
    )
}

@Composable
internal fun AiringTodayShelf(releases: List<ScheduledRelease>, onItemClick: (MediaItem) -> Unit, modifier: Modifier = Modifier) {
    val byTitle = remember(releases) { releases.associateBy { it.item } }
    HomeShelf(
        title = stringResource(Res.string.home_airing_today),
        mediaItems = releases.map { it.item },
        onItemClick = onItemClick,
        onSeeAll = null,
        modifier = modifier,
        card = { item, width, focusKey ->
            val release = byTitle.getValue(item)
            CaptionedCard(
                item = item,
                badge = if (release.hasTime) formatTime(release.airingAtEpochMillis) else null,
                caption = release.episodeNumber?.let { stringResource(Res.string.details_episode, it) }.orEmpty(),
                width = width,
                focusKey = focusKey,
                onClick = { onItemClick(item) },
            )
        },
    )
}

@Composable
internal fun PlanToWatchShelf(titles: List<MediaItem>, onItemClick: (MediaItem) -> Unit, modifier: Modifier = Modifier) {
    HomeShelf(
        title = stringResource(Res.string.library_status_plan_to_watch),
        mediaItems = titles,
        onItemClick = onItemClick,
        onSeeAll = null,
        modifier = modifier,
    )
}

@Composable
private fun CaptionedCard(item: MediaItem, badge: String?, caption: String, width: Dp, focusKey: String, onClick: () -> Unit) {
    val art = item.withTitleArt()
    MediaCard(
        title = art.title,
        posterUrl = art.posterUrl,
        width = width,
        onClick = onClick,
        badges = listOfNotNull(badge),
        focusKey = focusKey,
        caption = {
            Text(
                text = caption,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
    )
}
