package com.rix.mugenx.feature.details.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.rix.mugenx.core.ui.modifier.shimmer
import com.rix.mugenx.core.ui.theme.MugenXTheme

/**
 * Genres of a title as wrapping badges.
 */

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GenreBadges(
    genres: List<String>,
    modifier: Modifier = Modifier,
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier,
    ) {
        genres.forEach { GenreBadge(it) }
    }
}

@Composable
private fun GenreBadge(genre: String) {
    Surface(
        shape = MaterialTheme.shapes.small,
        modifier = Modifier.shimmer(MaterialTheme.shapes.small),
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    ) {
        Text(
            text = genre,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun GenreBadgesPreview() {
    MugenXTheme {
        GenreBadges(
            genres = listOf("Azione", "Avventura", "Fantasy", "Commedia", "Slice of Life", "Sci-Fi"),
            modifier = Modifier.padding(16.dp),
        )
    }
}
