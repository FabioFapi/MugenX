package com.rix.mugenx.feature.settings.updates

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rix.mugenx.core.data.update.UpdateManager
import com.rix.mugenx.core.data.update.UpdateState
import org.koin.compose.koinInject

/**
 * Opens the system's confirmation screen when Android asks for it, once the update the user
 * started has been downloaded. Placed at the root of the UI, not in the settings page: the user may
 * have left it during the download. Draws nothing.
 */
@Composable
fun UpdateConfirmationHost(updateManager: UpdateManager = koinInject()) {
    val state by updateManager.state.collectAsStateWithLifecycle()
    val confirmation = state as? UpdateState.NeedsConfirmation
    LaunchedEffect(confirmation) {
        if (confirmation != null) {
            runCatching { confirmation.confirm() }
            updateManager.confirmationShown(confirmation.info)
        }
    }
}
