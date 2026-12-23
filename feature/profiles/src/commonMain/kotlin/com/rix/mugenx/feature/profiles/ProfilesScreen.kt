package com.rix.mugenx.feature.profiles

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rix.mugenx.core.data.profile.Profile
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.ui.component.ProfileAvatar
import com.rix.mugenx.core.ui.component.ProfileAvatarCount
import com.rix.mugenx.core.ui.modifier.focusHighlight
import com.rix.mugenx.core.ui.modifier.initialTvFocus
import com.rix.mugenx.core.ui.platform.PlatformBackHandler
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/** What the editor is open on: a new profile ([id] null) or one that exists. */
private data class Editing(val id: String?)

@Composable
fun ProfilesRoute(
    atStart: Boolean,
    onLeaveProfile: suspend () -> Unit,
    onSelected: () -> Unit,
    onBack: () -> Unit,
    signIn: @Composable (onDismiss: () -> Unit) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ProfilesViewModel = koinViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val uiState = if (atStart) state else state.copy(welcome = false)
    var editing by remember { mutableStateOf<Editing?>(null) }
    var signingIn by remember { mutableStateOf(false) }

    val edited = editing
    if (edited != null) {
        val profile = uiState.profiles.firstOrNull { it.id == edited.id }
        val number = profile?.let { uiState.profiles.indexOf(it) + 1 } ?: (uiState.profiles.size + 1)
        val first = uiState.welcome
        ProfileEditorScreen(
            profile = profile,
            defaultName = stringResource(Res.string.profile_default_name, number),
            isNew = profile == null || first,
            defaultAvatar = (0 until ProfileAvatarCount).firstOrNull { index -> uiState.profiles.none { it.avatar == index } } ?: 0,
            onSave = { name, avatar ->
                viewModel.save(profile, name, avatar) { if (first && profile != null) viewModel.select(profile.id, onLeaveProfile, onSelected) }
                editing = null
            },
            onDelete = profile?.takeIf { !it.isMain }?.let {
                {
                    editing = null
                    viewModel.delete(it, onLeaveProfile)
                }
            },
            onBack = { editing = null },
            modifier = modifier,
        )
    } else {
        ProfilesScreen(
            uiState = uiState,
            onSelect = { viewModel.select(it.id, onLeaveProfile, onSelected) },
            onEdit = { editing = Editing(it.id) },
            onAdd = { editing = Editing(if (uiState.welcome) uiState.activeId else null) },
            onSignIn = { signingIn = true },
            onBack = onBack,
            modifier = modifier,
        )
    }
    if (signingIn) signIn { signingIn = false }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfilesScreen(
    uiState: ProfilesUiState,
    onSelect: (Profile) -> Unit,
    onEdit: (Profile) -> Unit,
    onAdd: () -> Unit,
    onSignIn: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var managing by rememberSaveable { mutableStateOf(false) }
    PlatformBackHandler { if (managing) managing = false else onBack() }

    Box(modifier = modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.Center) {
        if (uiState.loading) return@Box
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 32.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (uiState.welcome) {
                Welcome(onCreate = onAdd, onSignIn = onSignIn)
                return@Column
            }
            Text(
                text = stringResource(if (managing) Res.string.profiles_manage_title else Res.string.profiles_title),
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(32.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.widthIn(max = 640.dp),
            ) {
                uiState.profiles.forEachIndexed { index, profile ->
                    ProfileTile(
                        label = profile.name ?: stringResource(Res.string.profile_default_name, index + 1),
                        onClick = { if (managing) onEdit(profile) else onSelect(profile) },
                        modifier = if (profile.id == uiState.activeId) Modifier.initialTvFocus() else Modifier,
                    ) {
                        ProfileAvatar(profile.avatar, size = TileSize)
                        if (managing) EditBadge(Modifier.align(Alignment.BottomEnd))
                    }
                }
                if (uiState.canAdd) {
                    ProfileTile(label = stringResource(Res.string.profiles_add), onClick = onAdd) {
                        Box(
                            modifier = Modifier.size(TileSize).background(MaterialTheme.colorScheme.surfaceContainerHigh),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(40.dp))
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
            OutlinedButton(onClick = { managing = !managing }) {
                Text(stringResource(if (managing) Res.string.profiles_done else Res.string.profiles_manage))
            }
            if (uiState.syncing) {
                Row(
                    modifier = Modifier.padding(top = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Text(stringResource(Res.string.profiles_syncing), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun Welcome(onCreate: () -> Unit, onSignIn: () -> Unit) {
    Text(
        text = stringResource(Res.string.profiles_welcome_title),
        style = MaterialTheme.typography.displaySmall,
        color = MaterialTheme.colorScheme.onBackground,
        textAlign = TextAlign.Center,
    )
    Text(
        text = stringResource(Res.string.profiles_welcome_text),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.widthIn(max = 560.dp).padding(top = 12.dp, bottom = 28.dp),
    )
    Button(onClick = onCreate, modifier = Modifier.widthIn(min = 260.dp).initialTvFocus()) {
        Text(stringResource(Res.string.profiles_create))
    }
    Spacer(Modifier.height(8.dp))
    TextButton(onClick = onSignIn, modifier = Modifier.widthIn(min = 260.dp)) { Text(stringResource(Res.string.profiles_sign_in)) }
}

private val TileSize = 112.dp

@Composable
private fun ProfileTile(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    picture: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit,
) {
    val shape = RoundedCornerShape(TileSize * 0.24f)
    Column(modifier = Modifier.width(TileSize + 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = modifier.focusHighlight(shape).clip(shape).clickable(onClickLabel = label, onClick = onClick),
            content = picture,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 10.dp),
        )
    }
}

@Composable
private fun EditBadge(modifier: Modifier = Modifier, size: Dp = 32.dp) {
    Box(
        modifier = modifier.padding(6.dp).size(size).clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.surface),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Filled.Edit,
            contentDescription = stringResource(Res.string.profile_edit),
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(size * 0.56f),
        )
    }
}
