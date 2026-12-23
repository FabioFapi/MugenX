package com.rix.mugenx.feature.watchparty

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.ui.modifier.tvFormKeyboardActions
import com.rix.mugenx.core.ui.modifier.tvTextInput
import com.rix.mugenx.core.ui.text.asString
import com.rix.mugenx.core.watchparty.RoomProtocol
import com.rix.mugenx.core.watchparty.RoomStatus
import com.rix.mugenx.core.watchparty.WatchPartyState
import org.jetbrains.compose.resources.stringResource

/**
 * What is shown when you are not in a room: the name to use, then a choice between joining a
 * friend's room and creating one. Joining takes the invite (a Paste button reads the clipboard, and
 * the field says at once whether it is a valid invite); creating needs the user's own rooms server
 * and says so when there is none. [server] is the address rooms are created on, null when none;
 * [savedNickname] is the name used last time. Stateless apart from what is being typed.
 */

private enum class EnterMode { JOIN, CREATE }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EnterRoomView(
    state: WatchPartyState,
    server: String?,
    savedNickname: String,
    onCreate: (nickname: String) -> Unit,
    onJoin: (invite: String, nickname: String) -> Unit,
    onClearError: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var nickname by rememberSaveable { mutableStateOf("") }
    var invite by rememberSaveable { mutableStateOf("") }
    var picked by rememberSaveable { mutableStateOf<EnterMode?>(null) }
    val mode = picked ?: if (server == null) EnterMode.JOIN else EnterMode.CREATE
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current
    LaunchedEffect(savedNickname) {
        if (nickname.isEmpty()) nickname = savedNickname
    }
    val busy = state.status == RoomStatus.CREATING
    val parsed = RoomProtocol.parseInvite(invite)

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(
            stringResource(Res.string.watchparty_intro),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(
            value = nickname,
            onValueChange = {
                nickname = it.take(32)
                onClearError()
            },
            label = { Text(stringResource(Res.string.watchparty_nickname)) },
            leadingIcon = { Icon(Icons.Filled.Person, contentDescription = null) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
            keyboardActions = tvFormKeyboardActions(),
            modifier = Modifier.fillMaxWidth().tvTextInput(),
        )

        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            EnterMode.entries.forEachIndexed { index, option ->
                SegmentedButton(
                    selected = mode == option,
                    onClick = {
                        picked = option
                        onClearError()
                    },
                    shape = SegmentedButtonDefaults.itemShape(index, EnterMode.entries.size),
                ) {
                    Text(
                        stringResource(if (option == EnterMode.JOIN) Res.string.watchparty_tab_join else Res.string.watchparty_tab_create),
                        maxLines = 1,
                    )
                }
            }
        }

        when (mode) {
            EnterMode.JOIN -> {
                OutlinedTextField(
                    value = invite,
                    onValueChange = {
                        invite = it
                        onClearError()
                    },
                    label = { Text(stringResource(Res.string.watchparty_code)) },
                    placeholder = { Text("https://…/rooms/K7P2QX") },
                    trailingIcon = {
                        IconButton(onClick = { clipboard.getText()?.text?.let { invite = it.trim() } }) {
                            Icon(Icons.Filled.ContentPaste, contentDescription = stringResource(Res.string.watchparty_paste))
                        }
                    },
                    isError = invite.isNotBlank() && parsed == null,
                    supportingText = when {
                        invite.isBlank() -> null
                        parsed == null -> {
                            { Text(stringResource(Res.string.watchparty_error_invite)) }
                        }
                        else -> {
                            { Text(stringResource(Res.string.watchparty_room, parsed.code)) }
                        }
                    },
                    maxLines = 3,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    modifier = Modifier.fillMaxWidth().tvTextInput(),
                )
                Button(
                    onClick = { onJoin(invite, nickname) },
                    enabled = !busy && parsed != null,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(stringResource(Res.string.watchparty_join)) }
            }

            EnterMode.CREATE -> if (server == null) {
                Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
                    Row(modifier = Modifier.padding(14.dp)) {
                        Icon(Icons.Filled.Info, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(12.dp))
                        Text(stringResource(Res.string.watchparty_no_server), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            } else {
                Text(
                    stringResource(Res.string.watchparty_server_in_use, server),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(onClick = { onCreate(nickname) }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(Res.string.watchparty_create))
                }
                if (busy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
        }

        state.error?.let {
            Text(it.asString(), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
