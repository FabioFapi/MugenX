package com.rix.mugenx.feature.library

import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.LaunchedEffect
import org.jetbrains.compose.resources.StringResource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.DropdownMenuGroup
import androidx.compose.material3.DropdownMenuPopup
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.SelectableDropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import com.rix.mugenx.core.ui.device.LocalIsTv
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import org.jetbrains.compose.resources.stringResource
import com.rix.mugenx.core.data.LibraryEntry
import com.rix.mugenx.core.network.LibrarySortOption
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.ui.modifier.shimmer

/**
 * Pieces shared by the library screens: the menu choosing the sort order (remembered in settings),
 * the way a search field takes the D-pad on TV, entry keys and sort labels.
 */

internal fun LibrarySortOption.labelRes(): StringResource = when (this) {
    LibrarySortOption.RECENTLY_ADDED -> Res.string.library_sort_recent
    LibrarySortOption.TITLE -> Res.string.library_sort_title
    LibrarySortOption.STATUS -> Res.string.library_sort_status
}

internal val LibraryEntry.key: String
    get() = "${item.sourceProviderId}/${item.id}"

internal class TvFieldState(val readOnly: Boolean, val modifier: Modifier)

@Composable
internal fun rememberTvFieldState(query: String): TvFieldState {
    if (!LocalIsTv.current) return TvFieldState(readOnly = false, modifier = Modifier)
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    var armed by remember { mutableStateOf(false) }
    LaunchedEffect(armed) {
        if (armed) {
            withFrameNanos { }
            keyboard?.show()
        }
    }
    val modifier = Modifier
        .onFocusChanged { if (!it.hasFocus) armed = false }
        .onPreviewKeyEvent { event ->
            val direction = when (event.key) {
                Key.DirectionUp -> FocusDirection.Up
                Key.DirectionDown -> FocusDirection.Down
                Key.DirectionLeft -> FocusDirection.Left.takeIf { query.isEmpty() }
                Key.DirectionRight -> FocusDirection.Right.takeIf { query.isEmpty() }
                else -> null
            }
            when {
                event.key == Key.DirectionCenter || event.key == Key.Enter -> {
                    if (event.type == KeyEventType.KeyUp) {
                        if (armed) keyboard?.show() else armed = true
                    }
                    true
                }
                direction != null -> {
                    if (event.type == KeyEventType.KeyDown) focusManager.moveFocus(direction)
                    true
                }
                else -> false
            }
        }
    return TvFieldState(readOnly = !armed, modifier = modifier)
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun LibrarySortButton(sort: LibrarySortOption, onSortChange: (LibrarySortOption) -> Unit, modifier: Modifier = Modifier) {
    var sortMenuOpen by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        IconButton(onClick = { sortMenuOpen = true }, modifier = Modifier.shimmer(CircleShape)) {
            Icon(Icons.AutoMirrored.Rounded.Sort, contentDescription = stringResource(Res.string.library_sort))
        }
        DropdownMenuPopup(expanded = sortMenuOpen, onDismissRequest = { sortMenuOpen = false }) {
            DropdownMenuGroup(shapes = MenuDefaults.groupShape(0, 1)) {
                MenuDefaults.DropdownMenuGroupLabel { Text(stringResource(Res.string.library_sort)) }
                val options = LibrarySortOption.entries
                options.forEachIndexed { index, option ->
                    SelectableDropdownMenuItem(
                        selected = option == sort,
                        onClick = {
                            sortMenuOpen = false
                            onSortChange(option)
                        },
                        text = { Text(stringResource(option.labelRes())) },
                        shapes = MenuDefaults.itemShape(index, options.size),
                        selectedLeadingIcon = {
                            Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(MenuDefaults.LeadingIconSize))
                        },
                    )
                }
            }
        }
    }
}
