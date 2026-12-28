package com.rix.mugenx.core.data

import com.rix.mugenx.core.common.ioDispatcher

import com.rix.mugenx.core.database.InstalledPluginEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/**
 * Plugin updates: the catalog of every entry offered by the added repositories, the comparison
 * of installed versions with the ones in the manifests, and the update itself, which reinstalls
 * the plugin through PluginLoader. Only native entries built for a provider API the app still
 * supports, and APK extensions built for a supported library, are offered as updates. Versions
 * are compared part by part ("1.10" is newer than "1.9");
 * a plugin installed before versions were recorded counts as outdated as soon as its manifest
 * declares a version.
 */

data class CatalogEntry(val repositoryUrl: String, val repositoryName: String, val entry: ExtensionEntry)

data class PluginUpdate(val installed: InstalledPluginEntity, val repositoryUrl: String, val entry: ExtensionEntry)

object PluginVersions {
    fun compare(a: String, b: String): Int {
        val left = parts(a)
        val right = parts(b)
        for (i in 0 until maxOf(left.size, right.size)) {
            val l = left.getOrElse(i) { "0" }
            val r = right.getOrElse(i) { "0" }
            val ln = l.toLongOrNull()
            val rn = r.toLongOrNull()
            val result = when {
                ln != null && rn != null -> ln.compareTo(rn)
                ln != null -> 1
                rn != null -> -1
                else -> l.compareTo(r, ignoreCase = true)
            }
            if (result != 0) return result
        }
        return 0
    }

    fun isNewer(available: String?, installed: String?): Boolean = when {
        available.isNullOrBlank() -> false
        installed.isNullOrBlank() -> true
        else -> compare(available, installed) > 0
    }

    private fun parts(version: String): List<String> =
        version.trim().removePrefix("v").removePrefix("V")
            .split('.', '-', '_', '+', ' ')
            .filter { it.isNotEmpty() }
            .dropLastWhile { it == "0" }
}

fun findPluginUpdates(installed: List<InstalledPluginEntity>, catalog: List<CatalogEntry>): List<PluginUpdate> =
    installed.mapNotNull { plugin ->
        val candidates = catalog.filter { it.entry.id == plugin.providerId && it.entry.isUpdatable }
        val best = candidates.firstOrNull { it.repositoryUrl == plugin.repositoryUrl } ?: candidates.firstOrNull()
        best?.takeIf { PluginVersions.isNewer(it.entry.version, plugin.version) }
            ?.let { PluginUpdate(plugin, it.repositoryUrl, it.entry) }
    }

private val ExtensionEntry.isUpdatable: Boolean
    get() = (format == ExtensionFormat.NATIVE || format == ExtensionFormat.APK) && isInstallable && isCompatible

data class CatalogSnapshot(val entries: List<CatalogEntry>, val failedRepositoryUrls: Set<String>)

class PluginUpdater(
    private val extensionRepository: ExtensionRepository,
    private val pluginLoader: PluginLoader,
) {
    suspend fun fetchCatalog(): CatalogSnapshot = withContext(ioDispatcher) {
        val repositories = extensionRepository.observeRepositories().first()
        coroutineScope {
            val results = repositories.map { repo ->
                async {
                    val manifest = runCatching { extensionRepository.fetchManifest(repo.url) }.getOrNull()
                    repo.url to manifest?.providers?.map { CatalogEntry(repo.url, repo.name, it) }
                }
            }.awaitAll()
            val entries = results.flatMap { it.second.orEmpty() }
            pluginLoader.markAdult(entries)
            CatalogSnapshot(
                entries = entries,
                failedRepositoryUrls = results.filter { it.second == null }.map { it.first }.toSet(),
            )
        }
    }

    suspend fun catalog(): List<CatalogEntry> = fetchCatalog().entries

    suspend fun availableUpdates(catalog: List<CatalogEntry>): List<PluginUpdate> =
        findPluginUpdates(pluginLoader.observeInstalledProviderIds().first(), catalog)

    suspend fun update(update: PluginUpdate): InstallPluginResult =
        pluginLoader.install(update.repositoryUrl, update.entry)

    suspend fun updateAll(updates: List<PluginUpdate>): List<String> =
        updates.filter { update(it) is InstallPluginResult.Success }.map { it.entry.displayName }
}
