package com.rix.mugenx.feature.settings.account

import androidx.compose.ui.text.input.ImeAction
import com.rix.mugenx.core.ui.modifier.tvFormKeyboardActions
import com.rix.mugenx.core.ui.modifier.tvTextInput
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rix.mugenx.core.common.formatDateTime
import com.rix.mugenx.core.common.hostOf
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.sync.SupabaseProject
import com.rix.mugenx.core.sync.SyncAccount
import com.rix.mugenx.core.sync.SyncPhase
import com.rix.mugenx.core.sync.WebDavServer
import com.rix.mugenx.core.sync.tv.TvSignInCode
import com.rix.mugenx.core.ui.component.SettingsListItem
import com.rix.mugenx.core.ui.component.SettingsGroup
import com.rix.mugenx.core.ui.text.asString
import org.jetbrains.compose.resources.stringResource
import com.rix.mugenx.core.ui.device.LocalIsTv
import com.rix.mugenx.core.ui.platform.rememberLocalNetworkPermission
import com.rix.mugenx.core.ui.platform.rememberQrScanner
import com.rix.mugenx.feature.settings.platform.rememberOpenAuthPage
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

private sealed interface AccountDialog {
    data object Project : AccountDialog
    data class WebDav(val url: String = "", val username: String = "") : AccountDialog
    data class Credentials(val project: SupabaseProject, val email: String = "") : AccountDialog
}

/**
 * Cloud sync section of the Account settings: the saved Supabase, WebDAV and Google Drive accounts (tap to switch or to
 * sign in again), sync status and "Sync now", local-only mode, and the add-account dialog
 * (project URL and anon key first, then email and password to sign in or create the account; for
 * WebDAV address, username and password together; for Google Drive a code to approve).
 */
