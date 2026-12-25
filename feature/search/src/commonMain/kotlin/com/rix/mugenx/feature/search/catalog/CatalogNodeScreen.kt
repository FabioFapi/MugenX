package com.rix.mugenx.feature.search.catalog

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.unit.Dp
import com.rix.mugenx.core.model.CatalogNode
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import com.rix.mugenx.core.ui.modifier.focusHighlight
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.ui.component.ErrorState
import com.rix.mugenx.core.ui.component.PosterGridPage
import com.rix.mugenx.core.ui.modifier.focusHighlightRow
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/**
 * A catalog category with subcategories: on top a box that opens every title of the category
 * (when it has filters, not when it only groups others), below one row per subcategory, which
 * opens its titles or, when it has subcategories of its own, another page like this one.
 */
@Composable
fun CatalogNodeScreen(
    destination: CatalogDestination.Node,
    onOpen: (CatalogDestination) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: CatalogNodeViewModel = koinViewModel(
        key = "catalog-node/${destination.providerId}/${destination.path.joinToString("/")}",
    ) { parametersOf(CatalogNodeRef(destination.providerId, destination.path)) },
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    PosterGridPage(title = destination.title, subtitle = destination.sourceName, onBack = onBack, modifier = modifier) {
        when (val current = state) {
            CatalogNodeUiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            CatalogNodeUiState.Missing -> ErrorState(
                message = stringResource(Res.string.catalog_category_missing),
                onRetry = onBack,
                modifier = Modifier.fillMaxSize(),
            )
            is CatalogNodeUiState.Ready -> CatalogNodeContent(
                state = current,
                providerId = destination.providerId,
                sourceName = destination.sourceName,
                onOpen = onOpen,
            )
        }
    }
}

@Composable
internal fun CatalogNodeContent(
    state: CatalogNodeUiState.Ready,
    providerId: String,
    sourceName: String,
    onOpen: (CatalogDestination) -> Unit,
    metrics: CatalogMetrics = catalogMetrics(),
) {
    val node = state.node
    val parents = state.path.dropLast(1)
    val filters = state.path.fold(emptyMap<String, Set<String>>()) { merged, it -> merged + it.filters }
    val seeAll: (@Composable (Modifier, Dp) -> Unit)? = if (filters.isEmpty()) {
        null
    } else {
        { tileModifier, height ->
            CatalogTile(
                label = node.label,
                supportingText = stringResource(Res.string.catalog_see_all),
                colors = MaterialTheme.colorScheme.heroTileColors(),
                height = height,
                onClick = {
                    onOpen(
                        CatalogDestination.Grid(
                            providerId = providerId,
                            filters = filters,
                            title = node.label,
                            subtitle = (parents.map { it.label } + sourceName).joinToString(" · "),
                            path = state.path.map { it.id },
                        ),
                    )
                },
                modifier = tileModifier,
            )
        }
    }
    val openChild = { child: CatalogNode -> onOpen(child.destination(providerId, sourceName, state.path)) }

    if (metrics.wide) {
        Row(modifier = Modifier.fillMaxSize().padding(horizontal = metrics.horizontalPadding)) {
            seeAll?.let { tile ->
                tile(Modifier.width(SeeAllPaneWidth).padding(top = 8.dp, end = 24.dp), SeeAllPaneHeight)
            }
            LazyVerticalGrid(
                columns = GridCells.Adaptive(metrics.rowMinWidth ?: SubcategoryMinWidth),
                contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f).fillMaxHeight(),
            ) {
                gridItems(node.children, key = { it.id }, contentType = { "row" }) { child ->
                    SubcategoryCard(label = child.label, onClick = { openChild(child) })
                }
            }
        }
    } else {
        LazyColumn(contentPadding = PaddingValues(bottom = 24.dp), modifier = Modifier.fillMaxSize()) {
            seeAll?.let { tile ->
                item(key = "all", contentType = "hero") {
                    tile(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), metrics.heroHeight)
                }
            }
            items(node.children, key = { it.id }, contentType = { "row" }) { child ->
                ListItem(
                    headlineContent = { Text(child.label) },
                    trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
                    modifier = Modifier.padding(horizontal = 8.dp).focusHighlightRow().clickable { openChild(child) },
                )
            }
        }
    }
}

private val SeeAllPaneWidth = 340.dp
private val SeeAllPaneHeight = 200.dp
private val SubcategoryMinWidth = 240.dp

@Composable
private fun SubcategoryCard(label: String, onClick: () -> Unit) {
    val shape = MaterialTheme.shapes.medium
    Surface(
        onClick = onClick,
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth().focusHighlight(shape = shape, focusedScale = 1.03f),
    ) {
        ListItem(
            headlineContent = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        )
    }
}
