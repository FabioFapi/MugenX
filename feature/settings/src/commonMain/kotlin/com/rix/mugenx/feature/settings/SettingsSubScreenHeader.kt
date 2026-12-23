package com.rix.mugenx.feature.settings

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.unit.dp
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.ui.component.SettingsConfirmDialog
import com.rix.mugenx.core.ui.device.LocalIsTv

/**
 * Header with back button used by the settings sub screens. Title only next to the menu on wide
 * windows, and on TV, where the remote has its own Back key and an on-screen back arrow would be
 * the first thing the focus lands on (OK would then leave the section by mistake).
 *
 * [actions] are drawn at the end of the row, like the actions of a top app bar (e.g. the info
 * button that opens a setup guide). [subtitle] is a smaller line under the title. A page nested
 * inside a section (a repository inside Extensions) sets [showBackInTwoPane]: next to the menu it
 * still needs a way back to the section's own first page, which the menu cannot give (TV keeps
 * using the remote's Back key).
 */

@Composable
fun SettingsSubScreenHeader(
    title: String,
    onBack: () -> Unit,
    subtitle: String? = null,
    showBackInTwoPane: Boolean = false,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (LocalIsTv.current || (LocalSettingsTwoPane.current && !showBackInTwoPane)) {
            HeaderTitle(title, subtitle, Modifier.weight(1f).padding(start = 12.dp, top = 12.dp, bottom = 12.dp))
        } else {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(Res.string.common_back))
            }
            HeaderTitle(title, subtitle, Modifier.weight(1f))
        }
        actions()
    }
}

@Composable
fun SettingsSubScreen(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    showBackInTwoPane: Boolean = false,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    val scrollState = rememberScrollState()
    val dividerAlpha by animateFloatAsState(if (scrollState.canScrollBackward) 1f else 0f, label = "header-divider")
    Column(modifier = modifier.fillMaxSize()) {
        SettingsSubScreenHeader(
            title = title,
            onBack = onBack,
            subtitle = subtitle,
            showBackInTwoPane = showBackInTwoPane,
            actions = actions,
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = dividerAlpha))
        Column(
            modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(scrollState).padding(bottom = 16.dp),
            content = content,
        )
    }
}

@Composable
fun SettingsResetAction(onReset: () -> Unit) {
    var confirm by remember { mutableStateOf(false) }
    val label = stringResource(Res.string.settings_reset_defaults)
    IconButton(onClick = { confirm = true }) {
        Icon(Icons.Filled.RestartAlt, contentDescription = label)
    }
    if (confirm) {
        SettingsConfirmDialog(
            title = label,
            text = stringResource(Res.string.settings_reset_defaults_message),
            confirmLabel = stringResource(Res.string.settings_reset),
            onConfirm = onReset,
            onDismiss = { confirm = false },
        )
    }
}

@Composable
private fun HeaderTitle(title: String, subtitle: String?, modifier: Modifier) {
    Column(modifier = modifier) {
        Text(text = title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        subtitle?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
