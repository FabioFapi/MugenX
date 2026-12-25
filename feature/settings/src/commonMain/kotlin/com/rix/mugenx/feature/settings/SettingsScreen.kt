package com.rix.mugenx.feature.settings

import com.rix.mugenx.core.data.profile.ProfileRepository
import com.rix.mugenx.core.ui.component.ProfileAvatar
import com.rix.mugenx.core.ui.platform.LocalOpenProfiles
import com.rix.mugenx.feature.settings.shortcuts.ShortcutsSettingsScreen
import com.rix.mugenx.core.ui.device.LocalIsDesktop
import com.rix.mugenx.core.ui.shortcut.SectionShortcuts
import com.rix.mugenx.core.ui.device.LocalIsTv
import androidx.compose.runtime.remember
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.runtime.withFrameNanos
import com.rix.mugenx.feature.settings.watchparty.WatchPartySettingsScreen
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.ui.component.SettingsGroup
import com.rix.mugenx.core.ui.component.SettingsIcon
import com.rix.mugenx.core.ui.component.SettingsListItem
import com.rix.mugenx.core.data.update.UpdateManager
import com.rix.mugenx.core.data.update.UpdateState
import com.rix.mugenx.feature.settings.about.AboutSettingsScreen
import com.rix.mugenx.feature.settings.updates.UpdatesSettingsScreen
import com.rix.mugenx.feature.settings.advanced.AdvancedSettingsScreen
import com.rix.mugenx.feature.settings.backup.BackupSettingsScreen
import com.rix.mugenx.feature.settings.downloads.DownloadsSettingsScreen
import com.rix.mugenx.core.ui.navigation.AppNavDisplay
import com.rix.mugenx.feature.settings.account.AccountSettingsScreen
import com.rix.mugenx.feature.settings.extensions.ExtensionsSettingsScreen
import com.rix.mugenx.feature.settings.extensions.RepositoryLinkRequests
import com.rix.mugenx.feature.settings.general.GeneralSettingsScreen
import com.rix.mugenx.feature.settings.player.PlayerSettingsScreen
import com.rix.mugenx.feature.settings.stats.StatsSettingsScreen
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.feature.settings.ui.UiSettingsScreen
import androidx.savedstate.serialization.SavedStateConfiguration
import kotlinx.serialization.Serializable
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.polymorphic
import kotlinx.serialization.modules.subclass
import org.koin.compose.koinInject

/**
 * Settings with its own navigation: the sections menu and one screen per section. On expanded
 * windows (tablets in landscape, TVs) menu and section sit side by side (list-detail) and the
 * section headers drop their back button. A pending mugenx://repo link opens the
 * Extensions section, which asks to confirm it. [onNavigateToDetails] opens a title from the
 * history (Stats and history section), [onCustomizeHome] the page that arranges Home (Appearance).
 */

@Serializable
data object SettingsMenuKey : NavKey

@Serializable
data class SettingsCategoryKey(val category: SettingsCategory) : NavKey

private val SettingsSavedStateConfiguration = SavedStateConfiguration {
    serializersModule = SerializersModule {
        polymorphic(NavKey::class) {
            subclass(SettingsMenuKey::class, SettingsMenuKey.serializer())
            subclass(SettingsCategoryKey::class, SettingsCategoryKey.serializer())
        }
    }
}

internal val LocalSettingsTwoPane = staticCompositionLocalOf { false }

private val TwoPaneMinWidth = 840.dp
private val MenuPaneWidth = 360.dp

@Composable
fun SettingsScreen(
    onNavigateToDetails: (MediaItem) -> Unit,
    onCustomizeHome: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isTv = LocalIsTv.current
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        if (!isTv && maxWidth >= TwoPaneMinWidth) TwoPaneSettings(onNavigateToDetails, onCustomizeHome) else SinglePaneSettings(onNavigateToDetails, onCustomizeHome)
    }
}

@Composable
private fun SinglePaneSettings(onNavigateToDetails: (MediaItem) -> Unit, onCustomizeHome: () -> Unit) {
    val backStack = rememberNavBackStack(SettingsSavedStateConfiguration, SettingsMenuKey)
    val back: () -> Unit = { if (backStack.size > 1) backStack.removeAt(backStack.lastIndex) }
    var lastOpened by remember { mutableStateOf<SettingsCategory?>(null) }
    val linkRequests = koinInject<RepositoryLinkRequests>()
    val pendingRepositoryLink by linkRequests.pending.collectAsStateWithLifecycle()

    LaunchedEffect(pendingRepositoryLink) {
        val extensions = SettingsCategoryKey(SettingsCategory.EXTENSIONS)
        if (pendingRepositoryLink != null && backStack.lastOrNull() != extensions) backStack.add(extensions)
    }

    AppNavDisplay(
        backStack = backStack,
        onBack = back,
        modifier = Modifier.fillMaxSize(),
        entryProvider = entryProvider {
            entry<SettingsMenuKey> {
                SettingsMenu(
                    selected = null,
                    onCategoryClick = { category ->
                        lastOpened = category
                        backStack.add(SettingsCategoryKey(category))
                    },
                    focusOnTv = lastOpened,
                )
            }
            entry<SettingsCategoryKey> { key -> CategoryScreen(category = key.category, onBack = back, onNavigateToDetails = onNavigateToDetails, onCustomizeHome = onCustomizeHome) }
        },
    )
}

