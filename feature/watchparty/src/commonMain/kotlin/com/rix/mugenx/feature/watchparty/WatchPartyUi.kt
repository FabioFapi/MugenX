@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rix.mugenx.feature.watchparty

import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.text.style.TextOverflow
import com.rix.mugenx.core.ui.component.AdaptiveSheet
import com.rix.mugenx.core.ui.component.SheetPresentation
import com.rix.mugenx.core.ui.modifier.tvTextInput
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import com.rix.mugenx.core.watchparty.RoomReaction
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rix.mugenx.core.player.AppPlayerViewModel
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.resources.UiText
import com.rix.mugenx.core.ui.platform.LocalAppViewModelStoreOwner
import com.rix.mugenx.core.ui.text.asString
import com.rix.mugenx.core.watchparty.RoomStatus
import com.rix.mugenx.core.watchparty.WatchPartyController
import com.rix.mugenx.core.watchparty.WatchPartyConfig
import com.rix.mugenx.core.watchparty.WatchPartyPreferences
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

/**
 * Watch party UI. [WatchPartyHost] sits at the app root: it hands the room's episodes to the
 * player on a guest, stops it when the host closes the room and shows the room notices above everything (also over the full-screen
 * player). Rooms are created and joined from the settings ([WatchPartyPanel], with the server
 * choice in [WatchPartyServerSection]) or from the player top bar ([WatchPartyButton]); while in a
 * room [WatchPartyPill] sits above the mini player. The panel itself is [EnterRoomView] (name,
 * join or create) outside a room and [RoomView] (code, status, chat, people) inside one;
 * [WatchPartyPanel], [WatchPartySideContent] and [WatchPartyDialog] only choose how they are laid out.
 */

private const val NOTICE_MS = 3_000L

