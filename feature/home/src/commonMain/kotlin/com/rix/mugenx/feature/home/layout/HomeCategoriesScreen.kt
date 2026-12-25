package com.rix.mugenx.feature.home.layout

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rix.mugenx.core.data.CategoryStep
import com.rix.mugenx.core.data.catalogPath
import com.rix.mugenx.core.data.mergedFilters
import com.rix.mugenx.core.model.CatalogNode
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.ui.component.PosterGridPage
import com.rix.mugenx.core.ui.modifier.focusHighlightRow
import com.rix.mugenx.core.ui.modifier.initialTvFocus
import com.rix.mugenx.core.ui.platform.PlatformBackHandler
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/**
 * "Add section": the source's catalog as a list to pick from. A category is ticked while it is in
 * Home, so several can be added in one visit; one with subcategories opens them, with the whole
 * category as the first entry. Back goes up one level before leaving the page.
 */
@Composable
fun HomeCategoriesScreen(
    providerId: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: HomeCategoriesViewModel = koinViewModel(key = "home-categories/$providerId") { parametersOf(providerId) },
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    HomeCategoriesContent(state, viewModel::setShown, onBack, modifier)
}

@Composable
internal fun HomeCategoriesContent(
    state: HomeCategoriesUiState?,
    onSetShown: (path: List<CatalogNode>, shown: Boolean) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var openIds by rememberSaveable { mutableStateOf(emptyList<String>()) }
    val open = state?.let { catalogPath(it.nodes, openIds) }.orEmpty()
    PlatformBackHandler(enabled = openIds.isNotEmpty()) { openIds = openIds.dropLast(1) }

    PosterGridPage(
        title = open.lastOrNull()?.label ?: stringResource(Res.string.home_customize_add),
        onBack = { if (openIds.isEmpty()) onBack() else openIds = openIds.dropLast(1) },
        modifier = modifier,
    ) {
        when {
            state == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            state.nodes.isEmpty() -> Text(
                text = stringResource(Res.string.home_customize_no_categories),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(24.dp),
            )
            else -> key(openIds) {
                val whole = open.takeIf { it.mergedFilters().isNotEmpty() }
                val entries = listOfNotNull(whole) + (open.lastOrNull()?.children ?: state.nodes).map { open + it }
                LazyColumn(contentPadding = PaddingValues(bottom = 24.dp), modifier = Modifier.fillMaxSize()) {
                    itemsIndexed(entries, key = { _, path -> path.joinToString("/") { it.id } }) { index, path ->
                        val node = path.last()
                        val focus = if (index == 0) Modifier.initialTvFocus() else Modifier
                        if (node.children.isNotEmpty() && path != whole) {
                            ListItem(
                                headlineContent = { Text(node.label) },
                                trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
                                modifier = focus.padding(horizontal = 8.dp).focusHighlightRow().clickable { openIds = path.map { it.id } },
                            )
                        } else {
                            val steps = path.map { CategoryStep(it.id, it.label) }
                            val shown = state.shown.any { it.shows(steps) }
                            ListItem(
                                headlineContent = { Text(if (path == whole) stringResource(Res.string.common_all) else node.label) },
                                trailingContent = { Checkbox(checked = shown, onCheckedChange = null) },
                                modifier = focus.padding(horizontal = 8.dp).focusHighlightRow()
                                    .toggleable(value = shown, role = Role.Checkbox) { onSetShown(path, it) },
                            )
                        }
                    }
                }
            }
        }
    }
}
