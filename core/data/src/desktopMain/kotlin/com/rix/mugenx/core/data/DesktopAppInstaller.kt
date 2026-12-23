package com.rix.mugenx.core.data

import com.rix.mugenx.core.common.AppLog
import com.rix.mugenx.core.data.update.AppInstaller
import java.awt.EventQueue
import java.io.File
import java.util.concurrent.TimeUnit
import okio.Path
import kotlin.system.exitProcess

object DesktopAppExit {
    @Volatile
    var handler: () -> Unit = { exitProcess(0) }
}

/**
 * In-app update of the packaged desktop app. The package to download depends on how the app was
 * installed, found from the native launcher path (system property jpackage.app-path, missing
 * when running from sources: updates are then off):
 *  - Windows: MSI (per-user install, no administrator rights), installed with msiexec /passive;
 *  - macOS: DMG, whose MugenX.app replaces the installed one (the DMG is opened in Finder
 *    when the app folder is not writable);
 *  - Linux: inside an AppImage (APPIMAGE, set by the AppImage runtime) the new AppImage, which
 *    replaces the file in place; inside Flatpak (FLATPAK_ID) the .flatpak bundle, installed on the host with
 *    `flatpak install --reinstall --bundle` through flatpak-spawn (the manifest allows
 *    org.freedesktop.Flatpak); DEB or RPM when the launcher belongs to a system package
 *    (dpkg -S / rpm -qf), installed through pkexec (the system asks for the password); otherwise
 *    the tar.gz archive, which replaces the app folder in place.
 * install writes a small script next to the package that waits for the app to close, installs and
 * starts the new version, launches it detached and closes the app ([DesktopAppExit]). The script
 * output goes to install.log in the same folder. The script does not inherit _JPACKAGE_LAUNCHER,
 * set by the native launcher: with it the restarted app would take itself for already launched and
 * stop. The Flatpak script runs on the host: a process left inside the sandbox would be ended with
 * the app.
 */
class DesktopAppInstaller : AppInstaller {
    private val appPath: File? = System.getProperty("jpackage.app-path")?.let(::File)
    private val os = System.getProperty("os.name").orEmpty().lowercase()
    private val isWindows = os.startsWith("windows")
    private val isMac = os.startsWith("mac")
    private val isLinux = os.startsWith("linux")
    private val flatpakId: String? = System.getenv("FLATPAK_ID")?.takeIf { it.isNotBlank() }
    private val appImage: File? = System.getenv("APPIMAGE")?.takeIf { it.isNotBlank() }?.let(::File)

    override val supported: Boolean = appPath != null && (isWindows || isMac || isLinux)

    override val packageKey: String by lazy {
        when {
            isWindows -> WINDOWS_MSI
            isMac -> MACOS_DMG
            isLinux -> when {
                appImage != null -> LINUX_APPIMAGE
                flatpakId != null -> LINUX_FLATPAK
                appPath != null && ownedBy("dpkg", "-S", appPath.path) -> LINUX_DEB
                appPath != null && ownedBy("rpm", "-qf", appPath.path) -> LINUX_RPM
                else -> LINUX_TAR
            }
            else -> "unsupported"
        }
    }