@Composable
fun WatchPartyHost(modifier: Modifier = Modifier) {
    val controller: WatchPartyController = koinInject()
    val playerViewModel: AppPlayerViewModel = koinViewModel(viewModelStoreOwner = LocalAppViewModelStoreOwner.current)
    val state by controller.state.collectAsStateWithLifecycle()
    var notice by remember { mutableStateOf<UiText?>(null) }

    LaunchedEffect(controller) {
        controller.guestPlayback.collect { playback ->
            playerViewModel.playSources(playback.item, playback.sources)
        }
    }
    LaunchedEffect(controller) {
        controller.stopPlayback.collect { playerViewModel.stop() }
    }
    LaunchedEffect(controller) {
        controller.notices.collect {
            notice = it
            delay(NOTICE_MS)
            notice = null
        }
    }

    Box(modifier = modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
        if (state.inRoom) FloatingReactions(controller)
        val waiting = state.waitingFor
        val lastWaiting = remember { mutableStateOf(emptyList<String>()) }
        if (waiting.isNotEmpty()) lastWaiting.value = waiting
        AnimatedVisibility(
            visible = waiting.isNotEmpty() && notice == null,
            enter = slideInVertically { -it } + fadeIn(),
            exit = slideOutVertically { -it } + fadeOut(),
        ) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.inverseSurface,
                contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                shadowElevation = 6.dp,
                modifier = Modifier.padding(top = 12.dp, start = 16.dp, end = 16.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.inverseOnSurface,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        stringResource(Res.string.watchparty_waiting_for, lastWaiting.value.joinToString(", ")),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
        AnimatedVisibility(
            visible = notice != null,
            enter = slideInVertically { -it } + fadeIn(),
            exit = slideOutVertically { -it } + fadeOut(),
        ) {
            val last = remember { mutableStateOf<UiText?>(null) }
            notice?.let { last.value = it }
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.inverseSurface,
                contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                shadowElevation = 6.dp,
                modifier = Modifier.padding(top = 12.dp, start = 16.dp, end = 16.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Filled.Groups, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        last.value?.asString().orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
fun WatchPartyButton(onClick: (() -> Unit)? = null) {
    val controller: WatchPartyController = koinInject()
    val state by controller.state.collectAsStateWithLifecycle()
    var open by remember { mutableStateOf(false) }
    IconButton(
        onClick = { if (onClick != null) onClick() else open = true },
        shapes = IconButtonDefaults.shapes(),
        colors = IconButtonDefaults.iconButtonColors(
            contentColor = if (state.inRoom) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
        ),
    ) {
        BadgedBox(badge = { if (state.unreadChat > 0) Badge { Text(state.unreadChat.coerceAtMost(99).toString()) } }) {
            Icon(Icons.Filled.Groups, contentDescription = stringResource(Res.string.watchparty_title))
        }
    }
    if (open) WatchPartyDialog(onDismiss = { open = false })
}

@Composable
fun WatchPartyPill(modifier: Modifier = Modifier) {
    val controller: WatchPartyController = koinInject()
    val state by controller.state.collectAsStateWithLifecycle()
    var open by remember { mutableStateOf(false) }
    AnimatedVisibility(visible = state.inRoom, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically(), modifier = modifier) {
        val reconnecting = state.status != RoomStatus.CONNECTED
        Surface(
            onClick = { open = true },
            shape = RoundedCornerShape(20.dp),
            color = if (reconnecting) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer,
            contentColor = if (reconnecting) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.Groups, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    stringResource(Res.string.watchparty_pill, state.code.orEmpty(), state.members.size),
                    style = MaterialTheme.typography.labelLarge,
                )
                if (state.unreadChat > 0) {
                    Spacer(Modifier.width(8.dp))
                    Badge { Text(state.unreadChat.coerceAtMost(99).toString()) }
                }
            }
        }
    }
    if (open) WatchPartyDialog(onDismiss = { open = false })
}

@Composable
fun WatchPartyPanel(modifier: Modifier = Modifier) {
    WatchPartyContent(
        roomModifier = modifier.roomHeight().padding(horizontal = 16.dp, vertical = 8.dp),
        enterModifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
    )
}

@Composable
fun WatchPartyServerSection(modifier: Modifier = Modifier) {
    val controller: WatchPartyController = koinInject()
    val preferences: WatchPartyPreferences = koinInject()
    val state by controller.state.collectAsStateWithLifecycle()
    val saved by preferences.customServerUrl.collectAsStateWithLifecycle("")
    var address by remember(saved) { mutableStateOf(saved) }
    var check by remember { mutableStateOf<Boolean?>(null) }
    var checking by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val locked = state.inRoom
    val normalized = WatchPartyConfig.normalizeServerUrl(address)
    val valid = normalized != null

    Column(modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(
            stringResource(Res.string.watchparty_server_summary),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val buildServer = controller.buildServerUrl
        if (saved.isBlank() && buildServer != null) {
            Text(
                stringResource(Res.string.watchparty_server_build, buildServer),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        Spacer(Modifier.size(12.dp))
        OutlinedTextField(
            value = address,
            onValueChange = {
                address = it.trim()
                check = null
            },
            enabled = !locked,
            label = { Text(stringResource(Res.string.watchparty_server_url)) },
            placeholder = { Text("https://composestream-rooms.<account>.workers.dev") },
            singleLine = true,
            isError = address.isNotEmpty() && !valid,
            supportingText = if (address.isNotEmpty() && !valid) {
                { Text(stringResource(Res.string.watchparty_server_invalid)) }
            } else {
                null
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            modifier = Modifier.fillMaxWidth().tvTextInput(),
        )
        Spacer(Modifier.size(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            FilledTonalButton(
                onClick = {
                    checking = true
                    scope.launch {
                        check = controller.checkServer(address)
                        checking = false
                    }
                },
                enabled = valid && !checking,
            ) { Text(stringResource(Res.string.watchparty_server_check)) }
            Button(
                onClick = { controller.setCustomServer(address) },
                enabled = valid && !locked && normalized != saved,
            ) { Text(stringResource(Res.string.common_save)) }
            if (saved.isNotBlank()) {
                TextButton(
                    onClick = {
                        address = ""
                        check = null
                        controller.setCustomServer("")
                    },
                    enabled = !locked,
                ) { Text(stringResource(Res.string.common_remove)) }
            }
        }
        val result = check
        when {
            checking -> LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
            result != null -> Text(
                stringResource(if (result) Res.string.watchparty_server_ok else Res.string.watchparty_server_fail),
                color = if (result) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
        if (locked) {
            Text(
                stringResource(Res.string.watchparty_server_locked),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

@Composable
fun watchPartyTitle(): String = stringResource(Res.string.watchparty_title)

@Composable
fun WatchPartySideContent(modifier: Modifier = Modifier) {
    WatchPartyContent(
        roomModifier = modifier.fillMaxSize().padding(start = 8.dp, end = 8.dp, bottom = 16.dp),
        enterModifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(start = 8.dp, end = 8.dp, bottom = 24.dp),
    )
}

@Composable
fun WatchPartyDialog(onDismiss: () -> Unit) {
    AdaptiveSheet(
        title = stringResource(Res.string.watchparty_title),
        onDismissRequest = onDismiss,
        presentation = SheetPresentation.Dialog,
        skipPartiallyExpanded = true,
    ) {
        WatchPartyContent(
            roomModifier = Modifier.roomHeight().padding(horizontal = 24.dp),
            enterModifier = Modifier.verticalScroll(rememberScrollState()).padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
        )
    }
}

private fun Modifier.roomHeight(): Modifier = fillMaxWidth().heightIn(max = RoomViewMaxHeight).fillMaxHeight()

@Composable
private fun WatchPartyContent(roomModifier: Modifier, enterModifier: Modifier) {
    val controller: WatchPartyController = koinInject()
    val preferences: WatchPartyPreferences = koinInject()
    val state by controller.state.collectAsStateWithLifecycle()
    if (state.inRoom) {
        val chat by controller.chat.collectAsStateWithLifecycle()
        val actions = remember(controller) {
            RoomActions(
                onLeave = controller::leaveRoom,
                onReact = controller::sendReaction,
                onSendChat = controller::sendChat,
                onWatchWithRoom = controller::watchWithRoom,
                onSetGuestsControl = controller::setGuestsCanControl,
                onChatVisible = controller::setChatOpen,
            )
        }
        RoomView(state = state, chat = chat, actions = actions, modifier = roomModifier)
    } else {
        val server by controller.serverUrl.collectAsStateWithLifecycle()
        val savedNickname by preferences.nickname.collectAsStateWithLifecycle("")
        EnterRoomView(
            state = state,
            server = server,
            savedNickname = savedNickname,
            onCreate = controller::createRoom,
            onJoin = controller::joinRoom,
            onClearError = controller::clearError,
            modifier = enterModifier,
        )
    }
}

@Composable
private fun FloatingReactions(controller: WatchPartyController, modifier: Modifier = Modifier) {
    val active = remember { mutableStateListOf<RoomReaction>() }
    LaunchedEffect(controller) {
        controller.reactions.collect { reaction ->
            active += reaction
            if (active.size > MAX_FLOATING_REACTIONS) active.removeAt(0)
        }
    }
    Box(modifier = modifier.fillMaxSize()) {
        active.forEach { reaction ->
            key(reaction.id) {
                FloatingReaction(reaction, onDone = { active.remove(reaction) })
            }
        }
    }
}

@Composable
private fun BoxScope.FloatingReaction(reaction: RoomReaction, onDone: () -> Unit) {
    val progress = remember { Animatable(0f) }
    val lane = (reaction.id % 4).toInt()
    LaunchedEffect(reaction.id) {
        progress.animateTo(1f, tween(durationMillis = REACTION_FLOAT_MS, easing = LinearOutSlowInEasing))
        onDone()
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .align(Alignment.BottomEnd)
            .padding(end = 24.dp + (lane * 36).dp, bottom = 96.dp)
            .graphicsLayer {
                translationY = -progress.value * REACTION_RISE_DP.dp.toPx()
                alpha = 1f - progress.value * progress.value
            },
    ) {
        Text(reaction.emoji, style = MaterialTheme.typography.displaySmall)
        Text(
            reaction.name,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White,
            modifier = Modifier
                .background(Color.Black.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                .padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

private const val MAX_FLOATING_REACTIONS = 12
private const val REACTION_FLOAT_MS = 2_400
private const val REACTION_RISE_DP = 240
