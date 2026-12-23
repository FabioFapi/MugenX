@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rix.mugenx.feature.player.components

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.unit.dp
import com.rix.mugenx.core.data.aniskip.SkipType
import com.rix.mugenx.core.resources.*

/**
 * Material 3 Expressive buttons shown over the video: skip intro/ending/recap while inside an
 * AniSkip interval, the quick skip that jumps forward by a fixed amount (for titles without
 * AniSkip data), the "Next episode" prompt near the end of an episode with its countdown when
 * autoplay is on, worded as "Next season" when the next episode starts a new season (and a loading indicator while the next episode is being resolved), and the badge shown while holding for 2x speed. Buttons use the small size and
 * morph their shape while pressed.
 */

internal const val QUICK_SKIP_SECONDS = 85

private val ActionHeight = ButtonDefaults.MinHeight

@Composable
private fun ActionButtonContent(icon: ImageVector, text: String) {
    Icon(icon, contentDescription = null, modifier = Modifier.size(ButtonDefaults.iconSizeFor(ActionHeight)))
    Spacer(Modifier.width(ButtonDefaults.iconSpacingFor(ActionHeight)))
    Text(text, style = ButtonDefaults.textStyleFor(ActionHeight))
}

@Composable
internal fun SkipButton(type: SkipType, onSkip: () -> Unit, modifier: Modifier = Modifier) {
    Button(
        onClick = onSkip,
        shapes = ButtonDefaults.shapesFor(ActionHeight),
        contentPadding = ButtonDefaults.contentPaddingFor(ActionHeight),
        modifier = modifier.heightIn(min = ActionHeight),
    ) {
        ActionButtonContent(
            icon = Icons.Filled.SkipNext,
            text = stringResource(
                when (type) {
                    SkipType.OPENING -> Res.string.player_skip_opening
                    SkipType.ENDING -> Res.string.player_skip_ending
                    SkipType.RECAP -> Res.string.player_skip_recap
                },
            ),
        )
    }
}

@Composable
internal fun QuickSkipButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    FilledTonalButton(onClick = onClick, shapes = ButtonDefaults.shapes(), modifier = modifier) {
        Icon(Icons.Filled.FastForward, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
        Spacer(Modifier.width(ButtonDefaults.IconSpacing))
        Text(stringResource(Res.string.player_quick_skip, QUICK_SKIP_SECONDS), style = MaterialTheme.typography.labelLargeEmphasized)
    }
}

@Composable
internal fun NextEpisodeButton(
    countdownSeconds: Int?,
    loading: Boolean,
    nextSeason: Boolean,
    onPlayNext: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    playModifier: Modifier = Modifier,
) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = modifier) {
        FilledTonalIconButton(
            onClick = onDismiss,
            shapes = IconButtonDefaults.shapes(),
            modifier = Modifier.size(IconButtonDefaults.smallContainerSize()),
        ) {
            Icon(Icons.Filled.Close, contentDescription = stringResource(Res.string.player_dismiss))
        }
        Spacer(Modifier.width(8.dp))
        Button(
            onClick = onPlayNext,
            enabled = !loading,
            shapes = ButtonDefaults.shapesFor(ActionHeight),
            contentPadding = ButtonDefaults.contentPaddingFor(ActionHeight),
            modifier = playModifier.heightIn(min = ActionHeight),
        ) {
            val text = when {
                loading -> stringResource(Res.string.player_next_episode_loading)
                nextSeason && countdownSeconds != null -> stringResource(Res.string.player_next_season_in, countdownSeconds)
                nextSeason -> stringResource(Res.string.player_next_season)
                countdownSeconds != null -> stringResource(Res.string.player_next_episode_in, countdownSeconds)
                else -> stringResource(Res.string.player_next_episode)
            }
            if (loading) {
                LoadingIndicator(modifier = Modifier.size(ButtonDefaults.iconSizeFor(ActionHeight)))
                Spacer(Modifier.width(ButtonDefaults.iconSpacingFor(ActionHeight)))
                Text(text, style = ButtonDefaults.textStyleFor(ActionHeight))
            } else {
                ActionButtonContent(icon = Icons.Filled.SkipNext, text = text)
            }
        }
    }
}

@Composable
internal fun SpeedHoldHint(modifier: Modifier = Modifier) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        modifier = modifier,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            Text(stringResource(Res.string.player_speed_hold, "2"), style = MaterialTheme.typography.labelLargeEmphasized)
            Spacer(Modifier.width(4.dp))
            Icon(Icons.Filled.FastForward, contentDescription = null, modifier = Modifier.size(18.dp))
        }
    }
}
