package com.rix.mugenx.core.data

import com.rix.mugenx.core.common.AppLog
import com.rix.mugenx.core.common.AppPaths
import com.rix.mugenx.core.common.currentTimeMillis
import com.rix.mugenx.core.common.ioDispatcher
import com.rix.mugenx.core.common.systemFileSystem
import com.rix.mugenx.core.database.InstalledPluginDao
import com.rix.mugenx.core.database.InstalledPluginEntity
import com.rix.mugenx.core.providerapi.ContentProvider
import com.rix.mugenx.core.providerapi.KeyValueStorage
import com.rix.mugenx.core.providerapi.PROVIDER_API_VERSION
import com.rix.mugenx.core.providerapi.isSupportedProviderApi
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.resources.LocalizedException
import com.rix.mugenx.core.resources.UiText
import io.ktor.client.HttpClient
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.isSuccess
import io.ktor.utils.io.readAvailable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okio.Path
import okio.Path.Companion.toPath
import okio.buffer
import okio.use

/**
 * Downloads a provider's compiled code from a repository entry and loads it, after the user
 * explicitly agreed to run third-party code. Keeps track of the installed plugins and of those
 * that failed to load (for example, built for another API version). Installing over an existing
 * plugin is how updates work: the new code goes to a fresh read-only file, replaces the provider
 * in the loaded list (so ProviderRegistry sees it without a restart) and only then the old file
 * is deleted.
 *
 * Loading the code and the per-provider storage are platform specific: on Android plugins are dex
 * jars run through a DexClassLoader, on desktop plain JVM jars run through a URLClassLoader.
 *
 * An installed plugin is a group: native plugins hold one provider (with the plugin's id), APK
 * extensions one per source, with ids "<plugin id>:<source id>". It is marked as adult when its
 * repository or the APK itself says so; [markAdult] does it for plugins installed before the mark.
 */

sealed interface InstallPluginResult {
    data object Success : InstallPluginResult
    data class Error(val message: UiText) : InstallPluginResult
}

