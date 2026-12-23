package com.rix.mugenx.feature.details.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.ui.component.MediaCard
import com.rix.mugenx.core.ui.modifier.LocalTvFocusMemory
import org.jetbrains.compose.resources.stringResource

/**
 * "More like this" page of the TV details: the recommended titles as a grid of posters, the
 * first ones coming in one after the other. The focus starts on the first poster, unless the
 * user is coming back from one of these titles: then it goes back to that one.
 */

private val PosterWidth = 150.dp

private const val MaxStaggered = 12

@Composable
internal fun TvMoreLikeThisPage(
    items: List<MediaItem>,
    onOpen: (MediaItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val firstFocus = remember { FocusRequester() }
    val memory = LocalTvFocusMemory.current
    LaunchedEffect(Unit) {
        if (memory?.pending == null) firstFocus.requestFocusWhenReady()
    }
    Column(modifier = modifier.fillMaxSize().padding(start = TvPageStart, end = TvPageStart, top = TvPageTop)) {
        Text(
            text = stringResource(Res.string.details_tv_more_like_this),
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.tvEntrance(0),
        )
        LazyVerticalGrid(
            columns = GridCells.Adaptive(PosterWidth),
            contentPadding = PaddingValues(top = 20.dp, bottom = 32.dp),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            itemsIndexed(items, key = { _, item -> "${item.sourceProviderId}/${item.id}" }) { index, item ->
                MediaCard(
                    item = item,
                    onClick = { onOpen(item) },
                    modifier = Modifier
                        .tvEntrance(if (index < MaxStaggered) 1 + index else 0)
                        .then(if (index == 0) Modifier.focusRequester(firstFocus) else Modifier),
                )
            }
        }
    }
}
