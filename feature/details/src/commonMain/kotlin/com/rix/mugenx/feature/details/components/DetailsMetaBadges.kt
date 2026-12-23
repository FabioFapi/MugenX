package com.rix.mugenx.feature.details.components

import com.rix.mugenx.core.common.formatDecimal

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.rix.mugenx.core.model.MediaType
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.ui.modifier.ShimmerTextShape
import com.rix.mugenx.core.ui.modifier.shimmer
import com.rix.mugenx.core.ui.text.labelRes
import com.rix.mugenx.core.ui.theme.MugenXTheme
import com.rix.mugenx.core.common.formatDateTime

/**
 * Title metadata as wrapping pill badges: score, year, type and release status (with a
 * colored dot while airing), plus the next episode date when known.
 */

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DetailsMetaBadges(
    year: Int?,
    type: MediaType,
    status: String?,
    score: Double?,
    nextEpisodeAtEpochMillis: Long?,
    modifier: Modifier = Modifier,
    runtimeMinutes: Int? = null,
    ageRating: String? = null,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            score?.let {
                MetaBadge(
                    text = formatDecimal(it, 1),
                    icon = Icons.Rounded.Star,
                    container = MaterialTheme.colorScheme.tertiaryContainer,
                    content = MaterialTheme.colorScheme.onTertiaryContainer,
                    modifier = Modifier.shimmer(CircleShape),
                )
            }
            year?.let { MetaBadge(text = it.toString(), modifier = Modifier.shimmer(CircleShape)) }
            MetaBadge(text = stringResource(type.labelRes()), modifier = Modifier.shimmer(CircleShape))
            status?.takeIf { it.isNotBlank() }?.let { StatusBadge(it, Modifier.shimmer(CircleShape)) }
            runtimeMinutes?.let { MetaBadge(text = stringResource(Res.string.details_runtime_minutes, it), modifier = Modifier.shimmer(CircleShape)) }
            ageRating?.let { MetaBadge(text = it, modifier = Modifier.shimmer(CircleShape)) }
        }
        nextEpisodeAtEpochMillis?.let { NextEpisode(it) }
    }
}

@Composable
private fun MetaBadge(
    text: String,
    icon: ImageVector? = null,
    container: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    content: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier: Modifier = Modifier,
) {
    Surface(shape = CircleShape, color = container, contentColor = content, modifier = modifier) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(start = if (icon != null) 8.dp else 12.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
        ) {
            icon?.let { Icon(it, contentDescription = null, modifier = Modifier.size(16.dp)) }
            Text(text = text, style = MaterialTheme.typography.labelLargeEmphasized)
        }
    }
}

@Composable
private fun StatusBadge(status: String, modifier: Modifier = Modifier) {
    val ongoing = OngoingWords.any { status.contains(it, ignoreCase = true) }
    Surface(
        shape = CircleShape,
        modifier = modifier,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(start = 10.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .background(
                        color = if (ongoing) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                        shape = CircleShape,
                    ),
            )
            Text(text = status, style = MaterialTheme.typography.labelLargeEmphasized)
        }
    }
}

private val OngoingWords = listOf("in corso", "in onda", "releasing", "airing", "ongoing")

@Composable
private fun NextEpisode(epochMillis: Long) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.shimmer(ShimmerTextShape),
    ) {
        Icon(
            imageVector = Icons.Rounded.Schedule,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = stringResource(
                Res.string.details_next_episode,
                formatDateTime(epochMillis),
            ),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun DetailsMetaBadgesPreview() {
    MugenXTheme {
        DetailsMetaBadges(
            year = 2024,
            type = MediaType.ANIME,
            status = "In corso",
            score = 8.4,
            nextEpisodeAtEpochMillis = 1_800_000_000_000,
            modifier = Modifier.padding(16.dp),
        )
    }
}
