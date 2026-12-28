package com.rix.mugenx.feature.settings.account

import androidx.compose.runtime.Composable
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.ui.text.asString
import org.jetbrains.compose.resources.stringResource

/** Simkl login: a code to approve on simkl.com, already filled in when the page is opened from here. */
@Composable
internal fun SimklLoginDialog(
    state: SimklLoginState,
    onOpen: (String) -> Unit,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
) {
    val code = (state as? SimklLoginState.Waiting)?.code
    CodeSignInDialog(
        title = stringResource(Res.string.settings_simkl_login_title),
        hint = code?.let { stringResource(Res.string.settings_simkl_login_hint, it.url.removePrefix("https://")) },
        code = code?.userCode,
        qrText = code?.completeUrl,
        openLabel = stringResource(Res.string.settings_simkl_login_open),
        error = (state as? SimklLoginState.Failed)?.message?.asString(),
        onOpen = { code?.let { onOpen(it.completeUrl) } },
        onRetry = onRetry,
        onDismiss = onDismiss,
    )
}
