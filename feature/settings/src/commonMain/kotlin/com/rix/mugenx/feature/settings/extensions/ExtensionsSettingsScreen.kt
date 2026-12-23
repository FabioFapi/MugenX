package com.rix.mugenx.feature.settings.extensions

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rix.mugenx.core.data.CatalogEntry
import com.rix.mugenx.core.data.ExtensionEntry
import com.rix.mugenx.core.data.PluginUpdate
import com.rix.mugenx.core.data.ProviderToggleState
import com.rix.mugenx.core.database.ExtensionRepositoryEntity
import com.rix.mugenx.core.database.InstalledPluginEntity
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.ui.component.SettingsListItem
import com.rix.mugenx.core.ui.component.SettingsSwitchItem
import com.rix.mugenx.core.ui.component.SettingsSectionHeader
import com.rix.mugenx.core.ui.device.LocalIsDesktop
import com.rix.mugenx.core.ui.device.LocalIsTv
import com.rix.mugenx.core.ui.platform.PlatformBackHandler
import com.rix.mugenx.core.ui.text.asString
import com.rix.mugenx.feature.settings.SettingsSubScreenHeader
import com.rix.mugenx.feature.settings.providers.ProviderSettingsDialog
import com.rix.mugenx.feature.settings.providers.ProvidersSettingsViewModel
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/**
 * Extensions settings, the one place for the sources, in the style of a plugin store: the first page
 * lists the added repositories (how many plugins each offers, how many are installed and how many
 * have an update) with the way to add one, and a row that opens Installed plugins. Tapping a
 * repository opens its detail page: the plugins installed from it and the ones it offers that are
 * not installed yet, with search and a filter sheet (language, content type, status, format, 18+),
 * and the details sheet to install, update or remove a plugin. Installed plugins gathers every
 * installed plugin, each with its on/off switch, its options (the settings the provider declares),
 * the result of "Check providers" and why it could not be loaded.
 *
 * Repositories are added by URL or from a mugenx://repo link, always after the same code execution
 * warning. The URL is entered from a floating button on phones, an inline field on desktop and a full
 * page on TV. The pages are navigated inside this screen: Back (or the arrow of the header) returns
 * to the list of repositories, then leaves the section.
 */

private sealed interface ExtensionsPage {
    data object Repositories : ExtensionsPage
    data object Installed : ExtensionsPage
    data class Repository(val url: String) : ExtensionsPage
}

private val ExtensionsPageSaver = Saver<ExtensionsPage, String>(
    save = {
        when (it) {
            ExtensionsPage.Repositories -> "repositories"
            ExtensionsPage.Installed -> "installed"
            is ExtensionsPage.Repository -> "repository:${it.url}"
        }
    },
    restore = {
        when {
            it == "installed" -> ExtensionsPage.Installed
            it.startsWith("repository:") -> ExtensionsPage.Repository(it.removePrefix("repository:"))
            else -> ExtensionsPage.Repositories
        }
    },
)

