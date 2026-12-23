package com.rix.mugenx.feature.settings.extensions

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.rix.mugenx.core.data.ExtensionFormat
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.ui.component.AdaptiveSheet
import com.rix.mugenx.core.ui.component.SettingsSwitchItem
import com.rix.mugenx.core.ui.component.SheetPresentation
import org.jetbrains.compose.resources.stringResource

/**
 * The filters of a plugin page, in a sheet (a dialog on desktop and TV): status, language, content
 * type, format and 18+ plugins. Languages, types and formats can be picked more than once and a
 * group with nothing picked filters nothing. Filters apply while the sheet is open; the button at
 * the bottom shows how many plugins are left and closes it. [showStatus] is false on the page of
 * installed plugins, where every plugin is installed. [options] only holds what the page's plugins
 * declare, so a group nobody uses is not drawn.
 */

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ExtensionFiltersSheet(
    filters: ExtensionFilters,
    options: FilterOptions,
    showStatus: Boolean,
    resultCount: Int,
    onChange: (ExtensionFilters) -> Unit,
    onDismiss: () -> Unit,
) {
    AdaptiveSheet(
        title = stringResource(Res.string.extensions_filters),
        onDismissRequest = onDismiss,
        presentation = SheetPresentation.Dialog,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 24.dp),
        ) {
            if (showStatus) {
                FilterGroup(stringResource(Res.string.extensions_filter_status)) {
                    PluginStatusFilter.entries.forEach { status ->
                        PickChip(selected = filters.status == status, label = statusLabel(status), onClick = { onChange(filters.copy(status = status)) })
                    }
                }
            }
            if (options.languages.isNotEmpty()) {
                FilterGroup(stringResource(Res.string.extensions_filter_language)) {
                    options.languages.forEach { code ->
                        PickChip(selected = code in filters.languages, label = languageLabel(code), onClick = { onChange(filters.copy(languages = filters.languages.toggled(code))) })
                    }
                }
            }
            if (options.contentTypes.isNotEmpty()) {
                FilterGroup(stringResource(Res.string.extensions_filter_type)) {
                    options.contentTypes.forEach { type ->
                        PickChip(selected = type.lowercase() in filters.contentTypes, label = type, onClick = { onChange(filters.copy(contentTypes = filters.contentTypes.toggled(type.lowercase()))) })
                    }
                }
            }
            if (options.formats.size > 1) {
                FilterGroup(stringResource(Res.string.extensions_filter_format)) {
                    options.formats.forEach { format ->
                        PickChip(selected = format in filters.formats, label = formatLabel(format), onClick = { onChange(filters.copy(formats = filters.formats.toggled(format))) })
                    }
                }
            }
            if (options.hasNsfw) {
                SettingsSwitchItem(
                    title = stringResource(Res.string.extensions_filter_adult),
                    checked = filters.showNsfw,
                    onCheckedChange = { onChange(filters.copy(showNsfw = it)) },
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedButton(onClick = { onChange(filters.cleared()) }, enabled = filters.activeCount > 0) {
                    Text(stringResource(Res.string.extensions_filters_reset))
                }
                Button(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                    Text(stringResource(Res.string.extensions_filters_show, resultCount))
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FilterGroup(title: String, chips: @Composable () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = 16.dp)) {
        Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        FlowRow(
            modifier = Modifier.padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) { chips() }
    }
}

@Composable
internal fun ActiveFilterChips(
    filters: ExtensionFilters,
    onChange: (ExtensionFilters) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (filters.status != PluginStatusFilter.ALL) {
            RemovableChip(statusLabel(filters.status)) { onChange(filters.copy(status = PluginStatusFilter.ALL)) }
        }
        filters.languages.sorted().forEach { code ->
            RemovableChip(languageLabel(code)) { onChange(filters.copy(languages = filters.languages - code)) }
        }
        filters.contentTypes.sorted().forEach { type ->
            RemovableChip(type) { onChange(filters.copy(contentTypes = filters.contentTypes - type)) }
        }
        filters.formats.sorted().forEach { format ->
            RemovableChip(formatLabel(format)) { onChange(filters.copy(formats = filters.formats - format)) }
        }
        if (!filters.showNsfw) {
            RemovableChip(stringResource(Res.string.extensions_filter_adult_hidden)) { onChange(filters.copy(showNsfw = true)) }
        }
    }
}

@Composable
private fun PickChip(selected: Boolean, label: String, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        leadingIcon = if (selected) {
            { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize)) }
        } else {
            null
        },
    )
}

@Composable
private fun RemovableChip(label: String, onRemove: () -> Unit) {
    FilterChip(
        selected = true,
        onClick = onRemove,
        label = { Text(label) },
        trailingIcon = { Icon(Icons.Filled.Close, contentDescription = stringResource(Res.string.common_remove)) },
    )
}

private fun <T> Set<T>.toggled(value: T): Set<T> = if (value in this) this - value else this + value

@Composable
internal fun statusLabel(status: PluginStatusFilter): String = stringResource(
    when (status) {
        PluginStatusFilter.ALL -> Res.string.common_all
        PluginStatusFilter.INSTALLED -> Res.string.extensions_installed_badge
        PluginStatusFilter.NOT_INSTALLED -> Res.string.extensions_status_not_installed
        PluginStatusFilter.UPDATES -> Res.string.extensions_status_updates
    },
)

@Composable
internal fun languageLabel(code: String): String =
    if (code.equals("all", ignoreCase = true)) stringResource(Res.string.extensions_language_all) else code.uppercase()

@Composable
internal fun formatLabel(format: ExtensionFormat): String = stringResource(
    when (format) {
        ExtensionFormat.NATIVE -> Res.string.extensions_format_native
        ExtensionFormat.APK -> Res.string.extensions_apk_badge
        ExtensionFormat.UNSUPPORTED -> Res.string.extensions_format_other
    },
)
