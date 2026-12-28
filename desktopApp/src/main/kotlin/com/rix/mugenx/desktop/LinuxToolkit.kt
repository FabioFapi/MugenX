package com.rix.mugenx.desktop

import java.awt.Toolkit
import java.nio.file.Files
import java.nio.file.Path

/**
 * Which windowing system the app uses on Linux. The packaged app has a Java runtime that also
 * speaks Wayland (WLToolkit); it is used in a Wayland session, so that the windows are sharp at
 * any scale and do not need XWayland. Any other Java runtime only has X11.
 *
 * GNOME stays on XWayland: it has no way to ask on which workspace a Wayland window is, nor to
 * keep it above the others, and picture-in-picture needs both. MUGENX_WAYLAND=1 uses Wayland there
 * too, MUGENX_WAYLAND=0 never does. The choice is made before AWT starts, and AWT is started right
 * after it from the main thread, whose class names the windows on X11: the desktop entries
 * (StartupWMClass) find their windows by that name, so Wayland gets the same.
 *
 * The Wayland windows are drawn by the graphics card off screen, with the first OpenGL configuration
 * of the driver: Mesa puts first the ones with 10 bits per color, which do not work there and would
 * leave the drawing to the processor, so they are hidden (allow_rgb10_configs).
 */
internal object LinuxToolkit {
    private const val WAYLAND = "WLToolkit"

    fun choose() {
        if (!isLinuxDesktop()) return
        if (prefersWayland(System.getenv(), { Files.exists(it) }) && hasWaylandToolkit()) {
            System.setProperty(TOOLKIT_PROPERTY, WAYLAND)
            System.setProperty("awt.app.id", WINDOW_CLASS)
            setNativeEnvironment("allow_rgb10_configs", "false")
        }
        Toolkit.getDefaultToolkit()
    }

    val isWayland: Boolean by lazy { isLinuxDesktop() && System.getProperty(TOOLKIT_PROPERTY) == WAYLAND }

    internal fun prefersWayland(environment: Map<String, String>, exists: (Path) -> Boolean): Boolean {
        val display = environment["WAYLAND_DISPLAY"].orEmpty().ifEmpty { return false }
        val socket = Path.of(environment["XDG_RUNTIME_DIR"].orEmpty()).resolve(display)
        if (!exists(socket)) return false
        return when (environment["MUGENX_WAYLAND"]) {
            "0" -> false
            "1" -> true
            else -> environment["XDG_CURRENT_DESKTOP"].orEmpty().split(':').none { it.equals("GNOME", ignoreCase = true) }
        }
    }

    private fun hasWaylandToolkit(): Boolean =
        ModuleLayer.boot().findModule("java.desktop").orElse(null)
            ?.getResourceAsStream("sun/awt/wl/WLToolkit.class")?.use { true } ?: false

    private const val TOOLKIT_PROPERTY = "awt.toolkit.name"
    const val WINDOW_CLASS = "com-rix-mugenx-desktop-MainKt"
}
