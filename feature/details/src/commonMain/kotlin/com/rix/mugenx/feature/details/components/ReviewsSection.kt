package com.rix.mugenx.feature.details.components

import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.rix.mugenx.core.ui.image.AppAsyncImage
import com.rix.mugenx.core.common.DateStyle
import com.rix.mugenx.core.common.formatDate
import com.rix.mugenx.core.common.formatDecimal
import com.rix.mugenx.core.data.reviews.ReviewSource
import com.rix.mugenx.core.data.reviews.TitleReview
import com.rix.mugenx.core.data.reviews.TitleReviews
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.ui.component.AdaptiveSheet
import com.rix.mugenx.core.ui.component.SheetPresentation
import com.rix.mugenx.core.ui.component.avatarShape
import com.rix.mugenx.core.ui.modifier.HorizontalShelf
import com.rix.mugenx.core.ui.modifier.ShimmerTextShape
import com.rix.mugenx.core.ui.modifier.mouseDragScroll
import com.rix.mugenx.core.ui.modifier.shimmer
import com.rix.mugenx.core.ui.platform.windowSizeDp
import com.rix.mugenx.core.ui.theme.MugenXTheme
import com.rix.mugenx.feature.details.ReviewsState
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Reviews of a title from any extension, from the source with the most reviews
 * (AniList for anime, TMDB for films and series): a row of review cards. A card opens the whole
 * review; the last card opens every review on the source's site. The score is shown above, in
 * RatingsSummary.
 */

private val CardHeight = 212.dp
private val CardMaxWidth = 320.dp
private val AvatarSize = 40.dp
private val ScoreCardWidth = 200.dp

