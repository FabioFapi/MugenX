package com.rix.mugenx.feature.details.components

import com.rix.mugenx.core.ui.modifier.HorizontalShelf
import androidx.compose.ui.focus.focusRestorer
import com.rix.mugenx.core.ui.component.shelfCardWidth
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import com.rix.mugenx.core.ui.modifier.mouseDragScroll
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.model.MediaType
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.ui.component.MediaCard
import com.rix.mugenx.core.ui.modifier.ShimmerTextShape
import com.rix.mugenx.core.ui.modifier.shimmer
import com.rix.mugenx.core.ui.theme.MugenXTheme

/**
 * Horizontal row of titles recommended by the provider for the current one, with type and score
 * badges on each poster. Tapping a poster opens that title's details.
 */

@Composable
internal fun RecommendationsRow(
    items: List<MediaItem>,
    onOpen: (MediaItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.padding(top = 16.dp)) {
        Text(
            text = stringResource(Res.string.details_recommended),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(horizontal = 16.dp).shimmer(ShimmerTextShape),
        )
        val rowState = rememberLazyListState()
        HorizontalShelf(state = rowState, modifier = Modifier.padding(top = 12.dp)) {
            LazyRow(
                state = rowState,
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.focusRestorer().mouseDragScroll(rowState),
            ) {
                items(items, key = { "${it.sourceProviderId}/${it.id}" }) { item ->
                    MediaCard(item = item, onClick = { onOpen(item) }, width = shelfCardWidth())
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun RecommendationsRowPreview() {
    val items = (1..5).map { n ->
        MediaItem(
            id = "rec$n",
            sourceProviderId = "preview",
            type = MediaType.ANIME,
            title = "Titolo consigliato $n",
            posterUrl = null,
            backdropUrl = null,
            year = 2024,
            badges = listOf("SUB $n"),
            score = 7.5,
        )
    }
    MugenXTheme {
        RecommendationsRow(items = items, onOpen = {})
    }
}
