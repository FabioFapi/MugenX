package com.rix.mugenx.feature.home.layout

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rix.mugenx.core.data.HomeLayoutRepository
import com.rix.mugenx.core.data.HomeLayoutRow
import com.rix.mugenx.core.data.ProviderAggregator
import com.rix.mugenx.core.data.SelectedSourceRepository
import com.rix.mugenx.core.model.HomeSectionDef
import com.rix.mugenx.core.ui.component.SourceOption
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * State of the page that arranges Home. It starts from the source shown in Home; choosing another
 * one here changes only which layout is edited. Sections the source no longer offers are not
 * listed (they keep their place), except the categories the user added, which can be removed.
 * Changes are saved at once.
 */

data class HomeLayoutUiState(
    val sources: List<SourceOption> = emptyList(),
    val source: SourceOption? = null,
    val rows: List<HomeLayoutRow>? = null,
)

class HomeLayoutViewModel(
    private val layouts: HomeLayoutRepository,
    private val aggregator: ProviderAggregator,
    selectedSource: SelectedSourceRepository,
) : ViewModel() {

    private val chosen = MutableStateFlow<String?>(null)
    private var defs: Pair<String, List<HomeSectionDef>>? = null

    @OptIn(ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<HomeLayoutUiState> = combine(selectedSource.sources, selectedSource.selectedSourceId, chosen) { sources, selected, picked ->
        val options = sources.map { SourceOption(it.id, it.displayName) }
        HomeLayoutUiState(options, options.firstOrNull { it.id == picked } ?: options.firstOrNull { it.id == selected } ?: options.firstOrNull())
    }
        .distinctUntilChanged()
        .flatMapLatest { state ->
            flow {
                emit(state)
                val providerId = state.source?.id ?: return@flow
                val sections = aggregator.homeSectionDefs(providerId)
                defs = providerId to sections
                emitAll(
                    layouts.observe(providerId).map { layout ->
                        state.copy(rows = layouts.rows(providerId, layout, sections).filter { it !is HomeLayoutRow.Section || it.def != null || it.added })
                    },
                )
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeLayoutUiState())

    fun selectSource(providerId: String) {
        chosen.value = providerId
    }

    fun setShown(row: HomeLayoutRow, shown: Boolean) {
        when (row) {
            is HomeLayoutRow.Own -> viewModelScope.launch { layouts.setOwnRowShown(row.row, shown) }
            is HomeLayoutRow.Section -> editSection(row) { it.copy(enabled = shown) }
        }
    }

    fun rename(row: HomeLayoutRow.Section, title: String) =
        editSection(row) { it.copy(customTitle = title.trim().takeIf { text -> text.isNotEmpty() && text != it.name }) }

    fun remove(row: HomeLayoutRow.Section) = edit { rows -> rows.filterNot { it.key == row.key } }

    fun reorder(keys: List<String>) = edit { it.inOrder(keys) }

    fun reset() {
        val providerId = uiState.value.source?.id ?: return
        viewModelScope.launch { layouts.reset(providerId) }
    }

    private fun editSection(row: HomeLayoutRow.Section, change: (HomeLayoutRow.Section) -> HomeLayoutRow.Section) =
        edit { rows -> rows.map { if (it is HomeLayoutRow.Section && it.key == row.key) change(it) else it } }

    private fun edit(change: (List<HomeLayoutRow>) -> List<HomeLayoutRow>) {
        val (providerId, sections) = defs ?: return
        viewModelScope.launch { layouts.edit(providerId, sections, change) }
    }
}

internal fun List<HomeLayoutRow>.inOrder(keys: List<String>): List<HomeLayoutRow> {
    val moved = keys.mapNotNull { key -> firstOrNull { it.key == key } }.iterator()
    return map { row -> if (row.key in keys && moved.hasNext()) moved.next() else row }
}
