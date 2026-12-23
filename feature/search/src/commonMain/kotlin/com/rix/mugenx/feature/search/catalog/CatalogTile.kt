package com.rix.mugenx.feature.search.catalog

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.rix.mugenx.core.ui.component.WideLayoutMinWidth
import com.rix.mugenx.core.ui.modifier.focusHighlight
import com.rix.mugenx.core.ui.platform.windowSizeDp

/**
 * A colored box of the catalog: a category, "All titles" or the "see all" box on top of a
 * category page. The label sits at the bottom, with an optional line under it.
 */

internal val TileHeight = 96.dp

internal data class CatalogMetrics(
    val wide: Boolean,
    val horizontalPadding: Dp,
    val headerVerticalPadding: Dp,
    val spacing: Dp,
    val tileMinWidth: Dp,
    val tileHeight: Dp,
    val tileMaxHeight: Dp,
    val heroHeight: Dp,
    val rowMinWidth: Dp?,
)

@Composable
internal fun catalogMetrics(): CatalogMetrics = catalogMetrics(windowSizeDp().width >= WideLayoutMinWidth)

internal fun catalogMetrics(wide: Boolean): CatalogMetrics = if (wide) {
    CatalogMetrics(
        wide = true,
        horizontalPadding = 32.dp,
        headerVerticalPadding = 16.dp,
        spacing = 16.dp,
        tileMinWidth = 220.dp,
        tileHeight = 120.dp,
        tileMaxHeight = 260.dp,
        heroHeight = 140.dp,
        rowMinWidth = 240.dp,
    )
} else {
    CatalogMetrics(
        wide = false,
        horizontalPadding = 16.dp,
        headerVerticalPadding = 8.dp,
        spacing = 12.dp,
        tileMinWidth = 150.dp,
        tileHeight = TileHeight,
        tileMaxHeight = TileHeight,
        heroHeight = 128.dp,
        rowMinWidth = null,
    )
}

internal data class TileColors(val container: Color, val content: Color)

@Composable
internal fun CatalogTile(
    label: String,
    colors: TileColors,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    supportingText: String? = null,
    height: Dp = TileHeight,
    icon: ImageVector? = null,
) {
    val shape = MaterialTheme.shapes.large
    val gradient = Brush.linearGradient(listOf(colors.container, lerp(colors.container, Color.Black, 0.22f)))
    Surface(
        onClick = onClick,
        shape = shape,
        color = Color.Transparent,
        contentColor = colors.content,
        modifier = modifier.fillMaxWidth().height(height).focusHighlight(shape = shape),
    ) {
        Box(modifier = Modifier.fillMaxSize().background(gradient).clipToBounds()) {
            TileDecoration(label = label, icon = icon, size = height, modifier = Modifier.align(Alignment.BottomEnd))
            Column(
                verticalArrangement = Arrangement.Bottom,
                modifier = Modifier.fillMaxSize().padding(16.dp).padding(end = height * 0.35f),
            ) {
                Text(
                    text = label,
                    style = when {
                        height >= 140.dp -> MaterialTheme.typography.headlineSmall
                        height > TileHeight -> MaterialTheme.typography.titleLarge
                        else -> MaterialTheme.typography.titleMedium
                    },
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                supportingText?.let {
                    Text(text = it, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun TileDecoration(label: String, icon: ImageVector?, size: Dp, modifier: Modifier = Modifier) {
    val tint = LocalContentColor.current.copy(alpha = DecorationAlpha)
    val tilted = modifier.offset(x = size * 0.12f, y = size * 0.14f).rotate(18f)
    if (icon != null) {
        Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = tilted.size(size * 0.9f))
    } else {
        val initial = label.trim().firstOrNull()?.uppercaseChar()?.toString() ?: return
        Text(
            text = initial,
            color = tint,
            fontWeight = FontWeight.Black,
            fontSize = with(LocalDensity.current) { (size * 0.95f).toSp() },
            lineHeight = with(LocalDensity.current) { (size * 0.95f).toSp() },
            modifier = tilted,
        )
    }
}

private const val DecorationAlpha = 0.22f

internal fun ColorScheme.tilePalette(): List<TileColors> = listOf(
    TileColors(primaryContainer, onPrimaryContainer),
    TileColors(tertiaryContainer, onTertiaryContainer),
    TileColors(secondaryContainer, onSecondaryContainer),
    TileColors(primaryFixedDim, onPrimaryFixed),
    TileColors(tertiaryFixedDim, onTertiaryFixed),
    TileColors(secondaryFixedDim, onSecondaryFixed),
)

internal fun ColorScheme.heroTileColors(): TileColors = TileColors(primary, onPrimary)
