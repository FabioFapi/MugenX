package com.rix.mugenx.core.data

import com.rix.mugenx.core.common.PlatformKind
import com.rix.mugenx.core.common.currentPlatform
import com.rix.mugenx.core.common.ioDispatcher

import com.rix.mugenx.core.common.currentTimeMillis

import com.rix.mugenx.core.database.ExtensionRepositoryDao
import com.rix.mugenx.core.database.ExtensionRepositoryEntity
import com.rix.mugenx.core.resources.LocalizedException
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.resources.UiText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsBytes
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess

/**
 * Extension repositories: fetches and parses repository manifests (this app's format and
 * an external plugin list, whose plugins are only listed), stores the added repositories and exposes their entries.
 * Installable entries are downloaded and loaded by PluginLoader. Optional language and content
 * type fields of an entry feed the filters of the Extensions screen.
 *
 * An entry can publish two builds: downloadUrl (Android, a jar with classes.dex) and the optional
 * desktopDownloadUrl (a plain JVM jar). Desktop only installs the latter: an entry without it is
 * shown as not available on PC instead of failing after the download. Android ignores it, so
 * repositories that do not publish a desktop build keep working there as before. APK extensions
 * are the exception: the same APK installs on both, desktop converts its code to JVM bytecode.
 */

@Serializable
data class RepositoryManifest(
    val name: String,
    val providers: List<ExtensionEntry> = emptyList(),
    val manifestVersion: Int? = null,
    val pluginLists: List<String> = emptyList(),
)

enum class ExtensionFormat {
    NATIVE,

    UNSUPPORTED,

    APK,
}

@Serializable
data class ExtensionEntry(
    val id: String,
    val displayName: String,
    val description: String? = null,
    val downloadUrl: String? = null,
    val desktopDownloadUrl: String? = null,
    val entryClass: String? = null,
    val format: ExtensionFormat = ExtensionFormat.NATIVE,
    val sizeBytes: Long? = null,
    val version: String? = null,
    val author: String? = null,
    val apiVersion: Int? = null,
    val language: String? = null,
    val contentTypes: List<String> = emptyList(),
    val extensionLib: String? = null,
    val packageName: String? = null,
    val signingKey: String? = null,
    val iconUrl: String? = null,
    val nsfw: Boolean = false,
) {
    fun downloadUrlFor(platform: PlatformKind): String? = when (platform) {
        PlatformKind.ANDROID -> downloadUrl
        PlatformKind.DESKTOP -> desktopDownloadUrl ?: downloadUrl.takeIf { format == ExtensionFormat.APK }
    }

    val platformDownloadUrl: String? get() = downloadUrlFor(currentPlatform)

    fun isInstallableOn(platform: PlatformKind): Boolean =
        downloadUrlFor(platform) != null && (entryClass != null || format == ExtensionFormat.APK)

    val isInstallable: Boolean get() = isInstallableOn(currentPlatform)

    fun isAndroidOnlyOn(platform: PlatformKind): Boolean =
        platform == PlatformKind.DESKTOP && !isInstallableOn(platform) && isInstallableOn(PlatformKind.ANDROID)

    val isAndroidOnly: Boolean get() = isAndroidOnlyOn(currentPlatform)

    val isCompatible: Boolean
        get() = if (format == ExtensionFormat.APK) {
            ApkExtensionIndex.isSupportedLib(extensionLib)
        } else {
            com.rix.mugenx.core.providerapi.isSupportedProviderApi(apiVersion ?: 1)
        }
}

@Serializable
private data class PluginListEntry(
    val url: String,
    val name: String,
    val internalName: String? = null,
    val authors: List<String> = emptyList(),
    val description: String? = null,
    val fileSize: Long? = null,
    val version: Int? = null,
    val language: String? = null,
    val tvTypes: List<String>? = null,
)

private fun PluginListEntry.toExtensionEntry() = ExtensionEntry(
    language = language,
    contentTypes = tvTypes.orEmpty(),
    id = internalName ?: name,
    displayName = name,
    description = description,
    format = ExtensionFormat.UNSUPPORTED,
    sizeBytes = fileSize,
    version = version?.toString(),
    author = authors.joinToString().ifBlank { null },
)

data class AddedRepository(val url: String, val name: String, val manifest: RepositoryManifest?)

sealed interface AddRepositoryResult {
    data class Success(val repository: AddedRepository) : AddRepositoryResult
    data class Error(val message: UiText) : AddRepositoryResult
}

class ExtensionRepository(
    private val dao: ExtensionRepositoryDao,
    private val httpClient: HttpClient,
    private val json: Json,
) {
    fun observeRepositories(): Flow<List<ExtensionRepositoryEntity>> = dao.observeAll()

    suspend fun addRepository(url: String, displayName: String?): AddRepositoryResult = withContext(ioDispatcher) {
        val manifest = runCatching { fetchManifest(url) }.getOrElse {
            return@withContext AddRepositoryResult.Error(UiText.from(it, Res.string.extensions_error_read))
        }
        val name = displayName?.takeIf { it.isNotBlank() } ?: manifest.name
        dao.upsert(ExtensionRepositoryEntity(url = url, name = name, addedAtEpochMillis = currentTimeMillis()))
        AddRepositoryResult.Success(AddedRepository(url, name, manifest))
    }

    suspend fun fetchManifest(url: String): RepositoryManifest = withContext(ioDispatcher) {
        val bytes = fetchBytes(url)
        ApkExtensionIndex.read(url, bytes, json, ::fetchBytes)?.let { return@withContext it }
        val manifest = runCatching { json.decodeFromString<RepositoryManifest>(bytes.decodeToString()) }
            .getOrElse {
                if (!url.substringBefore('?').endsWith(".json")) {
                    runCatching { fetchBytes(url.trimEnd('/') + "/repo.json") }.getOrNull()
                        ?.let { ApkExtensionIndex.read(url.trimEnd('/') + "/repo.json", it, json, ::fetchBytes) }
                        ?.let { return@withContext it }
                }
                throw LocalizedException(Res.string.extensions_error_manifest)
            }

        if (manifest.pluginLists.isEmpty()) return@withContext manifest

        val pluginListEntries = manifest.pluginLists.flatMap { listUrl ->
            runCatching { json.decodeFromString<List<PluginListEntry>>(fetchBody(listUrl)) }
                .getOrDefault(emptyList())
                .map { it.toExtensionEntry() }
        }
        manifest.copy(providers = manifest.providers + pluginListEntries)
    }

    private suspend fun fetchBody(url: String): String {
        val response = httpClient.get(url)
        if (!response.status.isSuccess()) throw LocalizedException(Res.string.extensions_error_http, response.status.value)
        return response.bodyAsText().ifEmpty { throw LocalizedException(Res.string.extensions_error_empty) }
    }

    private suspend fun fetchBytes(url: String): ByteArray {
        val response = httpClient.get(url)
        if (!response.status.isSuccess()) throw LocalizedException(Res.string.extensions_error_http, response.status.value)
        return response.bodyAsBytes().takeIf { it.isNotEmpty() } ?: throw LocalizedException(Res.string.extensions_error_empty)
    }

    suspend fun remove(entity: ExtensionRepositoryEntity) = dao.delete(entity)
}
