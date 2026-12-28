package com.rix.mugenx.feature.settings.extensions

import com.rix.mugenx.core.data.CatalogEntry
import com.rix.mugenx.core.data.ExtensionEntry
import com.rix.mugenx.core.data.ExtensionFormat
import com.rix.mugenx.core.data.PluginUpdate
import com.rix.mugenx.core.database.InstalledPluginEntity

/**
 * The plugin lists of the Extensions pages, as plain data: what a repository (or the whole
 * "Installed plugins" page) shows in its Installed and Available sections, and the filters of the
 * filter sheet that narrow them down. No Compose here, so the rules can be tested.
 *
 * An installed plugin belongs to a repository page when it was installed from that repository or
 * when the repository offers the same plugin (it is then shown as installed there too). A plugin
 * installed from a repository that was later removed only appears in "Installed plugins". Without
 * 18+ content the adult plugins are left out of both sections, before any filter.
 */

enum class PluginStatusFilter { ALL, INSTALLED, NOT_INSTALLED, UPDATES }

data class ExtensionFilters(
    val query: String = "",
    val languages: Set<String> = emptySet(),
    val contentTypes: Set<String> = emptySet(),
    val formats: Set<ExtensionFormat> = emptySet(),
    val status: PluginStatusFilter = PluginStatusFilter.ALL,
    val showNsfw: Boolean = true,
) {
    val activeCount: Int
        get() = languages.size + contentTypes.size + formats.size +
            (if (status != PluginStatusFilter.ALL) 1 else 0) + (if (showNsfw) 0 else 1)

    fun cleared(): ExtensionFilters = ExtensionFilters(query = query)
}

data class InstalledItem(
    val plugin: InstalledPluginEntity,
    val catalog: CatalogEntry?,
    val update: PluginUpdate?,
)

data class PluginSections(
    val installed: List<InstalledItem> = emptyList(),
    val available: List<CatalogEntry> = emptyList(),
    val offered: Int = 0,
) {
    val size: Int get() = installed.size + available.size
}

data class FilterOptions(
    val languages: List<String> = emptyList(),
    val contentTypes: List<String> = emptyList(),
    val formats: List<ExtensionFormat> = emptyList(),
    val hasNsfw: Boolean = false,
)

fun buildPluginSections(
    repositoryUrl: String?,
    installed: List<InstalledPluginEntity>,
    catalog: List<CatalogEntry>,
    updates: List<PluginUpdate>,
): PluginSections {
    val updatesById = updates.associateBy { it.entry.id }
    val catalogById = catalog.groupBy { it.entry.id }
    val offered = if (repositoryUrl == null) {
        emptyList()
    } else {
        catalog.filter { it.repositoryUrl == repositoryUrl }.distinctBy { it.entry.id }
    }
    val offeredIds = offered.mapTo(HashSet()) { it.entry.id }
    val installedIds = installed.mapTo(HashSet()) { it.providerId }

    val items = installed
        .filter { repositoryUrl == null || it.repositoryUrl == repositoryUrl || it.providerId in offeredIds }
        .map { plugin ->
            val candidates = catalogById[plugin.providerId].orEmpty()
            val entry = candidates.firstOrNull { it.repositoryUrl == repositoryUrl }
                ?: candidates.firstOrNull { it.repositoryUrl == plugin.repositoryUrl }
                ?: candidates.firstOrNull()
            InstalledItem(plugin, entry, updatesById[plugin.providerId])
        }
        .sortedBy { it.plugin.displayName.lowercase() }
    val available = offered
        .filter { it.entry.id !in installedIds }
        .sortedBy { it.entry.displayName.lowercase() }
    return PluginSections(installed = items, available = available, offered = offered.size)
}

fun PluginSections.withoutAdult(): PluginSections = copy(
    installed = installed.filterNot { it.plugin.nsfw || it.catalog?.entry?.nsfw == true },
    available = available.filterNot { it.entry.nsfw },
)

fun PluginSections.filteredBy(filters: ExtensionFilters): PluginSections {
    val keepInstalled = filters.status != PluginStatusFilter.NOT_INSTALLED
    val keepAvailable = filters.status == PluginStatusFilter.ALL || filters.status == PluginStatusFilter.NOT_INSTALLED
    return copy(
        installed = if (!keepInstalled) {
            emptyList()
        } else {
            installed.filter { item ->
                (filters.status != PluginStatusFilter.UPDATES || item.update != null) &&
                    matches(filters, item.plugin.displayName, item.plugin.providerId, item.catalog?.entry)
            }
        },
        available = if (!keepAvailable) {
            emptyList()
        } else {
            available.filter { matches(filters, it.entry.displayName, it.entry.id, it.entry) }
        },
    )
}

private fun matches(filters: ExtensionFilters, name: String, id: String, entry: ExtensionEntry?): Boolean {
    val query = filters.query.trim()
    if (query.isNotEmpty()) {
        val fields = listOfNotNull(name, id, entry?.description, entry?.author)
        if (fields.none { it.contains(query, ignoreCase = true) }) return false
    }
    if (filters.languages.isNotEmpty() && entry?.language?.lowercase() !in filters.languages) return false
    if (filters.contentTypes.isNotEmpty() && entry?.contentTypes?.any { it.lowercase() in filters.contentTypes } != true) return false
    if (filters.formats.isNotEmpty() && entry?.format !in filters.formats) return false
    if (!filters.showNsfw && entry?.nsfw != false) return false
    return true
}

fun filterOptionsOf(sections: PluginSections): FilterOptions {
    val entries = sections.installed.mapNotNull { it.catalog?.entry } + sections.available.map { it.entry }
    return FilterOptions(
        languages = entries.mapNotNull { it.language?.takeIf(String::isNotBlank)?.lowercase() }.distinct().sorted(),
        contentTypes = entries.flatMap { it.contentTypes }.filter { it.isNotBlank() }.distinctBy { it.lowercase() }.sortedBy { it.lowercase() },
        formats = entries.map { it.format }.distinct().sorted(),
        hasNsfw = entries.any { it.nsfw },
    )
}

data class RepositorySummary(val offered: Int, val installed: Int, val updates: Int)

fun repositorySummaries(
    repositoryUrls: List<String>,
    installed: List<InstalledPluginEntity>,
    catalog: List<CatalogEntry>,
    updates: List<PluginUpdate>,
): Map<String, RepositorySummary> = repositoryUrls.associateWith { url ->
    val sections = buildPluginSections(url, installed, catalog, updates)
    RepositorySummary(
        offered = sections.offered,
        installed = sections.installed.size,
        updates = sections.installed.count { it.update != null },
    )
}
