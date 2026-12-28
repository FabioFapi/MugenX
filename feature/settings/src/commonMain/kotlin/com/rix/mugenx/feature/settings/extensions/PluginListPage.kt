package com.rix.mugenx.feature.settings.extensions

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rix.mugenx.core.data.CatalogEntry
import com.rix.mugenx.core.data.ExtensionFormat
import com.rix.mugenx.core.data.PluginUpdate
import com.rix.mugenx.core.data.ProviderToggleState
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.ui.component.SettingsListItem
import com.rix.mugenx.core.ui.component.SettingsSectionHeader
import com.rix.mugenx.core.ui.image.AppAsyncImage
import com.rix.mugenx.core.ui.modifier.tvTextInput
import com.rix.mugenx.core.ui.text.asString
import com.rix.mugenx.feature.settings.SettingsSubScreenHeader
import com.rix.mugenx.feature.settings.providers.ProvidersSettingsViewModel
import org.jetbrains.compose.resources.stringResource

/**
 * A page of plugins of the Extensions section. With a [repositoryUrl] it is the detail of that
 * repository: the plugins installed from it (or that it offers) with their switch, options, update
 * and uninstall, and the plugins it offers that are not installed yet, with a button to install
 * them. Without one it is "Installed plugins", every installed plugin whatever repository it came
 * from. Both have a search field and a button that opens the filter sheet; the active filters are
 * chips under the field. A note counts the plugins hidden as 18+ content. Dialogs and sheets that answer a tap (details, install confirmation,
 * provider options) are owned by the caller.
 */

