package com.rix.mugenx.desktop

import kotlin.test.Test
import kotlin.test.assertEquals

class LinuxToolkitTest {
    private fun prefers(desktop: String, choice: String? = null, display: String? = "wayland-0", socket: Boolean = true) =
        LinuxToolkit.prefersWayland(
            buildMap {
                put("XDG_RUNTIME_DIR", "/run/user/1")
                put("XDG_CURRENT_DESKTOP", desktop)
                display?.let { put("WAYLAND_DISPLAY", it) }
                choice?.let { put("MUGENX_WAYLAND", it) }
            },
        ) { socket && it.toString() == "/run/user/1/wayland-0" }

    @Test
    fun waylandSessionsUseWaylandExceptGnome() {
        assertEquals(true, prefers("KDE"))
        assertEquals(true, prefers("Hyprland"))
        assertEquals(false, prefers("GNOME"))
        assertEquals(false, prefers("ubuntu:GNOME"))
    }

    @Test
    fun theUserHasTheLastWord() {
        assertEquals(false, prefers("KDE", choice = "0"))
        assertEquals(true, prefers("GNOME", choice = "1"))
    }

    @Test
    fun withoutACompositorItIsX11() {
        assertEquals(false, prefers("KDE", display = null))
        assertEquals(false, prefers("KDE", socket = false))
        assertEquals(false, prefers("KDE", choice = "1", socket = false))
    }
}
