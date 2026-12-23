package com.rix.mugenx.feature.details.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.StarHalf
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.rix.mugenx.core.common.formatDecimal
import com.rix.mugenx.core.data.reviews.ReviewSource
import com.rix.mugenx.core.data.reviews.TitleRating
import com.rix.mugenx.core.data.reviews.TitleRatings
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.ui.modifier.ShimmerTextShape
import com.rix.mugenx.core.ui.modifier.shimmer
import com.rix.mugenx.core.ui.theme.MugenXTheme
import com.rix.mugenx.feature.details.ReviewsState
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * "Rating" block of the details: one expressive badge with the title's score (for anime, the
 * mean of AniList and MyAnimeList users' scores; otherwise TMDB's), its stars, and one pill per
 * platform with its own score and votes, which opens the title on that platform.
 */

private val ScoreBadgeSize = 72.dp
private val ScoreCardBadgeSize = 88.dp

@Composable
internal fun RatingsSummary(
    state: ReviewsState,
    onOpenUrl: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    when (state) {
        ReviewsState.Loading -> LoadingContent(modifier)
        is ReviewsState.Ready -> state.ratings?.takeIf { it.average != null }?.let { ReadyContent(it, onOpenUrl, modifier) }
        ReviewsState.Hidden -> Unit
    }
}

