package com.rix.mugenx.feature.search.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.unit.dp
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.ui.component.PersonCard
import com.rix.mugenx.core.ui.component.TvSafeHorizontal
import com.rix.mugenx.core.ui.device.LocalIsTv
import com.rix.mugenx.core.ui.modifier.HorizontalShelf
import com.rix.mugenx.core.ui.modifier.mouseDragScroll
import com.rix.mugenx.feature.search.SearchUiState
import org.jetbrains.compose.resources.stringResource

/**
 * The people whose name answers the search: choosing one opens their page, with their titles.
 */

@Composable
internal fun PeopleSection(
    state: SearchUiState,
    actions: SearchActions,
    modifier: Modifier = Modifier,
    first: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        SearchSectionHeader(title = stringResource(Res.string.search_people))
        Shelf {
            itemsIndexed(state.people, key = { _, person -> person.key }) { index, person ->
                Box(modifier = if (index == 0) first else Modifier) {
                    PersonCard(person, onClick = { actions.onOpenPerson(person) })
                }
            }
        }
    }
}

@Composable
private fun Shelf(content: LazyListScope.() -> Unit) {
    val rowState = rememberLazyListState()
    HorizontalShelf(state = rowState) {
        LazyRow(
            state = rowState,
            contentPadding = PaddingValues(
                start = SearchHorizontalPadding,
                end = SearchHorizontalPadding + if (LocalIsTv.current) TvSafeHorizontal else 0.dp,
            ),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.focusRestorer().mouseDragScroll(rowState),
            content = content,
        )
    }
}
