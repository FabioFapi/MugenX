package com.rix.mugenx.feature.settings.account

import com.rix.mugenx.core.ui.modifier.tvTextInput
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.OutlinedTextField
import com.rix.mugenx.core.common.isDesktop
import com.rix.mugenx.feature.settings.platform.rememberOpenAuthPage

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import org.jetbrains.compose.resources.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.ui.component.SettingsListItem
import com.rix.mugenx.core.ui.component.SettingsSwitchItem
import com.rix.mugenx.core.ui.component.SettingsConfirmDialog
import com.rix.mugenx.core.ui.component.SettingsGroup
import com.rix.mugenx.core.ui.text.asString
import com.rix.mugenx.feature.settings.SettingsSubScreen
import com.rix.mugenx.feature.settings.guide.CloudSyncSetupGuide
import com.rix.mugenx.feature.settings.guide.SetupGuideButton
import org.koin.compose.viewmodel.koinViewModel

private enum class PendingLogin { ANILIST, MYANIMELIST, KITSU, SIMKL }

/**
 * Account settings: AniList, MyAnimeList, Kitsu and Simkl linking (disconnecting asks first) and their automatic progress updates, and the
 * cloud sync accounts on the user's own Supabase project (CloudSyncSection), whose setup guide
 * opens from the info button of the header.
 */

