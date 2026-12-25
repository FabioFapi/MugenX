package com.rix.mugenx.feature.home.components

import com.rix.mugenx.core.ui.component.SeeAllCard
import com.rix.mugenx.core.ui.component.TvSafeHorizontal
import com.rix.mugenx.core.ui.device.LocalIsTv
import com.rix.mugenx.core.ui.modifier.rememberTvFocus
import androidx.compose.ui.focus.focusRestorer
import com.rix.mugenx.core.ui.component.shelfCardWidth
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import com.rix.mugenx.core.ui.modifier.HorizontalShelf
import com.rix.mugenx.core.ui.modifier.mouseDragScroll
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.ui.component.MediaCard
import com.rix.mugenx.core.ui.modifier.ShimmerTextShape
import com.rix.mugenx.core.ui.modifier.shimmer

/**
 * Long category row of poster cards; the header arrow opens the full section as a grid, when there
 * is one ([onSeeAll]). [scale] makes the posters of a row larger, [card] replaces the plain one.
 */

@Composable
internal fun HomeShelf(
    title: String,
    mediaItems: List<MediaItem>,
    onItemClick: (MediaItem) -> Unit,
    onSeeAll: (() -> Unit)?,
    modifier: Modifier = Modifier,
    scale: Float = 1f,
    card: @Composable (item: MediaItem, width: Dp, focusKey: String) -> Unit = { item, width, focusKey ->
        MediaCard(item = item, onClick = { onItemClick(item) }, width = width, focusKey = focusKey)
    },
) {
    val isTv = LocalIsTv.current
    Column(modifier = modifier.padding(vertical = 12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = if (isTv) TvSafeHorizontal else 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(end = 8.dp).shimmer(ShimmerTextShape),
            )
            if (!isTv && onSeeAll != null) {
                IconButton(onClick = onSeeAll, modifier = Modifier.shimmer(CircleShape)) {
                    Icon(imageVector = Icons.AutoMirrored.Filled.ArrowForward, contentDescription = stringResource(Res.string.home_see_all))
                }
            }
        }
        val cardWidth = shelfCardWidth() * scale
        val rowState = rememberLazyListState()
        HorizontalShelf(state = rowState, modifier = Modifier.padding(top = 16.dp)) {
            LazyRow(
                state = rowState,
                modifier = Modifier.focusRestorer().mouseDragScroll(rowState),
                contentPadding = PaddingValues(start = 16.dp, end = shelfEndPadding()),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(mediaItems, key = { "${it.sourceProviderId}/${it.id}" }) { item ->
                    card(item, cardWidth, "$title/${item.id}")
                }
                if (isTv && onSeeAll != null) {
                    item(key = "see-all", contentType = "see-all") {
                        SeeAllCard(onClick = onSeeAll, width = cardWidth, modifier = Modifier.rememberTvFocus("$title/see-all"))
                    }
                }
            }
        }
    }
}
