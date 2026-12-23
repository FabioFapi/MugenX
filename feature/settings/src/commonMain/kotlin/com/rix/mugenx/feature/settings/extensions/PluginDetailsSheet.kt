package com.rix.mugenx.feature.settings.extensions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.rix.mugenx.core.common.formatFileSize
import com.rix.mugenx.core.data.CatalogEntry
import com.rix.mugenx.core.data.ExtensionFormat
import com.rix.mugenx.core.data.PluginUpdate
import com.rix.mugenx.core.database.InstalledPluginEntity
import com.rix.mugenx.core.providerapi.PROVIDER_API_VERSION
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.ui.component.AdaptiveSheet
import com.rix.mugenx.core.ui.component.SheetPresentation
import org.jetbrains.compose.resources.stringResource

/**
 * Details of a plugin from a repository (version, author, size, API version, content types...)
 * with the button that installs, updates or removes it, or the reason it cannot be installed.
 */

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PluginDetailsSheet(
    item: CatalogEntry,
    installed: InstalledPluginEntity?,
    update: PluginUpdate?,
    busy: Boolean,
    onDismiss: () -> Unit,
    onInstallRequested: () -> Unit,
    onUpdate: (PluginUpdate) -> Unit,
    onUninstall: (String) -> Unit,
) {
    val entry = item.entry
    AdaptiveSheet(
        title = entry.displayName,
        subtitle = entry.id,
        onDismissRequest = onDismiss,
        presentation = SheetPresentation.Dialog,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp),
        ) {
            val versionText = listOfNotNull(
                entry.version?.let { "v$it" },
                installed?.let { stringResource(Res.string.extensions_installed_version, it.version?.let { v -> "v$v" } ?: stringResource(Res.string.extensions_version_unknown)) },
            ).joinToString(" · ")
            DetailLine(stringResource(Res.string.extensions_details_version), versionText)
            DetailLine(stringResource(Res.string.extensions_details_author), entry.author)
            DetailLine(stringResource(Res.string.extensions_details_repository), "${item.repositoryName}\n${item.repositoryUrl}")
            DetailLine(stringResource(Res.string.extensions_details_description), entry.description)
            DetailLine(stringResource(Res.string.extensions_details_size), entry.sizeBytes?.let { formatFileSize(it) })
            DetailLine(stringResource(Res.string.extensions_details_api_version), entry.apiVersion?.toString())
            DetailLine(stringResource(Res.string.extensions_details_language), entry.language?.uppercase())
            DetailLine(stringResource(Res.string.extensions_details_types), entry.contentTypes.joinToString().ifEmpty { null })
            DetailLine(stringResource(Res.string.extensions_details_extension_lib), entry.extensionLib)
            if (entry.nsfw) DetailLine(stringResource(Res.string.extensions_details_nsfw), "18+")
            if (entry.format == ExtensionFormat.APK) {
                Text(
                    stringResource(Res.string.extensions_apk_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 12.dp),
                )
            }

            Box(modifier = Modifier.padding(top = 16.dp)) {
                when {
                    busy -> CircularProgressIndicator()
                    entry.format == ExtensionFormat.UNSUPPORTED -> ErrorNote(stringResource(Res.string.extensions_other_format_unsupported))
                    installed != null -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (update != null) {
                            Button(onClick = { onUpdate(update) }) { Text(stringResource(Res.string.extensions_update)) }
                        }
                        OutlinedButton(onClick = { onUninstall(entry.id) }) { Text(stringResource(Res.string.common_uninstall)) }
                    }
                    entry.isAndroidOnly -> ErrorNote(stringResource(Res.string.extensions_desktop_unavailable))
                    entry.isInstallable && !entry.isCompatible && entry.format == ExtensionFormat.APK ->
                        ErrorNote(stringResource(Res.string.plugin_error_lib_unsupported, entry.extensionLib ?: "?"))
                    entry.isInstallable && !entry.isCompatible ->
                        ErrorNote(stringResource(Res.string.extensions_api_mismatch, entry.apiVersion ?: 1, PROVIDER_API_VERSION))
                    entry.isInstallable -> Button(onClick = onInstallRequested) { Text(stringResource(Res.string.common_install)) }
                    else -> ErrorNote(stringResource(Res.string.extensions_no_file))
                }
            }
        }
    }
}

@Composable
private fun DetailLine(label: String, value: String?) {
    if (value.isNullOrBlank()) return
    Column(modifier = Modifier.padding(top = 12.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
internal fun ErrorNote(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
}
