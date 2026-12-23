package com.rix.mugenx.feature.watchparty

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.ui.modifier.tvTextInput
import com.rix.mugenx.core.ui.platform.rememberShareText
import com.rix.mugenx.core.watchparty.ChatMessage
import com.rix.mugenx.core.watchparty.RoomMember
import com.rix.mugenx.core.watchparty.RoomProtocol
import com.rix.mugenx.core.watchparty.RoomStatus
import com.rix.mugenx.core.watchparty.WatchPartyState
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource

/**
 * The room as it is shown inside a room: a header with the connection, the code (copy and share)
 * and the way out; one card that says what the room is doing (waiting for someone, loading, the
 * host is away, you are watching something else); and two tabs. Chat has the messages, the
 * reactions and the field to write, which stay at the bottom; People has the host's switch for
 * guest control and everyone in the room, with how each guest follows (the host sees it).
 *
 * Stateless: [WatchPartyController] state and actions come in as arguments, so the same view serves
 * the player's side panel, the room dialog and the settings screen. It fills the height it is given.
 */

internal class RoomActions(
    val onLeave: () -> Unit,
    val onReact: (String) -> Unit,
    val onSendChat: (String) -> Unit,
    val onWatchWithRoom: () -> Unit,
    val onSetGuestsControl: (Boolean) -> Unit,
    val onChatVisible: (Boolean) -> Unit,
)

internal val RoomViewMaxHeight = 560.dp

private enum class RoomTab { CHAT, PEOPLE }

@Composable
internal fun RoomView(
    state: WatchPartyState,
    chat: List<ChatMessage>,
    actions: RoomActions,
    modifier: Modifier = Modifier,
) {
    var tab by rememberSaveable { mutableStateOf(RoomTab.CHAT) }
    var confirmLeave by remember { mutableStateOf(false) }
    val chatVisible = tab == RoomTab.CHAT
    DisposableEffect(chatVisible) {
        actions.onChatVisible(chatVisible)
        onDispose { actions.onChatVisible(false) }
    }
    val leave = { if (state.isHost && state.members.size > 1) confirmLeave = true else actions.onLeave() }

    Column(modifier = modifier) {
        RoomHeader(state, onLeave = leave)
        RoomStatusCard(state, onWatchWithRoom = actions.onWatchWithRoom)
        SecondaryTabRow(selectedTabIndex = tab.ordinal, containerColor = androidx.compose.ui.graphics.Color.Transparent) {
            Tab(selected = chatVisible, onClick = { tab = RoomTab.CHAT }) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 12.dp)) {
                    Text(stringResource(Res.string.watchparty_chat), style = MaterialTheme.typography.titleSmall)
                    if (state.unreadChat > 0) {
                        Spacer(Modifier.width(6.dp))
                        Badge { Text(state.unreadChat.coerceAtMost(MAX_UNREAD_SHOWN).toString()) }
                    }
                }
            }
            Tab(selected = !chatVisible, onClick = { tab = RoomTab.PEOPLE }) {
                Text(
                    stringResource(Res.string.watchparty_tab_people, state.members.size),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(vertical = 12.dp),
                )
            }
        }
        when (tab) {
            RoomTab.CHAT -> ChatTab(chat, onReact = actions.onReact, onSend = actions.onSendChat, enabled = state.status == RoomStatus.CONNECTED, modifier = Modifier.weight(1f))
            RoomTab.PEOPLE -> PeopleTab(state, onSetGuestsControl = actions.onSetGuestsControl, modifier = Modifier.weight(1f))
        }
    }

    if (confirmLeave) {
        AlertDialog(
            onDismissRequest = { confirmLeave = false },
            title = { Text(stringResource(Res.string.watchparty_leave_title)) },
            text = { Text(stringResource(Res.string.watchparty_leave_host_message)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmLeave = false
                    actions.onLeave()
                }) { Text(stringResource(Res.string.watchparty_leave), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmLeave = false }) { Text(stringResource(Res.string.common_cancel)) } },
        )
    }
}

