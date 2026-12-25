package com.rix.mugenx

import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import com.rix.mugenx.core.data.profile.ProfileRepository
import com.rix.mugenx.core.player.AppPlayerViewModel
import com.rix.mugenx.core.ui.platform.LocalOpenProfiles
import com.rix.mugenx.feature.profiles.ProfilesRoute
import com.rix.mugenx.feature.settings.account.CloudSignInDialog
import com.rix.mugenx.feature.settings.account.TvConnectHost
import com.rix.mugenx.core.ui.shortcut.ShortcutHelpHost
import androidx.compose.foundation.layout.fillMaxWidth
import com.rix.mugenx.core.ui.modifier.LocalTvFocusMemory
import com.rix.mugenx.core.ui.modifier.TvFocusMemory
import com.rix.mugenx.core.ui.modifier.initialTvFocus
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import com.rix.mugenx.core.player.PlayerController
import com.rix.mugenx.core.ui.modifier.ProvideTvFocusIndication
import com.rix.mugenx.core.ui.modifier.ProvideTvPageScroll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import org.koin.compose.koinInject
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rix.mugenx.core.network.DarkModeOption
import com.rix.mugenx.core.network.posterSizeFor
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.ui.component.LocalExpressiveAvatars
import com.rix.mugenx.core.ui.component.LocalPosterScale
import com.rix.mugenx.core.ui.device.LocalIsDesktop
import com.rix.mugenx.core.ui.device.LocalIsTv
import com.rix.mugenx.core.ui.platform.dynamicColorSupported
import com.rix.mugenx.core.ui.platform.LocalAppViewModelStoreOwner
import com.rix.mugenx.core.ui.platform.BackPriority
import com.rix.mugenx.core.ui.platform.PlatformBackHandler
import com.rix.mugenx.core.ui.platform.SystemBarsAppearanceEffect
import com.rix.mugenx.core.ui.theme.MugenXTheme
import com.rix.mugenx.core.ui.theme.ThemePreferences
import com.rix.mugenx.feature.player.MiniPlayerHost
import com.rix.mugenx.feature.player.PlayerOverlayHost
import com.rix.mugenx.feature.settings.updates.UpdateConfirmationHost
import com.rix.mugenx.feature.settings.updates.UpdateDialogHost
import com.rix.mugenx.feature.watchparty.WatchPartyHost
import com.rix.mugenx.feature.watchparty.WatchPartyPill
import com.rix.mugenx.navigation.MugenXNavShell
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import com.rix.mugenx.core.data.reviews.RatingsRepository
import com.rix.mugenx.core.ui.component.LocalItemScores
import com.rix.mugenx.core.ui.component.LocalTitleArt
import com.rix.mugenx.core.data.metadata.TitleMetadataRepository

/**
 * Root of the UI shared by Android and desktop: theme from the user preferences, the navigation shell with the mini player, the full-screen
 * player, the watch party (pill above the mini player, notices) and the update prompt, and the "confirm exit" dialog.
 * The "Who's watching?" page takes the place of all that while a profile is being chosen. [onExit] closes the activity or
 * the window.
 */
