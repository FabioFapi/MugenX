package com.rix.mugenx.feature.settings.extensions

import com.rix.mugenx.core.data.CatalogEntry
import com.rix.mugenx.core.data.ExtensionEntry
import com.rix.mugenx.core.data.ExtensionFormat
import com.rix.mugenx.core.data.PluginUpdate
import com.rix.mugenx.core.database.InstalledPluginEntity
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ExtensionFiltersTest {

    private val repoA = "https://a.example/repo.json"
    private val repoB = "https://b.example/repo.json"

    private fun entry(
        id: String,
        name: String = id,
        language: String? = null,
        types: List<String> = emptyList(),
        format: ExtensionFormat = ExtensionFormat.NATIVE,
        nsfw: Boolean = false,
        version: String? = "1",
    ) = ExtensionEntry(
        id = id,
        displayName = name,
        language = language,
        contentTypes = types,
        format = format,
        nsfw = nsfw,
        version = version,
    )

    private fun offered(repo: String, entry: ExtensionEntry) = CatalogEntry(repo, repo, entry)

    private fun installedFrom(repo: String, id: String, name: String = id, version: String? = "1") = InstalledPluginEntity(
        providerId = id,
        displayName = name,
        repositoryUrl = repo,
        downloadUrl = "https://x/$id.jar",
        entryClassName = "X",
        localFilePath = "/tmp/$id.jar",
        enabled = true,
        installedAtEpochMillis = 0,
        version = version,
    )

    @Test
    fun repositoryPageSplitsInstalledFromAvailableAndSortsByName() {
        val catalog = listOf(
            offered(repoA, entry("zeta", "Zeta")),
            offered(repoA, entry("alpha", "alpha")),
            offered(repoA, entry("mid", "Mid")),
            offered(repoB, entry("other", "Other")),
        )
        val sections = buildPluginSections(repoA, listOf(installedFrom(repoA, "mid", "Mid")), catalog, emptyList())

        assertEquals(listOf("mid"), sections.installed.map { it.plugin.providerId })
        assertEquals(listOf("alpha", "zeta"), sections.available.map { it.entry.id })
        assertEquals(3, sections.offered)
    }

    @Test
    fun pluginInstalledFromAnotherRepositoryCountsAsInstalledWhereOffered() {
        val catalog = listOf(offered(repoA, entry("shared")), offered(repoB, entry("shared")))
        val sections = buildPluginSections(repoB, listOf(installedFrom(repoA, "shared")), catalog, emptyList())

        assertEquals(listOf("shared"), sections.installed.map { it.plugin.providerId })
        assertTrue(sections.available.isEmpty())
        assertEquals(repoB, sections.installed.single().catalog?.repositoryUrl)
    }

    @Test
    fun pluginOfARemovedRepositoryOnlyAppearsInInstalledPlugins() {
        val installed = listOf(installedFrom("https://gone.example/repo.json", "orphan"))
        val catalog = listOf(offered(repoA, entry("alpha")))

        assertTrue(buildPluginSections(repoA, installed, catalog, emptyList()).installed.isEmpty())
        val all = buildPluginSections(null, installed, catalog, emptyList())
        assertEquals(listOf("orphan"), all.installed.map { it.plugin.providerId })
        assertNull(all.installed.single().catalog)
        assertTrue(all.available.isEmpty())
    }

    @Test
    fun installedItemCarriesItsUpdate() {
        val newer = entry("alpha", version = "2")
        val plugin = installedFrom(repoA, "alpha", version = "1")
        val update = PluginUpdate(plugin, repoA, newer)
        val sections = buildPluginSections(repoA, listOf(plugin), listOf(offered(repoA, newer)), listOf(update))

        assertEquals(update, sections.installed.single().update)
    }

    @Test
    fun languageAndTypeFiltersCanPickSeveralValues() {
        val catalog = listOf(
            offered(repoA, entry("it-anime", language = "it", types = listOf("anime"))),
            offered(repoA, entry("en-anime", language = "EN", types = listOf("Anime"))),
            offered(repoA, entry("fr-movie", language = "fr", types = listOf("movies"))),
            offered(repoA, entry("no-lang")),
        )
        val all = buildPluginSections(repoA, emptyList(), catalog, emptyList())

        val languages = all.filteredBy(ExtensionFilters(languages = setOf("it", "en")))
        assertEquals(listOf("en-anime", "it-anime"), languages.available.map { it.entry.id })

        val types = all.filteredBy(ExtensionFilters(contentTypes = setOf("anime")))
        assertEquals(listOf("en-anime", "it-anime"), types.available.map { it.entry.id })

        val both = all.filteredBy(ExtensionFilters(languages = setOf("it"), contentTypes = setOf("anime")))
        assertEquals(listOf("it-anime"), both.available.map { it.entry.id })

        assertEquals(4, all.filteredBy(ExtensionFilters()).available.size)
    }

    @Test
    fun statusFilterKeepsTheRightSection() {
        val newer = entry("up", version = "2")
        val upPlugin = installedFrom(repoA, "up", version = "1")
        val catalog = listOf(offered(repoA, newer), offered(repoA, entry("ok")), offered(repoA, entry("new")))
        val all = buildPluginSections(
            repoA,
            listOf(upPlugin, installedFrom(repoA, "ok")),
            catalog,
            listOf(PluginUpdate(upPlugin, repoA, newer)),
        )

        val installedOnly = all.filteredBy(ExtensionFilters(status = PluginStatusFilter.INSTALLED))
        assertEquals(2, installedOnly.installed.size)
        assertTrue(installedOnly.available.isEmpty())

        val notInstalled = all.filteredBy(ExtensionFilters(status = PluginStatusFilter.NOT_INSTALLED))
        assertTrue(notInstalled.installed.isEmpty())
        assertEquals(listOf("new"), notInstalled.available.map { it.entry.id })

        val withUpdates = all.filteredBy(ExtensionFilters(status = PluginStatusFilter.UPDATES))
        assertEquals(listOf("up"), withUpdates.installed.map { it.plugin.providerId })
        assertTrue(withUpdates.available.isEmpty())
    }

    @Test
    fun formatAndAdultFilters() {
        val catalog = listOf(
            offered(repoA, entry("apk", format = ExtensionFormat.APK)),
            offered(repoA, entry("native")),
            offered(repoA, entry("adult", nsfw = true)),
        )
        val all = buildPluginSections(repoA, emptyList(), catalog, emptyList())

        assertEquals(listOf("apk"), all.filteredBy(ExtensionFilters(formats = setOf(ExtensionFormat.APK))).available.map { it.entry.id })
        assertEquals(listOf("apk", "native"), all.filteredBy(ExtensionFilters(showNsfw = false)).available.map { it.entry.id })
    }

    @Test
    fun searchMatchesNameIdDescriptionAndAuthor() {
        val catalog = listOf(
            offered(repoA, entry("one", "Crunchy Source").copy(author = "Someone")),
            offered(repoA, entry("two", "Other").copy(description = "streams from crunchy")),
            offered(repoA, entry("three", "Nothing")),
        )
        val all = buildPluginSections(repoA, emptyList(), catalog, emptyList())

        assertEquals(listOf("one", "two"), all.filteredBy(ExtensionFilters(query = "  CRUNCHY ")).available.map { it.entry.id })
        assertEquals(listOf("one"), all.filteredBy(ExtensionFilters(query = "someone")).available.map { it.entry.id })
    }

    @Test
    fun filtersThatCannotBeCheckedLeaveOutAPluginTheCatalogNoLongerLists() {
        val orphan = installedFrom("https://gone.example/repo.json", "orphan", "Orphan")
        val all = buildPluginSections(null, listOf(orphan), emptyList(), emptyList())

        assertEquals(1, all.filteredBy(ExtensionFilters(query = "orph")).installed.size)
        assertTrue(all.filteredBy(ExtensionFilters(languages = setOf("it"))).installed.isEmpty())
    }

    @Test
    fun filterOptionsListTheValuesOfThePage() {
        val catalog = listOf(
            offered(repoA, entry("a", language = "it", types = listOf("anime", "Movies"))),
            offered(repoA, entry("b", language = "EN", types = listOf("ANIME"), format = ExtensionFormat.APK, nsfw = true)),
            offered(repoA, entry("c", language = "all")),
        )
        val options = filterOptionsOf(buildPluginSections(repoA, emptyList(), catalog, emptyList()))

        assertEquals(listOf("all", "en", "it"), options.languages)
        assertEquals(listOf("anime", "Movies"), options.contentTypes)
        assertEquals(listOf(ExtensionFormat.NATIVE, ExtensionFormat.APK), options.formats)
        assertTrue(options.hasNsfw)
    }

    @Test
    fun activeCountIgnoresSearchAndClearedKeepsIt() {
        val filters = ExtensionFilters(
            query = "x",
            languages = setOf("it", "en"),
            status = PluginStatusFilter.UPDATES,
            showNsfw = false,
        )
        assertEquals(4, filters.activeCount)
        assertEquals(ExtensionFilters(query = "x"), filters.cleared())
        assertEquals(0, filters.cleared().activeCount)
    }

    @Test
    fun repositorySummariesCountOfferedInstalledAndUpdates() {
        val newer = entry("a", version = "2")
        val plugin = installedFrom(repoA, "a", version = "1")
        val summaries = repositorySummaries(
            repositoryUrls = listOf(repoA, repoB),
            installed = listOf(plugin),
            catalog = listOf(offered(repoA, newer), offered(repoA, entry("b")), offered(repoB, entry("c"))),
            updates = listOf(PluginUpdate(plugin, repoA, newer)),
        )

        assertEquals(RepositorySummary(offered = 2, installed = 1, updates = 1), summaries[repoA])
        assertEquals(RepositorySummary(offered = 1, installed = 0, updates = 0), summaries[repoB])
    }

    @Test
    fun withoutAdultContentMarkedPluginsAreLeftOut() {
        val catalog = listOf(offered(repoA, entry("listed", nsfw = true)), offered(repoA, entry("free", nsfw = true)), offered(repoA, entry("safe")))
        val installed = listOf(installedFrom(repoA, "listed"), installedFrom(repoA, "marked").copy(nsfw = true), installedFrom(repoA, "plain"))
        val sections = buildPluginSections(repoA, installed, catalog, emptyList()).withoutAdult()

        assertEquals(listOf("plain"), sections.installed.map { it.plugin.providerId })
        assertEquals(listOf("safe"), sections.available.map { it.entry.id })
        assertEquals(false, filterOptionsOf(sections).hasNsfw)
    }
}