@Composable
internal fun ReviewsSection(
    state: ReviewsState,
    onOpenUrl: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val sources = (state as? ReviewsState.Ready)?.sources.orEmpty()
    if (state != ReviewsState.Loading && sources.isEmpty()) return
    var selected by remember(sources.map { it.source }) { mutableIntStateOf(0) }
    val reviews = sources.getOrNull(selected)
    val cardWidth = (windowSizeDp().width * 0.82f).coerceAtMost(CardMaxWidth)

    Column(modifier = modifier.fillMaxWidth().padding(top = 24.dp)) {
        if (reviews != null) {
            Text(
                text = stringResource(Res.string.details_reviews_from, reviews.source.label),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            SourceChips(sources, selected, onSelect = { selected = it }, modifier = Modifier.padding(top = 8.dp))
            ReadyContent(reviews, cardWidth, onOpenUrl)
        } else {
            LoadingContent(cardWidth)
        }
    }
}

@Composable
internal fun RatingsAndReviewsSection(
    state: ReviewsState,
    onOpenUrl: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val ready = state as? ReviewsState.Ready
    val ratings = ready?.ratings?.takeIf { it.average != null }
    val sources = ready?.sources.orEmpty()
    var selected by remember(sources.map { it.source }) { mutableIntStateOf(0) }
    val reviews = sources.getOrNull(selected)
    if (state == ReviewsState.Hidden || (ready != null && ratings == null && reviews == null)) return
    val cardWidth = (windowSizeDp().width * 0.82f).coerceAtMost(CardMaxWidth)
    val scoreCard: (@Composable () -> Unit)? = ratings?.let { r ->
        { RatingScoreCard(r, Modifier.width(ScoreCardWidth).height(CardHeight)) }
    }

    Column(modifier = modifier.fillMaxWidth().padding(top = 24.dp)) {
        if (ready == null) {
            LoadingContent(cardWidth)
            return@Column
        }
        Text(
            text = stringResource(if (reviews != null) Res.string.details_reviews_title else Res.string.details_ratings_title),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        SourceChips(sources, selected, onSelect = { selected = it }, modifier = Modifier.padding(top = 8.dp))
        val platforms: (@Composable () -> Unit)? = ratings?.takeIf { reviews == null || it.ratings.size > 1 }?.let { r ->
            {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp)
                        .padding(top = 12.dp),
                ) {
                    r.ratings.forEach { rating -> SourcePill(rating, onClick = { onOpenUrl(rating.pageUrl) }) }
                }
            }
        }
        if (reviews != null) {
            ReadyContent(reviews, cardWidth, onOpenUrl, leading = scoreCard, footer = platforms)
        } else {
            if (scoreCard != null) Box(modifier = Modifier.padding(horizontal = 16.dp).padding(top = 16.dp)) { scoreCard() }
            platforms?.invoke()
            if (ratings != null && ratings.ratings.any { it.source != ReviewSource.TMDB }) {
                Text(
                    text = stringResource(Res.string.details_ratings_attribution),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp).padding(top = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun SourceChips(sources: List<TitleReviews>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    if (sources.size < 2) return
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
    ) {
        sources.forEachIndexed { index, source ->
            FilterChip(
                selected = index == selected,
                onClick = { onSelect(index) },
                label = { Text(source.source.label) },
            )
        }
    }
}

@Composable
private fun ReadyContent(
    data: TitleReviews,
    cardWidth: Dp,
    onOpenUrl: (String) -> Unit,
    leading: (@Composable () -> Unit)? = null,
    footer: (@Composable () -> Unit)? = null,
) {
    var opened by remember(data) { mutableStateOf<TitleReview?>(null) }

    data.matchedTitle?.let { title ->
        Text(
            text = stringResource(Res.string.details_reviews_matched, data.matchedYear?.let { "$title ($it)" } ?: title),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 16.dp).padding(top = 8.dp),
        )
    }

    if (data.reviews.isEmpty()) {
        Text(
            text = stringResource(Res.string.details_reviews_none, data.source.label),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp).padding(top = 12.dp),
        )
    } else {
        ReviewsRow(data, cardWidth, onOpen = { opened = it }, onOpenAll = { onOpenUrl(data.reviewsUrl) }, leading = leading)
    }

    footer?.invoke()

    Text(
        text = stringResource(
            when (data.source) {
                ReviewSource.MYANIMELIST -> Res.string.details_reviews_attribution_mal
                ReviewSource.ANILIST -> Res.string.details_reviews_attribution_anilist
                ReviewSource.TMDB -> Res.string.details_reviews_attribution_tmdb
            },
        ),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 16.dp).padding(top = 12.dp),
    )

    opened?.let { review ->
        ReviewSheet(
            review = review,
            sourceLabel = data.source.label,
            onOpenUrl = { onOpenUrl(review.url ?: data.reviewsUrl) },
            onDismiss = { opened = null },
        )
    }
}

@Composable
private fun ReviewsRow(
    data: TitleReviews,
    cardWidth: Dp,
    onOpen: (TitleReview) -> Unit,
    onOpenAll: () -> Unit,
    leading: (@Composable () -> Unit)? = null,
) {
    val rowState = rememberLazyListState()
    HorizontalShelf(state = rowState, modifier = Modifier.padding(top = 16.dp)) {
        LazyRow(
            state = rowState,
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.focusRestorer().mouseDragScroll(rowState),
        ) {
            if (leading != null) item(key = "score-${data.source}") { leading() }
            items(data.reviews, key = { it.id }) { review ->
                ReviewCard(review, onClick = { onOpen(review) }, modifier = Modifier.width(cardWidth).height(CardHeight))
            }
            item(key = "all-${data.source}") {
                AllReviewsCard(
                    total = data.totalReviews,
                    onClick = onOpenAll,
                    modifier = Modifier.width(cardWidth * 0.5f).height(CardHeight),
                )
            }
        }
    }
}

@Composable
private fun ReviewCard(review: TitleReview, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Card(
        onClick = onClick,
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        modifier = modifier,
    ) {
        Column(modifier = Modifier.fillMaxHeight().padding(16.dp)) {
            ReviewAuthor(review)
            Column(modifier = Modifier.padding(top = 12.dp).weight(1f)) {
                review.summary?.let {
                    Text(
                        text = "“$it”",
                        style = MaterialTheme.typography.titleSmall,
                        fontStyle = FontStyle.Italic,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = review.content,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (review.summary != null) MaterialTheme.colorScheme.onSurfaceVariant else Color.Unspecified,
                    maxLines = if (review.summary != null) 2 else 5,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = if (review.summary != null) 6.dp else 0.dp),
                )
            }
            Text(
                text = stringResource(Res.string.details_reviews_read_more),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

@Composable
private fun ReviewAuthor(review: TitleReview, modifier: Modifier = Modifier) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = modifier.fillMaxWidth()) {
        Avatar(review)
        Column(modifier = Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(
                text = review.author,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            review.createdAtMillis?.let {
                Text(
                    text = formatDate(it, DateStyle.MEDIUM),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        review.rating?.let { RatingPill(it) }
    }
}

@Composable
private fun Avatar(review: TitleReview) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(AvatarSize)
            .clip(avatarShape(review.author))
            .background(MaterialTheme.colorScheme.tertiaryContainer),
    ) {
        Text(
            text = review.author.firstOrNull()?.uppercase() ?: "?",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onTertiaryContainer,
        )
        if (review.avatarUrl != null) {
            AppAsyncImage(
                model = review.avatarUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(AvatarSize),
                loadingShimmer = RectangleShape,
            )
        }
    }
}

private fun ratingText(rating: Double): String = formatDecimal(rating, if (rating % 1.0 == 0.0) 0 else 1)

@Composable
private fun RatingPill(rating: Double) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 8.dp, end = 10.dp, top = 4.dp, bottom = 4.dp),
        ) {
            Icon(Icons.Rounded.Star, contentDescription = null, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(4.dp))
            Text(
                text = stringResource(Res.string.details_reviews_rating, ratingText(rating)),
                style = MaterialTheme.typography.labelMedium,
            )
        }
    }
}

@Composable
private fun AllReviewsCard(total: Int, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Card(
        onClick = onClick,
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        ),
        modifier = modifier,
    ) {
        Column(
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth().fillMaxHeight().padding(12.dp),
        ) {
            Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null)
            Text(
                text = stringResource(Res.string.details_reviews_all),
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(top = 8.dp),
            )
            Text(
                text = pluralStringResource(Res.plurals.details_reviews_count, total, total),
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}

@Composable
private fun ReviewSheet(review: TitleReview, sourceLabel: String, onOpenUrl: () -> Unit, onDismiss: () -> Unit) {
    val subtitle = listOfNotNull(
        sourceLabel,
        review.createdAtMillis?.let { formatDate(it, DateStyle.LONG) },
        review.rating?.let { "★ " + stringResource(Res.string.details_reviews_rating, ratingText(it)) },
    ).joinToString(" · ")
    AdaptiveSheet(
        title = review.author,
        subtitle = subtitle,
        onDismissRequest = onDismiss,
        presentation = SheetPresentation.Dialog,
        skipPartiallyExpanded = true,
    ) {
        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp),
        ) {
            review.summary?.let {
                Text(
                    text = "“$it”",
                    style = MaterialTheme.typography.titleMedium,
                    fontStyle = FontStyle.Italic,
                    modifier = Modifier.padding(bottom = 12.dp),
                )
            }
            Text(text = review.content, style = MaterialTheme.typography.bodyLarge)
        }
        FilledTonalButton(
            onClick = onOpenUrl,
            modifier = Modifier.align(Alignment.End).padding(horizontal = 24.dp).padding(top = 16.dp, bottom = 8.dp),
        ) {
            Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(Res.string.details_reviews_open_on, sourceLabel))
        }
    }
}

