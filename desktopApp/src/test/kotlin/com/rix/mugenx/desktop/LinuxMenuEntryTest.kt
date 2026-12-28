package com.rix.mugenx.desktop

import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The entry the AppImage adds to the applications menu. */
class LinuxMenuEntryTest {
    private val root = Files.createTempDirectory("menu").toFile()
    private val dataHome = File(root, "share")
    private val system = File(root, "system")
    private val mount = File(root, "mount").apply { mkdirs() }
    private val menu = LinuxMenuEntry(dataHome, listOf(system), File(dataHome, "MugenX"))
    private val entry = File(dataHome, "applications/${LinuxMenuEntry.FILE_NAME}")

    init {
        File(mount, "mugenx.desktop").writeText("[Desktop Entry]\nName=MugenX\nExec=mugenx %U\nIcon=mugenx\nMimeType=x-scheme-handler/mugenx;\n")
        File(mount, "mugenx.png").writeText("icon")
    }

    private fun other(dir: File, text: String) = File(dir, "applications/other.desktop").apply { parentFile.mkdirs(); writeText("[Desktop Entry]\n$text\n") }

    @AfterTest
    fun clean() {
        root.deleteRecursively()
    }

    @Test
    fun theEntryStartsTheAppImageWithAnIconThatStays() {
        assertTrue(menu.register("/home/u/My Apps/MugenX.AppImage", mount))
        val icon = File(dataHome, "MugenX/icon.png")
        assertEquals(
            "[Desktop Entry]\nName=MugenX\nExec=\"/home/u/My Apps/MugenX.AppImage\" %U\nTryExec=/home/u/My Apps/MugenX.AppImage\nIcon=${icon.path}\n",
            entry.readText(),
        )
        assertEquals("icon", icon.readText())
    }

    @Test
    fun aRemovedEntryComesBackOnlyWhenTheAppImageIsMoved() {
        menu.register("/a/MugenX.AppImage", mount)
        entry.delete()
        assertFalse(menu.register("/a/MugenX.AppImage", mount))
        assertFalse(entry.exists())
        assertTrue(menu.register("/b/MugenX.AppImage", mount))
        assertContains(entry.readText(), "TryExec=/b/MugenX.AppImage")
    }

    @Test
    fun anotherEntryForTheSameAppImageIsEnough() {
        menu.register("/a/MugenX.AppImage", mount)
        other(system, "Exec=/b/MugenX.AppImage %U")
        assertFalse(menu.register("/b/MugenX.AppImage", mount))
        assertFalse(entry.exists())
    }

    @Test
    fun hiddenEntriesAndOtherAppsDoNotCount() {
        other(dataHome, "Exec=\"/a/MugenX.AppImage\" %u\nNoDisplay=true")
        other(system, "Exec=/a/Other.AppImage")
        assertTrue(menu.register("/a/MugenX.AppImage", mount))
    }

    @Test
    fun specialCharactersInThePathAreEscaped() {
        assertEquals("\"/a/50%% \\\\\$x.AppImage\"", LinuxMenuEntry.execPath("/a/50% \$x.AppImage"))
    }
}
