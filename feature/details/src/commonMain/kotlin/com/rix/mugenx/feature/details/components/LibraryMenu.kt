package com.rix.mugenx.feature.details.components

import org.jetbrains.compose.resources.StringResource
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.DropdownMenuGroup
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenuPopup
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.SelectableDropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import org.jetbrains.compose.resources.stringResource
import com.rix.mugenx.core.data.LibraryStatus
import com.rix.mugenx.core.resources.*

/**
 * Library status menu opened from the top bar bookmark (Material 3 Expressive menu): a group
 * with the statuses, the current one selected, and a separate group to remove the title.
 */

internal fun LibraryStatus.labelRes(): StringResource = when (this) {
    LibraryStatus.PLAN_TO_WATCH -> Res.string.library_status_plan_to_watch
    LibraryStatus.WATCHING -> Res.string.library_status_watching
    LibraryStatus.ON_HOLD -> Res.string.library_status_on_hold
    LibraryStatus.COMPLETED -> Res.string.library_status_completed
    LibraryStatus.DROPPED -> Res.string.library_status_dropped
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun LibraryMenu(
    expanded: Boolean,
    currentStatus: LibraryStatus?,
    onSelect: (LibraryStatus) -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
    onCategories: () -> Unit = {},
    onMigrate: () -> Unit = {},
) {
    val groupCount = if (currentStatus != null) 2 else 1
    DropdownMenuPopup(expanded = expanded, onDismissRequest = onDismiss) {
        DropdownMenuGroup(shapes = MenuDefaults.groupShape(0, groupCount)) {
            val statuses = LibraryStatus.entries
            statuses.forEachIndexed { index, status ->
                SelectableDropdownMenuItem(
                    selected = status == currentStatus,
                    onClick = { onSelect(status) },
                    text = { Text(stringResource(status.labelRes())) },
                    shapes = MenuDefaults.itemShape(index, statuses.size),
                    selectedLeadingIcon = {
                        Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(MenuDefaults.LeadingIconSize))
                    },
                )
            }
        }
        if (currentStatus != null) {
            Spacer(Modifier.height(MenuDefaults.GroupSpacing))
            DropdownMenuGroup(shapes = MenuDefaults.groupShape(1, groupCount)) {
                DropdownMenuItem(
                    onClick = onCategories,
                    text = { Text(stringResource(Res.string.library_categories)) },
                    shape = MenuDefaults.itemShape(0, 3).shape,
                    leadingIcon = {
                        Icon(Icons.AutoMirrored.Rounded.Label, contentDescription = null, modifier = Modifier.size(MenuDefaults.LeadingIconSize))
                    },
                )
                DropdownMenuItem(
                    onClick = onMigrate,
                    text = { Text(stringResource(Res.string.details_migrate)) },
                    shape = MenuDefaults.itemShape(1, 3).shape,
                    leadingIcon = {
                        Icon(Icons.Rounded.SwapHoriz, contentDescription = null, modifier = Modifier.size(MenuDefaults.LeadingIconSize))
                    },
                )
                DropdownMenuItem(
                    onClick = onRemove,
                    text = { Text(stringResource(Res.string.library_remove), color = MaterialTheme.colorScheme.error) },
                    shape = MenuDefaults.itemShape(2, 3).shape,
                    leadingIcon = {
                        Icon(
                            Icons.Rounded.Delete,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(MenuDefaults.LeadingIconSize),
                        )
                    },
                )
            }
        }
    }
}
