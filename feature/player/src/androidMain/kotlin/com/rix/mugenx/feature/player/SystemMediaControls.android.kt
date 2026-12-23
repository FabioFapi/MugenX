package com.rix.mugenx.feature.player

import androidx.compose.runtime.Composable
import com.rix.mugenx.core.player.AppPlayerViewModel

/** Android has its MediaSession, in the playback service. */
@Composable
actual fun SystemMediaControlsEffect(viewModel: AppPlayerViewModel) = Unit
