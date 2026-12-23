package com.rix.mugenx.core.ui.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.unit.dp
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.ui.modifier.shimmer

/**
 * Source picker shared by Home, the Calendar and the catalog (one setting, so switching in one
 * switches the others): on phones a FAB that collapses to its icon while scrolling, on TV and desktop an inline
 * button in the screen header ([ProviderSwitcherInlineButton]), and an [AdaptiveSheet] listing the
 * available sources (bottom sheet on phones, dialog on TV and desktop).
 */

@Composable
fun ProviderSwitcherButton(
    label: String,
    expanded: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ExtendedFloatingActionButton(
        text = { Text(text = label) },
        icon = { Icon(imageVector = Icons.Filled.FilterList, contentDescription = stringResource(Res.string.home_source_description, label)) },
        expanded = expanded,
        onClick = onClick,
        modifier = modifier.shimmer(FloatingActionButtonDefaults.extendedFabShape),
    )
}

@Composable
fun ProviderSwitcherInlineButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    FilledTonalButton(onClick = onClick, modifier = modifier) {
        Icon(
            imageVector = Icons.Filled.FilterList,
            contentDescription = stringResource(Res.string.home_source_description, label),
            modifier = Modifier.size(18.dp),
        )
        Text(text = label, maxLines = 1, modifier = Modifier.padding(start = 8.dp))
        Icon(imageVector = Icons.Filled.ArrowDropDown, contentDescription = null, modifier = Modifier.padding(start = 4.dp).size(18.dp))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProviderSwitcherSheet(
    providers: List<SourceOption>,
    selectedProviderId: String?,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    AdaptiveSheet(
        title = stringResource(Res.string.home_source),
        onDismissRequest = onDismiss,
        presentation = SheetPresentation.Dialog,
    ) {
        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
            providers.forEach { provider ->
                ListItem(
                    headlineContent = { Text(provider.displayName) },
                    leadingContent = {
                        RadioButton(selected = selectedProviderId == provider.id, onClick = { onSelect(provider.id) })
                    },
                    modifier = Modifier.clickable { onSelect(provider.id) },
                )
            }
        }
    }
}

data class SourceOption(val id: String, val displayName: String)