@Composable
fun ExtensionsSettingsScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ExtensionsViewModel = koinViewModel(),
    providersViewModel: ProvidersSettingsViewModel = koinViewModel(),
) {
    val repositories by viewModel.repositories.collectAsStateWithLifecycle()
    val installed by viewModel.installed.collectAsStateWithLifecycle()
    val updates by viewModel.updates.collectAsStateWithLifecycle()
    val catalog by viewModel.catalog.collectAsStateWithLifecycle()
    val autoUpdate by viewModel.autoUpdate.collectAsStateWithLifecycle()
    val busyIds by viewModel.busyIds.collectAsStateWithLifecycle()
    val addState by viewModel.addState.collectAsStateWithLifecycle()
    val installError by viewModel.installError.collectAsStateWithLifecycle()
    val pendingLink by viewModel.pendingRepositoryLink.collectAsStateWithLifecycle()

    var page by rememberSaveable(stateSaver = ExtensionsPageSaver) { mutableStateOf<ExtensionsPage>(ExtensionsPage.Repositories) }
    val repositoriesListState = rememberLazyListState()
    var showAddDialog by remember { mutableStateOf(false) }
    var urlDraft by rememberSaveable { mutableStateOf("") }
    val isTv = LocalIsTv.current
    val isDesktop = LocalIsDesktop.current
    val isAdding = addState is AddRepositoryUiState.Loading

    LaunchedEffect(page) { viewModel.resetFilters() }
    PlatformBackHandler(enabled = page != ExtensionsPage.Repositories) { page = ExtensionsPage.Repositories }
    LaunchedEffect(pendingLink) {
        if (pendingLink != null) page = ExtensionsPage.Repositories
    }

    var hasSubmitted by remember { mutableStateOf(false) }
    LaunchedEffect(addState) {
        when (addState) {
            is AddRepositoryUiState.Error -> hasSubmitted = false
            AddRepositoryUiState.Idle -> if (hasSubmitted) {
                showAddDialog = false
                urlDraft = ""
                hasSubmitted = false
            }
            AddRepositoryUiState.Loading -> Unit
        }
    }
    val submitRepository: (name: String, url: String) -> Unit = { name, url ->
        hasSubmitted = true
        viewModel.addRepository(url, name.ifBlank { null })
    }
    var pendingInstall by remember { mutableStateOf<Pair<String, ExtensionEntry>?>(null) }
    var detailsOf by remember { mutableStateOf<CatalogEntry?>(null) }
    var optionsFor by remember { mutableStateOf<ProviderToggleState?>(null) }
    var repositoryToRemove by remember { mutableStateOf<ExtensionRepositoryEntity?>(null) }
    var pluginToUninstall by remember { mutableStateOf<Pair<String, String>?>(null) }
    val requestUninstall: (String, String) -> Unit = { providerId, name -> pluginToUninstall = providerId to name }

    val installedById = installed.associateBy { it.providerId }
    val updatesById = updates.associateBy { it.entry.id }

    Box(modifier = modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = page,
            transitionSpec = { fadeIn(tween(PageFadeMs)) togetherWith fadeOut(tween(PageFadeMs)) },
            label = "extensions-page",
        ) { current ->
            when (current) {
                ExtensionsPage.Repositories -> RepositoriesPage(
                    listState = repositoriesListState,
                    onBack = onBack,
                    repositories = repositories,
                    installed = installed,
                    updates = updates,
                    catalog = catalog,
                    autoUpdate = autoUpdate,
                    onAutoUpdateChange = viewModel::setAutoUpdate,
                    urlDraft = urlDraft,
                    onUrlDraftChange = { urlDraft = it },
                    isAdding = isAdding,
                    onAddInline = { submitRepository("", urlDraft) },
                    onAddOnTv = { showAddDialog = true },
                    onOpenInstalled = { page = ExtensionsPage.Installed },
                    onOpenRepository = { page = ExtensionsPage.Repository(it) },
                    onRemoveRepository = { repositoryToRemove = it },
                )
                ExtensionsPage.Installed -> PluginListPage(
                    title = stringResource(Res.string.extensions_installed_title),
                    subtitle = null,
                    repositoryUrl = null,
                    onBack = { page = ExtensionsPage.Repositories },
                    onShowDetails = { detailsOf = it },
                    onRequestInstall = { pendingInstall = it.repositoryUrl to it.entry },
                    onShowOptions = { optionsFor = it },
                    onRequestUninstall = requestUninstall,
                    onRemoveRepository = null,
                    viewModel = viewModel,
                    providersViewModel = providersViewModel,
                )
                is ExtensionsPage.Repository -> {
                    val repository = repositories.firstOrNull { it.url == current.url }
                    PluginListPage(
                        title = repository?.name ?: current.url,
                        subtitle = repository?.url,
                        repositoryUrl = current.url,
                        onBack = { page = ExtensionsPage.Repositories },
                        onShowDetails = { detailsOf = it },
                        onRequestInstall = { pendingInstall = it.repositoryUrl to it.entry },
                        onShowOptions = { optionsFor = it },
                        onRequestUninstall = requestUninstall,
                        onRemoveRepository = repository?.let { { repositoryToRemove = it } },
                        viewModel = viewModel,
                        providersViewModel = providersViewModel,
                    )
                }
            }
        }

        if (page == ExtensionsPage.Repositories && !isTv && !isDesktop) {
            FloatingActionButton(
                onClick = { showAddDialog = true },
                modifier = Modifier.align(Alignment.BottomEnd).padding(24.dp),
            ) {
                Icon(Icons.Filled.Add, contentDescription = stringResource(Res.string.extensions_add_repository))
            }
        }
    }

    if (showAddDialog) {
        val dismissAdd = {
            showAddDialog = false
            hasSubmitted = false
            viewModel.dismissError()
        }
        if (isTv) {
            AddRepositoryTvScreen(isLoading = isAdding, onDismiss = dismissAdd, onConfirm = submitRepository)
        } else {
            AddRepositoryDialog(isLoading = isAdding, onDismiss = dismissAdd, onConfirm = submitRepository)
        }
    }

    pendingLink?.let { url ->
        AlertDialog(
            onDismissRequest = viewModel::dismissRepositoryLink,
            title = { Text(stringResource(Res.string.extensions_link_title)) },
            text = { Text(stringResource(Res.string.extensions_install_warning, url)) },
            confirmButton = {
                TextButton(onClick = { viewModel.confirmRepositoryLink(url) }) { Text(stringResource(Res.string.common_add)) }
            },
            dismissButton = { TextButton(onClick = viewModel::dismissRepositoryLink) { Text(stringResource(Res.string.common_cancel)) } },
        )
    }

    (addState as? AddRepositoryUiState.Error)?.let { error ->
        AlertDialog(
            onDismissRequest = viewModel::dismissError,
            title = { Text(stringResource(Res.string.extensions_add_failed)) },
            text = { Text(error.message.asString()) },
            confirmButton = { TextButton(onClick = viewModel::dismissError) { Text(stringResource(Res.string.common_ok)) } },
        )
    }

    repositoryToRemove?.let { repository ->
        AlertDialog(
            onDismissRequest = { repositoryToRemove = null },
            title = { Text(stringResource(Res.string.extensions_remove_repository_title)) },
            text = { Text(stringResource(Res.string.extensions_remove_repository_message, repository.name)) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.removeRepository(repository)
                    val current = page
                    if (current is ExtensionsPage.Repository && current.url == repository.url) page = ExtensionsPage.Repositories
                    repositoryToRemove = null
                }) { Text(stringResource(Res.string.common_remove)) }
            },
            dismissButton = { TextButton(onClick = { repositoryToRemove = null }) { Text(stringResource(Res.string.common_cancel)) } },
        )
    }

    optionsFor?.let { provider ->
        ProviderSettingsDialog(
            providerName = provider.displayName,
            settings = providersViewModel.settingsOf(provider.id),
            valueOf = { key -> providersViewModel.settingValue(provider.id, key) },
            onChange = { key, value -> providersViewModel.setSettingValue(provider.id, key, value) },
            onDismiss = { optionsFor = null },
        )
    }

    detailsOf?.let { item ->
        PluginDetailsSheet(
            item = item,
            installed = installedById[item.entry.id],
            update = updatesById[item.entry.id],
            busy = item.entry.id in busyIds,
            onDismiss = { detailsOf = null },
            onInstallRequested = { pendingInstall = item.repositoryUrl to item.entry },
            onUpdate = viewModel::update,
            onUninstall = { providerId -> requestUninstall(providerId, installedById[providerId]?.displayName ?: item.entry.displayName) },
        )
    }

    pluginToUninstall?.let { (providerId, name) ->
        AlertDialog(
            onDismissRequest = { pluginToUninstall = null },
            title = { Text(stringResource(Res.string.extensions_uninstall_title, name)) },
            text = { Text(stringResource(Res.string.extensions_uninstall_message)) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.uninstall(providerId)
                    pluginToUninstall = null
                }) { Text(stringResource(Res.string.common_uninstall)) }
            },
            dismissButton = { TextButton(onClick = { pluginToUninstall = null }) { Text(stringResource(Res.string.common_cancel)) } },
        )
    }

    pendingInstall?.let { (repositoryUrl, entry) ->
        AlertDialog(
            onDismissRequest = { pendingInstall = null },
            title = { Text(stringResource(Res.string.extensions_install_title, entry.displayName)) },
            text = { Text(stringResource(Res.string.extensions_install_warning, entry.platformDownloadUrl.orEmpty())) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.install(repositoryUrl, entry)
                    pendingInstall = null
                }) { Text(stringResource(Res.string.extensions_install_anyway)) }
            },
            dismissButton = { TextButton(onClick = { pendingInstall = null }) { Text(stringResource(Res.string.common_cancel)) } },
        )
    }

    installError?.let { error ->
        AlertDialog(
            onDismissRequest = viewModel::dismissInstallError,
            title = { Text(stringResource(Res.string.extensions_install_failed)) },
            text = { Text(error.asString()) },
            confirmButton = { TextButton(onClick = viewModel::dismissInstallError) { Text(stringResource(Res.string.common_ok)) } },
        )
    }
}