@Composable
fun CloudSyncSection(viewModel: CloudSyncViewModel = koinViewModel()) {
    val accounts by viewModel.accounts.collectAsStateWithLifecycle()
    val activeId by viewModel.activeAccountId.collectAsStateWithLifecycle()
    val status by viewModel.status.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val googleDriveLogin by viewModel.googleDriveLogin.collectAsStateWithLifecycle()
    val openPage = rememberOpenAuthPage()
    var dialog by remember { mutableStateOf<AccountDialog?>(null) }
    var scanning by remember { mutableStateOf<AccountDialog?>(null) }
    val isTv = LocalIsTv.current
    val openDialog = { step: AccountDialog -> if (isTv) scanning = step else dialog = step }
    var switchTo by remember { mutableStateOf<SyncAccount?>(null) }
    var removing by remember { mutableStateOf<SyncAccount?>(null) }

    SettingsGroup(
        title = stringResource(Res.string.cloud_sync_title),
        footer = stringResource(Res.string.cloud_sync_summary),
    ) {
        accounts.forEach { account ->
            val active = account.id == activeId
            val subtitle = when {
                account.needsSignIn -> stringResource(Res.string.cloud_sync_needs_login)
                active && status.phase == SyncPhase.SYNCING -> stringResource(Res.string.cloud_sync_syncing)
                active && status.phase == SyncPhase.ERROR -> errorText(status.error, status.errorMessage).asString()
                active -> account.lastSyncAtEpochMillis
                    ?.let { stringResource(Res.string.cloud_sync_last, formatDateTime(it)) }
                    ?: stringResource(Res.string.cloud_sync_never)
                else -> stringResource(Res.string.cloud_sync_inactive)
            }
            SettingsListItem(
                title = account.email,
                subtitle = "${hostOf(account.address) ?: account.address} · $subtitle",
                leading = {
                    Icon(
                        when {
                            account.needsSignIn -> Icons.Filled.Warning
                            active -> Icons.Filled.CheckCircle
                            else -> Icons.Filled.Cloud
                        },
                        contentDescription = if (active) stringResource(Res.string.cloud_sync_active) else null,
                        tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
                trailing = {
                    IconButton(onClick = { removing = account }, enabled = !busy) {
                        Icon(Icons.Filled.Delete, contentDescription = stringResource(Res.string.cloud_sync_remove))
                    }
                },
                onClick = {
                    when {
                        busy -> Unit
                        account.needsSignIn -> {
                            viewModel.clearDialogMessage()
                            if (account.googleDrive != null) viewModel.startGoogleDriveLogin()
                            account.webDav?.let { dialog = AccountDialog.WebDav(it.url, it.username) }
                            account.project?.let { openDialog(AccountDialog.Credentials(it, account.email)) }
                        }
                        active -> viewModel.syncNow()
                        activeId != null -> switchTo = account
                        else -> viewModel.activate(account.id)
                    }
                },
            )
        }

        if (activeId != null) {
            SettingsListItem(
                title = stringResource(Res.string.cloud_sync_now),
                leading = {
                    if (status.phase == SyncPhase.SYNCING || busy) {
                        CircularProgressIndicator(modifier = Modifier.padding(2.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Filled.Sync, contentDescription = null)
                    }
                },
                onClick = { if (!busy) viewModel.syncNow() },
            )
            SettingsListItem(
                title = stringResource(Res.string.cloud_sync_local_only),
                subtitle = stringResource(Res.string.cloud_sync_local_only_summary),
                leading = { Icon(Icons.Filled.CloudOff, contentDescription = null) },
                onClick = { if (!busy) viewModel.useLocalOnly() },
            )
        }
        SettingsListItem(
            title = stringResource(Res.string.cloud_sync_connect),
            leading = { Icon(Icons.Filled.AddCircle, contentDescription = null) },
            onClick = {
                viewModel.clearDialogMessage()
                openDialog(viewModel.lastProject.value?.let { AccountDialog.Credentials(it) } ?: AccountDialog.Project)
            },
        )
        SettingsListItem(
            title = stringResource(Res.string.cloud_sync_connect_webdav),
            subtitle = stringResource(Res.string.cloud_sync_connect_webdav_summary),
            leading = { Icon(Icons.Filled.AddCircle, contentDescription = null) },
            onClick = {
                viewModel.clearDialogMessage()
                dialog = AccountDialog.WebDav()
            },
        )
        SettingsListItem(
            title = stringResource(Res.string.cloud_sync_connect_drive),
            subtitle = stringResource(
                if (viewModel.googleDriveEnabled) Res.string.cloud_sync_connect_drive_summary else Res.string.settings_mal_not_configured,
            ),
            leading = { Icon(Icons.Filled.AddCircle, contentDescription = null) },
            onClick = if (viewModel.googleDriveEnabled) viewModel::startGoogleDriveLogin else null,
        )
        if (!isTv) ConnectTvItem()
    }

    dialog?.let { AddAccountDialogs(viewModel, it, onChange = { next -> dialog = next }) }

    googleDriveLogin?.let { login ->
        val code = (login as? GoogleDriveLoginState.Waiting)?.code
        CodeSignInDialog(
            title = stringResource(Res.string.cloud_sync_connect_drive),
            hint = code?.let { stringResource(Res.string.cloud_sync_drive_hint, it.url.removePrefix("https://").removePrefix("www.")) },
            code = code?.userCode,
            qrText = code?.url,
            openLabel = stringResource(Res.string.cloud_sync_drive_open),
            error = (login as? GoogleDriveLoginState.Failed)?.message?.asString(),
            onOpen = { code?.let { openPage(it.url) } },
            onRetry = viewModel::startGoogleDriveLogin,
            onDismiss = viewModel::cancelGoogleDriveLogin,
        )
    }

    scanning?.let { manual ->
        TvSignInDialog(
            onDismiss = { scanning = null },
            onManual = {
                scanning = null
                dialog = manual
            },
        )
    }

    switchTo?.let { account ->
        AlertDialog(
            onDismissRequest = { switchTo = null },
            title = { Text(stringResource(Res.string.cloud_sync_switch_title)) },
            text = { Text(stringResource(Res.string.cloud_sync_switch_confirm, account.email)) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.activate(account.id)
                    switchTo = null
                }) { Text(stringResource(Res.string.cloud_sync_switch_title)) }
            },
            dismissButton = { TextButton(onClick = { switchTo = null }) { Text(stringResource(Res.string.common_cancel)) } },
        )
    }

    removing?.let { account ->
        AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text(stringResource(Res.string.cloud_sync_remove)) },
            text = { Text(stringResource(Res.string.cloud_sync_remove_confirm, account.email)) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.remove(account.id)
                    removing = null
                }) { Text(stringResource(Res.string.common_remove)) }
            },
            dismissButton = { TextButton(onClick = { removing = null }) { Text(stringResource(Res.string.common_cancel)) } },
        )
    }

    message?.let { text ->
        AlertDialog(
            onDismissRequest = viewModel::clearMessage,
            title = { Text(stringResource(Res.string.cloud_sync_title)) },
            text = { Text(text.asString()) },
            confirmButton = { TextButton(onClick = viewModel::clearMessage) { Text(stringResource(Res.string.common_ok)) } },
        )
    }
}

