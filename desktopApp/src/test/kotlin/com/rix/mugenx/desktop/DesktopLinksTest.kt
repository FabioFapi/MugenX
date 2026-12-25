package com.rix.mugenx.desktop

import kotlin.test.Test
import kotlin.test.assertEquals

/** Which file the system starts for the app's links, on Linux. */
class DesktopLinksTest {
    private val mounted = "/tmp/.mount_MugenXabc/usr/lib/mugenx/bin/MugenX"

    @Test
    fun anAppImageRegistersItsOwnFile() {
        assertEquals("/home/u/MugenX.AppImage", DesktopLinks.registeredPath(mounted, "/home/u/MugenX.AppImage", "/tmp/.mount_MugenXabc"))
    }

    @Test
    fun theVariablesOfAnotherAppImageAreIgnored() {
        assertEquals("/opt/mugenx/bin/MugenX", DesktopLinks.registeredPath("/opt/mugenx/bin/MugenX", "/home/u/Terminal.AppImage", "/tmp/.mount_Term"))
    }

    @Test
    fun otherPackagesRegisterTheLauncher() {
        assertEquals("/opt/mugenx/bin/MugenX", DesktopLinks.registeredPath("/opt/mugenx/bin/MugenX", null, null))
    }
}