private const val PageFadeMs = 150

@Composable
private fun RepositoriesPage(
    listState: LazyListState,
    onBack: () -> Unit,
    repositories: List<ExtensionRepositoryEntity>,
    installed: List<InstalledPluginEntity>,
    updates: List<PluginUpdate>,
    catalog: CatalogUiState,
    autoUpdate: Boolean,
    onAutoUpdateChange: (Boolean) -> Unit,
    urlDraft: String,
    onUrlDraftChange: (String) -> Unit,
    isAdding: Boolean,
    onAddInline: () -> Unit,
    onAddOnTv: () -> Unit,
    onOpenInstalled: () -> Unit,
    onOpenRepository: (String) -> Unit,
    onRemoveRepository: (ExtensionRepositoryEntity) -> Unit,
) {
    val isTv = LocalIsTv.current
    val isDesktop = LocalIsDesktop.current
    val summaries = remember(repositories, installed, catalog.entries, updates) {
        repositorySummaries(repositories.map { it.url }, installed, catalog.entries, updates)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        SettingsSubScreenHeader(title = stringResource(Res.string.settings_extensions), onBack = onBack)

        LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
            item { InfoBanner() }
            item {
                SettingsSwitchItem(
                    title = stringResource(Res.string.extensions_auto_update),
                    subtitle = stringResource(Res.string.extensions_auto_update_summary),
                    checked = autoUpdate,
                    onCheckedChange = onAutoUpdateChange,
                )
            }
            item {
                SettingsListItem(
                    title = stringResource(Res.string.extensions_installed_title),
                    subtitle = listOfNotNull(
                        stringResource(Res.string.extensions_count_installed, installed.size),
                        updates.size.takeIf { it > 0 }?.let { stringResource(Res.string.extensions_count_updates, it) },
                    ).joinToString(" · "),
                    onClick = onOpenInstalled,
                    leading = { Icon(Icons.Filled.Extension, contentDescription = null) },
                    trailing = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (updates.isNotEmpty()) Badge(containerColor = MaterialTheme.colorScheme.primary) { Text(updates.size.toString()) }
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                        }
                    },
                )
            }

            item { SettingsSectionHeader(title = stringResource(Res.string.extensions_repositories_title)) }
            if (isDesktop) {
                item(key = "add-repository") {
                    InlineAddRepository(
                        url = urlDraft,
                        onUrlChange = onUrlDraftChange,
                        isLoading = isAdding,
                        onAdd = onAddInline,
                    )
                }
            } else if (isTv) {
                item(key = "add-repository") {
                    SettingsListItem(
                        title = stringResource(Res.string.extensions_add_repository),
                        subtitle = stringResource(Res.string.extensions_add_repository_summary),
                        onClick = onAddOnTv,
                        leading = { Icon(Icons.Filled.Add, contentDescription = null) },
                    )
                }
            }
            if (repositories.isEmpty()) {
                item {
                    Text(
                        stringResource(Res.string.extensions_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
            } else {
                items(repositories, key = { "repo:${it.url}" }) { repo ->
                    val summary = summaries[repo.url]
                    val status = when {
                        repo.url in catalog.failedRepositoryUrls -> stringResource(Res.string.extensions_repo_unreadable)
                        summary == null || (summary.offered == 0 && summary.installed == 0) -> null
                        else -> listOfNotNull(
                            stringResource(Res.string.extensions_count_plugins, summary.offered),
                            summary.installed.takeIf { it > 0 }?.let { stringResource(Res.string.extensions_count_installed, it) },
                            summary.updates.takeIf { it > 0 }?.let { stringResource(Res.string.extensions_count_updates, it) },
                        ).joinToString(" · ")
                    }
                    SettingsListItem(
                        title = repo.name,
                        subtitle = listOfNotNull(status, repo.url).joinToString("\n"),
                        onClick = { onOpenRepository(repo.url) },
                        leading = { Icon(Icons.Filled.Folder, contentDescription = null) },
                        trailing = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = { onRemoveRepository(repo) }) {
                                    Icon(Icons.Filled.Delete, contentDescription = stringResource(Res.string.common_remove))
                                }
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                            }
                        },
                    )
                }
            }
            item { Box(modifier = Modifier.padding(48.dp)) }
        }
    }
}

@Composable
private fun InfoBanner() {
    Box(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
        Row {
            Icon(Icons.Filled.Info, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
            Text(
                stringResource(Res.string.extensions_intro),
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}
