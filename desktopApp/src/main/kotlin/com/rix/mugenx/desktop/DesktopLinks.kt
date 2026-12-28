package com.rix.mugenx.desktop

import com.rix.mugenx.core.common.AppLog
import java.awt.Desktop
import java.awt.desktop.AppReopenedListener
import java.io.File

/**
 * The app's links (mugenx://anilist#access_token=… after the AniList login, mugenx://repo?url=…),
 * on desktop as on Android, where the manifest declares them.
 *
 * - **Registration**: the packaged app registers the mugenx:// and composestream:// schemes for the
 *   current user, so the browser can hand the link back (Windows: HKCU\Software\Classes, no admin
 *   rights; Linux: a .desktop handler with xdg-mime; macOS: CFBundleURLTypes in Info.plist, set at
 *   build time, plus [installMacHandlers]). Runs from sources are not registered.
 *   An AppImage registers its own file: the launcher inside is in a folder that lasts as long as
 *   the app is open. APPIMAGE alone is not enough, since it is inherited from other AppImages.
 *   It also adds itself to the applications menu ([LinuxMenuEntry]).
 * - **One instance**: the browser opens a link by starting the app with the link as argument, which
 *   [SingleInstance] hands to the app already running. Runs from sources are an instance of their
 *   own, next to the installed app, and get the links first ([sourcesInstance]). macOS never starts
 *   a second app: it reports the link, or the click on the Dock icon, to the running one.
 */
internal object DesktopLinks {
    private val SCHEMES = listOf("mugenx", "composestream")
    private const val APP_DIR_NAME = "MugenX"
    private const val TAG = "DesktopLinks"

    private val os = System.getProperty("os.name").orEmpty().lowercase()
    private val isWindows = os.startsWith("windows")
    private val isMac = os.startsWith("mac")
    private val appPath: String? = System.getProperty("jpackage.app-path")

    fun linkIn(args: Array<String>): String? =
        args.firstOrNull { arg -> SCHEMES.any { arg.startsWith("$it://", ignoreCase = true) } }

    fun instance(): SingleInstance = if (appPath != null) SingleInstance(dataDir(), "app") else sourcesInstance()

    fun handToSources(link: String): Boolean = appPath != null && sourcesInstance().send(link)

    private fun sourcesInstance() = SingleInstance(dataDir(), "app-dev")

    fun installMacHandlers(onLink: (String) -> Unit, onReopen: () -> Unit) {
        if (!isMac) return
        runCatching {
            Desktop.getDesktop().setOpenURIHandler { event -> linkIn(arrayOf(event.uri.toString()))?.let(onLink) }
        }
        runCatching { Desktop.getDesktop().addAppEventListener(AppReopenedListener { onReopen() }) }
    }

    fun registerSchemes() {
        val exe = registeredPath(appPath ?: return, System.getenv("APPIMAGE"), System.getenv("APPDIR"))
        val marker = File(dataDir(), "url-schemes.registered")
        if (marker.isFile && marker.readText() == exe) return
        val done = when {
            isWindows -> registerWindows(exe)
            isMac -> true
            else -> registerLinux(exe)
        }
        if (done) runCatching { marker.parentFile.mkdirs(); marker.writeText(exe) }
    }

    fun registerMenuEntry() {
        val launcher = appPath ?: return
        val path = registeredPath(launcher, System.getenv("APPIMAGE"), System.getenv("APPDIR"))
        if (path != launcher) LinuxMenuEntry.registerRunning(path, System.getenv("APPDIR"), dataDir())
    }

    internal fun registeredPath(launcher: String, appImage: String?, mountDir: String?): String {
        val fromAppImage = !appImage.isNullOrBlank() && !mountDir.isNullOrBlank() && launcher.startsWith("$mountDir/")
        return if (fromAppImage) appImage else launcher
    }

    private fun registerWindows(exe: String): Boolean = runCatching {
        fun esc(value: String) = value.replace("\\", "\\\\").replace("\"", "\\\"")
        val command = esc("\"$exe\" \"%1\"")
        val reg = buildString {
            append("Windows Registry Editor Version 5.00\r\n\r\n")
            SCHEMES.forEach { scheme ->
                val key = "HKEY_CURRENT_USER\\Software\\Classes\\$scheme"
                append("[$key]\r\n@=\"URL:MugenX\"\r\n\"URL Protocol\"=\"\"\r\n\r\n")
                append("[$key\\DefaultIcon]\r\n@=\"${esc("\"$exe\",0")}\"\r\n\r\n")
                append("[$key\\shell\\open\\command]\r\n@=\"$command\"\r\n\r\n")
            }
        }
        val file = File.createTempFile("mugenx-schemes", ".reg")
        try {
            file.writeBytes(byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + reg.toByteArray(Charsets.UTF_16LE))
            run("reg", "import", file.absolutePath)
        } finally {
            file.delete()
        }
    }.onFailure { AppLog.w(TAG, "Windows scheme registration failed", it) }.getOrDefault(false)

    private fun registerLinux(exe: String): Boolean = runCatching {
        val home = System.getProperty("user.home")
        val dataHome = System.getenv("XDG_DATA_HOME")?.takeIf { it.isNotBlank() } ?: "$home/.local/share"
        val desktopFile = File("$dataHome/applications/mugenx-url-handler.desktop")
        desktopFile.parentFile.mkdirs()
        desktopFile.writeText(
            """
            |[Desktop Entry]
            |Type=Application
            |Name=MugenX
            |Exec=${LinuxMenuEntry.execPath(exe)} %u
            |NoDisplay=true
            |MimeType=${SCHEMES.joinToString("") { "x-scheme-handler/$it;" }}
            |""".trimMargin(),
        )
        SCHEMES.all { run("xdg-mime", "default", desktopFile.name, "x-scheme-handler/$it") }
    }.onFailure { AppLog.w(TAG, "Linux scheme registration failed", it) }.getOrDefault(false)

    private fun run(vararg command: String): Boolean {
        val process = ProcessBuilder(*command).redirectErrorStream(true).start()
        process.inputStream.readBytes()
        return process.waitFor() == 0
    }

    private fun dataDir(): File {
        val home = File(System.getProperty("user.home"))
        return when {
            isWindows -> File(System.getenv("APPDATA")?.let(::File) ?: File(home, "AppData/Roaming"), APP_DIR_NAME)
            isMac -> File(home, "Library/Application Support/$APP_DIR_NAME")
            else -> File(System.getenv("XDG_DATA_HOME")?.takeIf { it.isNotBlank() }?.let(::File) ?: File(home, ".local/share"), APP_DIR_NAME)
        }
    }
}