abstract class PluginLoader(
    private val httpClient: HttpClient,
    private val dao: InstalledPluginDao,
    private val paths: AppPaths,
) {
    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)

    private val _loadedProviders = MutableStateFlow<List<ContentProvider>>(emptyList())
    val loadedProviders: StateFlow<List<ContentProvider>> = _loadedProviders.asStateFlow()

    private val _loadErrors = MutableStateFlow<Map<String, String>>(emptyMap())
    val loadErrors: StateFlow<Map<String, String>> = _loadErrors.asStateFlow()

    private val _installedLoaded = MutableStateFlow(false)

    val installedLoaded: StateFlow<Boolean> = _installedLoaded.asStateFlow()

    protected abstract fun loadProviders(file: Path, entryClassName: String, pluginId: String): List<ContentProvider>

    protected open fun verifyDownload(file: Path, entry: ExtensionEntry) {}

    protected open suspend fun onInstalled(pluginId: String, providers: List<ContentProvider>, firstInstall: Boolean) {}

    protected open fun onUninstalled(pluginId: String) {}

    abstract fun storageFor(providerId: String): KeyValueStorage

    protected fun start() {
        scope.launch { loadAllInstalled() }
    }

    fun observeInstalledProviderIds() = dao.observeAll()

    suspend fun markAdult(catalog: List<CatalogEntry>) {
        val adult = catalog.filter { it.entry.nsfw }.mapTo(mutableSetOf()) { it.repositoryUrl to it.entry.id }
        val found = dao.observeAll().first().filter { !it.nsfw && (it.repositoryUrl to it.providerId) in adult }
        if (found.isNotEmpty()) dao.markAdult(found.map { it.providerId })
    }

    private fun List<ContentProvider>.declareAdult() = any { it is DeclaresAdultContent && it.adultContent }

    suspend fun install(repositoryUrl: String, entry: ExtensionEntry): InstallPluginResult = withContext(ioDispatcher) {
        if (entry.isAndroidOnly) return@withContext InstallPluginResult.Error(UiText.Res(Res.string.plugin_error_desktop_unavailable))
        val downloadUrl = entry.platformDownloadUrl ?: return@withContext InstallPluginResult.Error(UiText.Res(Res.string.plugin_error_no_file))
        val isApk = entry.format == ExtensionFormat.APK
        val entryClass = (if (isApk) APK_ENTRY_CLASS else entry.entryClass)
            ?: return@withContext InstallPluginResult.Error(UiText.Res(Res.string.plugin_error_no_class))
        if (!entry.isCompatible) {
            return@withContext InstallPluginResult.Error(
                if (isApk) {
                    UiText.Res(Res.string.plugin_error_lib_unsupported, entry.extensionLib ?: "?")
                } else {
                    UiText.Res(Res.string.plugin_error_api_mismatch, entry.apiVersion ?: 1, PROVIDER_API_VERSION)
                },
            )
        }

        val fs = systemFileSystem
        val pluginsDir = paths.files / "plugins"
        fs.createDirectories(pluginsDir)
        val previous = dao.get(entry.id)
        val localFile = pluginsDir / "${fileStem(entry.id)}-${currentTimeMillis()}.${if (isApk) "apk" else "jar"}"

        runCatching { download(downloadUrl, localFile) }.getOrElse {
            fs.delete(localFile)
            return@withContext InstallPluginResult.Error(UiText.Res(Res.string.plugin_error_download, it.reason()))
        }

        val providers = runCatching {
            verifyDownload(localFile, entry)
            loadProviders(localFile, entryClass, entry.id)
        }.getOrElse {
            fs.delete(localFile)
            return@withContext InstallPluginResult.Error(UiText.Res(Res.string.plugin_error_load, it.reason()))
        }
        val pluginId = if (isApk) entry.id else providers.single().metadata.id

        dao.upsert(
            InstalledPluginEntity(
                providerId = pluginId,
                displayName = entry.displayName,
                repositoryUrl = repositoryUrl,
                downloadUrl = downloadUrl,
                entryClassName = entryClass,
                localFilePath = localFile.toString(),
                enabled = true,
                installedAtEpochMillis = currentTimeMillis(),
                version = entry.version,
                nsfw = entry.nsfw || providers.declareAdult(),
            ),
        )
        register(pluginId, providers)
        onInstalled(pluginId, providers, firstInstall = previous == null)
        listOfNotNull(previous?.localFilePath, (pluginsDir / "${fileStem(entry.id)}.jar").toString())
            .filter { it != localFile.toString() }
            .forEach { runCatching { fs.delete(it.toPath()) } }
        InstallPluginResult.Success
    }

    suspend fun uninstall(providerId: String) = withContext(ioDispatcher) {
        val installed = dao.get(providerId) ?: return@withContext
        runCatching { systemFileSystem.delete(pluginFile(installed)) }
        dao.delete(providerId)
        _loadedProviders.value = _loadedProviders.value.filterNot { it.belongsTo(providerId) }
        _loadErrors.value = _loadErrors.value - providerId
        onUninstalled(providerId)
    }

    private suspend fun loadAllInstalled() {
        try {
            dao.observeAll().first().forEach { saved ->
                val installed = relocated(saved)
                runCatching { loadProviders(installed.localFilePath.toPath(), installed.entryClassName, installed.providerId) }
                    .onSuccess {
                        if (!installed.nsfw && it.declareAdult()) dao.markAdult(listOf(installed.providerId))
                        register(installed.providerId, it)
                    }
                    .onFailure {
                        AppLog.w(TAG, "plugin ${installed.providerId} non caricato", it)
                        _loadErrors.value = _loadErrors.value + (installed.providerId to (it.message ?: it::class.simpleName.orEmpty()))
                    }
            }
        } finally {
            _installedLoaded.value = true
        }
    }

    private fun pluginFile(installed: InstalledPluginEntity): Path {
        val saved = installed.localFilePath.toPath()
        if (systemFileSystem.exists(saved)) return saved
        val moved = paths.files / "plugins" / saved.name
        return if (systemFileSystem.exists(moved)) moved else saved
    }

    private suspend fun relocated(installed: InstalledPluginEntity): InstalledPluginEntity {
        val file = pluginFile(installed).toString()
        if (file == installed.localFilePath) return installed
        return installed.copy(localFilePath = file).also { dao.upsert(it) }
    }

    private fun register(pluginId: String, providers: List<ContentProvider>) {
        _loadedProviders.value = _loadedProviders.value.filterNot { it.belongsTo(pluginId) } + providers
        _loadErrors.value = _loadErrors.value - pluginId
    }

    private fun fileStem(pluginId: String): String = pluginId.replace(Regex("[^A-Za-z0-9._-]"), "_")

    private fun ContentProvider.belongsTo(pluginId: String): Boolean =
        metadata.id == pluginId || metadata.id.startsWith("$pluginId:")

    protected fun checkApiVersion(provider: ContentProvider) {
        val version = runCatching { provider.metadata.apiVersion }.getOrDefault(1)
        if (!isSupportedProviderApi(version)) {
            throw LocalizedException(Res.string.plugin_error_api_mismatch, version, PROVIDER_API_VERSION)
        }
    }

    protected fun safeId(providerId: String) = providerId.replace(Regex("[^A-Za-z0-9._-]"), "_")

    private suspend fun download(url: String, destination: Path) {
        httpClient.prepareGet(url).execute { response ->
            if (!response.status.isSuccess()) throw LocalizedException(Res.string.error_http_code, response.status.value)
            val channel = response.bodyAsChannel()
            systemFileSystem.delete(destination)
            systemFileSystem.sink(destination).buffer().use { out ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val n = channel.readAvailable(buffer, 0, buffer.size)
                    if (n < 0) break
                    if (n > 0) out.write(buffer, 0, n)
                }
            }
        }
    }

    companion object {
        private const val TAG = "PluginLoader"

        const val APK_ENTRY_CLASS = "@apk"
    }
}

private fun Throwable.reason(): UiText = UiText.from(this, Res.string.common_error)
