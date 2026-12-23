package com.rix.mugenx.core.data

import com.rix.mugenx.core.common.PlatformKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json

class ExtensionEntryTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun androidOnlyEntryIsNotInstallableOnDesktop() {
        val entry = ExtensionEntry(id = "a", displayName = "A", downloadUrl = "https://x/a.jar", entryClass = "x.A")
        assertTrue(entry.isInstallableOn(PlatformKind.ANDROID))
        assertFalse(entry.isInstallableOn(PlatformKind.DESKTOP))
        assertTrue(entry.isAndroidOnlyOn(PlatformKind.DESKTOP))
        assertFalse(entry.isAndroidOnlyOn(PlatformKind.ANDROID))
        assertNull(entry.downloadUrlFor(PlatformKind.DESKTOP))
    }

    @Test
    fun desktopUsesDesktopDownloadUrl() {
        val entry = ExtensionEntry(
            id = "a", displayName = "A", entryClass = "x.A",
            downloadUrl = "https://x/a.jar", desktopDownloadUrl = "https://x/a-jvm.jar",
        )
        assertEquals("https://x/a.jar", entry.downloadUrlFor(PlatformKind.ANDROID))
        assertEquals("https://x/a-jvm.jar", entry.downloadUrlFor(PlatformKind.DESKTOP))
        assertFalse(entry.isAndroidOnlyOn(PlatformKind.DESKTOP))
    }

    @Test
    fun apkEntryInstallsTheSameApkOnDesktop() {
        val entry = ExtensionEntry(
            id = "a", displayName = "A", format = ExtensionFormat.APK,
            downloadUrl = "https://x/a.apk", extensionLib = "16",
        )
        assertEquals("https://x/a.apk", entry.downloadUrlFor(PlatformKind.DESKTOP))
        assertTrue(entry.isInstallableOn(PlatformKind.DESKTOP))
        assertFalse(entry.isAndroidOnlyOn(PlatformKind.DESKTOP))
    }

    @Test
    fun entryWithoutFilesIsNotAndroidOnly() {
        val entry = ExtensionEntry(id = "a", displayName = "A", entryClass = "x.A")
        assertFalse(entry.isAndroidOnlyOn(PlatformKind.DESKTOP))
    }

    @Test
    fun manifestFieldIsOptional() {
        val old = json.decodeFromString<ExtensionEntry>("""{"id":"a","displayName":"A","downloadUrl":"u","entryClass":"x.A"}""")
        assertNull(old.desktopDownloadUrl)
        val new = json.decodeFromString<ExtensionEntry>(
            """{"id":"a","displayName":"A","downloadUrl":"u","desktopDownloadUrl":"d","entryClass":"x.A"}""",
        )
        assertEquals("d", new.desktopDownloadUrl)
    }
}
