package com.rix.mugenx.feature.settings.advanced

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rix.mugenx.core.network.DnsProviderOption
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.ui.component.SettingsChoiceItem
import com.rix.mugenx.core.ui.component.SettingsConfirmDialog
import com.rix.mugenx.core.ui.component.SettingsGroup
import com.rix.mugenx.core.ui.component.SettingsListItem
import com.rix.mugenx.core.ui.component.SettingsSwitchItem
import com.rix.mugenx.core.ui.modifier.tvTextInput
import com.rix.mugenx.feature.settings.SettingsResetAction
import com.rix.mugenx.feature.settings.SettingsSubScreen
import com.rix.mugenx.feature.settings.platform.BatteryOptimization
import com.rix.mugenx.feature.settings.platform.rememberBatteryOptimization
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/**
 * Advanced settings: network (DNS over HTTPS, user agent of the requests, verbose network log),
 * the cookies the sites keep (cleared after a confirmation), battery optimization with its current
 * state (Android) and the app log. The header action resets the network settings.
 */

@Composable
private fun DnsProviderOption.label(): String = when (this) {
    DnsProviderOption.SYSTEM -> stringResource(Res.string.settings_dns_system)
    DnsProviderOption.CLOUDFLARE -> "Cloudflare (1.1.1.1)"
    DnsProviderOption.GOOGLE -> "Google (8.8.8.8)"
    DnsProviderOption.ADGUARD -> "AdGuard"
    DnsProviderOption.DNS_WATCH -> "DNS.WATCH"
    DnsProviderOption.QUAD9 -> "Quad9 (9.9.9.9)"
    DnsProviderOption.DNS_SB -> "DNS.SB"
    DnsProviderOption.CANADIAN_SHIELD -> "Canadian Shield"
}

@Composable
fun AdvancedSettingsScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: AdvancedSettingsViewModel = koinViewModel(),
) {
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val cookiesCleared by viewModel.cookiesCleared.collectAsStateWithLifecycle()
    val battery = rememberBatteryOptimization()
    var editUserAgent by remember { mutableStateOf(false) }
    var confirmClearCookies by remember { mutableStateOf(false) }
    var showLog by remember { mutableStateOf(false) }

    SettingsSubScreen(
        title = stringResource(Res.string.settings_advanced),
        onBack = onBack,
        modifier = modifier,
        actions = { SettingsResetAction(onReset = viewModel::resetToDefaults) },
    ) {
        SettingsGroup(title = stringResource(Res.string.settings_network)) {
            SettingsChoiceItem(
                title = stringResource(Res.string.settings_dns),
                options = DnsProviderOption.entries,
                selected = preferences.dnsProvider,
                optionLabel = { it.label() },
                onSelect = viewModel::setDnsProvider,
                description = stringResource(Res.string.settings_dns_description),
            )
            SettingsListItem(
                title = stringResource(Res.string.settings_user_agent),
                subtitle = preferences.userAgent ?: stringResource(Res.string.settings_user_agent_default),
                onClick = { editUserAgent = true },
            )
            SettingsSwitchItem(
                title = stringResource(Res.string.settings_verbose_network_log),
                subtitle = stringResource(Res.string.settings_verbose_network_log_summary),
                checked = preferences.verboseNetworkLog,
                onCheckedChange = viewModel::setVerboseNetworkLog,
            )
        }

        SettingsGroup(title = stringResource(Res.string.settings_data)) {
            SettingsListItem(
                title = stringResource(Res.string.settings_clear_cookies),
                subtitle = stringResource(
                    if (cookiesCleared) Res.string.settings_clear_cookies_done else Res.string.settings_clear_cookies_summary,
                ),
                onClick = { confirmClearCookies = true },
            )
        }

        SettingsGroup(title = stringResource(Res.string.settings_system)) {
            if (battery != null) BatteryRow(battery)
            SettingsListItem(
                title = stringResource(Res.string.settings_show_log),
                subtitle = stringResource(Res.string.settings_show_log_summary),
                onClick = { showLog = true },
            )
        }
    }

    if (editUserAgent) {
        UserAgentDialog(
            current = preferences.userAgent,
            onSave = viewModel::setUserAgent,
            onDismiss = { editUserAgent = false },
        )
    }
    if (confirmClearCookies) {
        SettingsConfirmDialog(
            title = stringResource(Res.string.settings_clear_cookies),
            text = stringResource(Res.string.settings_clear_cookies_message),
            confirmLabel = stringResource(Res.string.common_clear),
            onConfirm = viewModel::clearCookies,
            onDismiss = { confirmClearCookies = false },
        )
    }
    if (showLog) AppLogDialog(onDismiss = { showLog = false })
}

@Composable
private fun BatteryRow(battery: BatteryOptimization) {
    var exempt by remember { mutableStateOf(battery.isIgnoring()) }
    LifecycleResumeEffect(battery) {
        exempt = battery.isIgnoring()
        onPauseOrDispose { }
    }
    SettingsListItem(
        title = stringResource(Res.string.settings_battery),
        subtitle = stringResource(if (exempt) Res.string.settings_battery_exempt else Res.string.settings_battery_summary),
        onClick = if (exempt) null else battery.request,
        trailing = {
            if (exempt) {
                Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            } else {
                Icon(Icons.Filled.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error)
            }
        },
    )
}

@Composable
private fun UserAgentDialog(current: String?, onSave: (String?) -> Unit, onDismiss: () -> Unit) {
    val field = rememberTextFieldState(current.orEmpty())
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.settings_user_agent)) },
        text = {
            Column {
                Text(
                    text = stringResource(Res.string.settings_user_agent_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 12.dp),
                )
                OutlinedTextField(
                    state = field,
                    label = { Text(stringResource(Res.string.settings_user_agent)) },
                    lineLimits = TextFieldLineLimits.MultiLine(maxHeightInLines = 4),
                    modifier = Modifier.fillMaxWidth().tvTextInput(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(field.text.toString())
                onDismiss()
            }) { Text(stringResource(Res.string.common_save)) }
        },
        dismissButton = {
            TextButton(onClick = {
                onSave(null)
                onDismiss()
            }) { Text(stringResource(Res.string.settings_user_agent_default)) }
        },
    )
}
