package com.rix.mugenx.feature.player

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerIcon
import com.rix.mugenx.core.network.ResizeModeOption
import com.rix.mugenx.core.network.SubtitleStyle
import com.rix.mugenx.core.player.AppPlayer
import com.rix.mugenx.core.player.AppPlayerViewModel

/**
 * Player pieces that depend on the platform: the video surface (Media3 PlayerView on Android, VLC
 * frames drawn by Compose on desktop), screen brightness and volume for the swipe gestures,
 * Picture-in-Picture, immersive full screen and the Cast button (Android only).
 */

@Composable
expect fun PlayerSurface(
    player: AppPlayer,
    modifier: Modifier = Modifier,
    resizeMode: ResizeModeOption = ResizeModeOption.FIT,
    subtitleStyle: SubtitleStyle = SubtitleStyle(),
)

interface PlayerLevels {
    val brightnessSupported: Boolean

    var brightness: Float
}

@Composable
expect fun rememberPlayerLevels(player: AppPlayer): PlayerLevels

@Composable
expect fun rememberIsInPictureInPicture(): Boolean

@Composable
expect fun FullScreenPlayerEffect()

@Composable
expect fun SystemMediaControlsEffect(viewModel: AppPlayerViewModel)

@Composable
expect fun CastButton()

expect val HiddenPointerIcon: PointerIcon
