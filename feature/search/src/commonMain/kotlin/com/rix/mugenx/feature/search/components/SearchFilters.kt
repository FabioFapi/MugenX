package com.rix.mugenx.feature.search.components

import com.rix.mugenx.core.providerapi.SearchFilter
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import com.rix.mugenx.core.ui.component.AdaptiveSheet
import com.rix.mugenx.core.ui.component.SheetPresentation
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.unit.dp
import com.rix.mugenx.core.data.SearchableProvider
import com.rix.mugenx.core.model.MediaType
import com.rix.mugenx.core.network.SearchResultsViewOption
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.feature.search.SearchFilters

/**
 * Type chips under the search bar (only for types present in the results, filtering locally)
 * and the filters bottom sheet.
 */

private val FilterableTypes = MediaType.entries - MediaType.EPISODE

@Composable
internal fun SearchTypeChips(
    types: List<MediaType>,
    selected: MediaType?,
    onSelect: (MediaType?) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = SearchHorizontalPadding),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "all") {
            TypeChip(label = stringResource(Res.string.common_all), selected = selected == null, onClick = { onSelect(null) })
        }
        items(types, key = { it.name }) { type ->
            TypeChip(label = type.chipLabel(), selected = selected == type, onClick = { onSelect(if (selected == type) null else type) })
        }
    }
}

@Composable
private fun TypeChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        leadingIcon = if (selected) {
            { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.padding(0.dp)) }
        } else {
            null
        },
        colors = FilterChipDefaults.filterChipColors(),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SearchFiltersSheet(
    draft: SearchFilters,
    providers: List<SearchableProvider>,
    actions: SearchActions,
) {
    AdaptiveSheet(
        title = stringResource(Res.string.search_filters),
        onDismissRequest = actions.onCloseFilters,
        presentation = SheetPresentation.Dialog,
        skipPartiallyExpanded = true,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(bottom = 16.dp),
        ) {
            SheetSectionTitle(stringResource(Res.string.search_filter_sources))
            providers.forEach { provider ->
                val checked = draft.providerIds.isEmpty() || provider.id in draft.providerIds
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { actions.onToggleDraftProvider(provider.id) }
                        .padding(horizontal = 12.dp),
                ) {
                    Checkbox(checked = checked, onCheckedChange = { actions.onToggleDraftProvider(provider.id) })
                    Text(provider.name, style = MaterialTheme.typography.bodyLarge)
                }
            }

            providers
                .filter { it.filters.isNotEmpty() && (draft.providerIds.isEmpty() || it.id in draft.providerIds) }
                .forEach { provider ->
                    ProviderFilterSection(
                        provider = provider,
                        selected = draft.providerFilters[provider.id].orEmpty(),
                        onChange = { chosen ->
                            val all = draft.providerFilters + (provider.id to chosen.filterValues { it.isNotEmpty() })
                            actions.onUpdateDraft(draft.copy(providerFilters = all.filterValues { it.isNotEmpty() }))
                        },
                    )
                }

            SheetSectionTitle(stringResource(Res.string.search_filter_type))
            FlowRow(
                modifier = Modifier.padding(horizontal = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TypeChip(
                    label = stringResource(Res.string.common_all),
                    selected = draft.type == null,
                    onClick = { actions.onUpdateDraft(draft.copy(type = null)) },
                )
                FilterableTypes.forEach { type ->
                    TypeChip(
                        label = type.chipLabel(),
                        selected = draft.type == type,
                        onClick = { actions.onUpdateDraft(draft.copy(type = type)) },
                    )
                }
            }

            SheetSectionTitle(stringResource(Res.string.search_filter_view))
            val views = SearchResultsViewOption.entries
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
                views.forEachIndexed { index, view ->
                    SegmentedButton(
                        selected = draft.view == view,
                        onClick = { actions.onUpdateDraft(draft.copy(view = view)) },
                        shape = SegmentedButtonDefaults.itemShape(index, views.size),
                    ) {
                        Text(
                            stringResource(
                                when (view) {
                                    SearchResultsViewOption.BY_PROVIDER -> Res.string.search_view_by_provider
                                    SearchResultsViewOption.GRID -> Res.string.search_view_grid
                                },
                            ),
                        )
                    }
                }
            }

            Button(
                onClick = actions.onCloseFilters,
                modifier = Modifier.align(Alignment.End).padding(horizontal = 24.dp, vertical = 16.dp),
            ) {
                Text(stringResource(Res.string.common_ok))
            }
        }
    }
}

@Composable
private fun SheetSectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 8.dp),
    )
}

@Composable
private fun ProviderFilterSection(
    provider: SearchableProvider,
    selected: Map<String, Set<String>>,
    onChange: (Map<String, Set<String>>) -> Unit,
) {
    SheetSectionTitle(provider.name)
    provider.filters.forEach { filter: SearchFilter ->
        Text(
            text = filter.label,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 4.dp),
        )
        val chosen = selected[filter.id].orEmpty()
        FlowRow(
            modifier = Modifier.padding(horizontal = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            filter.options.forEach { option ->
                val isSelected = option.id in chosen
                FilterChip(
                    selected = isSelected,
                    onClick = {
                        val next = when {
                            isSelected -> chosen - option.id
                            filter.multiSelect -> chosen + option.id
                            else -> setOf(option.id)
                        }
                        onChange(selected + (filter.id to next))
                    },
                    label = { Text(option.label) },
                )
            }
        }
    }
}
