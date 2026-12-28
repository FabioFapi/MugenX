package com.rix.mugenx.feature.settings.account

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.rix.mugenx.core.common.isDesktop
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.ui.device.LocalIsTv
import org.jetbrains.compose.resources.stringResource

/**
 * Sign-in with a code to approve on a site, in the browser of this device or, from a TV or a computer,
 * on the phone by scanning the QR code. The dialog waits for the approval and the caller closes it once
 * the account is linked. A TV has no browser, so it only shows the codes. Without a code nor an error
 * the code is still being asked for.
 */
@Composable
internal fun CodeSignInDialog(
    title: String,
    hint: String?,
    code: String?,
    qrText: String?,
    openLabel: String,
    error: String?,
    onOpen: () -> Unit,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
) {
    val isTv = LocalIsTv.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
            ) {
                hint?.let { Text(it) }
                if (qrText != null && (isTv || isDesktop)) QrCode(qrText, title, Modifier.size(QrSide))
                code?.let {
                    SelectionContainer {
                        Text(it, style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
                    }
                }
                if (error != null) {
                    Text(error, color = MaterialTheme.colorScheme.error)
                } else {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            }
        },
        confirmButton = {
            when {
                error != null -> TextButton(onClick = onRetry) { Text(stringResource(Res.string.common_retry)) }
                code != null && !isTv -> TextButton(onClick = onOpen) { Text(openLabel) }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.common_cancel)) } },
    )
}

private val QrSide = 180.dp
