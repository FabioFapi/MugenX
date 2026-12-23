package com.rix.mugenx.feature.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.rix.mugenx.core.network.ResizeModeOption
import com.rix.mugenx.core.network.SubtitleStyle
import com.rix.mugenx.core.player.AppPlayer
import com.rix.mugenx.core.resources.Res
import com.rix.mugenx.core.resources.common_pause
import com.rix.mugenx.core.resources.common_play
import com.rix.mugenx.core.resources.player_close
import com.rix.mugenx.core.resources.player_open_app
import org.jetbrains.compose.resources.stringResource

/** Content of the desktop picture-in-picture window: the video, with its three controls over it. */
@Composable
fun PictureInPicturePlayer(
    player: AppPlayer,
    controlsVisible: Boolean,
    onOpenApp: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val playPause = rememberPlayPauseButtonState(player)
    Box(modifier = modifier.fillMaxSize().background(Color.Black)) {
        PlayerSurface(
            player = player,
            modifier = Modifier.fillMaxSize(),
            resizeMode = ResizeModeOption.FIT,
            subtitleStyle = SubtitleStyle(),
        )
        AnimatedVisibility(
            visible = controlsVisible,
            enter = fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()),
            exit = fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            Row(modifier = Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalIconButton(onClick = onOpenApp, shapes = IconButtonDefaults.shapes()) {
                    Icon(Icons.Filled.OpenInFull, contentDescription = stringResource(Res.string.player_open_app))
                }
                FilledTonalIconButton(
                    onClick = { playPause.onClick() },
                    enabled = playPause.isEnabled,
                    shapes = IconButtonDefaults.shapes(),
                ) {
                    Icon(
                        if (playPause.showPlay) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                        contentDescription = stringResource(if (playPause.showPlay) Res.string.common_play else Res.string.common_pause),
                    )
                }
                FilledTonalIconButton(onClick = onClose, shapes = IconButtonDefaults.shapes()) {
                    Icon(Icons.Filled.Close, contentDescription = stringResource(Res.string.player_close))
                }
            }
        }
    }
}