    override fun install(packageFile: Path) {
        val app = appPath ?: throw UnsupportedOperationException("Not a packaged app")
        val file = packageFile.toFile()
        val dir = file.parentFile
        val log = File(dir, "install.log")
        val pid = ProcessHandle.current().pid()
        val command = if (packageKey == LINUX_FLATPAK) {
            val script = File(dir, "install.sh").apply { writeText(flatpakScript(file, log, flatpakId!!)) }
            listOf("flatpak-spawn", "--host", "/bin/sh", script.path)
        } else if (isWindows) {
            val script = File(dir, "install.ps1").apply { writeText(windowsScript(pid, file, app)) }
            listOf("powershell.exe", "-NoProfile", "-ExecutionPolicy", "Bypass", "-WindowStyle", "Hidden", "-File", script.path)
        } else {
            val body = when (packageKey) {
                MACOS_DMG -> macScript(file, app)
                LINUX_DEB -> linuxPackageScript(file, app, "apt-get install -y", "dpkg -i")
                LINUX_RPM -> linuxPackageScript(file, app, "dnf install -y", "rpm -U --replacepkgs")
                LINUX_APPIMAGE -> appImageScript(file, appImage!!)
                else -> linuxTarScript(file, app)
            }
            val script = File(dir, "install.sh").apply { writeText(unixHeader(pid, log) + body) }
            listOf("/bin/sh", script.path)
        }
        AppLog.d(TAG, "starting $packageKey update: $command")
        ProcessBuilder(command)
            .directory(dir)
            .redirectErrorStream(true)
            .redirectOutput(ProcessBuilder.Redirect.appendTo(log))
            .apply { environment().remove(LAUNCHER_VARIABLE) }
            .start()
        EventQueue.invokeLater { DesktopAppExit.handler() }
    }

    private fun ownedBy(vararg command: String): Boolean = runCatching {
        val process = ProcessBuilder(*command).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start()
        process.waitFor(5, TimeUnit.SECONDS) && process.exitValue() == 0
    }.getOrDefault(false)

    private fun unixHeader(pid: Long, log: File) = """
        |#!/bin/sh
        |# MugenX update: waits for the app (pid $pid) to close, installs, restarts it.
        |exec >>${sh(log.path)} 2>&1
        |echo "update started: ${'$'}(date)"
        |while kill -0 $pid 2>/dev/null; do sleep 0.5; done
        |
    """.trimMargin()

    private fun macScript(dmg: File, app: File): String {
        val bundle = app.parentFile.parentFile.parentFile
        return """
            |BUNDLE=${sh(bundle.path)}
            |DMG=${sh(dmg.path)}
            |if [ ! -w "${'$'}(dirname "${'$'}BUNDLE")" ]; then open "${'$'}DMG"; exit 0; fi
            |MNT=${'$'}(mktemp -d)
            |hdiutil attach -nobrowse -quiet -mountpoint "${'$'}MNT" "${'$'}DMG" || { open "${'$'}DMG"; exit 1; }
            |NEW=${'$'}(ls -d "${'$'}MNT"/*.app | head -n 1)
            |if [ -n "${'$'}NEW" ]; then
            |  rm -rf "${'$'}BUNDLE.old"
            |  if mv "${'$'}BUNDLE" "${'$'}BUNDLE.old"; then
            |    if cp -R "${'$'}NEW" "${'$'}BUNDLE"; then rm -rf "${'$'}BUNDLE.old"; else rm -rf "${'$'}BUNDLE"; mv "${'$'}BUNDLE.old" "${'$'}BUNDLE"; fi
            |  fi
            |fi
            |hdiutil detach -quiet "${'$'}MNT"
            |open "${'$'}BUNDLE"
            |
        """.trimMargin()
    }

    private fun linuxPackageScript(pkg: File, app: File, primary: String, fallback: String): String {
        val tool = primary.substringBefore(' ')
        return """
            |PKG=${sh(pkg.path)}
            |if command -v pkexec >/dev/null 2>&1; then
            |  if command -v $tool >/dev/null 2>&1; then pkexec $primary "${'$'}PKG"; else pkexec $fallback "${'$'}PKG"; fi
            |else
            |  xdg-open "${'$'}PKG"; exit 0
            |fi
            |nohup ${sh(app.path)} >/dev/null 2>&1 &
            |
        """.trimMargin()
    }

