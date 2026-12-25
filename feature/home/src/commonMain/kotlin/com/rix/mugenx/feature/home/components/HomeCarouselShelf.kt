package com.rix.mugenx.feature.home.components

import androidx.compose.foundation.layout.PaddingValues
import com.rix.mugenx.core.ui.device.LocalIsTv
import androidx.compose.ui.graphics.RectangleShape
import com.rix.mugenx.core.ui.component.withTitleArt
import com.rix.mugenx.core.ui.modifier.rememberTvFocus
import com.rix.mugenx.core.ui.modifier.focusHighlight
import com.rix.mugenx.core.ui.modifier.ProvideTvRowScroll
import com.rix.mugenx.core.ui.modifier.mouseDragScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import com.rix.mugenx.core.resources.*
import org.jetbrains.compose.resources.stringResource
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.carousel.CarouselItemScope
import androidx.compose.material3.carousel.HorizontalMultiBrowseCarousel
import androidx.compose.material3.carousel.rememberCarouselState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rix.mugenx.core.ui.image.AppAsyncImage
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.ui.modifier.ShimmerTextShape
import com.rix.mugenx.core.ui.modifier.shimmer

/**
 * Short ranked sections (for example "Top 10") shown as an M3 Expressive multi-browse
 * carousel: one large poster with rank, title and metadata followed by smaller ones. When they are
 * the start of a longer chart, the header arrow opens all of it.
 */

internal const val MAX_CAROUSEL_ITEMS = 10

@Composable
internal fun HomeCarouselShelf(
    title: String,
    mediaItems: List<MediaItem>,
    onItemClick: (MediaItem) -> Unit,
    modifier: Modifier = Modifier,
    onSeeAll: (() -> Unit)? = null,
) {
    val isTv = LocalIsTv.current
    Column(modifier = modifier.padding(vertical = 12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = if (onSeeAll == null) 16.dp else 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.weight(1f, fill = onSeeAll != null).shimmer(ShimmerTextShape),
            )
            if (onSeeAll != null) {
                IconButton(onClick = onSeeAll) {
                    Icon(imageVector = Icons.AutoMirrored.Filled.ArrowForward, contentDescription = stringResource(Res.string.home_see_all))
                }
            }
        }
        val carouselState = rememberCarouselState { mediaItems.size }
        ProvideTvRowScroll {
            HorizontalMultiBrowseCarousel(
                state = carouselState,
                preferredItemWidth = if (isTv) 170.dp else 240.dp,
                contentPadding = if (isTv) PaddingValues(start = 16.dp, end = shelfEndPadding()) else PaddingValues(),
                itemSpacing = 8.dp,
                modifier = Modifier
                    .padding(top = 16.dp)
                    .fillMaxWidth()
                    .height(if (isTv) 230.dp else 340.dp)
                    .mouseDragScroll(carouselState),
            ) { index ->
                CarouselPoster(
                    item = mediaItems[index],
                    rank = index + 1,
                    onClick = { onItemClick(mediaItems[index]) },
                )
            }
        }
    }
}

@Composable
private fun CarouselItemScope.CarouselPoster(item: MediaItem, rank: Int, onClick: () -> Unit) {
    val art = item.withTitleArt()
    Box(
        modifier = Modifier
            .fillMaxSize()
            .maskClip(RoundedCornerShape(24.dp))
            .rememberTvFocus("carousel/${item.sourceProviderId}/${item.id}")
            .focusHighlight(RoundedCornerShape(24.dp), focusedScale = 1f, borderWidth = 4.dp)
            .background(MaterialTheme.colorScheme.primaryContainer)
            .clickable(onClick = onClick)
            .shimmer(),
    ) {
        val imageUrl = art.posterUrl ?: art.backdropUrl
        if (imageUrl != null) {
            AppAsyncImage(
                model = imageUrl,
                contentDescription = art.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                loadingShimmer = RectangleShape,
            )
        } else {
            Text(
                text = art.title.take(1).uppercase(),
                style = MaterialTheme.typography.displayMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.align(Alignment.Center),
            )
        }
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .graphicsLayer {
                    val info = carouselItemDrawInfo
                    val range = info.maxSize - info.minSize
                    alpha = if (range <= 0f) 1f else ((info.size - info.minSize) / range).coerceIn(0f, 1f)
                }
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f))))
                .padding(start = 16.dp, end = 16.dp, top = 48.dp, bottom = 16.dp),
        ) {
            Text(
                text = "#$rank",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = Color.Black,
                modifier = Modifier
                    .background(Color(0xFFE6E6E6), RoundedCornerShape(8.dp))
                    .padding(horizontal = 8.dp, vertical = 2.dp),
            )
            Text(
                text = art.title,
                style = if (LocalIsTv.current) MaterialTheme.typography.titleMedium else MaterialTheme.typography.headlineSmall,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 8.dp),
            )
            val isTv = LocalIsTv.current
            val metadata = if (isTv) {
                listOf(item.metadataLine(), item.badges.joinToString(" · ")).filter { it.isNotBlank() }.joinToString("\n")
            } else {
                (listOf(item.metadataLine()) + item.badges).filter { it.isNotBlank() }.joinToString(" · ")
            }
            if (metadata.isNotEmpty()) {
                Text(
                    text = metadata,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.8f),
                    maxLines = if (isTv) 2 else 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
    }
}
