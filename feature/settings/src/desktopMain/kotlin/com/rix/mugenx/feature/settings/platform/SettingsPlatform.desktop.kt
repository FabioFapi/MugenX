package com.rix.mugenx.feature.settings.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.rix.mugenx.core.common.applyLocaleTag
import com.rix.mugenx.core.common.openExternally
import java.io.File

@Composable
actual fun rememberOpenAuthPage(): (url: String) -> Unit = remember {
    { url: String -> openExternally(url) }
}

@Composable
actual fun rememberBatteryOptimization(): BatteryOptimization? = null

/** The desktop app recomposes with the new default locale (see the desktop main window). */
actual fun applyAppLanguage(tag: String?) = applyLocaleTag(tag)

actual fun readAppLog(): String = com.rix.mugenx.core.common.DesktopLogBuffer.text()

actual fun backupFolderLabel(folder: String): String = folder

@Composable
actual fun rememberCopyText(): (text: String) -> Unit = remember {
    { text: String ->
        java.awt.Toolkit.getDefaultToolkit().systemClipboard.setContents(java.awt.datatransfer.StringSelection(text), null)
    }
}

@Composable
actual fun rememberVideoPlayers(): List<VideoPlayerApp> = remember { desktopVideoPlayers() }

private val PathPlayers = listOf(
    "mpv" to "mpv",
    "vlc" to "VLC",
    "celluloid" to "Celluloid",
    "haruna" to "Haruna",
    "smplayer" to "SMPlayer",
    "mplayer" to "MPlayer",
    "totem" to "GNOME Video",
)

private val InstalledPlayers = listOf(
    "C:\\Program Files\\VideoLAN\\VLC\\vlc.exe" to "VLC",
    "C:\\Program Files\\mpv\\mpv.exe" to "mpv",
    "C:\\Program Files\\MPC-HC\\mpc-hc64.exe" to "MPC-HC",
    "C:\\Program Files\\DAUM\\PotPlayer\\PotPlayerMini64.exe" to "PotPlayer",
    "/Applications/VLC.app/Contents/MacOS/VLC" to "VLC",
    "/Applications/IINA.app/Contents/MacOS/iina-cli" to "IINA",
    "/opt/homebrew/bin/mpv" to "mpv",
    "/usr/local/bin/mpv" to "mpv",
)

private fun desktopVideoPlayers(): List<VideoPlayerApp> {
    val windows = System.getProperty("os.name").orEmpty().startsWith("Windows")
    val path = System.getenv("PATH").orEmpty().split(File.pathSeparator).filter { it.isNotBlank() }
    val onPath = PathPlayers.mapNotNull { (name, label) ->
        path.asSequence()
            .map { File(it, if (windows) "$name.exe" else name) }
            .firstOrNull { it.isFile && it.canExecute() }
            ?.let { VideoPlayerApp(it.absolutePath, label) }
    }
    val installed = InstalledPlayers.mapNotNull { (file, label) ->
        File(file).takeIf { it.isFile && it.canExecute() }?.let { VideoPlayerApp(it.absolutePath, label) }
    }
    return (onPath + installed).distinctBy { it.label }
}

@Composable
actual fun rememberShareApp(versionName: String): (suspend () -> Boolean)? = null

actual fun systemDescription(): String =
    "${System.getProperty("os.name")} ${System.getProperty("os.version")} (${System.getProperty("os.arch")}) · " +
        "Java ${System.getProperty("java.version")}"