@Composable
private fun ReadyContent(data: TitleRatings, onOpenUrl: (String) -> Unit, modifier: Modifier) {
    val average = data.average ?: return
    val single = data.ratings.singleOrNull()
    val style = single?.source?.style() ?: averageStyle()
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = stringResource(Res.string.details_ratings_title),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 16.dp).padding(top = 12.dp),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(ScoreBadgeSize).clip(style.shape).background(style.container),
            ) {
                Text(
                    text = formatDecimal(average, 1),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = style.content,
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.padding(start = 12.dp)) {
                Text(
                    text = when {
                        single != null -> stringResource(Res.string.details_ratings_single, single.source.label)
                        data.ratings.size == 2 -> stringResource(
                            Res.string.details_ratings_average_two,
                            data.ratings[0].source.label,
                            data.ratings[1].source.label,
                        )
                        else -> stringResource(Res.string.details_ratings_average_of, data.ratings.joinToString(", ") { it.source.label })
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                StarRow(average)
                val votes = data.ratings.sumOf { it.voteCount }
                if (votes > 0) {
                    Text(
                        text = pluralStringResource(Res.plurals.details_reviews_votes, votes, compactCount(votes)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(top = 12.dp),
        ) {
            data.ratings.forEach { rating -> SourcePill(rating, onClick = { onOpenUrl(rating.pageUrl) }) }
        }
        if (data.ratings.any { it.source != ReviewSource.TMDB }) {
            Text(
                text = stringResource(Res.string.details_ratings_attribution),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp).padding(top = 8.dp),
            )
        }
    }
}

@Composable
internal fun SourcePill(rating: TitleRating, onClick: () -> Unit) {
    val style = rating.source.style()
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = style.container,
        contentColor = style.content,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(start = 14.dp, end = 10.dp, top = 6.dp, bottom = 6.dp),
        ) {
            Text(rating.source.label, style = MaterialTheme.typography.labelLarge)
            Text(formatDecimal(rating.score, 1), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            if (rating.voteCount > 0) {
                Text(
                    text = compactCount(rating.voteCount),
                    style = MaterialTheme.typography.labelSmall,
                    color = style.content.copy(alpha = 0.72f),
                )
            }
            Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(14.dp))
        }
    }
}

@Composable
internal fun ratingCaption(data: TitleRatings): String {
    val single = data.ratings.singleOrNull()
    return when {
        single != null -> stringResource(Res.string.details_reviews_users_score, single.source.label)
        data.ratings.size == 2 -> stringResource(
            Res.string.details_ratings_average_two,
            data.ratings[0].source.label,
            data.ratings[1].source.label,
        )
        else -> stringResource(Res.string.details_ratings_average_of, data.ratings.joinToString(", ") { it.source.label })
    }
}

@Composable
internal fun RatingScoreCard(data: TitleRatings, modifier: Modifier = Modifier) {
    val average = data.average ?: return
    val style = data.ratings.singleOrNull()?.source?.style() ?: averageStyle()
    val votes = data.ratings.sumOf { it.voteCount }
    androidx.compose.material3.Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier,
    ) {
        Column(
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth().padding(16.dp),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(ScoreCardBadgeSize).clip(style.shape).background(style.container),
            ) {
                Text(
                    text = formatDecimal(average, 1),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = style.content,
                )
            }
            Text(
                text = ratingCaption(data),
                style = MaterialTheme.typography.labelLarge,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 12.dp),
            )
            StarRow(average, modifier = Modifier.padding(top = 4.dp))
            if (votes > 0) {
                Text(
                    text = pluralStringResource(Res.plurals.details_reviews_votes, votes, compactCount(votes)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
    }
}

internal class SourceStyle(val shape: Shape, val container: Color, val content: Color)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ReviewSource.style(): SourceStyle = when (this) {
    ReviewSource.ANILIST -> SourceStyle(
        MaterialShapes.Cookie12Sided.toShape(),
        MaterialTheme.colorScheme.tertiaryContainer,
        MaterialTheme.colorScheme.onTertiaryContainer,
    )
    ReviewSource.MYANIMELIST -> SourceStyle(
        MaterialShapes.Cookie7Sided.toShape(),
        MaterialTheme.colorScheme.secondaryContainer,
        MaterialTheme.colorScheme.onSecondaryContainer,
    )
    ReviewSource.TMDB -> SourceStyle(
        MaterialShapes.Cookie9Sided.toShape(),
        MaterialTheme.colorScheme.primaryContainer,
        MaterialTheme.colorScheme.onPrimaryContainer,
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun averageStyle() = SourceStyle(
    MaterialShapes.SoftBurst.toShape(),
    MaterialTheme.colorScheme.primaryContainer,
    MaterialTheme.colorScheme.onPrimaryContainer,
)

@Composable
internal fun StarRow(score: Double, size: Dp = 16.dp, modifier: Modifier = Modifier) {
    val halves = kotlin.math.round(score.coerceIn(0.0, 10.0)).toInt()
    Row(modifier = modifier) {
        repeat(5) { i ->
            val icon = when {
                halves >= (i + 1) * 2 -> Icons.Rounded.Star
                halves == i * 2 + 1 -> Icons.AutoMirrored.Rounded.StarHalf
                else -> Icons.Rounded.StarOutline
            }
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(size))
        }
    }
}

internal fun compactCount(n: Int): String = when {
    n >= 1_000_000 -> "${formatDecimal(n / 1_000_000.0, 1)}M"
    n >= 10_000 -> "${formatDecimal(n / 1_000.0, 0)}k"
    else -> n.toString()
}

@Composable
private fun LoadingContent(modifier: Modifier) {
    Column(modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Box(Modifier.width(88.dp).height(18.dp).shimmer(ShimmerTextShape, visible = true))
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 12.dp)) {
            Box(Modifier.size(ScoreBadgeSize).clip(CircleShape).shimmer(CircleShape, visible = true))
            Column(Modifier.padding(start = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.width(140.dp).height(14.dp).shimmer(ShimmerTextShape, visible = true))
                Box(Modifier.width(96.dp).height(14.dp).shimmer(ShimmerTextShape, visible = true))
            }
        }
    }
}

private val PreviewRatings = TitleRatings(
    listOf(
        TitleRating(ReviewSource.ANILIST, 9.0, 220_792, "https://anilist.co/anime/154587"),
        TitleRating(ReviewSource.MYANIMELIST, 9.3, 812_455, "https://myanimelist.net/anime/52991"),
    ),
)

@Preview(showBackground = true)
@Composable
private fun RatingsSummaryPreview() {
    MugenXTheme { RatingsSummary(ReviewsState.Ready(PreviewRatings), onOpenUrl = {}) }
}

@Preview(showBackground = true)
@Composable
private fun RatingsSummaryLoadingPreview() {
    MugenXTheme { RatingsSummary(ReviewsState.Loading, onOpenUrl = {}) }
}
