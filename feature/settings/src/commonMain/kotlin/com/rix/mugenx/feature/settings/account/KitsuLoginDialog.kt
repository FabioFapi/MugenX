package com.rix.mugenx.feature.settings.account

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.ui.modifier.tvFormKeyboardActions
import com.rix.mugenx.core.ui.modifier.tvTextInput
import com.rix.mugenx.core.ui.text.asString
import org.jetbrains.compose.resources.stringResource

/**
 * Kitsu login: the account's email and password, since Kitsu has no login page for other apps.
 * They are only passed on to the login request; a refused login is explained in the dialog, which
 * the caller closes once the account is linked.
 */
@Composable
internal fun KitsuLoginDialog(viewModel: AccountSettingsViewModel, onDismiss: () -> Unit) {
    val signingIn by viewModel.kitsuSigningIn.collectAsStateWithLifecycle()
    val message by viewModel.kitsuLoginMessage.collectAsStateWithLifecycle()
    KitsuLoginDialog(
        signingIn = signingIn,
        message = message?.asString(),
        onSignIn = viewModel::signInKitsu,
        onDismiss = {
            viewModel.dismissKitsuMessage()
            onDismiss()
        },
    )
}

@Composable
internal fun KitsuLoginDialog(
    signingIn: Boolean,
    message: String?,
    onSignIn: (email: String, password: String) -> Unit,
    onDismiss: () -> Unit,
) {
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    val ready = !signingIn && email.isNotBlank() && password.isNotEmpty()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.settings_kitsu_login_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(Res.string.settings_kitsu_login_hint))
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
                    keyboardActions = tvFormKeyboardActions(onDone = { if (ready) onSignIn(email, password) }),
                    modifier = Modifier.fillMaxWidth().tvTextInput(),
                )
                message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(enabled = ready, onClick = { onSignIn(email, password) }) { Text(stringResource(Res.string.cloud_sync_sign_in)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.common_cancel)) } },
    )
}
