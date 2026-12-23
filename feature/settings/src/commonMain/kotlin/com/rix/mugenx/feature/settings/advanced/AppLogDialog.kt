package com.rix.mugenx.feature.settings.advanced

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.ui.platform.rememberSaveFileLauncher
import com.rix.mugenx.feature.settings.platform.readAppLog
import com.rix.mugenx.feature.settings.platform.rememberCopyText
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** The recent log of the app, selectable, with copy to the clipboard and export to a text file. */
@Composable
internal fun AppLogDialog(onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    val copyText = rememberCopyText()
    var notice by remember { mutableStateOf<String?>(null) }
    var pendingContent by remember { mutableStateOf<String?>(null) }
    val copied = stringResource(Res.string.settings_log_copied)
    val exported = stringResource(Res.string.settings_log_exported, "%s")
    val exportFailed = stringResource(Res.string.settings_log_export_failed)
    val logError = stringResource(Res.string.settings_log_error, "%s")
    val logText = remember { runCatching { readAppLog() }.getOrElse { logError.replace("%s", it.message.orEmpty()) } }

    val exportLauncher = rememberSaveFileLauncher("text/plain") { target ->
        val content = pendingContent
        pendingContent = null
        if (target != null && content != null) {
            scope.launch {
                val written = runCatching { target.writeBytes(content.encodeToByteArray()) }.isSuccess
                notice = if (written) exported.replace("%s", target.name) else exportFailed
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.settings_log)) },
        text = {
            Column {
                SelectionContainer {
                    Text(
                        text = logText,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.heightIn(max = 400.dp).verticalScroll(rememberScrollState()),
                    )
                }
                notice?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        },
        confirmButton = {
            Row {
                TextButton(onClick = {
                    copyText(logText)
                    notice = copied
                }) { Text(stringResource(Res.string.settings_log_copy)) }
                TextButton(onClick = {
                    pendingContent = logText
                    exportLauncher("mugenx-log.txt")
                }) { Text(stringResource(Res.string.settings_log_export)) }
                TextButton(onClick = onDismiss) { Text(stringResource(Res.string.common_close)) }
            }
        },
    )
}
