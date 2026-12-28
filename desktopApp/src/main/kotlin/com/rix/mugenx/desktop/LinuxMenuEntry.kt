package com.rix.mugenx.desktop

import com.rix.mugenx.core.common.AppLog
import java.io.File

/**
 * The app in the applications menu, for the AppImage: desktops do not look inside AppImages, so
 * without an entry there is nothing to start from the menu and the window has a generic icon.
 *
 * The entry is the one packed in the AppImage, with the path of the AppImage and a copy of the icon
 * that stays when the app is closed. It has the name of the app's windows, which is how KDE Plasma
 * finds the icon of a Wayland window, and TryExec hides it once the AppImage is deleted.
 *
 * It is written once for each path of the AppImage: again when the file is moved, but not when the
 * user removed or changed the entry. When another entry already starts this AppImage (made by hand or
 * by a tool that installs AppImages) that one is enough.
 */
internal class LinuxMenuEntry(private val dataHome: File, private val otherDataDirs: List<File>, private val appData: File) {
    private val entry = File(dataHome, "applications/$FILE_NAME")

    fun register(appImage: String, mountDir: File): Boolean {
        val marker = File(appData, "menu-entry.registered")
        if (marker.isFile && marker.readText() == appImage) return false
        val written = !isInMenu(appImage)
        if (written) {
            val icon = File(appData, "icon.png")
            appData.mkdirs()
            File(mountDir, PACKED_ICON).copyTo(icon, overwrite = true)
            entry.parentFile.mkdirs()
            entry.writeText(entryFor(File(mountDir, PACKED_ENTRY).readText(), appImage, icon.path))
        } else {
            entry.delete()
        }
        appData.mkdirs()
        marker.writeText(appImage)
        return written
    }

    private fun isInMenu(appImage: String): Boolean =
        (listOf(dataHome) + otherDataDirs)
            .flatMap { File(it, "applications").listFiles { file -> file.extension == "desktop" && file != entry }.orEmpty().toList() }
            .any { file ->
                val lines = runCatching { file.readLines() }.getOrDefault(emptyList())
                lines.none { it.trim() == "NoDisplay=true" || it.trim() == "Hidden=true" } &&
                    lines.any { it.startsWith("Exec=") && (appImage in it || execPath(appImage) in it) }
            }

    companion object {
        const val FILE_NAME = "${LinuxToolkit.WINDOW_CLASS}.desktop"
        private const val PACKED_ENTRY = "mugenx.desktop"
        private const val PACKED_ICON = "mugenx.png"
        private const val TAG = "LinuxMenuEntry"
        private val Replaced = listOf("Exec=", "TryExec=", "Icon=", "MimeType=")

        fun registerRunning(appImage: String, mountDir: String, appData: File) {
            runCatching {
                val dataDirs = System.getenv("XDG_DATA_DIRS")?.takeIf { it.isNotBlank() } ?: "/usr/local/share:/usr/share"
                val menu = LinuxMenuEntry(appData.parentFile, dataDirs.split(':').filter { it.isNotBlank() }.map(::File), appData)
                if (menu.register(appImage, File(mountDir))) refreshPlasma()
            }.onFailure { AppLog.w(TAG, "menu entry not written", it) }
        }

        private fun refreshPlasma() {
            runCatching {
                ProcessBuilder("kbuildsycoca6").redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start()
            }
        }

        fun entryFor(packed: String, appImage: String, icon: String): String {
            val kept = packed.trim().lines().filter { line -> Replaced.none { line.startsWith(it) } }
            val own = listOf("Exec=${execPath(appImage)} %U", "TryExec=${escaped(appImage)}", "Icon=${escaped(icon)}")
            return (kept + own).joinToString("\n", postfix = "\n")
        }

        fun execPath(path: String): String =
            escaped("\"" + path.replace(Regex("""[\\"`$]""")) { "\\" + it.value }.replace("%", "%%") + "\"")

        private fun escaped(value: String) = value.replace("\\", "\\\\")
    }
}
