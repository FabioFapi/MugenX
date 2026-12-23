package com.rix.mugenx.core.ui.component

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.rix.mugenx.core.resources.Res
import com.rix.mugenx.core.resources.tv_long_press_hint
import com.rix.mugenx.core.ui.device.LocalIsTv
import org.jetbrains.compose.resources.stringResource

/**
 * TV only: a discreet line telling that holding OK on the items below opens more options (the
 * long press of phones). With a remote nothing else hints that these menus exist.
 */
@Composable
fun TvLongPressHint(modifier: Modifier = Modifier) {
    if (!LocalIsTv.current) return
    Row(verticalAlignment = Alignment.CenterVertically, modifier = modifier) {
        Icon(
            Icons.Outlined.TouchApp,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = stringResource(Res.string.tv_long_press_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 6.dp),
        )
    }
}
