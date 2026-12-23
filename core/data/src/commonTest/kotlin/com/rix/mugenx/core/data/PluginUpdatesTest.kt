package com.rix.mugenx.core.data

import com.rix.mugenx.core.database.InstalledPluginEntity
import com.rix.mugenx.core.providerapi.PROVIDER_API_VERSION
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.test.Test

/**
 * JVM tests of the plugin version comparison and of how installed plugins are matched with
 * the repository catalog to find the available updates.
 */

class PluginUpdatesTest {

    @Test
    fun `le versioni si confrontano per parti numeriche`() {
        assertTrue(PluginVersions.compare("1.10", "1.9") > 0)
        assertTrue(PluginVersions.compare("2", "11") < 0)
        assertEquals(0, PluginVersions.compare("1.0", "1"))
        assertEquals(0, PluginVersions.compare("v1.2.0", "1.2"))
        assertTrue(PluginVersions.compare("1.0.0-beta", "1.0.0") < 0)
        assertTrue(PluginVersions.compare("1.0.1", "1.0.0-beta") > 0)
    }

    @Test
    fun `isNewer gestisce versioni mancanti`() {
        assertTrue(PluginVersions.isNewer("12", "11"))
        assertFalse(PluginVersions.isNewer("11", "11"))
        assertFalse(PluginVersions.isNewer("10", "11"))
        assertTrue(PluginVersions.isNewer("1", null))
        assertFalse(PluginVersions.isNewer(null, "1"))
        assertFalse(PluginVersions.isNewer("", null))
    }

    @Test
    fun `aggiornamenti solo per voci native compatibili e piu recenti`() {
        val installed = listOf(
            installed("a", "1.0", repo = "r1"),
            installed("b", "2.0", repo = "r1"),
            installed("c", "1.0", repo = "r1"),
            installed("d", null, repo = "r2"),
        )
        val catalog = listOf(
            CatalogEntry("r1", "R1", entry("a", "1.1")),
            CatalogEntry("r1", "R1", entry("b", "2.0")),
            CatalogEntry("r1", "R1", entry("c", "5.0", apiVersion = PROVIDER_API_VERSION + 1)),
            CatalogEntry("r2", "R2", entry("d", "3")),
        )
        val updates = findPluginUpdates(installed, catalog)
        assertEquals(listOf("a", "d"), updates.map { it.entry.id })
        assertEquals("r2", updates.last().repositoryUrl)
    }

    @Test
    fun `si preferisce la repository da cui il plugin e stato installato`() {
        val catalog = listOf(
            CatalogEntry("other", "Other", entry("a", "9")),
            CatalogEntry("r1", "R1", entry("a", "2")),
        )
        val update = findPluginUpdates(listOf(installed("a", "1", repo = "r1")), catalog).single()
        assertEquals("r1", update.repositoryUrl)
        assertEquals("2", update.entry.version)
    }

    private fun installed(id: String, version: String?, repo: String) = InstalledPluginEntity(
        providerId = id,
        displayName = id,
        repositoryUrl = repo,
        downloadUrl = "https://example.org/$id.jar",
        entryClassName = "x.$id",
        localFilePath = "/plugins/$id.jar",
        enabled = true,
        installedAtEpochMillis = 0,
        version = version,
    )

    private fun entry(id: String, version: String, apiVersion: Int = PROVIDER_API_VERSION) = ExtensionEntry(
        id = id,
        displayName = id,
        downloadUrl = "https://example.org/$id.jar",
        desktopDownloadUrl = "https://example.org/$id-jvm.jar",
        entryClass = "x.$id",
        version = version,
        apiVersion = apiVersion,
    )
}
