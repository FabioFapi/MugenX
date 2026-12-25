package com.rix.mugenx.feature.search.catalog

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddHome
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.Icon
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.rix.mugenx.core.data.CategoryStep
import com.rix.mugenx.core.data.HomeLayoutRepository
import com.rix.mugenx.core.data.HomeLayoutRow
import com.rix.mugenx.core.data.ProviderAggregator
import com.rix.mugenx.core.data.catalogPath
import com.rix.mugenx.core.resources.*
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/**
 * Puts the open catalog category among the Home sections, or takes it away: an icon in a page's
 * bar, a button with its text where there is room ([labelled]). Not shown until it is known
 * whether the category is already there, nor for the whole catalog, which is not a category.
 */

data class HomeCategoryRef(val providerId: String, val path: List<String>)

class HomeCategoryViewModel(
    private val ref: HomeCategoryRef,
    private val aggregator: ProviderAggregator,
    private val layouts: HomeLayoutRepository,
) : ViewModel() {

    private suspend fun steps(): List<CategoryStep> =
        catalogPath(aggregator.catalogOf(ref.providerId)?.nodes.orEmpty(), ref.path).orEmpty().map { CategoryStep(it.id, it.label) }

    val inHome: StateFlow<Boolean?> = flow {
        val path = steps().ifEmpty { return@flow }
        val defs = aggregator.homeSectionDefs(ref.providerId)
        emitAll(
            layouts.observe(ref.providerId).map { layout ->
                layouts.rows(ref.providerId, layout, defs).any { it is HomeLayoutRow.Section && it.enabled && it.shows(path) }
            },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun setInHome(shown: Boolean) {
        viewModelScope.launch { layouts.setCategoryShown(ref.providerId, steps(), shown) }
    }
}

@Composable
internal fun AddToHomeButton(providerId: String, path: List<String>, modifier: Modifier = Modifier, labelled: Boolean = false) {
    if (path.isEmpty()) return
    val viewModel: HomeCategoryViewModel = koinViewModel(key = "home-category/$providerId/${path.joinToString("/")}") {
        parametersOf(HomeCategoryRef(providerId, path))
    }
    val state by viewModel.inHome.collectAsStateWithLifecycle()
    val inHome = state ?: return
    val label = stringResource(if (inHome) Res.string.home_remove_category else Res.string.home_add_category)
    val icon = if (inHome) Icons.Filled.Home else Icons.Filled.AddHome
    if (labelled) {
        OutlinedButton(onClick = { viewModel.setInHome(!inHome) }, modifier = modifier) {
            Icon(icon, contentDescription = null)
            Text(label, modifier = Modifier.padding(start = 8.dp))
        }
    } else {
        IconToggleButton(checked = inHome, onCheckedChange = viewModel::setInHome, modifier = modifier) {
            Icon(icon, contentDescription = label)
        }
    }
}