@Composable
private fun TwoPaneSettings(onNavigateToDetails: (MediaItem) -> Unit, onCustomizeHome: () -> Unit) {
    var selected by rememberSaveable { mutableStateOf(SettingsCategory.entries.first()) }
    val linkRequests = koinInject<RepositoryLinkRequests>()
    val pendingRepositoryLink by linkRequests.pending.collectAsStateWithLifecycle()

    LaunchedEffect(pendingRepositoryLink) {
        if (pendingRepositoryLink != null) selected = SettingsCategory.EXTENSIONS
    }

    SectionShortcuts(SettingsCategory.shown(LocalIsDesktop.current), selected) { selected = it }

    Row(modifier = Modifier.fillMaxSize()) {
        Box(modifier = Modifier.width(MenuPaneWidth).fillMaxHeight()) {
            SettingsMenu(selected = selected, onCategoryClick = { selected = it })
        }
        VerticalDivider()
        Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
            CompositionLocalProvider(LocalSettingsTwoPane provides true) {
                CategoryScreen(category = selected, onBack = {}, onNavigateToDetails = onNavigateToDetails, onCustomizeHome = onCustomizeHome)
            }
        }
    }
}

@Composable
private fun CategoryScreen(
    category: SettingsCategory,
    onBack: () -> Unit,
    onNavigateToDetails: (MediaItem) -> Unit,
    onCustomizeHome: () -> Unit,
) {
    when (category) {
        SettingsCategory.GENERAL -> GeneralSettingsScreen(onBack = onBack)
        SettingsCategory.UI -> UiSettingsScreen(onBack = onBack, onCustomizeHome = onCustomizeHome)
        SettingsCategory.PLAYER -> PlayerSettingsScreen(onBack = onBack)
        SettingsCategory.DOWNLOADS -> DownloadsSettingsScreen(onBack = onBack)
        SettingsCategory.ACCOUNT -> AccountSettingsScreen(onBack = onBack)
        SettingsCategory.EXTENSIONS -> ExtensionsSettingsScreen(onBack = onBack)
        SettingsCategory.BACKUP -> BackupSettingsScreen(onBack = onBack)
        SettingsCategory.STATS -> StatsSettingsScreen(onBack = onBack, onNavigateToDetails = onNavigateToDetails)
        SettingsCategory.WATCH_PARTY -> WatchPartySettingsScreen(onBack = onBack)
        SettingsCategory.SHORTCUTS -> ShortcutsSettingsScreen(onBack = onBack)
        SettingsCategory.ADVANCED -> AdvancedSettingsScreen(onBack = onBack)
        SettingsCategory.APP_UPDATES -> UpdatesSettingsScreen(onBack = onBack)
        SettingsCategory.ABOUT -> AboutSettingsScreen(onBack = onBack)
    }
}

@Composable
private fun SettingsMenu(
    selected: SettingsCategory?,
    onCategoryClick: (SettingsCategory) -> Unit,
    focusOnTv: SettingsCategory? = null,
) {
    val isTv = LocalIsTv.current
    val focusTarget = remember { FocusRequester() }
    val initialFocus = remember { focusOnTv }
    LaunchedEffect(isTv) {
        if (isTv && initialFocus != null) {
            withFrameNanos { }
            runCatching { focusTarget.requestFocus() }
        }
    }
    val updateState by koinInject<UpdateManager>().state.collectAsStateWithLifecycle()
    val newVersion = updateState as? UpdateState.Available
    val isDesktop = LocalIsDesktop.current
    val groups = remember(isDesktop) { SettingsCategory.shown(isDesktop).groupBy { it.group }.values.toList() }
    Column(modifier = Modifier.fillMaxSize()) {
        Text(
            text = stringResource(Res.string.settings_title),
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 8.dp),
        )
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(bottom = 16.dp),
        ) {
            item { ActiveProfileItem() }
            items(groups) { categories ->
                SettingsGroup {
                    categories.forEach { category ->
                        SettingsListItem(
                            title = stringResource(category.titleRes),
                            subtitle = newVersion?.takeIf { category == SettingsCategory.APP_UPDATES }
                                ?.let { stringResource(Res.string.settings_app_updates_available, it.info.versionName) }
                                ?: stringResource(category.subtitleRes),
                            leading = { SettingsIcon(category.icon) },
                            onClick = { onCategoryClick(category) },
                            selected = category == selected,
                            modifier = if (isTv && category == initialFocus) Modifier.focusRequester(focusTarget) else Modifier,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ActiveProfileItem() {
    val profiles = koinInject<ProfileRepository>()
    val profile by profiles.activeProfile.collectAsStateWithLifecycle(null)
    val current = profile
    val openProfiles = LocalOpenProfiles.current
    SettingsGroup {
        SettingsListItem(
            title = if (current == null) " " else current.name ?: stringResource(Res.string.profile_default_name, 1),
            subtitle = stringResource(Res.string.profile_switch),
            leading = { ProfileAvatar(current?.avatar ?: 0, size = 40.dp) },
            onClick = openProfiles,
        )
    }
}
