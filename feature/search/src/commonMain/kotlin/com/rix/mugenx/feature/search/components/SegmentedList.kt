package com.rix.mugenx.feature.search.components

import androidx.compose.ui.graphics.RectangleShape
import com.rix.mugenx.core.ui.component.withTitleArt
import com.rix.mugenx.core.ui.modifier.rememberTvFocus
import com.rix.mugenx.core.common.formatDecimal

import com.rix.mugenx.core.ui.component.stackedItemShape
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rix.mugenx.core.ui.image.AppAsyncImage
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.model.MediaType
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.ui.modifier.ShimmerTextShape
import com.rix.mugenx.core.ui.modifier.focusHighlight
import com.rix.mugenx.core.ui.modifier.shimmer
import com.rix.mugenx.core.ui.component.displayScore

/**
 * Segmented list building blocks for search: grouped item shapes, list rows, poster
 * thumbnails, section headers and type labels.
 */

private val GroupEndCorner = 20.dp
private val GroupJointCorner = 4.dp

internal val SegmentGap = 2.dp

internal val SearchHorizontalPadding = 16.dp

internal fun groupRowShape(index: Int, count: Int): Shape =
    stackedItemShape(index, count, outer = GroupEndCorner, inner = GroupJointCorner)

@Composable
internal fun SegmentedListItem(
    index: Int,
    count: Int,
    headline: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    supporting: String? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val shape = groupRowShape(index, count)
    Surface(
        onClick = onClick,
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = SearchHorizontalPadding)
            .rememberTvFocus("search/$headline")
            .focusHighlight(shape, focusedScale = 1f)
            .shimmer(shape),
    ) {
        ListItem(
            headlineContent = { Text(headline, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            supportingContent = supporting?.let { { Text(it, maxLines = 1, overflow = TextOverflow.Ellipsis) } },
            leadingContent = leading,
            trailingContent = trailing,
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        )
    }
}

@Composable
internal fun MediaListItem(
    item: MediaItem,
    index: Int,
    count: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    val art = item.withTitleArt()
    SegmentedListItem(
        index = index,
        count = count,
        headline = art.title,
        supporting = art.metaLine(),
        onClick = onClick,
        leading = { PosterThumbnail(item) },
        trailing = trailing,
        modifier = modifier,
    )
}

@Composable
internal fun PosterThumbnail(item: MediaItem, modifier: Modifier = Modifier) {
    val art = item.withTitleArt()
    Box(
        modifier = modifier
            .size(width = 40.dp, height = 60.dp)
            .clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        if (art.posterUrl != null) {
            AppAsyncImage(
                model = art.posterUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                loadingShimmer = RectangleShape,
            )
        } else {
            Text(
                text = art.title.take(1).uppercase(),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
    }
}

@Composable
internal fun SearchSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = SearchHorizontalPadding, end = 4.dp, top = 16.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false).shimmer(ShimmerTextShape),
            )
            subtitle?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 8.dp, bottom = 2.dp),
                )
            }
        }
        if (actionLabel != null && onAction != null) {
            TextButton(onClick = onAction) { Text(actionLabel) }
        }
    }
}

@Composable
internal fun MediaType.chipLabel(): String = stringResource(
    when (this) {
        MediaType.MOVIE -> Res.string.search_type_movies
        MediaType.TV_SHOW -> Res.string.search_type_tv_shows
        MediaType.EPISODE -> Res.string.search_type_episodes
        MediaType.ANIME -> Res.string.search_type_anime
    },
)

@Composable
private fun MediaType.singularLabel(): String = stringResource(
    when (this) {
        MediaType.MOVIE -> Res.string.media_type_movie
        MediaType.TV_SHOW -> Res.string.media_type_tv_show
        MediaType.EPISODE -> Res.string.media_type_episode
        MediaType.ANIME -> Res.string.media_type_anime
    },
)

@Composable
internal fun MediaItem.metaLine(): String = listOfNotNull(
    type.singularLabel(),
    year?.toString(),
    displayScore()?.let { stringResource(Res.string.search_score, formatDecimal(it, 1)) },
).joinToString(" · ")

@Composable
internal fun resultsCount(count: Int): String = pluralStringResource(Res.plurals.search_results_count, count, count)
