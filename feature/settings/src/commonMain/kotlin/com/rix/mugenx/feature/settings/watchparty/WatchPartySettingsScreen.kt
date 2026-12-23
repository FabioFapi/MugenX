package com.rix.mugenx.feature.settings.watchparty

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.ui.component.SettingsSectionHeader
import com.rix.mugenx.feature.settings.SettingsSubScreen
import com.rix.mugenx.feature.settings.guide.SetupGuideButton
import com.rix.mugenx.feature.settings.guide.WatchPartySetupGuide
import com.rix.mugenx.feature.watchparty.WatchPartyPanel
import com.rix.mugenx.feature.watchparty.WatchPartyServerSection
import org.jetbrains.compose.resources.stringResource

/**
 * Watch together settings: create or join a room (or the current room), and the rooms server
 * (the default one or a custom Worker, see docs/WATCH_TOGETHER.md). The info button opens the setup guide.
 */
@Composable
fun WatchPartySettingsScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    SettingsSubScreen(
        title = stringResource(Res.string.settings_watchparty),
        onBack = onBack,
        modifier = modifier,
        actions = { SetupGuideButton { onDismiss -> WatchPartySetupGuide(onDismiss) } },
    ) {
        SettingsSectionHeader(stringResource(Res.string.watchparty_section_room))
        WatchPartyPanel()
        SettingsSectionHeader(stringResource(Res.string.watchparty_section_server))
        WatchPartyServerSection()
    }
}
