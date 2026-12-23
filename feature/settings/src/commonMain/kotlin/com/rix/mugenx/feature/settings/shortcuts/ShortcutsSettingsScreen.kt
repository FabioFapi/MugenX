package com.rix.mugenx.feature.settings.shortcuts

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.ui.shortcut.ShortcutList
import com.rix.mugenx.feature.settings.SettingsSubScreen
import org.jetbrains.compose.resources.stringResource

/** Desktop: the keyboard shortcuts of the app, the same list F1 shows. */
@Composable
fun ShortcutsSettingsScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    SettingsSubScreen(title = stringResource(Res.string.settings_shortcuts), onBack = onBack, modifier = modifier) {
        ShortcutList()
    }
}
