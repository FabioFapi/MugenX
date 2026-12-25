package com.rix.mugenx.feature.watchparty

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.watchparty.MemberSync
import com.rix.mugenx.core.watchparty.MemberSyncStatus
import com.rix.mugenx.core.watchparty.RoomStatus
import com.rix.mugenx.core.ui.component.avatarShape
import org.jetbrains.compose.resources.stringResource

/**
 * Small pieces of the room panel: the avatar of a person (initials on a color taken from the name,
 * so everyone keeps the same color on every device), the connection chip and the host's label of
 * how a guest follows.
 */

internal fun initialsOf(name: String): String {
    val words = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    return words.take(2).joinToString("") { it.firstSymbol() }.uppercase().ifEmpty { "?" }
}

private fun String.firstSymbol(): String =
    if (length > 1 && this[0].isHighSurrogate() && this[1].isLowSurrogate()) substring(0, 2) else substring(0, 1)

internal fun avatarHue(name: String): Float {
    var hash = 0
    for (char in name.trim().lowercase()) hash = hash * 31 + char.code
    return (((hash % 360) + 360) % 360).toFloat()
}

@Composable
internal fun MemberAvatar(name: String, isHost: Boolean, modifier: Modifier = Modifier, size: Dp = 40.dp) {
    Box(modifier = modifier.size(size)) {
        Box(
            modifier = Modifier.fillMaxSize().clip(avatarShape(name)).background(Color.hsv(avatarHue(name), 0.42f, 0.9f)),
            contentAlignment = Alignment.Center,
        ) {
            Text(initialsOf(name), style = MaterialTheme.typography.titleSmall, color = AvatarInk)
        }
        if (isHost) {
            Icon(
                Icons.Filled.Star,
                contentDescription = stringResource(Res.string.watchparty_host),
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(size / 2.4f)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape)
                    .padding(2.dp),
            )
        }
    }
}

private val AvatarInk = Color(0xFF1B1B1F)

@Composable
internal fun ConnectionChip(status: RoomStatus, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val (label, color) = when (status) {
        RoomStatus.CONNECTED -> stringResource(Res.string.watchparty_connected) to colors.tertiary
        RoomStatus.RECONNECTING -> stringResource(Res.string.watchparty_reconnecting_short) to colors.error
        else -> stringResource(Res.string.watchparty_connecting) to colors.onSurfaceVariant
    }
    Row(
        modifier = modifier.clip(CircleShape).background(color.copy(alpha = 0.14f)).padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (status == RoomStatus.CONNECTED) {
            Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(color))
        } else {
            CircularProgressIndicator(strokeWidth = 2.dp, color = color, modifier = Modifier.size(12.dp))
        }
        Spacer(Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = color)
    }
}

@Composable
internal fun MemberSyncLabel(sync: MemberSync) {
    val seconds = ((sync.driftMs + 500) / 1_000).toInt()
    val text = when (sync.status) {
        MemberSyncStatus.IN_SYNC -> stringResource(Res.string.watchparty_sync_in_sync)
        MemberSyncStatus.BEHIND -> stringResource(Res.string.watchparty_sync_behind, seconds)
        MemberSyncStatus.AHEAD -> stringResource(Res.string.watchparty_sync_ahead, seconds)
        MemberSyncStatus.BUFFERING -> stringResource(Res.string.watchparty_sync_buffering)
        MemberSyncStatus.LOADING -> stringResource(Res.string.watchparty_sync_loading)
        MemberSyncStatus.ELSEWHERE -> stringResource(Res.string.watchparty_sync_elsewhere)
    }
    val color = when (sync.status) {
        MemberSyncStatus.IN_SYNC -> MaterialTheme.colorScheme.tertiary
        MemberSyncStatus.ELSEWHERE -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(6.dp))
        Text(text, style = MaterialTheme.typography.labelMedium, color = color)
    }
}
