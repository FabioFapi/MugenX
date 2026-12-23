package com.rix.mugenx.feature.profiles

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.rix.mugenx.core.data.profile.Profile
import com.rix.mugenx.core.data.profile.ProfileRepository
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.ui.component.ProfileAvatar
import com.rix.mugenx.core.ui.component.ProfileAvatarCount
import com.rix.mugenx.core.ui.component.SettingsConfirmDialog
import com.rix.mugenx.core.ui.modifier.focusHighlight
import com.rix.mugenx.core.ui.modifier.initialTvFocus
import com.rix.mugenx.core.ui.modifier.tvTextInput
import com.rix.mugenx.core.ui.platform.PlatformBackHandler
import org.jetbrains.compose.resources.stringResource

private const val AvatarsPerRow = 6

/**
 * Name and picture of a profile. The name can be left empty, which keeps [defaultName]: with a
 * remote, a profile is made without typing.
 */
@Composable
fun ProfileEditorScreen(
    profile: Profile?,
    defaultName: String,
    isNew: Boolean,
    defaultAvatar: Int = 0,
    onSave: (name: String, avatar: Int) -> Unit,
    onDelete: (() -> Unit)?,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var name by rememberSaveable { mutableStateOf(profile?.name.orEmpty()) }
    var avatar by rememberSaveable { mutableIntStateOf(profile?.avatar ?: defaultAvatar) }
    var confirmDelete by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    PlatformBackHandler { onBack() }

    Box(modifier = modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.Center) {
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 24.dp).widthIn(max = 480.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp), modifier = Modifier.fillMaxWidth()) {
                ProfileAvatar(avatar, size = 88.dp)
                Column {
                    Text(
                        text = stringResource(if (isNew) Res.string.profile_new else Res.string.profile_edit),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    if (!isNew && onDelete == null) {
                        Text(
                            text = stringResource(Res.string.profile_first_hint),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                (0 until ProfileAvatarCount).chunked(AvatarsPerRow).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        row.forEach { index ->
                            AvatarOption(
                                index = index,
                                selected = index == avatar,
                                onClick = { avatar = index },
                                modifier = if (index == avatar) Modifier.initialTvFocus() else Modifier,
                            )
                        }
                    }
                }
            }
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(ProfileRepository.MAX_NAME_LENGTH) },
                label = { Text(stringResource(Res.string.profile_name)) },
                placeholder = { Text(defaultName) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                modifier = Modifier.fillMaxWidth().tvTextInput(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Button(onClick = { onSave(name.ifBlank { defaultName }, avatar) }, modifier = Modifier.weight(1f)) { Text(stringResource(Res.string.profile_save)) }
                TextButton(onClick = onBack) { Text(stringResource(Res.string.common_cancel)) }
                if (onDelete != null) {
                    TextButton(onClick = { confirmDelete = true }) {
                        Text(stringResource(Res.string.profile_delete), color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }

    if (confirmDelete && onDelete != null) {
        SettingsConfirmDialog(
            title = stringResource(Res.string.profile_delete),
            text = stringResource(Res.string.profile_delete_message, profile?.name ?: defaultName),
            confirmLabel = stringResource(Res.string.common_remove),
            onConfirm = onDelete,
            onDismiss = { confirmDelete = false },
        )
    }
}

@Composable
private fun AvatarOption(index: Int, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val label = stringResource(Res.string.profile_picture, index + 1)
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = modifier
            .focusHighlight(shape)
            .clip(shape)
            .then(if (selected) Modifier.border(3.dp, MaterialTheme.colorScheme.onBackground, shape) else Modifier)
            .clickable(onClick = onClick)
            .semantics {
                contentDescription = label
                this.selected = selected
            }
            .padding(5.dp),
    ) {
        ProfileAvatar(index, size = 42.dp)
    }
}
