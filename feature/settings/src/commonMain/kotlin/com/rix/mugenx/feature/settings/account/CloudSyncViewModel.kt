package com.rix.mugenx.feature.settings.account

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.resources.UiText
import com.rix.mugenx.core.sync.AccountResult
import com.rix.mugenx.core.sync.SupabaseException
import com.rix.mugenx.core.sync.SupabaseProject
import com.rix.mugenx.core.sync.SyncAccount
import com.rix.mugenx.core.sync.SyncManager
import com.rix.mugenx.core.sync.SyncStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Cloud sync accounts (Supabase): add a project and sign in or up, switch between saved
 * accounts, sync now, go back to local-only, remove an account.
 */
class CloudSyncViewModel(private val sync: SyncManager) : ViewModel() {
    val accounts: StateFlow<List<SyncAccount>> = sync.accounts
    val activeAccountId: StateFlow<String?> = sync.activeAccountId
    val status: StateFlow<SyncStatus> = sync.status
    val lastProject: StateFlow<SupabaseProject?> = sync.lastProject

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _dialogMessage = MutableStateFlow<UiText?>(null)
    val dialogMessage: StateFlow<UiText?> = _dialogMessage.asStateFlow()

    private val _message = MutableStateFlow<UiText?>(null)
    val message: StateFlow<UiText?> = _message.asStateFlow()

    fun clearDialogMessage() {
        _dialogMessage.value = null
    }

    fun clearMessage() {
        _message.value = null
    }

    fun checkProject(url: String, anonKey: String, onValid: (SupabaseProject) -> Unit) {
        val normalized = SupabaseProject.normalizeUrl(url)
        if (normalized == null || anonKey.isBlank()) {
            _dialogMessage.value = UiText.Res(Res.string.cloud_sync_error_project)
            return
        }
        val project = SupabaseProject(normalized, anonKey.trim())
        launchBusy {
            val failure = sync.checkProject(project)
            if (failure == null) {
                _dialogMessage.value = null
                onValid(project)
            } else {
                _dialogMessage.value = failure.toUiText()
            }
        }
    }

    fun signIn(project: SupabaseProject, email: String, password: String, onDone: () -> Unit) = launchBusy {
        handle(sync.signIn(project, email, password), onDone)
    }

    fun signUp(project: SupabaseProject, email: String, password: String, onDone: () -> Unit) = launchBusy {
        handle(sync.signUp(project, email, password), onDone)
    }

    fun activate(id: String) = launchBusy {
        sync.activate(id)?.let { _message.value = UiText.Res(Res.string.cloud_sync_error_switch) }
    }

    fun useLocalOnly() = launchBusy { sync.useLocalOnly() }

    fun remove(id: String) = launchBusy { sync.remove(id) }

    fun syncNow() = sync.syncNow()

    private fun handle(result: AccountResult, onDone: () -> Unit) {
        when (result) {
            is AccountResult.Success -> {
                _dialogMessage.value = null
                onDone()
            }
            AccountResult.ConfirmationRequired -> _dialogMessage.value = UiText.Res(Res.string.cloud_sync_confirm_email)
            is AccountResult.Failure -> _dialogMessage.value = result.toUiText()
        }
    }

    private fun launchBusy(block: suspend () -> Unit) {
        viewModelScope.launch {
            _busy.value = true
            try {
                block()
            } finally {
                _busy.value = false
            }
        }
    }
}

internal fun AccountResult.Failure.toUiText(): UiText = errorText(kind, message)

internal fun errorText(kind: SupabaseException.Kind?, message: String?): UiText = when (kind) {
    SupabaseException.Kind.INVALID_PROJECT -> UiText.Res(Res.string.cloud_sync_error_project)
    SupabaseException.Kind.INVALID_CREDENTIALS -> UiText.Res(Res.string.cloud_sync_error_credentials)
    SupabaseException.Kind.EMAIL_NOT_CONFIRMED -> UiText.Res(Res.string.cloud_sync_error_not_confirmed)
    SupabaseException.Kind.USER_EXISTS -> UiText.Res(Res.string.cloud_sync_error_exists)
    SupabaseException.Kind.WEAK_PASSWORD -> UiText.Res(Res.string.cloud_sync_error_weak_password)
    SupabaseException.Kind.SESSION_EXPIRED -> UiText.Res(Res.string.cloud_sync_error_session)
    SupabaseException.Kind.MISSING_TABLE -> UiText.Res(Res.string.cloud_sync_error_table)
    SupabaseException.Kind.RATE_LIMITED -> UiText.Res(Res.string.cloud_sync_error_rate)
    SupabaseException.Kind.OTHER, null -> UiText.Res(Res.string.cloud_sync_error_other, message.orEmpty())
}
