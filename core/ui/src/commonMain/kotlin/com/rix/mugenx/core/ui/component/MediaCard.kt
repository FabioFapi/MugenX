package com.rix.mugenx.core.ui.component

import androidx.compose.ui.graphics.RectangleShape
import com.rix.mugenx.core.ui.modifier.rememberTvFocus
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.indication
import androidx.compose.material3.ripple
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rix.mugenx.core.ui.image.AppAsyncImage
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.ui.modifier.ShimmerTextShape
import com.rix.mugenx.core.ui.modifier.focusHighlight
import com.rix.mugenx.core.ui.modifier.shimmer
import com.rix.mugenx.core.ui.text.labelRes
import com.rix.mugenx.core.ui.theme.MugenXTheme

/**
 * The app's poster card, used by every row and grid of titles (home, search, library,
 * recommendations): a rounded 2:3 poster with type, score and provider badges drawn over it
 * (PosterBadges), then a two-line title and the year below, so cards in a row stay aligned. The
 * poster loads with Coil and falls back to an initial-letter placeholder while loading, on error
 * or without artwork. Its width is [width] when given (rows), otherwise the one from the
 * modifier or the grid cell.
 */

val PosterShape = RoundedCornerShape(16.dp)

private const val HOVER_SCALE = 1.04f

@Composable
fun MediaCard(
    item: MediaItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    width: Dp? = null,
    focusKey: String = "${item.sourceProviderId}/${item.id}",
) {
    val shown = item.withTitleArt()
    MediaCard(
        title = shown.title,
        posterUrl = shown.posterUrl,
        width = width,
        onClick = onClick,
        typeLabel = stringResource(item.type.labelRes()),
        score = item.displayScore(),
        badges = item.badges,
        year = shown.year,
        modifier = modifier,
        focusKey = focusKey,
    )
}

@Composable
fun MediaCard(
    title: String,
    modifier: Modifier = Modifier,
    posterUrl: String? = null,
    width: Dp? = null,
    onClick: () -> Unit = {},
    typeLabel: String? = null,
    score: Double? = null,
    badges: List<String> = emptyList(),
    year: Int? = null,
    focusKey: String? = null,
    onLongClick: (() -> Unit)? = null,
    caption: (@Composable () -> Unit)? = null,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val hovered by interactionSource.collectIsHoveredAsState()
    val hoverScale by animateFloatAsState(if (hovered) HOVER_SCALE else 1f, label = "posterHover")
    Column(
        modifier = modifier
            .then(if (width != null) Modifier.width(width) else Modifier)
            .pointerHoverIcon(PointerIcon.Hand)
            .then(if (focusKey != null) Modifier.rememberTvFocus(focusKey) else Modifier)
            .then(
                if (onLongClick == null) {
                    Modifier.clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
                } else {
                    Modifier.combinedClickable(interactionSource = interactionSource, indication = null, onLongClick = onLongClick, onClick = onClick)
                },
            ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .graphicsLayer {
                    scaleX = hoverScale
                    scaleY = hoverScale
                }
                .focusHighlight(focused = focused, shape = PosterShape, focusedScale = 1.08f)
                .clip(PosterShape)
                .indication(interactionSource, ripple())
                .background(MaterialTheme.colorScheme.primaryContainer)
                .shimmer(PosterShape),
        ) {
            if (posterUrl != null) {
                AppAsyncImage(
                    model = posterUrl,
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                    loadingShimmer = RectangleShape,
                )
            } else {
                Text(
                    text = title.take(1).uppercase(),
                    style = MaterialTheme.typography.displayMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.align(Alignment.Center),
                )
            }
            PosterBadges(typeLabel = typeLabel, score = score, badges = badges)
        }
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 20.sp),
            maxLines = if (caption == null) 2 else 1,
            minLines = if (caption == null) 2 else 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 8.dp).shimmer(ShimmerTextShape),
        )
        if (caption != null) {
            caption()
        } else if (year != null) {
            Text(
                text = year.toString(),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 4.dp).shimmer(ShimmerTextShape),
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun MediaCardPreview() {
    MugenXTheme {
        MediaCard(
            title = "Titolo di esempio piuttosto lungo",
            width = 120.dp,
            typeLabel = "Anime",
            score = 8.4,
            badges = listOf("SUB 12"),
            year = 2024,
        )
    }
}
