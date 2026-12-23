package com.rix.mugenx.core.common

import java.awt.Desktop
import java.io.File
import java.net.URI

/**
 * Opens a local file or a web address with the system's default app. java.awt.Desktop first;
 * on Linux, when it is unsupported or fails (inside Flatpak, or on desktops without the GNOME
 * libraries AWT relies on), xdg-open, which in a Flatpak goes through the OpenURI portal.
 */
fun openExternally(target: String) {
    val file = File(target)
    val opened = runCatching {
        check(Desktop.isDesktopSupported())
        val desktop = Desktop.getDesktop()
        if (file.exists()) desktop.open(file) else desktop.browse(URI(target))
    }.isSuccess
    if (opened || !System.getProperty("os.name").orEmpty().lowercase().startsWith("linux")) return
    runCatching { ProcessBuilder("xdg-open", target).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start() }
        .onFailure { AppLog.w("OpenExternally", "cannot open $target", it) }
}