@Composable
internal fun PluginListPage(
    title: String,
    subtitle: String?,
    repositoryUrl: String?,
    onBack: () -> Unit,
    onShowDetails: (CatalogEntry) -> Unit,
    onRequestInstall: (CatalogEntry) -> Unit,
    onShowOptions: (ProviderToggleState) -> Unit,
    onRequestUninstall: (providerId: String, name: String) -> Unit,
    onRemoveRepository: (() -> Unit)?,
    viewModel: ExtensionsViewModel,
    providersViewModel: ProvidersSettingsViewModel,
    modifier: Modifier = Modifier,
) {
    val installed by viewModel.installed.collectAsStateWithLifecycle()
    val updates by viewModel.updates.collectAsStateWithLifecycle()
    val catalog by viewModel.catalog.collectAsStateWithLifecycle()
    val showAdultContent by viewModel.showAdultContent.collectAsStateWithLifecycle()
    val filters by viewModel.filters.collectAsStateWithLifecycle()
    val busyIds by viewModel.busyIds.collectAsStateWithLifecycle()
    val loadErrors by viewModel.loadErrors.collectAsStateWithLifecycle()
    val toggles by providersViewModel.providerToggles.collectAsStateWithLifecycle()
    val testResults by providersViewModel.testResults.collectAsStateWithLifecycle()
    val isTesting by providersViewModel.isTesting.collectAsStateWithLifecycle()

    val togglesById = remember(toggles) { toggles.associateBy { it.id } }
    val everything = remember(repositoryUrl, installed, catalog.entries, updates) {
        buildPluginSections(repositoryUrl, installed, catalog.entries, updates)
    }
    val all = remember(everything, showAdultContent) { if (showAdultContent) everything else everything.withoutAdult() }
    val hiddenAsAdult = everything.size - all.size
    val sections = remember(all, filters) { all.filteredBy(filters) }
    val options = remember(all) { filterOptionsOf(all) }
    val pageUpdates = remember(sections) { sections.installed.mapNotNull { it.update } }
    var showFilters by rememberSaveable { mutableStateOf(false) }

    val isInstalledPage = repositoryUrl == null
    val unreadable = repositoryUrl != null && repositoryUrl in catalog.failedRepositoryUrls
    val hasFilters = filters.query.isNotBlank() || filters.activeCount > 0

    Column(modifier = modifier.fillMaxSize()) {
        SettingsSubScreenHeader(title = title, subtitle = subtitle, onBack = onBack, showBackInTwoPane = true) {
            if (!isInstalledPage) {
                if (catalog.loading) {
                    CircularProgressIndicator(modifier = Modifier.padding(horizontal = 12.dp).size(24.dp))
                } else {
                    IconButton(onClick = viewModel::refreshCatalog) {
                        Icon(Icons.Filled.Refresh, contentDescription = stringResource(Res.string.extensions_refresh))
                    }
                }
            }
            if (onRemoveRepository != null) {
                IconButton(onClick = onRemoveRepository) {
                    Icon(Icons.Filled.Delete, contentDescription = stringResource(Res.string.common_remove))
                }
            }
        }

        LazyColumn(modifier = Modifier.fillMaxSize()) {
            if (all.size > 0 || hasFilters) {
                item(key = "search") {
                    SearchAndFilterBar(
                        query = filters.query,
                        activeFilters = filters.activeCount,
                        onQueryChange = viewModel::setQuery,
                        onOpenFilters = { showFilters = true },
                    )
                }
            }
            if (filters.activeCount > 0) {
                item(key = "active-filters") {
                    ActiveFilterChips(
                        filters = filters,
                        onChange = { updated -> viewModel.updateFilters { updated } },
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                }
            }
            if (catalog.loading) {
                item(key = "loading") { LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) }
            }
            if (unreadable) {
                item(key = "unreadable") {
                    Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ErrorNote(stringResource(Res.string.extensions_repo_unreadable))
                        Button(onClick = viewModel::refreshCatalog) { Text(stringResource(Res.string.common_retry)) }
                    }
                }
            }

            if (all.installed.isNotEmpty()) {
                item(key = "installed-header") {
                    SectionHeaderRow(title = stringResource(Res.string.extensions_section_installed, sections.installed.size)) {
                        if (isTesting) {
                            CircularProgressIndicator(modifier = Modifier.padding(horizontal = 12.dp).size(20.dp))
                        } else if (toggles.isNotEmpty()) {
                            TextButton(onClick = providersViewModel::testProviders) { Text(stringResource(Res.string.settings_check_providers)) }
                        }
                        if (pageUpdates.isNotEmpty()) {
                            TextButton(onClick = { viewModel.updateAll(pageUpdates) }) { Text(stringResource(Res.string.extensions_update_all)) }
                        }
                    }
                }
                items(sections.installed, key = { "installed:${it.plugin.providerId}" }) { item ->
                    val plugin = item.plugin
                    val provider = togglesById[plugin.providerId]
                    InstalledPluginRow(
                        item = item,
                        busy = plugin.providerId in busyIds,
                        provider = provider,
                        hasOptions = provider != null && providersViewModel.settingsOf(provider.id).isNotEmpty(),
                        testResult = testResults[plugin.providerId]?.message?.asString(),
                        loadError = if (provider == null) loadErrors[plugin.providerId] else null,
                        onEnabledChange = { providersViewModel.setProviderEnabled(plugin.providerId, it) },
                        onOptions = { provider?.let(onShowOptions) },
                        onClick = { item.catalog?.let(onShowDetails) },
                        onUpdate = viewModel::update,
                        onUninstall = { onRequestUninstall(plugin.providerId, plugin.displayName) },
                    )
                }
            } else if (isInstalledPage && hiddenAsAdult == 0) {
                item(key = "none-installed") {
                    Text(
                        stringResource(Res.string.extensions_no_installed),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }

            if (all.available.isNotEmpty() && sections.available.isNotEmpty()) {
                item(key = "available-header") {
                    SettingsSectionHeader(title = stringResource(Res.string.extensions_section_available, sections.available.size))
                }
                items(sections.available, key = { "entry:${it.repositoryUrl}:${it.entry.id}" }) { item ->
                    CatalogRow(
                        item = item,
                        busy = item.entry.id in busyIds,
                        onClick = { onShowDetails(item) },
                        onInstall = { onRequestInstall(item) },
                    )
                }
            }

            if (sections.size == 0 && all.size > 0) {
                item(key = "no-results") {
                    Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(stringResource(Res.string.extensions_no_results), style = MaterialTheme.typography.bodyMedium)
                        TextButton(onClick = viewModel::resetFilters) { Text(stringResource(Res.string.extensions_filters_reset)) }
                    }
                }
            } else if (!isInstalledPage && everything.size == 0 && !catalog.loading && !unreadable) {
                item(key = "empty-repository") {
                    Text(
                        stringResource(Res.string.extensions_no_providers),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
            if (hiddenAsAdult > 0) {
                item(key = "hidden-adult") {
                    Text(
                        stringResource(Res.string.extensions_adult_hidden, hiddenAsAdult),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
            item(key = "end") { Box(modifier = Modifier.padding(48.dp)) }
        }
    }

    if (showFilters) {
        ExtensionFiltersSheet(
            filters = filters,
            options = options,
            showStatus = !isInstalledPage,
            resultCount = sections.size,
            onChange = { updated -> viewModel.updateFilters { updated } },
            onDismiss = { showFilters = false },
        )
    }
}

@Composable
private fun SectionHeaderRow(title: String, action: @Composable () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SettingsSectionHeader(title = title, modifier = Modifier.weight(1f))
        action()
    }
}

@Composable
private fun SearchAndFilterBar(
    query: String,
    activeFilters: Int,
    onQueryChange: (String) -> Unit,
    onOpenFilters: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            placeholder = { Text(stringResource(Res.string.extensions_search_hint)) },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            trailingIcon = if (query.isNotEmpty()) {
                {
                    IconButton(onClick = { onQueryChange("") }) {
                        Icon(Icons.Filled.Clear, contentDescription = stringResource(Res.string.common_clear))
                    }
                }
            } else {
                null
            },
            singleLine = true,
            modifier = Modifier.weight(1f).tvTextInput(),
        )
        IconButton(onClick = onOpenFilters) {
            BadgedBox(badge = { if (activeFilters > 0) Badge { Text(activeFilters.toString()) } }) {
                Icon(Icons.Filled.FilterList, contentDescription = stringResource(Res.string.extensions_filters))
            }
        }
    }
}

@Composable
private fun PluginIcon(iconUrl: String?) {
    Box(
        modifier = Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        if (iconUrl != null) {
            AppAsyncImage(model = iconUrl, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            Icon(Icons.Filled.Extension, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun InstalledPluginRow(
    item: InstalledItem,
    busy: Boolean,
    provider: ProviderToggleState?,
    hasOptions: Boolean,
    testResult: String?,
    loadError: String?,
    onEnabledChange: (Boolean) -> Unit,
    onOptions: () -> Unit,
    onClick: () -> Unit,
    onUpdate: (PluginUpdate) -> Unit,
    onUninstall: () -> Unit,
) {
    val plugin = item.plugin
    val update = item.update
    val version = plugin.version?.let { "v$it" } ?: stringResource(Res.string.extensions_version_unknown)
    val meta = listOfNotNull(version, item.catalog?.entry?.language?.let { languageLabel(it) }).joinToString(" · ")
    SettingsListItem(
        title = plugin.displayName,
        subtitle = listOfNotNull(
            meta,
            update?.let { stringResource(Res.string.extensions_update_available, "v${it.entry.version}") },
            loadError?.let { stringResource(Res.string.extensions_plugin_not_loaded, it) },
            testResult,
        ).joinToString("\n"),
        onClick = onClick,
        leading = { PluginIcon(item.catalog?.entry?.iconUrl) },
        trailing = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (hasOptions) {
                    IconButton(onClick = onOptions) {
                        Icon(Icons.Rounded.Tune, contentDescription = stringResource(Res.string.settings_provider_options))
                    }
                }
                when {
                    busy -> CircularProgressIndicator(modifier = Modifier.size(24.dp))
                    update != null -> Button(onClick = { onUpdate(update) }) { Text(stringResource(Res.string.extensions_update)) }
                    else -> IconButton(onClick = onUninstall) {
                        Icon(Icons.Filled.Delete, contentDescription = stringResource(Res.string.common_uninstall))
                    }
                }
                if (provider != null) {
                    Switch(checked = provider.enabled, onCheckedChange = onEnabledChange)
                }
            }
        },
    )
}

@Composable
private fun CatalogRow(
    item: CatalogEntry,
    busy: Boolean,
    onClick: () -> Unit,
    onInstall: () -> Unit,
) {
    val entry = item.entry
    val meta = listOfNotNull(
        entry.version?.let { "v$it" },
        entry.language?.let { languageLabel(it) },
        if (entry.format == ExtensionFormat.APK) stringResource(Res.string.extensions_apk_badge) else null,
        if (entry.nsfw) "18+" else null,
        entry.author?.let { stringResource(Res.string.extensions_by_author, it) },
    ).joinToString(" · ")
    SettingsListItem(
        title = entry.displayName,
        subtitle = listOfNotNull(entry.description, meta.ifEmpty { null }).joinToString("\n"),
        onClick = onClick,
        leading = { PluginIcon(entry.iconUrl) },
        trailing = when {
            busy -> {
                { CircularProgressIndicator(modifier = Modifier.size(24.dp)) }
            }
            entry.isInstallable && entry.isCompatible -> {
                {
                    IconButton(onClick = onInstall) {
                        Icon(Icons.Filled.Download, contentDescription = stringResource(Res.string.common_install))
                    }
                }
            }
            else -> null
        },
    )
}