@Composable
private fun AddAccountDialogs(viewModel: CloudSyncViewModel, step: AccountDialog, onChange: (AccountDialog?) -> Unit) {
    when (step) {
        AccountDialog.Project -> ProjectDialog(
            viewModel = viewModel,
            onDismiss = { onChange(null) },
            onValid = { project -> onChange(AccountDialog.Credentials(project)) },
        )
        is AccountDialog.WebDav -> WebDavDialog(viewModel, step, onDismiss = { onChange(null) })
        is AccountDialog.Credentials -> CredentialsDialog(
            viewModel = viewModel,
            state = step,
            onDismiss = { onChange(null) },
            onChangeProject = {
                viewModel.clearDialogMessage()
                onChange(AccountDialog.Project)
            },
        )
    }
}

@Composable
private fun ConnectTvItem() {
    val requests = koinInject<TvLinkRequests>()
    var failed by remember { mutableStateOf(false) }
    val scan = rememberQrScanner { text -> failed = !requests.handle(text) } ?: return
    SettingsListItem(
        title = stringResource(Res.string.tv_connect_title),
        subtitle = stringResource(if (failed) Res.string.tv_connect_scan_failed else Res.string.tv_connect_summary),
        leading = { Icon(Icons.Filled.QrCodeScanner, contentDescription = null) },
        onClick = {
            failed = false
            scan()
        },
    )
}

@Composable
fun CloudSignInDialog(onDismiss: () -> Unit, viewModel: CloudSyncViewModel = koinViewModel()) {
    var step by remember {
        mutableStateOf<AccountDialog>(viewModel.lastProject.value?.let { AccountDialog.Credentials(it) } ?: AccountDialog.Project)
    }
    val isTv = LocalIsTv.current
    var scanning by remember { mutableStateOf(isTv) }
    LaunchedEffect(viewModel) { viewModel.clearDialogMessage() }
    if (scanning) TvSignInDialog(onDismiss = onDismiss, onManual = { scanning = false }) else AddAccountDialogs(viewModel, step, onChange = { next -> if (next == null) onDismiss() else step = next })
}

@Composable
private fun ProjectDialog(viewModel: CloudSyncViewModel, onDismiss: () -> Unit, onValid: (SupabaseProject) -> Unit) {
    val last by viewModel.lastProject.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val dialogMessage by viewModel.dialogMessage.collectAsStateWithLifecycle()
    var url by remember(last) { mutableStateOf(last?.url.orEmpty()) }
    var key by remember(last) { mutableStateOf(last?.anonKey.orEmpty()) }
    val canContinue = !busy && url.isNotBlank() && key.isNotBlank()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.cloud_sync_project_title)) },
        text = {
            Column {
                Text(stringResource(Res.string.cloud_sync_project_hint), style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it.trim() },
                    label = { Text(stringResource(Res.string.cloud_sync_project_url)) },
                    placeholder = { Text("https://<project>.supabase.co") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
                    keyboardActions = tvFormKeyboardActions(),
                    modifier = Modifier.fillMaxWidth().tvTextInput(),
                )
                OutlinedTextField(
                    value = key,
                    onValueChange = { key = it.trim() },
                    label = { Text(stringResource(Res.string.cloud_sync_anon_key)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = tvFormKeyboardActions(onDone = { if (canContinue) viewModel.checkProject(url, key, onValid) }),
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp).tvTextInput(),
                )
                dialogMessage?.let {
                    Text(it.asString(), color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 8.dp))
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = canContinue,
                onClick = { viewModel.checkProject(url, key, onValid) },
            ) { Text(stringResource(Res.string.cloud_sync_continue)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.common_cancel)) } },
    )
}