@Composable
fun MugenXRoot(
    onExit: () -> Unit,
    isTv: Boolean = false,
    windowBar: @Composable () -> Unit = {},
) {
    val appOwner = checkNotNull(LocalViewModelStoreOwner.current) { "No ViewModelStoreOwner at the app root" }
    val tvFocusMemory = remember(isTv) { if (isTv) TvFocusMemory() else null }
    CompositionLocalProvider(
        LocalAppViewModelStoreOwner provides appOwner,
        LocalIsTv provides isTv,
        LocalTvFocusMemory provides tvFocusMemory,
    ) {
        val viewModel: AppRootViewModel = koinViewModel(viewModelStoreOwner = appOwner)
        val preferences by viewModel.preferences.collectAsStateWithLifecycle()
        val dynamicColorAvailable = dynamicColorSupported && !isTv && !LocalIsDesktop.current
        val themePreferences = ThemePreferences(
            useDynamicColor = dynamicColorAvailable && preferences.useDynamicColor,
            useDarkTheme = when (preferences.darkMode) {
                DarkModeOption.SYSTEM -> null
                DarkModeOption.LIGHT -> false
                DarkModeOption.DARK -> true
            },
            usePureBlack = preferences.usePureBlack,
            primarySeedColor = Color(preferences.primarySeedArgb),
        )
        SystemBarsAppearanceEffect(darkTheme = themePreferences.useDarkTheme ?: isSystemInDarkTheme())
        var showExitDialog by remember { mutableStateOf(false) }

        PlatformBackHandler(enabled = preferences.confirmExit, priority = BackPriority.APP) { showExitDialog = true }

        val posterScale = preferences.posterSizeFor(isTv).scale

        var profilesOpen by rememberSaveable { mutableStateOf(isTv) }
        var profileChosen by rememberSaveable { mutableStateOf(!isTv) }
        val profileRepository = koinInject<ProfileRepository>()
        val activeProfile by profileRepository.activeProfile.collectAsStateWithLifecycle(null)
        val playerViewModel: AppPlayerViewModel = koinViewModel(viewModelStoreOwner = appOwner)
        val profileScreens = rememberSaveableStateHolder()

        val screenFocus = remember { FocusRequester() }
        var appHasFocus by remember { mutableStateOf(false) }
        if (isTv) {
            val playerController = koinInject<PlayerController>()
            val playerExpanded by playerController.isExpanded.collectAsStateWithLifecycle()
            LaunchedEffect(playerExpanded) {
                if (!playerExpanded) tvFocusMemory?.restoreLast()
            }
            KeepScreenFocused(
                hasFocus = { appHasFocus },
                enabled = !playerExpanded && !profilesOpen,
                screenFocus = screenFocus,
            )
        }

        val ratings = koinInject<RatingsRepository>()
        val itemScores = remember(ratings) { RepositoryItemScores(ratings) }
        val metadata = koinInject<TitleMetadataRepository>()
        val titleArt = remember(metadata) { RepositoryTitleArt(metadata) }
        CompositionLocalProvider(
            LocalPosterScale provides posterScale,
            LocalExpressiveAvatars provides preferences.expressiveAvatars,
            LocalItemScores provides itemScores,
            LocalTitleArt provides titleArt,
            LocalOpenProfiles provides { profilesOpen = true },
        ) {
        MugenXTheme(preferences = themePreferences) {
        ProvideTvFocusIndication(enabled = isTv) {
        ProvideTvPageScroll {
            Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                val content: @Composable () -> Unit = {
                    Column(modifier = Modifier.fillMaxSize()) {
                    windowBar()
                    Box(modifier = Modifier.fillMaxWidth().weight(1f).onFocusChanged { appHasFocus = it.hasFocus }) {
                        val profileId = activeProfile?.id
                        if (profilesOpen) {
                            ProfilesRoute(
                                atStart = !profileChosen,
                                onLeaveProfile = {
                                    playerViewModel.stopAndSave()
                                    profileId?.let(profileScreens::removeState)
                                },
                                onSelected = {
                                    profileChosen = true
                                    profilesOpen = false
                                },
                                onBack = { if (profileChosen) profilesOpen = false else showExitDialog = true },
                                signIn = { onDismiss -> CloudSignInDialog(onDismiss) },
                            )
                        } else if (profileId != null) {
                            profileScreens.SaveableStateProvider(profileId) {
                                MugenXNavShell(
                                    screenFocus = screenFocus,
                                    onRequestExit = { showExitDialog = true },
                                    bottomContent = {
                                        Column {
                                            WatchPartyPill()
                                            MiniPlayerHost()
                                        }
                                    },
                                )
                            }
                            PlayerOverlayHost()
                            WatchPartyHost()
                            UpdateConfirmationHost()
                            UpdateDialogHost()
                            ShortcutHelpHost()
                        }
                        if (!isTv) TvConnectHost()
                    }
                    }
                }
                content()
            }

            if (showExitDialog) {
                AlertDialog(
                    onDismissRequest = { showExitDialog = false },
                    title = { Text(stringResource(Res.string.exit_dialog_title)) },
                    confirmButton = { TextButton(onClick = onExit) { Text(stringResource(Res.string.exit_dialog_confirm)) } },
                    dismissButton = {
                        TextButton(onClick = { showExitDialog = false }, modifier = Modifier.initialTvFocus()) {
                            Text(stringResource(Res.string.common_cancel))
                        }
                    },
                )
            }
        }
        }
        }
        }
    }
}

@Composable
private fun KeepScreenFocused(hasFocus: () -> Boolean, enabled: Boolean, screenFocus: FocusRequester) {
    LaunchedEffect(enabled, screenFocus) {
        if (!enabled) return@LaunchedEffect
        snapshotFlow { hasFocus() }.collectLatest { focused ->
            if (focused) return@collectLatest
            delay(FocusSettleDelayMs)
            repeat(FocusRetries) {
                if (hasFocus()) return@collectLatest
                runCatching { screenFocus.requestFocus() }
                delay(FocusRetryDelayMs)
            }
        }
    }
}

private const val FocusSettleDelayMs = 400L
private const val FocusRetryDelayMs = 250L
private const val FocusRetries = 20
