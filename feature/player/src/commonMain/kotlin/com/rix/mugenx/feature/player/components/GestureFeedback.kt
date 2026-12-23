@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rix.mugenx.feature.player.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.BrightnessMedium
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.rix.mugenx.core.resources.*
import kotlin.math.roundToInt

/**
 * Material 3 Expressive feedback for the player gestures: the double tap seek bubble on the
 * tapped side, whose seconds accumulate while the user keeps tapping the same side; the thick
 * vertical brightness and volume bars on the screen edges; the centered hint used while dragging
 * to seek or after an action; and the morphing loading indicator shown while buffering.
 */

internal data class SeekFeedback(val direction: Int, val seconds: Int, val id: Int)

internal enum class LevelKind { BRIGHTNESS, VOLUME }

internal data class LevelFeedback(val kind: LevelKind, val level: Float, val id: Int, val max: Float = 1f)

@Composable
internal fun BoxScope.DoubleTapSeekOverlay(feedback: SeekFeedback?) {
    val last = remember { arrayOfNulls<SeekFeedback>(1) }
    if (feedback != null) last[0] = feedback
    val forward = (last[0]?.direction ?: 1) > 0
    val colors = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    AnimatedVisibility(
        visible = feedback != null,
        enter = fadeIn(motion.fastEffectsSpec()) + scaleIn(motion.fastSpatialSpec(), initialScale = 0.9f),
        exit = fadeOut(motion.defaultEffectsSpec()),
        modifier = Modifier
            .align(if (forward) Alignment.CenterEnd else Alignment.CenterStart)
            .fillMaxHeight()
            .fillMaxWidth(0.4f),
    ) {
        val shape = if (forward) {
            RoundedCornerShape(topStartPercent = 50, bottomStartPercent = 50)
        } else {
            RoundedCornerShape(topEndPercent = 50, bottomEndPercent = 50)
        }
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .clip(shape)
                .background(colors.primary.copy(alpha = 0.18f)),
        ) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = colors.primaryContainer,
                contentColor = colors.onPrimaryContainer,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                ) {
                    Icon(
                        imageVector = if (forward) Icons.Filled.FastForward else Icons.Filled.FastRewind,
                        contentDescription = null,
                        modifier = Modifier.size(32.dp),
                    )
                    Text(
                        text = stringResource(Res.string.player_seek_seconds, last[0]?.seconds ?: 0),
                        style = MaterialTheme.typography.titleMediumEmphasized,
                    )
                }
            }
        }
    }
}

@Composable
internal fun BoxScope.LevelIndicator(feedback: LevelFeedback?, kind: LevelKind) {
    val shown = feedback?.takeIf { it.kind == kind }
    val colors = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val fromStart = kind == LevelKind.BRIGHTNESS
    AnimatedVisibility(
        visible = shown != null,
        enter = slideInHorizontally(motion.defaultSpatialSpec()) { if (fromStart) -it / 2 else it / 2 } +
            fadeIn(motion.defaultEffectsSpec()),
        exit = slideOutHorizontally(motion.fastSpatialSpec()) { if (fromStart) -it / 2 else it / 2 } +
            fadeOut(motion.fastEffectsSpec()),
        modifier = Modifier
            .align(if (kind == LevelKind.BRIGHTNESS) Alignment.CenterStart else Alignment.CenterEnd)
            .padding(horizontal = 32.dp),
    ) {
        val lastLevel = remember { floatArrayOf(0f, 1f) }
        shown?.let {
            lastLevel[1] = it.max.coerceAtLeast(1f)
            lastLevel[0] = it.level.coerceIn(0f, lastLevel[1])
        }
        val boosted = lastLevel[0] > 1f
        val level by animateFloatAsState(
            targetValue = lastLevel[0],
            animationSpec = motion.fastSpatialSpec(),
            label = "level",
        )
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = colors.surfaceContainerHigh.copy(alpha = 0.92f),
            contentColor = colors.onSurface,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 14.dp),
            ) {
                Text(
                    text = "${(level * 100).roundToInt()}",
                    style = MaterialTheme.typography.labelLargeEmphasized,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.width(36.dp),
                )
                Box(
                    contentAlignment = Alignment.BottomCenter,
                    modifier = Modifier
                        .width(16.dp)
                        .height(150.dp)
                        .clip(CircleShape)
                        .background(colors.secondaryContainer),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .fillMaxHeight((level / lastLevel[1]).coerceIn(0f, 1f))
                            .clip(CircleShape)
                            .background(if (boosted) colors.tertiary else colors.primary),
                    )
                }
                Icon(
                    imageVector = if (kind == LevelKind.BRIGHTNESS) Icons.Filled.BrightnessMedium else Icons.AutoMirrored.Filled.VolumeUp,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
internal fun CenterHint(text: String?, modifier: Modifier = Modifier) {
    val lastText = remember { arrayOf(text.orEmpty()) }
    if (text != null) lastText[0] = text
    val motion = MaterialTheme.motionScheme
    AnimatedVisibility(
        visible = text != null,
        enter = fadeIn(motion.fastEffectsSpec()) + scaleIn(motion.defaultSpatialSpec(), initialScale = 0.85f),
        exit = fadeOut(motion.fastEffectsSpec()) + scaleOut(motion.fastSpatialSpec(), targetScale = 0.9f),
        modifier = modifier,
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f),
            contentColor = MaterialTheme.colorScheme.onSurface,
        ) {
            Text(
                text = lastText[0],
                style = MaterialTheme.typography.titleMediumEmphasized,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
            )
        }
    }
}

@Composable
internal fun BufferingIndicator(modifier: Modifier = Modifier) {
    LoadingIndicator(
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier.size(72.dp),
    )
}