@Composable
private fun CredentialsDialog(
    viewModel: CloudSyncViewModel,
    state: AccountDialog.Credentials,
    onDismiss: () -> Unit,
    onChangeProject: () -> Unit,
) {
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val dialogMessage by viewModel.dialogMessage.collectAsStateWithLifecycle()
    var email by remember(state) { mutableStateOf(state.email) }
    var password by remember(state) { mutableStateOf("") }
    val ready = !busy && email.contains('@') && password.isNotEmpty()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.cloud_sync_credentials_title, hostOf(state.project.url) ?: state.project.url)) },
        text = {
            Column {
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it.trim() },
                    label = { Text(stringResource(Res.string.cloud_sync_email)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
                    keyboardActions = tvFormKeyboardActions(),
                    modifier = Modifier.fillMaxWidth().tvTextInput(),
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text(stringResource(Res.string.cloud_sync_password)) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                    keyboardActions = tvFormKeyboardActions(onDone = { if (ready) viewModel.signIn(state.project, email, password, onDismiss) }),
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp).tvTextInput(),
                )
                dialogMessage?.let {
                    Text(it.asString(), color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 8.dp))
                }
                TextButton(onClick = onChangeProject, enabled = !busy, modifier = Modifier.padding(top = 4.dp)) {
                    Text(stringResource(Res.string.cloud_sync_other_project))
                }
            }
        },
        confirmButton = {
            TextButton(enabled = ready, onClick = { viewModel.signIn(state.project, email, password, onDismiss) }) {
                Text(stringResource(Res.string.cloud_sync_sign_in))
            }
        },
        dismissButton = {
            TextButton(enabled = ready, onClick = { viewModel.signUp(state.project, email, password, onDismiss) }) {
                Text(stringResource(Res.string.cloud_sync_sign_up))
            }
        },
    )
}

@Composable
private fun WebDavDialog(viewModel: CloudSyncViewModel, state: AccountDialog.WebDav, onDismiss: () -> Unit) {
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val dialogMessage by viewModel.dialogMessage.collectAsStateWithLifecycle()
    var url by remember(state) { mutableStateOf(state.url) }
    var username by remember(state) { mutableStateOf(state.username) }
    var password by remember(state) { mutableStateOf("") }
    val ready = !busy && url.isNotBlank() && username.isNotBlank() && password.isNotEmpty()
    val signIn = { viewModel.signInWebDav(url, username, password, onDismiss) }
    val signInAtHome = rememberLocalNetworkPermission { signIn() }
    val connect = { if (isHomeServer(url)) signInAtHome() else signIn() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.cloud_sync_connect_webdav)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(Res.string.cloud_sync_webdav_hint), style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it.trim() },
                    label = { Text(stringResource(Res.string.cloud_sync_webdav_url)) },
                    placeholder = { Text("https://cloud.example.com") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
                    keyboardActions = tvFormKeyboardActions(),
                    modifier = Modifier.fillMaxWidth().tvTextInput(),
                )
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text(stringResource(Res.string.cloud_sync_username)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    keyboardActions = tvFormKeyboardActions(),
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp).tvTextInput(),
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text(stringResource(Res.string.cloud_sync_password)) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                    keyboardActions = tvFormKeyboardActions(onDone = { if (ready) connect() }),
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp).tvTextInput(),
                )
                dialogMessage?.let {
                    Text(it.asString(), color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 8.dp))
                }
            }
        },
        confirmButton = {
            TextButton(enabled = ready, onClick = connect) { Text(stringResource(Res.string.cloud_sync_sign_in)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.common_cancel)) } },
    )
}

private fun isHomeServer(url: String): Boolean {
    val host = hostOf(WebDavServer.normalizeUrl(url) ?: return false)?.substringBefore(':') ?: return false
    return TvSignInCode.isHomeAddress(host) || '.' !in host || host.endsWith(".local") || host.endsWith(".lan") || host.endsWith(".home")
}
