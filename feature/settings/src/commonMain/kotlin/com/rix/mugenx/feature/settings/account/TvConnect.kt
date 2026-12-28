package com.rix.mugenx.feature.settings.account

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.rix.mugenx.core.common.hostOf
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.resources.UiText
import com.rix.mugenx.core.sync.SupabaseProject
import com.rix.mugenx.core.sync.SyncManager
import com.rix.mugenx.core.sync.tv.TvSignInCode
import com.rix.mugenx.core.sync.tv.TvSignInRequest
import com.rix.mugenx.core.sync.tv.sendTvSignIn
import com.rix.mugenx.core.ui.platform.rememberLocalNetworkPermission
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.rix.mugenx.core.ui.text.asString
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

/** The TV whose QR code was scanned, with the app's scanner or the phone's camera (mugenx://tv links). */
class TvLinkRequests {
    private val _pending = MutableStateFlow<TvSignInCode?>(null)
    val pending: StateFlow<TvSignInCode?> = _pending.asStateFlow()

    fun handle(uri: String?): Boolean {
        if (!TvSignInCode.isCode(uri)) return false
        TvSignInCode.parse(uri)?.let { _pending.value = it }
        return true
    }

    fun consume() {
        _pending.value = null
    }
}

data class TvConnectUiState(
    val project: SupabaseProject? = null,
    val email: String = "",
    val busy: Boolean = false,
    val connected: Boolean = false,
    val error: UiText? = null,
)

class TvConnectViewModel(private val sync: SyncManager) : ViewModel() {
    private val _uiState = MutableStateFlow(TvConnectUiState())
    val uiState: StateFlow<TvConnectUiState> = _uiState.asStateFlow()

    fun open() {
        val account = sync.accounts.value.firstOrNull { it.id == sync.activeAccountId.value && it.project != null }
        _uiState.value = TvConnectUiState(project = account?.project ?: sync.lastProject.value, email = account?.email.orEmpty())
    }

    fun connect(code: TvSignInCode, url: String, anonKey: String, email: String, password: String) {
        val project = SupabaseProject.normalizeUrl(url)
        if (project == null || anonKey.isBlank()) {
            fail(UiText.Res(Res.string.cloud_sync_error_project))
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(busy = true, error = null) }
            try {
                val reply = sendTvSignIn(code, TvSignInRequest(project, anonKey.trim(), email.trim(), password))
                _uiState.update {
                    it.copy(busy = false, connected = reply.ok, error = if (reply.ok) null else errorText(reply.error, reply.message))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                fail(UiText.Res(Res.string.tv_connect_unreachable))
            }
        }
    }

    fun onPermissionDenied() = fail(UiText.Res(Res.string.tv_sign_in_no_permission))

    private fun fail(error: UiText) = _uiState.update { it.copy(busy = false, error = error) }
}

@Composable
fun TvConnectHost() {
    val requests = koinInject<TvLinkRequests>()
    val code by requests.pending.collectAsStateWithLifecycle()
    code?.let { TvConnectDialog(it, onDismiss = requests::consume) }
}

@Composable
private fun TvConnectDialog(code: TvSignInCode, onDismiss: () -> Unit, viewModel: TvConnectViewModel = koinViewModel()) {
    remember(code) { viewModel.open() }
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var url by remember(code) { mutableStateOf(uiState.project?.url.orEmpty()) }
    var key by remember(code) { mutableStateOf(uiState.project?.anonKey.orEmpty()) }
    var email by remember(code) { mutableStateOf(uiState.email) }
    var password by remember(code) { mutableStateOf("") }
    var editProject by remember(code) { mutableStateOf(uiState.project == null) }
    val connect = rememberLocalNetworkPermission { allowed ->
        if (allowed) viewModel.connect(code, url, key, email, password) else viewModel.onPermissionDenied()
    }

    if (uiState.connected) {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(stringResource(Res.string.tv_connect_done)) },
            text = { Text(stringResource(Res.string.tv_connect_done_text)) },
            confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.common_ok)) } },
        )
        return
    }
    val ready = !uiState.busy && url.isNotBlank() && key.isNotBlank() && email.contains('@') && password.isNotEmpty()
    AlertDialog(
        onDismissRequest = { if (!uiState.busy) onDismiss() },
        title = { Text(stringResource(Res.string.tv_connect_title)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(Res.string.tv_connect_check))
                Text(code.checkDigits, style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
                if (editProject) {
                    Field(url, { url = it.trim() }, stringResource(Res.string.cloud_sync_project_url), KeyboardType.Uri)
                    Field(key, { key = it.trim() }, stringResource(Res.string.cloud_sync_anon_key))
                }
                Field(email, { email = it.trim() }, stringResource(Res.string.cloud_sync_email), KeyboardType.Email)
                Field(
                    value = password,
                    onValueChange = { password = it },
                    label = stringResource(Res.string.cloud_sync_password),
                    keyboardType = KeyboardType.Password,
                    onDone = { if (ready) connect() },
                )
                uiState.error?.let { Text(it.asString(), color = MaterialTheme.colorScheme.error) }
                if (!editProject) {
                    Text(hostOf(url) ?: url, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    TextButton(onClick = { editProject = true }, enabled = !uiState.busy) {
                        Text(stringResource(Res.string.cloud_sync_other_project))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = connect, enabled = ready) {
                Text(stringResource(if (uiState.busy) Res.string.tv_connect_working else Res.string.tv_connect_action))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !uiState.busy) { Text(stringResource(Res.string.common_cancel)) }
        },
    )
}

@Composable
private fun Field(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    keyboardType: KeyboardType = KeyboardType.Text,
    onDone: (() -> Unit)? = null,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        visualTransformation = if (keyboardType == KeyboardType.Password) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = if (onDone == null) ImeAction.Next else ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onDone?.invoke() }),
        modifier = Modifier.fillMaxWidth(),
    )
}
