package com.rix.mugenx.feature.search.catalog

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ripple
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.ui.modifier.focusHighlight
import com.rix.mugenx.core.ui.platform.rememberVoiceSearchLauncher
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun CatalogSearchPill(
    onClick: () -> Unit,
    onVoiceResult: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val placeholder = stringResource(Res.string.search_placeholder)
    val voice = rememberVoiceSearchLauncher { text -> text.takeIf { it.isNotBlank() }?.let(onVoiceResult) }
    val contentColor = MaterialTheme.colorScheme.onSurfaceVariant
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier.height(PillHeight),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .focusHighlight(shape = CircleShape, focusedScale = 1.02f)
                    .clip(CircleShape)
                    .clickable(
                        interactionSource = null,
                        indication = ripple(color = Color.Unspecified, focusRingShape = CircleShape),
                        role = Role.Button,
                        onClick = onClick,
                    )
                    .padding(horizontal = 16.dp),
            ) {
                Icon(imageVector = Icons.Filled.Search, contentDescription = null, tint = contentColor)
                Text(
                    text = placeholder,
                    style = MaterialTheme.typography.bodyLarge,
                    color = contentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 16.dp),
                )
            }
            if (voice != null) {
                IconButton(onClick = voice, modifier = Modifier.padding(end = 4.dp)) {
                    Icon(
                        imageVector = Icons.Filled.Mic,
                        contentDescription = stringResource(Res.string.search_voice),
                        tint = contentColor,
                    )
                }
            }
        }
    }
}

private val PillHeight = 56.dp
