package com.rix.mugenx.feature.widgets

import android.content.Context
import android.os.Build
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.glance.GlanceTheme
import androidx.glance.LocalContext
import androidx.glance.color.ColorProviders
import androidx.glance.material3.ColorProviders
import com.rix.mugenx.core.network.AppPreferences
import com.rix.mugenx.core.network.DarkModeOption
import com.rix.mugenx.core.ui.theme.seedColorScheme

/**
 * The colors of the app, as chosen in Settings › Appearance, on the widgets: the wallpaper's or the
 * ones generated from the accent color, light or dark with the system or always one of the two.
 */
data class WidgetTheme(val dynamicColor: Boolean, val darkMode: DarkModeOption, val pureBlack: Boolean, val seedArgb: Long) {

    fun colors(context: Context): ColorProviders? {
        val wallpaper = dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
        if (wallpaper && darkMode == DarkModeOption.SYSTEM && !pureBlack) return null
        val light = if (wallpaper) dynamicLightColorScheme(context) else seedColorScheme(Color(seedArgb), dark = false, pureBlack = false)
        val dark = when {
            wallpaper -> dynamicDarkColorScheme(context).let { if (pureBlack) it.copy(surface = Color.Black) else it }
            else -> seedColorScheme(Color(seedArgb), dark = true, pureBlack = pureBlack)
        }
        return when (darkMode) {
            DarkModeOption.SYSTEM -> ColorProviders(light, dark)
            DarkModeOption.LIGHT -> ColorProviders(light)
            DarkModeOption.DARK -> ColorProviders(dark)
        }
    }

    companion object {
        fun of(preferences: AppPreferences) =
            WidgetTheme(preferences.useDynamicColor, preferences.darkMode, preferences.usePureBlack, preferences.primarySeedArgb)
    }
}

@Composable
internal fun WidgetTheme(theme: WidgetTheme, content: @Composable () -> Unit) {
    val colors = theme.colors(LocalContext.current)
    if (colors == null) GlanceTheme(content = content) else GlanceTheme(colors, content)
}
