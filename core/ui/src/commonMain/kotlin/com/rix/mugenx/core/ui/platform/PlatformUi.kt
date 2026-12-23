package com.rix.mugenx.core.ui.platform

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize

/**
 * UI services that differ between Android and desktop: dynamic colors, window size, the system
 * back gesture, file pickers and sharing.
 */

@Composable
expect fun platformDynamicColorScheme(dark: Boolean): ColorScheme?

expect val dynamicColorSupported: Boolean

expect val isMacOs: Boolean

@Composable
expect fun windowSizeDp(): DpSize

@Composable
expect fun PlatformBackHandler(enabled: Boolean = true, priority: Int = BackPriority.SCREEN, onBack: () -> Unit)

object BackPriority {
    const val APP = -10

    const val NAVIGATION = 0

    const val SCREEN = 1

    const val FOCUSED_FIELD = 2

    const val OVERLAY = 10

    const val OVERLAY_PANEL = 11

    const val DIALOG = 15

    const val FULLSCREEN = 20
}

class PickedFile(
    val name: String,
    val location: String,
    val readBytes: suspend () -> ByteArray,
)

class SaveTarget(
    val name: String,
    val writeBytes: suspend (ByteArray) -> Unit,
)

@Composable
expect fun rememberOpenFileLauncher(
    mimeTypes: List<String>,
    extensions: List<String>,
    onResult: (PickedFile?) -> Unit,
): () -> Unit

@Composable
expect fun rememberSaveFileLauncher(
    mimeType: String,
    onResult: (SaveTarget?) -> Unit,
): (suggestedName: String) -> Unit

@Composable
expect fun rememberPickFolderLauncher(onResult: (String?) -> Unit): () -> Unit

@Composable
expect fun rememberShareText(): (String) -> Unit

interface ExternalLauncher {
    fun openVideo(
        uri: String,
        mimeType: String?,
        title: String? = null,
        headers: Map<String, String> = emptyMap(),
        player: String? = null,
    )

    fun openUri(uri: String)
}

@Composable
expect fun rememberExternalLauncher(): ExternalLauncher

@Composable
expect fun rememberNotificationPermissionGate(): (action: () -> Unit) -> Unit

@Composable
expect fun rememberVoiceSearchLauncher(onResult: (String) -> Unit): (() -> Unit)?

@Composable
expect fun rememberIsOnline(): Boolean

@Composable
expect fun StatusBarIconsEffect(lightIcons: Boolean)

@Composable
expect fun SystemBarsAppearanceEffect(darkTheme: Boolean)

expect val blurSupported: Boolean

@Composable
expect fun AppVerticalScrollbar(state: androidx.compose.foundation.lazy.LazyListState, modifier: androidx.compose.ui.Modifier = androidx.compose.ui.Modifier)

expect val platformSystemFontFamily: androidx.compose.ui.text.font.FontFamily?

@androidx.compose.runtime.Composable
expect fun rememberLocalNetworkPermission(onResult: (Boolean) -> Unit): () -> Unit

@androidx.compose.runtime.Composable
expect fun rememberQrScanner(onResult: (String?) -> Unit): (() -> Unit)?