@Composable
fun AccountSettingsScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: AccountSettingsViewModel = koinViewModel(),
) {
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val aniListUser by viewModel.aniListUser.collectAsStateWithLifecycle()
    val aniListMessage by viewModel.aniListLoginMessage.collectAsStateWithLifecycle()
    val malUser by viewModel.myAnimeListUser.collectAsStateWithLifecycle()
    val malMessage by viewModel.myAnimeListLoginMessage.collectAsStateWithLifecycle()
    val kitsuUser by viewModel.kitsuUser.collectAsStateWithLifecycle()
    val simklUser by viewModel.simklUser.collectAsStateWithLifecycle()
    val simklLogin by viewModel.simklLogin.collectAsStateWithLifecycle()
    var kitsuLogin by remember { mutableStateOf(false) }
    val openAuthPage = rememberOpenAuthPage()
    var pendingLogin by remember { mutableStateOf<PendingLogin?>(null) }
    var confirmLogout by remember { mutableStateOf<PendingLogin?>(null) }
    val cancelLabel = stringResource(Res.string.common_cancel)

    SettingsSubScreen(
        title = stringResource(Res.string.settings_account),
        onBack = onBack,
        modifier = modifier,
        actions = { SetupGuideButton { onDismiss -> CloudSyncSetupGuide(onDismiss) } },
    ) {
        SettingsGroup(title = stringResource(Res.string.settings_trackers)) {
            val aniList = aniListUser
            if (aniList != null) {
                SettingsListItem(
                    title = "AniList",
                    subtitle = stringResource(Res.string.settings_anilist_connected_as, aniList.name),
                    trailing = { TextButton(onClick = { confirmLogout = PendingLogin.ANILIST }) { Text(stringResource(Res.string.settings_disconnect_anilist)) } },
                )
                SettingsSwitchItem(
                    title = stringResource(Res.string.settings_anilist_progress),
                    subtitle = stringResource(Res.string.settings_anilist_progress_summary),
                    checked = preferences.aniListAutoProgress,
                    onCheckedChange = viewModel::setAniListAutoProgress,
                )
            } else {
                SettingsListItem(
                    title = "AniList",
                    subtitle = stringResource(Res.string.settings_anilist_not_connected),
                    onClick = {
                        openAuthPage(viewModel.aniListAuthorizeUrl)
                        if (isDesktop) pendingLogin = PendingLogin.ANILIST
                    },
                )
            }

            val mal = malUser
            when {
                !viewModel.myAnimeListEnabled -> SettingsListItem(
                    title = "MyAnimeList",
                    subtitle = stringResource(Res.string.settings_mal_not_configured),
                )
                mal != null -> {
                    SettingsListItem(
                        title = "MyAnimeList",
                        subtitle = stringResource(Res.string.settings_anilist_connected_as, mal.name),
                        trailing = { TextButton(onClick = { confirmLogout = PendingLogin.MYANIMELIST }) { Text(stringResource(Res.string.settings_disconnect_anilist)) } },
                    )
                    SettingsSwitchItem(
                        title = stringResource(Res.string.settings_mal_progress),
                        subtitle = stringResource(Res.string.settings_mal_progress_summary),
                        checked = preferences.myAnimeListAutoProgress,
                        onCheckedChange = viewModel::setMyAnimeListAutoProgress,
                    )
                }
                else -> SettingsListItem(
                    title = "MyAnimeList",
                    subtitle = stringResource(Res.string.settings_anilist_not_connected),
                    onClick = {
                        viewModel.startMyAnimeListLogin(openAuthPage)
                        if (isDesktop) pendingLogin = PendingLogin.MYANIMELIST
                    },
                )
            }

            val kitsu = kitsuUser
            if (kitsu != null) {
                SettingsListItem(
                    title = "Kitsu",
                    subtitle = stringResource(Res.string.settings_anilist_connected_as, kitsu.name),
                    trailing = { TextButton(onClick = { confirmLogout = PendingLogin.KITSU }) { Text(stringResource(Res.string.settings_disconnect_anilist)) } },
                )
                SettingsSwitchItem(
                    title = stringResource(Res.string.settings_kitsu_progress),
                    subtitle = stringResource(Res.string.settings_kitsu_progress_summary),
                    checked = preferences.kitsuAutoProgress,
                    onCheckedChange = viewModel::setKitsuAutoProgress,
                )
            } else {
                SettingsListItem(
                    title = "Kitsu",
                    subtitle = stringResource(Res.string.settings_anilist_not_connected),
                    onClick = { kitsuLogin = true },
                )
            }

            val simkl = simklUser
            when {
                !viewModel.simklEnabled -> SettingsListItem(
                    title = "Simkl",
                    subtitle = stringResource(Res.string.settings_mal_not_configured),
                )
                simkl != null -> {
                    SettingsListItem(
                        title = "Simkl",
                        subtitle = stringResource(Res.string.settings_anilist_connected_as, simkl.name),
                        trailing = { TextButton(onClick = { confirmLogout = PendingLogin.SIMKL }) { Text(stringResource(Res.string.settings_disconnect_anilist)) } },
                    )
                    SettingsSwitchItem(
                        title = stringResource(Res.string.settings_simkl_progress),
                        subtitle = stringResource(Res.string.settings_simkl_progress_summary),
                        checked = preferences.simklAutoProgress,
                        onCheckedChange = viewModel::setSimklAutoProgress,
                    )
                }
                else -> SettingsListItem(
                    title = "Simkl",
                    subtitle = stringResource(Res.string.settings_anilist_not_connected),
                    onClick = viewModel::startSimklLogin,
                )
            }
        }

        CloudSyncSection()
    }

    confirmLogout?.let { account ->
        val name = when (account) {
            PendingLogin.ANILIST -> "AniList"
            PendingLogin.MYANIMELIST -> "MyAnimeList"
            PendingLogin.KITSU -> "Kitsu"
            PendingLogin.SIMKL -> "Simkl"
        }
        SettingsConfirmDialog(
            title = stringResource(Res.string.settings_disconnect_title, name),
            text = stringResource(Res.string.settings_disconnect_message, name),
            confirmLabel = stringResource(Res.string.settings_disconnect_anilist),
            onConfirm = when (account) {
                PendingLogin.ANILIST -> viewModel::logoutAniList
                PendingLogin.MYANIMELIST -> viewModel::logoutMyAnimeList
                PendingLogin.KITSU -> viewModel::logoutKitsu
                PendingLogin.SIMKL -> viewModel::logoutSimkl
            },
            onDismiss = { confirmLogout = null },
        )
    }

    if (kitsuLogin) {
        KitsuLoginDialog(viewModel = viewModel, onDismiss = { kitsuLogin = false })
    }
    simklLogin?.let { login ->
        SimklLoginDialog(
            state = login,
            onOpen = openAuthPage,
            onRetry = viewModel::startSimklLogin,
            onDismiss = viewModel::cancelSimklLogin,
        )
    }
    LaunchedEffect(kitsuUser) { if (kitsuUser != null) kitsuLogin = false }

    aniListMessage?.let { message ->
        AlertDialog(
            onDismissRequest = viewModel::dismissAniListMessage,
            title = { Text("AniList") },
            text = { Text(message.asString()) },
            confirmButton = { TextButton(onClick = viewModel::dismissAniListMessage) { Text(stringResource(Res.string.common_ok)) } },
        )
    }

    malMessage?.let { message ->
        AlertDialog(
            onDismissRequest = viewModel::dismissMyAnimeListMessage,
            title = { Text("MyAnimeList") },
            text = { Text(message.asString()) },
            confirmButton = { TextButton(onClick = viewModel::dismissMyAnimeListMessage) { Text(stringResource(Res.string.common_ok)) } },
        )
    }

    LaunchedEffect(aniListUser, aniListMessage) {
        if (pendingLogin == PendingLogin.ANILIST && (aniListUser != null || aniListMessage != null)) pendingLogin = null
    }
    LaunchedEffect(malUser, malMessage) {
        if (pendingLogin == PendingLogin.MYANIMELIST && (malUser != null || malMessage != null)) pendingLogin = null
    }
    pendingLogin?.let { login ->
        var address by remember(login) { mutableStateOf("") }
        var manual by remember(login) { mutableStateOf(false) }
        val isMal = login == PendingLogin.MYANIMELIST
        AlertDialog(
            onDismissRequest = { pendingLogin = null },
            title = { Text(stringResource(if (isMal) Res.string.settings_mal_paste_title else Res.string.settings_anilist_paste_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(if (isMal) Res.string.settings_mal_waiting_hint else Res.string.settings_anilist_waiting_hint))
                    if (manual) {
                        Text(
                            stringResource(if (isMal) Res.string.settings_mal_paste_hint else Res.string.settings_anilist_paste_hint),
                            style = MaterialTheme.typography.bodySmall,
                        )
                        OutlinedTextField(
                            modifier = Modifier.tvTextInput(),
                            value = address,
                            onValueChange = { address = it },
                            label = { Text(stringResource(Res.string.settings_anilist_paste_label)) },
                            singleLine = true,
                        )
                    } else {
                        TextButton(onClick = { manual = true }) { Text(stringResource(Res.string.settings_anilist_paste_manually)) }
                    }
                }
            },
            confirmButton = {
                if (manual) TextButton(
                    enabled = address.isNotBlank(),
                    onClick = {
                        if (isMal) viewModel.completeMyAnimeListLogin(address) else viewModel.completeAniListLogin(address)
                        pendingLogin = null
                    },
                ) { Text(stringResource(Res.string.settings_anilist_paste_confirm)) }
            },
            dismissButton = { TextButton(onClick = { pendingLogin = null }) { Text(cancelLabel) } },
        )
    }
}
