package com.rix.mugenx.feature.details.components

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.rix.mugenx.core.ui.device.LocalIsTv
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.ui.modifier.ShimmerTextShape
import com.rix.mugenx.core.ui.modifier.shimmer
import com.rix.mugenx.core.ui.theme.MugenXTheme

/**
 * Synopsis collapsed to a few lines that expands and collapses on tap; the toggle only
 * appears when the text is actually truncated.
 */

private const val CollapsedLines = 4

@Composable
internal fun ExpandableSynopsis(
    text: String,
    modifier: Modifier = Modifier,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    var overflows by remember { mutableStateOf(false) }
    val isTv = LocalIsTv.current

    Column(
        modifier = modifier
            .animateContentSize(spring(stiffness = Spring.StiffnessMediumLow))
            .clickable(
                enabled = overflows || expanded,
                interactionSource = remember { MutableInteractionSource() },
                indication = if (isTv) LocalIndication.current else null,
                onClickLabel = stringResource(if (expanded) Res.string.details_collapse_synopsis else Res.string.details_expand_synopsis),
            ) { expanded = !expanded }
            .then(if (isTv) Modifier.padding(8.dp) else Modifier),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = if (expanded) Int.MAX_VALUE else CollapsedLines,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { if (!expanded) overflows = it.hasVisualOverflow },
            modifier = Modifier.shimmer(RoundedCornerShape(12.dp)),
        )
        if (overflows || expanded) {
            Text(
                text = stringResource(if (expanded) Res.string.details_show_less else Res.string.details_show_more),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 4.dp).shimmer(ShimmerTextShape),
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun ExpandableSynopsisPreview() {
    MugenXTheme {
        ExpandableSynopsis(
            text = "Una trama di esempio molto lunga. ".repeat(12),
            modifier = Modifier.padding(16.dp),
        )
    }
}
