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

    private fun corner(monitor: String, pinned: Boolean = false) = hyprlandCorner(
        """[{"address": "0x1f", "pid": 10, "title": "PiP", "monitor": 1, "pinned": $pinned}]""",
        """[{"id": 0, "x": 0, "y": 0, "width": 800, "height": 600, "scale": 1}, $monitor]""",
        pid = 10, title = "PiP", width = 400, height = 200,
    )

    @Test
    fun pictureInPictureGoesToTheCornerOfItsMonitor() {
        val plain = corner("""{"id": 1, "x": 1920, "y": 0, "width": 1920, "height": 1080, "scale": 1.00, "transform": 0, "reserved": [60, 10, 10, 20]}""")
        assertEquals(HyprlandCorner("0x1f", false, 1920 + 1920 - 10 - 400 - 16, 1080 - 20 - 200 - 16, 400, 200), plain)
        val turned = corner("""{"id": 1, "x": 0, "y": 0, "width": 3840, "height": 2160, "scale": 1.50, "transform": 1}""")
        assertEquals(1440 - 400 - 16 to 2560 - 200 - 16, turned?.let { it.x to it.y })
        assertNull(corner("""{"id": 2}"""))
    }

    @Test
    fun theKeyboardGoesBackToTheWindowThatHadIt() {
        fun before(workspace: String, pipHasIt: Boolean = true) = hyprlandTypingBefore(
            """[
                {"address": "0x1", "focusHistoryID": ${if (pipHasIt) 0 else 2}, "workspace": {"name": "4"}},
                {"address": "0x2", "focusHistoryID": 1, "workspace": {"name": "$workspace"}}
            ]""",
            monitors, pictureInPicture = "0x1",
        )
        assertEquals("0x2", before("gaming"))
        assertNull(before("9"))
        assertNull(before("gaming", pipHasIt = false))
    }

    @Test
    fun aPinnedWindowIsNotPinnedAgain() {
        val corner = HyprlandCorner("0x1f", pinned = false, x = 1, y = 2, width = 400, height = 200)
        assertEquals(
            listOf("setfloating address:0x1f", "resizewindowpixel exact 400 200,address:0x1f", "movewindowpixel exact 1 2,address:0x1f", "pin address:0x1f"),
            hyprlandPlacing(corner).map { it.classic },
        )
        assertEquals("window.move({ x = 1, y = 2, window = 'address:0x1f' })", hyprlandPlacing(corner)[2].lua)
        assertEquals(3, hyprlandPlacing(corner.copy(pinned = true)).size)
    }
}
