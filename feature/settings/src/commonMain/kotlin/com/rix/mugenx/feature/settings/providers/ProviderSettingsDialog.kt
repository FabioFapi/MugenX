package com.rix.mugenx.feature.settings.providers

import com.rix.mugenx.core.ui.modifier.tvTextInput
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.rix.mugenx.core.providerapi.ProviderSetting
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.ui.modifier.focusHighlightRow

/**
 * Settings a provider declares (ContentProvider.settings, API v4), edited in a dialog: toggles
 * and choices are saved as soon as they change, text fields when the dialog is confirmed.
 */
@Composable
internal fun ProviderSettingsDialog(
    providerName: String,
    settings: List<ProviderSetting>,
    valueOf: (key: String) -> String?,
    onChange: (key: String, value: String?) -> Unit,
    onDismiss: () -> Unit,
) {
    val values = remember {
        mutableStateOf(settings.associate { it.key to (valueOf(it.key) ?: it.defaultValue()) })
    }
    var current by values
    fun update(key: String, value: String, save: Boolean) {
        current = current + (key to value)
        if (save) onChange(key, value)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(providerName) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                settings.forEach { setting ->
                    when (setting) {
                        is ProviderSetting.Toggle -> {
                            val checked = current[setting.key] == "true"
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusHighlightRow()
                                    .toggleable(value = checked, role = Role.Switch) {
                                        update(setting.key, it.toString(), save = true)
                                    }
                                    .padding(vertical = 8.dp),
                            ) {
                                SettingTexts(setting, Modifier.weight(1f))
                                Switch(checked = checked, onCheckedChange = null)
                            }
                        }
                        is ProviderSetting.Choice -> {
                            SettingTexts(setting, Modifier.padding(top = 8.dp))
                            setting.options.forEach { option ->
                                val selected = current[setting.key] == option.id
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .focusHighlightRow()
                                        .selectable(selected = selected, role = Role.RadioButton) {
                                            update(setting.key, option.id, save = true)
                                        }
                                        .padding(vertical = 4.dp),
                                ) {
                                    RadioButton(selected = selected, onClick = null)
                                    Text(option.label, modifier = Modifier.padding(start = 12.dp))
                                }
                            }
                        }
                        is ProviderSetting.Text -> {
                            OutlinedTextField(
                                value = current[setting.key].orEmpty(),
                                onValueChange = { update(setting.key, it, save = false) },
                                label = { Text(setting.title) },
                                supportingText = setting.summary?.let { { Text(it) } },
                                singleLine = true,
                                visualTransformation = if (setting.secret) PasswordVisualTransformation() else VisualTransformation.None,
                                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp).tvTextInput(),
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                settings.filterIsInstance<ProviderSetting.Text>().forEach { setting ->
                    val value = current[setting.key]
                    if (value != valueOf(setting.key)) onChange(setting.key, value)
                }
                onDismiss()
            }) { Text(stringResource(Res.string.common_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.common_cancel)) } },
    )
}

@Composable
private fun SettingTexts(setting: ProviderSetting, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(setting.title, style = MaterialTheme.typography.bodyLarge)
        setting.summary?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun ProviderSetting.defaultValue(): String = when (this) {
    is ProviderSetting.Toggle -> default.toString()
    is ProviderSetting.Choice -> default ?: options.firstOrNull()?.id.orEmpty()
    is ProviderSetting.Text -> default
}
