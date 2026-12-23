package com.rix.mugenx.desktop

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Answers cut down from Hyprland 0.57 (named workspaces have no id) and earlier versions. */
class HyprlandWorkspacesTest {
    private val monitors = """[
        {"id": 0, "activeWorkspace": {"address": "4", "id": 4, "type": "normal", "name": "4"}, "specialWorkspace": {"address": "", "name": ""}},
        {"id": 1, "activeWorkspace": {"address": "gaming", "name": "gaming"}, "specialWorkspace": {"id": -98, "name": "special:music"}}
    ]"""

    private fun shows(workspace: String, title: String = "MugenX", pid: Long = 10, mapped: Boolean = true): Boolean? {
        val clients = """[
            {"mapped": true, "workspace": {"id": 4, "name": "4"}, "title": "MugenX", "pid": 99},
            {"mapped": $mapped, "workspace": $workspace, "title": "$title", "pid": 10}
        ]"""
        return hyprlandShows(clients, monitors, pid, "MugenX")
    }

    @Test
    fun aWorkspaceOnAnyMonitorIsShown() {
        assertEquals(true, shows("""{"id": 4, "name": "4"}"""))
        assertEquals(true, shows("""{"address": "gaming", "name": "gaming"}"""))
        assertEquals(true, shows("""{"id": -98, "name": "special:music"}"""))
    }

    @Test
    fun theOthersAreNot() {
        assertEquals(false, shows("""{"id": 5, "name": "5"}"""))
        assertEquals(false, shows("""{"id": -97, "name": "special:other"}"""))
    }

    @Test
    fun withoutTheWindowItIsUnknown() {
        assertNull(shows("""{"id": 5, "name": "5"}""", title = "Picture-in-Picture"))
        assertNull(shows("""{"id": 5, "name": "5"}""", pid = 11))
        assertNull(shows("""{"id": 5, "name": "5"}""", mapped = false))
        assertNull(shows("""{"name": ""}"""))
    }
}