    private fun flatpakScript(bundle: File, log: File, appId: String) = """
        |#!/bin/sh
        |# MugenX update (Flatpak): waits for the app to close, installs the bundle, restarts it.
        |exec >>${sh(log.path)} 2>&1
        |echo "update started: ${'$'}(date)"
        |APP=${sh(appId)}
        |BUNDLE=${sh(bundle.path)}
        |while flatpak ps --columns=application 2>/dev/null | grep -qx "${'$'}APP"; do sleep 0.5; done
        |if flatpak info --user "${'$'}APP" >/dev/null 2>&1; then SCOPE=--user; else SCOPE=--system; fi
        |flatpak install "${'$'}SCOPE" -y --noninteractive --reinstall --bundle "${'$'}BUNDLE" || xdg-open "${'$'}(dirname "${'$'}BUNDLE")"
        |nohup flatpak run "${'$'}APP" >/dev/null 2>&1 &
        |
    """.trimMargin()

    private fun appImageScript(newImage: File, current: File) = """
        |TARGET=${sh(current.path)}
        |NEW=${sh(newImage.path)}
        |if [ ! -w "${'$'}(dirname "${'$'}TARGET")" ]; then xdg-open "${'$'}(dirname "${'$'}NEW")"; exit 0; fi
        |if cp "${'$'}NEW" "${'$'}TARGET.new" && chmod +x "${'$'}TARGET.new"; then
        |  mv -f "${'$'}TARGET.new" "${'$'}TARGET"
        |else
        |  rm -f "${'$'}TARGET.new"
        |fi
        |nohup "${'$'}TARGET" >/dev/null 2>&1 &
        |
    """.trimMargin()

    private fun linuxTarScript(archive: File, app: File): String {
        val appDir = app.parentFile.parentFile
        return """
            |APPDIR=${sh(appDir.path)}
            |ARCHIVE=${sh(archive.path)}
            |PARENT=${'$'}(dirname "${'$'}APPDIR")
            |if [ ! -w "${'$'}PARENT" ] || [ ! -w "${'$'}APPDIR" ]; then xdg-open "${'$'}(dirname "${'$'}ARCHIVE")"; exit 0; fi
            |TMP=${'$'}(mktemp -d "${'$'}PARENT/.mugenx-update.XXXXXX")
            |if tar -xzf "${'$'}ARCHIVE" -C "${'$'}TMP" && [ -d "${'$'}TMP/MugenX/bin" ]; then
            |  rm -rf "${'$'}APPDIR.old"
            |  if mv "${'$'}APPDIR" "${'$'}APPDIR.old"; then
            |    if mv "${'$'}TMP/MugenX" "${'$'}APPDIR"; then rm -rf "${'$'}APPDIR.old"; else mv "${'$'}APPDIR.old" "${'$'}APPDIR"; fi
            |  fi
            |fi
            |rm -rf "${'$'}TMP"
            |nohup ${sh(app.path)} >/dev/null 2>&1 &
            |
        """.trimMargin()
    }

    private fun windowsScript(pid: Long, msi: File, app: File) = """
        |# MugenX update: waits for the app (pid $pid) to close, installs, restarts it.
        |Start-Transcript -Append -Path ${ps(File(msi.parentFile, "install.log").path)} | Out-Null
        |Wait-Process -Id $pid -ErrorAction SilentlyContinue
        |${'$'}p = Start-Process -FilePath msiexec.exe -ArgumentList @('/i', '"${msi.path.replace("'", "''")}"', '/passive', '/norestart') -Wait -PassThru
        |"msiexec exit code: " + ${'$'}p.ExitCode
        |Start-Process -FilePath ${ps(app.path)}
        |Stop-Transcript | Out-Null
        |
    """.trimMargin()

    private fun sh(value: String) = "'" + value.replace("'", "'\\''") + "'"

    private fun ps(value: String) = "'" + value.replace("'", "''") + "'"

    companion object {
        private const val LAUNCHER_VARIABLE = "_JPACKAGE_LAUNCHER"
        private const val TAG = "DesktopAppInstaller"
        const val WINDOWS_MSI = "windows-msi"
        const val MACOS_DMG = "macos-dmg"
        const val LINUX_DEB = "linux-deb"
        const val LINUX_RPM = "linux-rpm"
        const val LINUX_TAR = "linux-tar"
        const val LINUX_FLATPAK = "linux-flatpak"
        const val LINUX_APPIMAGE = "linux-appimage"
    }
}
