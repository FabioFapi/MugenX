package com.rix.mugenx.core.ui.component

import com.rix.mugenx.core.common.formatDecimal

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.rix.mugenx.core.ui.theme.MugenXTheme

/**
 * Small labels drawn over a poster: the title type in the top-left corner, the score in the
 * top-right one and the provider badges (for example "SUB 12" or "ITA 10", which carry the
 * episode count when known) along the bottom edge. Each part is omitted when its value is
 * missing. Meant to sit inside the poster box, so a skeleton shimmer on that box hides it.
 */

private val BadgeShape = RoundedCornerShape(6.dp)
private const val MAX_PROVIDER_BADGES = 2

@Composable
fun BoxScope.PosterBadges(
    typeLabel: String?,
    score: Double?,
    badges: List<String>,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.matchParentSize().padding(6.dp)) {
        if (typeLabel != null) {
            PosterBadge(text = typeLabel, modifier = Modifier.align(Alignment.TopStart))
        }
        if (score != null && score > 0) {
            PosterBadge(
                text = "★ ${formatDecimal(score.toDouble(), 1)}",
                container = MaterialTheme.colorScheme.tertiaryContainer,
                content = MaterialTheme.colorScheme.onTertiaryContainer,
                modifier = Modifier.align(Alignment.TopEnd),
            )
        }
        val shown = badges.filter { it.isNotBlank() }.take(MAX_PROVIDER_BADGES)
        if (shown.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.Bottom),
                modifier = Modifier.align(Alignment.BottomStart),
            ) {
                shown.forEach { badge ->
                    PosterBadge(
                        text = badge,
                        container = MaterialTheme.colorScheme.primary,
                        content = MaterialTheme.colorScheme.onPrimary,
                    )
                }
            }
        }
    }
}

@Composable
private fun PosterBadge(
    text: String,
    modifier: Modifier = Modifier,
    container: Color = Color.Black.copy(alpha = 0.7f),
    content: Color = Color.White,
) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        color = content,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
            .background(container, BadgeShape)
            .padding(horizontal = 5.dp, vertical = 1.dp),
    )
}

@Preview
@Composable
private fun PosterBadgesPreview() {
    MugenXTheme {
        Box(modifier = Modifier.size(width = 140.dp, height = 210.dp).background(Color.DarkGray)) {
            PosterBadges(typeLabel = "Anime", score = 8.4, badges = listOf("SUB 12", "ITA 10"))
        }
    }
}
