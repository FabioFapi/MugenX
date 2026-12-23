package com.rix.mugenx.feature.details.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.luminance
import com.rix.mugenx.core.ui.platform.StatusBarIconsEffect as PlatformStatusBarIconsEffect

/**
 * Keeps the status bar icons readable on the details screen: light over the hero image,
 * theme colored once the top bar is filled, and restored when leaving the screen (Android only;
 * desktop windows have no status bar).
 */

@Composable
internal fun StatusBarIconsEffect(barVisible: () -> Boolean) {
    val darkTheme = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val visible by remember { derivedStateOf(barVisible) }
    PlatformStatusBarIconsEffect(lightIcons = !(visible && !darkTheme))
}
