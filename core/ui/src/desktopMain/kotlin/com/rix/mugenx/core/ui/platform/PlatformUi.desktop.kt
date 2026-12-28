package com.rix.mugenx.core.ui.platform

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.rix.mugenx.core.common.ioDispatcher
import com.rix.mugenx.core.resources.Res
import com.rix.mugenx.core.resources.file_picker_folder
import com.rix.mugenx.core.resources.file_picker_open
import com.rix.mugenx.core.resources.file_picker_save
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource

@Composable
actual fun platformDynamicColorScheme(dark: Boolean): ColorScheme? = null

actual val dynamicColorSupported: Boolean = false

actual val isMacOs: Boolean = System.getProperty("os.name").orEmpty().lowercase().startsWith("mac")

@OptIn(ExperimentalComposeUiApi::class)
@Composable
actual fun windowSizeDp(): DpSize {
    val size = LocalWindowInfo.current.containerSize
    return with(LocalDensity.current) { DpSize(size.width.toDp(), size.height.toDp()) }
}

/** Desktop windows have no system back gesture: the desktop app maps Escape and the mouse back button to back itself. */
@Composable
actual fun PlatformBackHandler(enabled: Boolean, priority: Int, onBack: () -> Unit) {
    DesktopBackDispatcher.Register(enabled, priority, onBack)
}

@Composable
actual fun rememberOpenFileLauncher(
    mimeTypes: List<String>,
    extensions: List<String>,
    onResult: (PickedFile?) -> Unit,
): () -> Unit {
    val scope = rememberCoroutineScope()
    val title = stringResource(Res.string.file_picker_open)
    val currentOnResult by rememberUpdatedState(onResult)
    return remember(scope, title, extensions) {
        {
            scope.launch {
                val file = FileDialogs.openFile(title, extensions)
                currentOnResult(file?.let { f -> PickedFile(f.name, f.absolutePath) { withContext(ioDispatcher) { f.readBytes() } } })
            }
        }
    }
}

@Composable
actual fun rememberSaveFileLauncher(
    mimeType: String,
    onResult: (SaveTarget?) -> Unit,
): (suggestedName: String) -> Unit {
    val scope = rememberCoroutineScope()
    val title = stringResource(Res.string.file_picker_save)
    val currentOnResult by rememberUpdatedState(onResult)
    return remember(scope, title) {
        { suggestedName: String ->
            scope.launch {
                val file = FileDialogs.saveFile(title, suggestedName)
                currentOnResult(file?.let { f -> SaveTarget(f.name) { bytes -> withContext(ioDispatcher) { f.writeBytes(bytes) } } })
            }
        }
    }
}

@Composable
actual fun rememberPickFolderLauncher(onResult: (String?) -> Unit): () -> Unit {
    val scope = rememberCoroutineScope()
    val title = stringResource(Res.string.file_picker_folder)
    val currentOnResult by rememberUpdatedState(onResult)
    return remember(scope, title) {
        { scope.launch { currentOnResult(FileDialogs.pickFolder(title)?.absolutePath) } }
    }
}

@Composable
actual fun rememberShareText(): (String) -> Unit = remember {
    { text: String -> Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(text), null) }
}

@Composable
actual fun rememberExternalLauncher(): ExternalLauncher = remember {
    object : ExternalLauncher {
        override fun openVideo(uri: String, mimeType: String?, title: String?, headers: Map<String, String>, player: String?) {
            if (player != null && launchDesktopPlayer(player, uri, title, headers)) return
            openUri(uri)
        }

        override fun openUri(uri: String) = com.rix.mugenx.core.common.openExternally(uri)
    }
}

@Composable
actual fun rememberNotificationPermissionGate(): (action: () -> Unit) -> Unit = remember { { action: () -> Unit -> action() } }

@Composable
actual fun rememberVoiceSearchLauncher(onResult: (String) -> Unit): (() -> Unit)? = null

@Composable
actual fun rememberIsOnline(): Boolean = true

@Composable
actual fun StatusBarIconsEffect(lightIcons: Boolean) = Unit

@Composable
actual fun SystemBarsAppearanceEffect(darkTheme: Boolean) = Unit

actual val blurSupported: Boolean = true

@Composable
actual fun AppVerticalScrollbar(state: androidx.compose.foundation.lazy.LazyListState, modifier: androidx.compose.ui.Modifier) {
    androidx.compose.foundation.VerticalScrollbar(
        adapter = androidx.compose.foundation.rememberScrollbarAdapter(state),
        modifier = modifier.padding(end = 2.dp, top = 4.dp, bottom = 4.dp),
        style = androidx.compose.foundation.defaultScrollbarStyle().copy(
            unhoverColor = androidx.compose.material3.MaterialTheme.colorScheme.onSurface.copy(alpha = 0.18f),
            hoverColor = androidx.compose.material3.MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f),
            thickness = 8.dp,
        ),
    )
}

actual val platformSystemFontFamily: androidx.compose.ui.text.font.FontFamily? by lazy { DesktopSystemFont.resolve() }

private fun launchDesktopPlayer(executable: String, uri: String, title: String?, headers: Map<String, String>): Boolean {
    val name = java.io.File(executable).name.lowercase()
    val userAgent = headers.entries.firstOrNull { it.key.equals("User-Agent", true) }?.value
    val referer = headers.entries.firstOrNull { it.key.equals("Referer", true) }?.value
    val others = headers.filterKeys { !it.equals("User-Agent", true) && !it.equals("Referer", true) }
    val options = when {
        name.startsWith("mpv") -> buildList {
            title?.let { add("--force-media-title=$it") }
            userAgent?.let { add("--user-agent=$it") }
            referer?.let { add("--referrer=$it") }
            others.forEach { (key, value) -> add("--http-header-fields-append=$key: $value") }
        }
        name.startsWith("vlc") -> buildList {
            title?.let { add("--meta-title=$it") }
            userAgent?.let { add("--http-user-agent=$it") }
            referer?.let { add("--http-referrer=$it") }
        }
        else -> emptyList()
    }
    return runCatching { ProcessBuilder(listOf(executable) + options + uri).start() }.isSuccess
}

@androidx.compose.runtime.Composable
actual fun rememberLocalNetworkPermission(onResult: (Boolean) -> Unit): () -> Unit = { onResult(true) }

@androidx.compose.runtime.Composable
actual fun rememberQrScanner(onResult: (String?) -> Unit): (() -> Unit)? = null
