package com.rix.mugenx.core.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import com.rix.mugenx.core.ui.platform.platformSystemFontFamily
import com.rix.mugenx.core.ui.platform.platformDynamicColorScheme
import com.materialkolor.PaletteStyle
import com.materialkolor.dynamicColorScheme
import com.rix.mugenx.core.ui.modifier.LocalShimmerColors
import com.rix.mugenx.core.ui.modifier.ShimmerColors
import com.materialkolor.rememberDynamicColorScheme

/**
 * App theme: light or dark, dynamic color from the wallpaper (Android 12+) or a palette generated from
 * the chosen seed color, optional pure black for OLED screens, M3 Expressive typography in the
 * operating system's UI font and shimmer colors. The preferences in use are exposed through LocalThemePreferences, so a part
 * of the UI (such as the video player) can apply the same theme forced to dark.
 * [seedColorScheme] gives the generated palette outside of Compose UI, for the widgets.
 */

data class ThemePreferences(
    val useDynamicColor: Boolean = false,
    val useDarkTheme: Boolean? = null,
    val usePureBlack: Boolean = false,
    val primarySeedColor: Color = SeedPrimary,
)

val LocalThemePreferences = staticCompositionLocalOf { ThemePreferences() }

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MugenXTheme(
    preferences: ThemePreferences = ThemePreferences(),
    content: @Composable () -> Unit,
) {
    val darkTheme = preferences.useDarkTheme ?: isSystemInDarkTheme()
    val pureBlack = darkTheme && preferences.usePureBlack
    val dynamicScheme = if (preferences.useDynamicColor) platformDynamicColorScheme(darkTheme) else null
    var colorScheme = dynamicScheme ?: run {
        rememberDynamicColorScheme(
            seedColor = preferences.primarySeedColor,
            isDark = darkTheme,
            isAmoled = pureBlack,
            style = PaletteStyle.TonalSpot,
        )
    }

    if (pureBlack) {
        colorScheme = colorScheme.copy(background = PureBlack, surface = PureBlack)
    }

    val shimmerColors = remember(colorScheme) {
        ShimmerColors(base = colorScheme.surfaceContainerHighest, highlight = colorScheme.surfaceBright)
    }

    MaterialExpressiveTheme(
        colorScheme = colorScheme,
        typography = remember { systemTypography(platformSystemFontFamily) },
        motionScheme = MotionScheme.expressive(),
    ) {
        CompositionLocalProvider(
            LocalShimmerColors provides shimmerColors,
            LocalThemePreferences provides preferences,
            content = content,
        )
    }
}

fun seedColorScheme(seedColor: Color, dark: Boolean, pureBlack: Boolean): ColorScheme {
    val scheme = dynamicColorScheme(seedColor = seedColor, isDark = dark, isAmoled = dark && pureBlack, style = PaletteStyle.TonalSpot)
    return if (dark && pureBlack) scheme.copy(background = PureBlack, surface = PureBlack) else scheme
}

private fun systemTypography(fontFamily: FontFamily?): Typography {
    val base = Typography()
    if (fontFamily == null) return base
    fun TextStyle.withFamily() = copy(fontFamily = fontFamily)
    return base.copy(
        displayLarge = base.displayLarge.withFamily(),
        displayMedium = base.displayMedium.withFamily(),
        displaySmall = base.displaySmall.withFamily(),
        headlineLarge = base.headlineLarge.withFamily(),
        headlineMedium = base.headlineMedium.withFamily(),
        headlineSmall = base.headlineSmall.withFamily(),
        titleLarge = base.titleLarge.withFamily(),
        titleMedium = base.titleMedium.withFamily(),
        titleSmall = base.titleSmall.withFamily(),
        bodyLarge = base.bodyLarge.withFamily(),
        bodyMedium = base.bodyMedium.withFamily(),
        bodySmall = base.bodySmall.withFamily(),
        labelLarge = base.labelLarge.withFamily(),
        labelMedium = base.labelMedium.withFamily(),
        labelSmall = base.labelSmall.withFamily(),
        displayLargeEmphasized = base.displayLargeEmphasized.withFamily(),
        displayMediumEmphasized = base.displayMediumEmphasized.withFamily(),
        displaySmallEmphasized = base.displaySmallEmphasized.withFamily(),
        headlineLargeEmphasized = base.headlineLargeEmphasized.withFamily(),
        headlineMediumEmphasized = base.headlineMediumEmphasized.withFamily(),
        headlineSmallEmphasized = base.headlineSmallEmphasized.withFamily(),
        titleLargeEmphasized = base.titleLargeEmphasized.withFamily(),
        titleMediumEmphasized = base.titleMediumEmphasized.withFamily(),
        titleSmallEmphasized = base.titleSmallEmphasized.withFamily(),
        bodyLargeEmphasized = base.bodyLargeEmphasized.withFamily(),
        bodyMediumEmphasized = base.bodyMediumEmphasized.withFamily(),
        bodySmallEmphasized = base.bodySmallEmphasized.withFamily(),
        labelLargeEmphasized = base.labelLargeEmphasized.withFamily(),
        labelMediumEmphasized = base.labelMediumEmphasized.withFamily(),
        labelSmallEmphasized = base.labelSmallEmphasized.withFamily(),
    )
}
