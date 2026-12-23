package com.rix.mugenx.feature.details.components

import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.foundation.layout.fillMaxHeight
import com.rix.mugenx.core.ui.platform.blurSupported
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.rix.mugenx.core.ui.image.AppAsyncImage
import com.rix.mugenx.core.ui.modifier.shimmer

/**
 * Fixed hero image of the details screen, drawn behind the list. Two veils sit on it: a short
 * dark one at the top so the status bar and the bar buttons stay legible, and a fade into the
 * page color along the bottom edge, where the title block starts. On Android 12 and later a
 * softened copy of the picture fills the frame while the sharp one loads.
 */

private const val TopVeilFraction = 0.35f
private const val BottomFadeFraction = 0.2f

private const val DesktopBottomFadeFraction = 0.55f

private const val StartFadeFraction = 0.6f

private val WideImageAlignment = BiasAlignment(horizontalBias = 0f, verticalBias = -0.65f)

@Composable
internal fun DetailsHeroImage(
    imageUrl: String?,
    height: Dp,
    wide: Boolean,
    modifier: Modifier = Modifier,
    overlaidTitle: Boolean = false,
) {
    val surface = MaterialTheme.colorScheme.surface
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clipToBounds()
            .background(MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Box(modifier = Modifier.fillMaxSize().shimmer()) {
            if (imageUrl != null) {
                if (blurSupported && !overlaidTitle) {
                    AppAsyncImage(
                        model = imageUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize().blur(36.dp),
                    )
                }
                AppAsyncImage(
                    model = imageUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    alignment = if (wide) WideImageAlignment else Alignment.Center,
                    modifier = Modifier.fillMaxSize(),
                    loadingShimmer = RectangleShape,
                )
            }
        }
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .fillMaxHeight(TopVeilFraction)
                .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.3f), Color.Transparent))),
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .fillMaxHeight(if (overlaidTitle) DesktopBottomFadeFraction else BottomFadeFraction)
                .background(
                    Brush.verticalGradient(
                        if (overlaidTitle) {
                            listOf(Color.Transparent, surface.copy(alpha = 0.55f), surface.copy(alpha = 0.92f), surface)
                        } else {
                            listOf(Color.Transparent, surface.copy(alpha = 0.6f), surface)
                        },
                    ),
                ),
        )
        if (overlaidTitle) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .fillMaxHeight()
                    .fillMaxWidth(StartFadeFraction)
                    .background(Brush.horizontalGradient(listOf(surface.copy(alpha = 0.7f), Color.Transparent))),
            )
        }
    }
}