@Composable
private fun LoadingContent(cardWidth: Dp) {
    Box(Modifier.padding(horizontal = 16.dp).width(160.dp).height(18.dp).shimmer(ShimmerTextShape, visible = true))
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.padding(start = 16.dp, top = 16.dp),
    ) {
        repeat(2) {
            Box(Modifier.width(cardWidth).height(CardHeight).shimmer(MaterialTheme.shapes.extraLarge, visible = true))
        }
    }
}

private val PreviewAniList =
    TitleReviews(
        source = ReviewSource.ANILIST,
        score = 9.0,
        voteCount = 220_792,
        reviews = listOf(
            TitleReview(
                "a1", "befalt", null, 10.0,
                "Fascinating, fulfilling, and full of feelings—a trek where every step matters.",
                "Have you ever felt you're running out of time? ".repeat(4), 1_711_118_302_000, null,
            ),
        ),
        totalReviews = 500,
        pageUrl = "https://anilist.co/anime/154587",
        reviewsUrl = "https://anilist.co/anime/154587/reviews",
    )

@Preview(showBackground = true)
@Composable
private fun ReviewsSectionPreview() {
    MugenXTheme { ReviewsSection(ReviewsState.Ready(null, listOf(PreviewAniList)), onOpenUrl = {}) }
}

@Preview(showBackground = true)
@Composable
private fun ReviewsSectionLoadingPreview() {
    MugenXTheme { ReviewsSection(ReviewsState.Loading, onOpenUrl = {}) }
}
