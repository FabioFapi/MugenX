package com.rix.mugenx.feature.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.rix.mugenx.core.data.LibraryCategory
import com.rix.mugenx.core.data.LibraryStatus
import com.rix.mugenx.core.network.ContentLayoutOption
import com.rix.mugenx.core.network.LibrarySortOption
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.ui.component.AdaptiveSheet
import com.rix.mugenx.core.ui.component.SheetPresentation
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Filters and order of the library on phones, in one sheet: order, status, user categories, which
 * list is shown (the local one or a linked tracker's) and grid or rows. Every choice applies at
 * once; the button only closes the sheet and says how many titles are left. On a tracker's list
 * only the choice of the list makes sense, so it is the only one shown.
 */
@Composable
internal fun LibraryFilterSheet(
    filters: LibraryFilters,
    actions: LibraryFilterActions,
    count: Int,
    onDismiss: () -> Unit,
) {
    AdaptiveSheet(
        title = stringResource(Res.string.library_filters),
        onDismissRequest = onDismiss,
        presentation = SheetPresentation.Dialog,
        skipPartiallyExpanded = true,
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 8.dp),
        ) {
            val local = filters.source == LibrarySource.LOCAL
            if (local) {
                Group(stringResource(Res.string.library_sort)) {
                    LibrarySortOption.entries.forEach { option ->
                        Choice(stringResource(option.labelRes()), option == filters.sort) { actions.onSort(option) }
                    }
                }
                Group(stringResource(Res.string.library_filter_status)) {
                    Choice(stringResource(Res.string.common_all), filters.status == null) { actions.onStatus(null) }
                    LibraryStatus.entries.forEach { option ->
                        Choice(stringResource(option.labelRes()), option == filters.status) { actions.onStatus(option) }
                    }
                }
                Group(stringResource(Res.string.library_categories)) {
                    filters.categories.forEach { category ->
                        val selected = category.id == filters.categoryId
                        Choice(category.name, selected) { actions.onCategory(if (selected) null else category.id) }
                    }
                    AssistChip(
                        onClick = actions.onManageCategories,
                        label = { Text(stringResource(Res.string.library_manage_categories)) },
                        leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize)) },
                    )
                }
            }
            if (filters.sources.size > 1) {
                Group(stringResource(Res.string.library_list)) {
                    filters.sources.forEach { option ->
                        Choice(option.label(), option == filters.source) { actions.onSource(option) }
                    }
                }
            }
            if (local) {
                Group(stringResource(Res.string.library_view)) {
                    Choice(stringResource(Res.string.library_view_grid), filters.layout == ContentLayoutOption.GRID) { actions.onLayout(ContentLayoutOption.GRID) }
                    Choice(stringResource(Res.string.library_view_list), filters.layout == ContentLayoutOption.LIST) { actions.onLayout(ContentLayoutOption.LIST) }
                }
            }
        }
        Button(
            onClick = onDismiss,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp).heightIn(min = 56.dp),
        ) {
            Text(
                if (filters.source == LibrarySource.LOCAL) {
                    pluralStringResource(Res.plurals.library_show_titles, count, count)
                } else {
                    stringResource(Res.string.common_close)
                },
                style = MaterialTheme.typography.titleMedium,
            )
        }
    }
}

internal data class LibraryFilters(
    val sort: LibrarySortOption = LibrarySortOption.RECENTLY_ADDED,
    val status: LibraryStatus? = null,
    val categories: List<LibraryCategory> = emptyList(),
    val categoryId: Long? = null,
    val sources: List<LibrarySource> = listOf(LibrarySource.LOCAL),
    val source: LibrarySource = LibrarySource.LOCAL,
    val layout: ContentLayoutOption = ContentLayoutOption.GRID,
)

internal class LibraryFilterActions(
    val onSort: (LibrarySortOption) -> Unit = {},
    val onStatus: (LibraryStatus?) -> Unit = {},
    val onCategory: (Long?) -> Unit = {},
    val onManageCategories: () -> Unit = {},
    val onSource: (LibrarySource) -> Unit = {},
    val onLayout: (ContentLayoutOption) -> Unit = {},
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColumnScope.Group(title: String, content: @Composable () -> Unit) {
    Column {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.semantics { heading() },
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { content() }
    }
}

@Composable
private fun Choice(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        leadingIcon = if (selected) {
            { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize)) }
        } else null,
    )
}
