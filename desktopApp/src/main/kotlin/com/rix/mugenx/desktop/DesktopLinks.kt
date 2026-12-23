package com.rix.mugenx.desktop

import com.rix.mugenx.core.common.AppLog
import java.awt.Desktop
import java.io.File
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.SecureRandom
import kotlin.concurrent.thread

/**
 * The app's links (mugenx://anilist#access_token=… after the AniList login, mugenx://repo?url=…),
 * on desktop as on Android, where the manifest declares them.
 *
 * - **Registration**: the packaged app registers the mugenx:// and composestream:// schemes for the
 *   current user, so the browser can hand the link back (Windows: HKCU\Software\Classes, no admin
 *   rights; Linux: a .desktop handler with xdg-mime; macOS: CFBundleURLTypes in Info.plist, set at
 *   build time, plus [installMacHandler]). Runs from sources are not registered.
 * - **One instance**: the browser opens a link by starting the app with the link as argument. The
 *   running app listens on a loopback port written, with a random secret, in a file only the user
 *   can read; a second start forwards its link there and exits ([forwardToRunningInstance]).
 */
object DesktopLinks {
    private val SCHEMES = listOf("mugenx", "composestream")
    private const val APP_DIR_NAME = "MugenX"
    private const val TAG = "DesktopLinks"

    private val os = System.getProperty("os.name").orEmpty().lowercase()
    private val isWindows = os.startsWith("windows")
    private val isMac = os.startsWith("mac")
    private val appPath: String? = System.getProperty("jpackage.app-path")

    fun linkIn(args: Array<String>): String? =
        args.firstOrNull { arg -> SCHEMES.any { arg.startsWith("$it://", ignoreCase = true) } }

    fun forwardToRunningInstance(link: String): Boolean = runCatching {
        val (port, secret) = endpointFile().readLines().let { it[0].trim().toInt() to it[1].trim() }
        Socket().use { socket ->
            socket.connect(InetSocketAddress(InetAddress.getLoopbackAddress(), port), 2_000)
            socket.getOutputStream().bufferedWriter().apply {
                write(secret); newLine()
                write(link); newLine()
                flush()
            }
        }
        true
    }.getOrDefault(false)

    fun startListening(onLink: (String) -> Unit) {
        runCatching {
            val secret = ByteArray(24).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
            val server = ServerSocket(0, 8, InetAddress.getLoopbackAddress())
            endpointFile().apply {
                parentFile.mkdirs()
                writeText("${server.localPort}\n$secret\n")
                setReadable(false, false)
                setReadable(true, true)
                deleteOnExit()
            }
            thread(isDaemon = true, name = "mugenx-links") {
                while (true) {
                    val socket = runCatching { server.accept() }.getOrNull() ?: break
                    socket.use {
                        it.soTimeout = 2_000
                        val lines = runCatching { it.getInputStream().bufferedReader().readLines() }.getOrDefault(emptyList())
                        if (lines.size >= 2 && lines[0] == secret) linkIn(arrayOf(lines[1]))?.let(onLink)
                    }
                }
            }
        }.onFailure { AppLog.w(TAG, "link listener not started", it) }
    }

    fun installMacHandler(onLink: (String) -> Unit) {
        if (!isMac) return
        runCatching {
            Desktop.getDesktop().setOpenURIHandler { event -> linkIn(arrayOf(event.uri.toString()))?.let(onLink) }
        }
    }

    fun registerSchemes() {
        val exe = appPath ?: return
        val marker = File(dataDir(), "url-schemes.registered")
        if (marker.isFile && marker.readText() == exe) return
        val done = when {
            isWindows -> registerWindows(exe)
            isMac -> true
            else -> registerLinux(exe)
        }
        if (done) runCatching { marker.parentFile.mkdirs(); marker.writeText(exe) }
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
            |Exec="$exe" %u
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

    private fun endpointFile() = File(dataDir(), "instance.lock")

    private fun dataDir(): File {
        val home = File(System.getProperty("user.home"))
        return when {
            isWindows -> File(System.getenv("APPDATA")?.let(::File) ?: File(home, "AppData/Roaming"), APP_DIR_NAME)
            isMac -> File(home, "Library/Application Support/$APP_DIR_NAME")
            else -> File(System.getenv("XDG_DATA_HOME")?.takeIf { it.isNotBlank() }?.let(::File) ?: File(home, ".local/share"), APP_DIR_NAME)
        }
    }
}
