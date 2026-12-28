package com.rix.mugenx.feature.settings.account

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.sync.tv.TvSignIn
import com.rix.mugenx.core.sync.tv.TvSignInState
import com.rix.mugenx.core.sync.tv.qrCode
import com.rix.mugenx.core.ui.modifier.initialTvFocus
import com.rix.mugenx.core.ui.platform.rememberLocalNetworkPermission
import com.rix.mugenx.core.ui.text.asString
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

/**
 * On TV: the QR code to sign in from the phone, over the whole screen. It listens only while it is
 * open. [onManual] goes on to typing with the remote.
 */
@Composable
internal fun TvSignInDialog(onDismiss: () -> Unit, onManual: () -> Unit, signIn: TvSignIn = koinInject()) {
    var state by remember { mutableStateOf<TvSignInState?>(null) }
    var allowed by remember { mutableStateOf<Boolean?>(null) }
    val askPermission = rememberLocalNetworkPermission { allowed = it }
    val currentOnDismiss by rememberUpdatedState(onDismiss)

    LaunchedEffect(Unit) { askPermission() }
    LaunchedEffect(allowed) {
        if (allowed != true) return@LaunchedEffect
        signIn.states().collect { state = it }
        currentOnDismiss()
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            TvSignInContent(state, denied = allowed == false, onAskPermission = askPermission, onManual = onManual, onDismiss = onDismiss)
        }
    }
}

@Composable
internal fun TvSignInContent(
    state: TvSignInState?,
    denied: Boolean,
    onAskPermission: () -> Unit,
    onManual: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxSize().padding(horizontal = 56.dp, vertical = 32.dp),
        horizontalArrangement = Arrangement.spacedBy(48.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.size(QrSize), contentAlignment = Alignment.Center) {
            when {
                denied -> Hint(stringResource(Res.string.tv_sign_in_no_permission))
                state is TvSignInState.Waiting -> QrCode(state.code.uri, stringResource(Res.string.tv_sign_in_title), Modifier.fillMaxSize())
                state == TvSignInState.NoNetwork -> Hint(stringResource(Res.string.tv_sign_in_no_network))
                else -> CircularProgressIndicator()
            }
        }
        Column(modifier = Modifier.widthIn(max = 440.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = stringResource(Res.string.tv_sign_in_title),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
            listOf(Res.string.tv_sign_in_step_1, Res.string.tv_sign_in_step_2, Res.string.tv_sign_in_step_3).forEachIndexed { index, step ->
                Text(
                    text = "${index + 1}.  ${stringResource(step)}",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (state is TvSignInState.Waiting) {
                Text(
                    text = stringResource(Res.string.tv_sign_in_check, state.code.checkDigits),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                state.failure?.let {
                    Text(
                        text = errorText(it.error, it.message).asString(),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
            if (state == TvSignInState.SigningIn) {
                Text(
                    text = stringResource(Res.string.tv_sign_in_working),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 8.dp)) {
                if (denied) {
                    OutlinedButton(onClick = onAskPermission) { Text(stringResource(Res.string.tv_sign_in_allow)) }
                }
                OutlinedButton(onClick = onManual, modifier = Modifier.initialTvFocus()) {
                    Text(stringResource(Res.string.tv_sign_in_manual))
                }
                TextButton(onClick = onDismiss) { Text(stringResource(Res.string.common_cancel)) }
            }
        }
    }
}

private val QrSize = 300.dp

private const val QuietZone = 3

@Composable
private fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
}

@Composable
internal fun QrCode(text: String, label: String, modifier: Modifier = Modifier) {
    val rows = remember(text) { qrCode(text) }
    Canvas(modifier.clip(RoundedCornerShape(16.dp)).background(Color.White).semantics { contentDescription = label }) {
        val modules = rows.size + 2 * QuietZone
        val side = (size.minDimension / modules).toInt().coerceAtLeast(1).toFloat()
        val start = (size.minDimension - side * rows.size) / 2
        rows.forEachIndexed { y, row ->
            row.forEachIndexed { x, dark ->
                if (dark) drawRect(Color.Black, Offset(start + x * side, start + y * side), Size(side, side))
            }
        }
    }
}
