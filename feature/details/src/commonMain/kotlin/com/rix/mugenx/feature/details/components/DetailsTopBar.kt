package com.rix.mugenx.feature.details.components

import androidx.compose.material3.IconButtonDefaults
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rix.mugenx.core.data.LibraryStatus
import com.rix.mugenx.core.resources.*

/**
 * Top bar of the details screen. With [filled] at 0 it floats over the hero image with light
 * buttons on dark discs and no title; at 1 it is a regular surface bar. Colors come from the
 * standard TopAppBar and IconButton color parameters. Reports its height (status bar included)
 * and hosts the library menu.
 */

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DetailsTopBar(
    title: String,
    libraryStatus: LibraryStatus?,
    filled: Float,
    onBack: () -> Unit,
    onShare: () -> Unit,
    onSetLibraryStatus: (LibraryStatus) -> Unit,
    onRemoveFromLibrary: () -> Unit,
    onHeightChanged: (heightPx: Int) -> Unit,
    modifier: Modifier = Modifier,
    onEditCategories: () -> Unit = {},
    onMigrate: () -> Unit = {},
    onChangeMatch: (() -> Unit)? = null,
    windowInsets: WindowInsets? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val buttonColors = IconButtonDefaults.iconButtonColors(
        containerColor = Color.Black.copy(alpha = ImageButtonScrim * (1f - filled)),
        contentColor = lerp(Color.White, scheme.onSurface, filled),
    )
    TopAppBar(
        title = {
            Text(
                text = title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = scheme.onSurface.copy(alpha = filled),
            )
        },
        navigationIcon = {
            IconButton(onClick = onBack, colors = buttonColors) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(Res.string.common_back))
            }
        },
        actions = {
            var libraryMenuExpanded by remember { mutableStateOf(false) }
            Box {
                IconButton(onClick = { libraryMenuExpanded = true }, colors = buttonColors) {
                    Icon(
                        if (libraryStatus != null) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                        contentDescription = stringResource(libraryStatus?.labelRes() ?: Res.string.library_add),
                    )
                }
                LibraryMenu(
                    expanded = libraryMenuExpanded,
                    currentStatus = libraryStatus,
                    onSelect = { status ->
                        onSetLibraryStatus(status)
                        libraryMenuExpanded = false
                    },
                    onRemove = {
                        onRemoveFromLibrary()
                        libraryMenuExpanded = false
                    },
                    onDismiss = { libraryMenuExpanded = false },
                    onCategories = {
                        onEditCategories()
                        libraryMenuExpanded = false
                    },
                    onMigrate = {
                        onMigrate()
                        libraryMenuExpanded = false
                    },
                )
            }
            IconButton(onClick = onShare, colors = buttonColors) {
                Icon(Icons.Filled.Share, contentDescription = stringResource(Res.string.common_share))
            }
            if (onChangeMatch != null) {
                var moreExpanded by remember { mutableStateOf(false) }
                Box {
                    IconButton(onClick = { moreExpanded = true }, colors = buttonColors) {
                        Icon(Icons.Filled.MoreVert, contentDescription = stringResource(Res.string.tmdb_match_change))
                    }
                    DropdownMenu(expanded = moreExpanded, onDismissRequest = { moreExpanded = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(Res.string.tmdb_match_change)) },
                            onClick = {
                                moreExpanded = false
                                onChangeMatch()
                            },
                        )
                    }
                }
            }
        },
        windowInsets = windowInsets ?: TopAppBarDefaults.windowInsets,
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = scheme.surface.copy(alpha = filled),
            scrolledContainerColor = scheme.surface.copy(alpha = filled),
        ),
        modifier = modifier.onSizeChanged { onHeightChanged(it.height) },
    )
}

private const val ImageButtonScrim = 0.35f
