@file:Suppress("FunctionName")

package com.rix.mugenx.desktop

import com.rix.mugenx.core.common.AppLog
import com.rix.mugenx.core.common.linux.LinuxSessionBus
import java.awt.Frame
import java.awt.Window
import java.nio.file.Files
import java.nio.file.Path
import org.freedesktop.dbus.annotations.DBusInterfaceName
import org.freedesktop.dbus.connections.impl.DBusConnection
import org.freedesktop.dbus.interfaces.DBusInterface

/**
 * Plasma's virtual desktops for the app's Wayland windows. Wayland tells a window neither on which
 * desktop it is nor lets it stay above the others, so a small KWin script does it: it reports
 * whether the main window is on the current desktop, and puts picture-in-picture in the corner,
 * above the other windows and on every desktop, and gives the keyboard back to the window that had it
 * when picture-in-picture takes it. The script lives as long as the app: it is
 * unloaded on exit, and one left behind by a crash is replaced at the next start.
 */
internal class KWinWorkspaces private constructor(private val bus: DBusConnection) : Workspaces {
    @Volatile private var mainOnCurrent: Boolean? = null

    override fun isOnCurrent(window: Window): Boolean? =
        if ((window as? Frame)?.title == PIP_TITLE) true else mainOnCurrent

    private inner class Listener : KWinReports {
        override fun getObjectPath(): String = REPORT_PATH
        override fun MainWindow(onCurrent: Boolean) {
            mainOnCurrent = onCurrent
        }
    }

    private fun start(folder: Path) {
        bus.exportObject(REPORT_PATH, Listener())
        val file = Files.createDirectories(folder).resolve("kwin-windows.js")
        Files.writeString(file, kwinScript(bus.uniqueName, ProcessHandle.current().pid()))
        val scripting = bus.getRemoteObject(KWIN, "/Scripting", KWinScripting::class.java)
        scripting.unloadScript(SCRIPT_NAME)
        check(scripting.loadScript(file.toString(), SCRIPT_NAME) >= 0) { "KWin did not load the script" }
        scripting.start()
        Runtime.getRuntime().addShutdownHook(Thread { runCatching { scripting.unloadScript(SCRIPT_NAME) } })
    }

    companion object {
        private const val KWIN = "org.kde.KWin"
        private const val SCRIPT_NAME = "com.rix.mugenx.windows"
        private const val REPORT_PATH = "/com/rix/mugenx/windows"

        fun start(folder: Path): KWinWorkspaces? {
            val bus = LinuxSessionBus.connection?.takeIf { LinuxSessionBus.hasOwner(KWIN) } ?: return null
            return runCatching { KWinWorkspaces(bus).apply { start(folder) } }
                .onFailure { AppLog.w("KWinWorkspaces", "KWin script not started", it) }
                .getOrNull()
        }

        /** Inside a Flatpak the app has another process number, so there the windows are known by title alone. */
        internal fun kwinScript(client: String, pid: Long, sandboxed: Boolean = Files.exists(Path.of("/.flatpak-info"))): String = """
            const mine = (w) => w && w.normalWindow && ($sandboxed || w.pid === $pid);
            const isMain = (w) => mine(w) && w.caption === "$MAIN_TITLE";
            const isPip = (w) => mine(w) && w.caption === "$PIP_TITLE";
            const onCurrent = (w) => w.onAllDesktops || w.desktops.some((d) => d.id === workspace.currentDesktop.id);
            let typing = null;
            function activated(w) {
                if (!isPip(w)) {
                    typing = w;
                } else if (typing && onCurrent(typing) && !typing.minimized) {
                    workspace.activeWindow = typing;
                }
            }
            function report() {
                const main = workspace.windowList().find(isMain);
                if (main) callDBus("$client", "$REPORT_PATH", "$REPORT_INTERFACE", "MainWindow", onCurrent(main));
            }
            function added(w) {
                if (isPip(w)) {
                    const area = workspace.clientArea(KWin.PlacementArea, w);
                    const size = w.frameGeometry;
                    w.keepAbove = true;
                    w.onAllDesktops = true;
                    w.skipTaskbar = true;
                    w.skipPager = true;
                    w.skipSwitcher = true;
                    w.frameGeometry = {
                        x: area.x + area.width - size.width - $PIP_MARGIN,
                        y: area.y + area.height - size.height - $PIP_MARGIN,
                        width: size.width,
                        height: size.height,
                    };
                } else if (isMain(w)) {
                    w.desktopsChanged.connect(report);
                    report();
                }
            }
            activated(workspace.activeWindow);
            workspace.windowActivated.connect(activated);
            workspace.windowRemoved.connect((w) => { if (w === typing) typing = null; });
            workspace.windowAdded.connect(added);
            workspace.currentDesktopChanged.connect(report);
            workspace.windowList().forEach(added);
        """.trimIndent()
    }
}

private const val REPORT_INTERFACE = "com.rix.mugenx.Windows"

@DBusInterfaceName(REPORT_INTERFACE)
internal interface KWinReports : DBusInterface {
    fun MainWindow(onCurrent: Boolean)
}

@DBusInterfaceName("org.kde.kwin.Scripting")
internal interface KWinScripting : DBusInterface {
    fun loadScript(path: String, name: String): Int
    fun unloadScript(name: String): Boolean
    fun start()
}
