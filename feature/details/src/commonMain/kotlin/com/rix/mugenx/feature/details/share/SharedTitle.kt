package com.rix.mugenx.feature.details.share

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.rix.mugenx.core.data.people.SourceTitleFinder
import com.rix.mugenx.core.data.share.SharedTitleRequests
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.model.TitleSearch
import com.rix.mugenx.core.ui.component.TitleSearchSheet
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import org.koin.compose.viewmodel.koinViewModel

/**
 * A title opened from a mugenx://title link: it is looked for in the user's sources, and opened
 * at once when only one has it.
 */
class SharedTitleViewModel(
    private val requests: SharedTitleRequests,
    finder: SourceTitleFinder,
) : ViewModel() {

    @OptIn(ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<TitleSearch?> = requests.pending
        .flatMapLatest { credit -> if (credit == null) flowOf(null) else finder.find(credit) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun close() = requests.consume()
}

@Composable
fun SharedTitleRoute(
    onOpen: (MediaItem) -> Unit,
    onSearchTitle: (String) -> Unit,
    viewModel: SharedTitleViewModel = koinViewModel(),
) {
    val search by viewModel.uiState.collectAsStateWithLifecycle()
    search?.let {
        TitleSearchSheet(
            search = it,
            onOpen = { item ->
                viewModel.close()
                onOpen(item)
            },
            onSearchByHand = { title ->
                viewModel.close()
                onSearchTitle(title)
            },
            onDismiss = viewModel::close,
        )
    }
}