@Composable
private fun RoomHeader(state: WatchPartyState, onLeave: () -> Unit) {
    val share = rememberShareText()
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current
    val invite = state.invite.orEmpty()
    val shareText = stringResource(Res.string.watchparty_share_text, invite)
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(COPIED_FEEDBACK_MS)
            copied = false
        }
    }

    Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ConnectionChip(state.status)
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onLeave) {
                    Text(stringResource(Res.string.watchparty_leave), color = MaterialTheme.colorScheme.error)
                }
            }
            Text(
                text = state.code.orEmpty(),
                style = MaterialTheme.typography.displaySmall.copy(fontFamily = FontFamily.Monospace, letterSpacing = 6.sp),
                color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(end = 8.dp),
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp, end = 8.dp),
            ) {
                FilledTonalButton(
                    onClick = {
                        clipboard.setText(AnnotatedString(invite))
                        copied = true
                    },
                    enabled = invite.isNotEmpty(),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(if (copied) Icons.Filled.Check else Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(if (copied) Res.string.watchparty_copied else Res.string.watchparty_copy), maxLines = 1)
                }
                FilledTonalButton(onClick = { share(shareText) }, enabled = invite.isNotEmpty(), modifier = Modifier.weight(1f)) {
                    Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(Res.string.watchparty_share), maxLines = 1)
                }
            }
        }
    }
}

private const val COPIED_FEEDBACK_MS = 2_000L
private const val MAX_UNREAD_SHOWN = 99

private enum class BannerTone { NEUTRAL, WARNING, ERROR }

@Composable
private fun RoomStatusCard(state: WatchPartyState, onWatchWithRoom: () -> Unit) {
    if (state.status != RoomStatus.CONNECTED) return
    val title = state.roomTitle
    when {
        state.waitingFor.isNotEmpty() ->
            StatusBanner(stringResource(Res.string.watchparty_waiting_for, state.waitingFor.joinToString(", ")), progress = true)
        state.loadingEpisode -> StatusBanner(stringResource(Res.string.watchparty_loading), progress = true)
        !state.isHost && !state.hostOnline ->
            StatusBanner(stringResource(Res.string.watchparty_host_offline), tone = BannerTone.ERROR, icon = Icons.Filled.Warning)
        state.outOfSync -> StatusBanner(
            text = stringResource(Res.string.watchparty_out_of_sync),
            detail = title?.let { stringResource(Res.string.watchparty_watching, it) },
            tone = BannerTone.WARNING,
            icon = Icons.Filled.Warning,
            action = { Button(onClick = onWatchWithRoom) { Text(stringResource(Res.string.watchparty_watch_with_room)) } },
        )
        title != null -> StatusBanner(stringResource(Res.string.watchparty_watching, title), icon = Icons.Filled.PlayArrow)
        state.isHost -> StatusBanner(stringResource(Res.string.watchparty_host_start_hint), icon = Icons.Filled.Info)
        else -> StatusBanner(stringResource(Res.string.watchparty_waiting_host), icon = Icons.Filled.Info)
    }
}

@Composable
private fun StatusBanner(
    text: String,
    modifier: Modifier = Modifier,
    detail: String? = null,
    tone: BannerTone = BannerTone.NEUTRAL,
    progress: Boolean = false,
    icon: ImageVector? = null,
    action: (@Composable () -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val (container, content) = when (tone) {
        BannerTone.NEUTRAL -> colors.surfaceContainer to colors.onSurface
        BannerTone.WARNING -> colors.tertiaryContainer to colors.onTertiaryContainer
        BannerTone.ERROR -> colors.errorContainer to colors.onErrorContainer
    }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = container,
        contentColor = content,
        modifier = modifier.fillMaxWidth().padding(top = 8.dp),
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                when {
                    progress -> CircularProgressIndicator(strokeWidth = 2.dp, color = content, modifier = Modifier.size(16.dp))
                    icon != null -> Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
                }
                if (progress || icon != null) Spacer(Modifier.width(10.dp))
                Column {
                    Text(text, style = MaterialTheme.typography.bodyMedium)
                    detail?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = content.copy(alpha = 0.75f)) }
                }
            }
            action?.let { Box(modifier = Modifier.padding(top = 8.dp)) { it() } }
        }
    }
}

