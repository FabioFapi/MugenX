package com.rix.mugenx.feature.settings.extensions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.ui.component.AdaptiveSheet
import com.rix.mugenx.core.ui.component.SheetPresentation
import com.rix.mugenx.core.ui.modifier.tvFormKeyboardActions
import com.rix.mugenx.core.ui.modifier.tvTextInput
import org.jetbrains.compose.resources.stringResource

/**
 * The ways to type a repository address: a dialog on phones, an inline field in the Repositories
 * section on desktop and a full page on TV.
 */

@Composable
internal fun AddRepositoryDialog(
    isLoading: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (name: String, url: String) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.extensions_add_repository)) },
        text = {
            Column {
                OutlinedTextField(
                    modifier = Modifier.tvTextInput(),
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(Res.string.extensions_name_optional)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    keyboardActions = tvFormKeyboardActions(),
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text(stringResource(Res.string.extensions_manifest_url)) },
                    singleLine = true,
                    keyboardOptions = UrlKeyboardOptions,
                    keyboardActions = KeyboardActions(onDone = { if (url.isNotBlank() && !isLoading) onConfirm(name, url) }),
                    modifier = Modifier.padding(top = 8.dp).tvTextInput(),
                )
                if (isLoading) {
                    CircularProgressIndicator(modifier = Modifier.padding(top = 8.dp))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(name, url) }, enabled = url.isNotBlank() && !isLoading) {
                Text(stringResource(Res.string.common_add))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.common_cancel)) } },
    )
}

internal val UrlKeyboardOptions = KeyboardOptions(
    capitalization = KeyboardCapitalization.None,
    autoCorrectEnabled = false,
    keyboardType = KeyboardType.Uri,
    imeAction = ImeAction.Done,
)

@Composable
internal fun InlineAddRepository(
    url: String,
    onUrlChange: (String) -> Unit,
    isLoading: Boolean,
    onAdd: () -> Unit,
) {
    val canAdd = url.isNotBlank() && !isLoading
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        OutlinedTextField(
            value = url,
            onValueChange = onUrlChange,
            label = { Text(stringResource(Res.string.extensions_manifest_url)) },
            placeholder = { Text(stringResource(Res.string.extensions_add_repository_hint)) },
            singleLine = true,
            enabled = !isLoading,
            keyboardOptions = UrlKeyboardOptions,
            keyboardActions = KeyboardActions(onDone = { if (canAdd) onAdd() }),
            modifier = Modifier.weight(1f).tvTextInput(),
        )
        if (isLoading) {
            CircularProgressIndicator(modifier = Modifier.size(24.dp))
        } else {
            Button(onClick = onAdd, enabled = canAdd) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                Text(stringResource(Res.string.common_add))
            }
        }
    }
}

@Composable
internal fun AddRepositoryTvScreen(
    isLoading: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (name: String, url: String) -> Unit,
) {
    var url by rememberSaveable { mutableStateOf("https://") }
    var name by rememberSaveable { mutableStateOf("") }
    val canAdd = url.removePrefix("https://").removePrefix("http://").isNotBlank() && !isLoading
    val urlFocus = remember { FocusRequester() }

    AdaptiveSheet(
        title = stringResource(Res.string.extensions_add_repository),
        onDismissRequest = onDismiss,
        presentation = SheetPresentation.Screen,
        initialFocus = urlFocus,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 48.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            OutlinedTextField(
                value = url,
                onValueChange = { url = it },
                label = { Text(stringResource(Res.string.extensions_manifest_url)) },
                singleLine = true,
                enabled = !isLoading,
                keyboardOptions = UrlKeyboardOptions.copy(imeAction = ImeAction.Next),
                keyboardActions = tvFormKeyboardActions(),
                modifier = Modifier.fillMaxWidth().focusRequester(urlFocus).tvTextInput(),
            )
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(stringResource(Res.string.extensions_name_optional)) },
                singleLine = true,
                enabled = !isLoading,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (canAdd) onConfirm(name, url) }),
                modifier = Modifier.fillMaxWidth().tvTextInput(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(onClick = { onConfirm(name, url) }, enabled = canAdd) { Text(stringResource(Res.string.common_add)) }
                OutlinedButton(onClick = onDismiss) { Text(stringResource(Res.string.common_cancel)) }
                if (isLoading) CircularProgressIndicator(modifier = Modifier.size(24.dp))
            }
            Text(
                stringResource(Res.string.extensions_add_repository_tv_note),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