@Composable
private fun ChatTab(
    messages: List<ChatMessage>,
    onReact: (String) -> Unit,
    onSend: (String) -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    var draft by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) listState.animateScrollToItem(messages.lastIndex)
    }
    val send = {
        if (draft.isNotBlank()) {
            onSend(draft)
            draft = ""
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (messages.isEmpty()) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.fillMaxSize().padding(24.dp),
                ) {
                    Icon(Icons.Filled.Forum, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(32.dp))
                    Spacer(Modifier.size(8.dp))
                    Text(
                        stringResource(Res.string.watchparty_chat_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(vertical = 8.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    itemsIndexed(messages, key = { _, message -> message.id }) { index, message ->
                        val previous = messages.getOrNull(index - 1)
                        val startsRun = previous == null || previous.mine != message.mine || previous.name != message.name
                        ChatBubble(message, startsRun = startsRun)
                    }
                }
            }
        }
        ReactionBar(onReact, enabled = enabled)
        OutlinedTextField(
            value = draft,
            onValueChange = { draft = it.take(RoomProtocol.MAX_CHAT_LENGTH) },
            placeholder = { Text(stringResource(Res.string.watchparty_chat_hint)) },
            singleLine = true,
            enabled = enabled,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { send() }),
            trailingIcon = {
                IconButton(onClick = send, enabled = draft.isNotBlank() && enabled) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = stringResource(Res.string.watchparty_chat_send))
                }
            },
            shape = CircleShape,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 12.dp).tvTextInput(),
        )
    }
}

@Composable
private fun ReactionBar(onReact: (String) -> Unit, enabled: Boolean) {
    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
        Row(
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
        ) {
            RoomProtocol.REACTIONS.forEach { emoji ->
                IconButton(onClick = { onReact(emoji) }, enabled = enabled, modifier = Modifier.size(40.dp)) {
                    Text(emoji, style = MaterialTheme.typography.titleLarge)
                }
            }
        }
    }
}

@Composable
private fun ChatBubble(message: ChatMessage, startsRun: Boolean) {
    val colors = MaterialTheme.colorScheme
    Column(
        horizontalAlignment = if (message.mine) Alignment.End else Alignment.Start,
        modifier = Modifier.fillMaxWidth().padding(top = if (startsRun) 8.dp else 2.dp),
    ) {
        if (!message.mine && startsRun) {
            Text(
                message.name,
                style = MaterialTheme.typography.labelMedium,
                color = colors.primary,
                modifier = Modifier.padding(start = 8.dp, bottom = 2.dp),
            )
        }
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = if (message.mine) colors.primaryContainer else colors.surfaceContainerHighest,
            contentColor = if (message.mine) colors.onPrimaryContainer else colors.onSurface,
        ) {
            Text(
                message.text,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            )
        }
    }
}

@Composable
private fun PeopleTab(state: WatchPartyState, onSetGuestsControl: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val members = remember(state.members) { state.members.sortedByDescending { it.isHost } }
    LazyColumn(
        contentPadding = PaddingValues(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        item(key = "control") { PlaybackControlCard(state, onSetGuestsControl) }
        items(members, key = { it.clientId }) { member ->
            MemberRow(member, isMe = member.clientId == state.clientId, sync = state.memberSync[member.clientId], hostView = state.isHost)
        }
    }
}

@Composable
private fun PlaybackControlCard(state: WatchPartyState, onSetGuestsControl: (Boolean) -> Unit) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
    ) {
        Row(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                if (state.isHost) {
                    Text(stringResource(Res.string.watchparty_guests_control), style = MaterialTheme.typography.bodyLarge)
                    Text(
                        stringResource(Res.string.watchparty_guests_control_summary),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Text(
                        stringResource(if (state.guestsCanControl) Res.string.watchparty_everyone_controls else Res.string.watchparty_host_only),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            if (state.isHost) {
                Spacer(Modifier.width(12.dp))
                Switch(checked = state.guestsCanControl, onCheckedChange = onSetGuestsControl)
            }
        }
    }
}

@Composable
private fun MemberRow(member: RoomMember, isMe: Boolean, sync: com.rix.mugenx.core.watchparty.MemberSync?, hostView: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MemberAvatar(member.name, isHost = member.isHost)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                if (isMe) stringResource(Res.string.watchparty_you, member.name) else member.name,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            )
            if (member.isHost) {
                Text(stringResource(Res.string.watchparty_host), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            } else if (hostView && sync != null) {
                MemberSyncLabel(sync)
            }
        }
    }
}
