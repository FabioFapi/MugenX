package com.rix.mugenx.core.data

import com.rix.mugenx.core.common.AppLog
import com.rix.mugenx.core.common.AppPaths
import com.rix.mugenx.core.data.apkext.DesktopApkExtensionLoader
import com.rix.mugenx.core.data.apkext.apkProviders
import com.rix.mugenx.core.data.apkext.disableOtherLanguageSources
import com.rix.mugenx.core.data.apkext.sameFingerprint
import com.rix.mugenx.core.database.InstalledPluginDao
import com.rix.mugenx.core.database.ProviderStateDao
import com.rix.mugenx.core.providerapi.ContentProvider
import com.rix.mugenx.core.providerapi.KeyValueStorage
import com.rix.mugenx.core.providerapi.ProviderContext
import com.rix.mugenx.core.providerapi.ProviderLogger
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.resources.LocalizedException
import io.ktor.client.HttpClient
import java.io.File
import java.net.URLClassLoader
import java.util.Properties
import okhttp3.OkHttpClient
import okio.Path

/**
 * Desktop plugins: plain JVM jars (class files, not dex) run through a URLClassLoader whose parent
 * is the app class loader, so they see the same provider API. Settings are kept in a properties
 * file per provider. Android-only native plugin builds (dex) cannot be loaded here: the repository
 * must publish a JVM jar for desktop, in the desktopDownloadUrl field of the entry.
 *
 * APK anime extensions are loaded too (DesktopApkExtensionLoader: their dex is converted to JVM
 * bytecode once), one provider per source. As on Android, an APK extension must keep the signing
 * certificate it was first installed with, and the one its repository declares.
 */
class DesktopPluginLoader(
    private val okHttpClient: OkHttpClient,
    private val appVersion: String,
    httpClient: HttpClient,
    dao: InstalledPluginDao,
    private val paths: AppPaths,
    private val providerStates: ProviderStateDao,
) : PluginLoader(httpClient, dao, paths) {
    private val pluginsDir = (paths.files / "plugins").toFile()
    private val apkLoader by lazy { DesktopApkExtensionLoader(okHttpClient, appVersion, (paths.files / "extensions").toFile()) }
    private val signatures by lazy { PropertiesStorage((paths.files / "apk_extension_signatures.properties").toFile()) }

    init {
        runCatching { apkLoader.deleteStaleJars(pluginsDir) }
        start()
    }

    override fun loadProviders(file: Path, entryClassName: String, pluginId: String): List<ContentProvider> {
        if (entryClassName != APK_ENTRY_CLASS) return listOf(loadProvider(file, entryClassName))
        val apk = file.toFile()
        if (apk.canWrite() && !apk.setReadOnly()) throw LocalizedException(Res.string.plugin_error_read_only)
        val loaded = apkLoader.load(apk)
        val known = signatures.getString(pluginId)
        if (known != null && !sameFingerprint(known, loaded.signature)) {
            throw LocalizedException(Res.string.plugin_error_signature_changed)
        }
        signatures.putString(pluginId, loaded.signature)
        return apkProviders(loaded, pluginId).onEach { it.attach(contextFor(it.metadata.id)) }
    }

    override fun verifyDownload(file: Path, entry: ExtensionEntry) {
        if (entry.format != ExtensionFormat.APK) return
        val declared = entry.signingKey?.takeIf { it.isNotBlank() && it != "NO_SIGNING_KEY" } ?: return
        val actual = apkLoader.signatureOf(file.toFile()) ?: throw LocalizedException(Res.string.plugin_error_unsigned)
        if (!sameFingerprint(declared, actual)) throw LocalizedException(Res.string.plugin_error_signature_mismatch)
    }

    override suspend fun onInstalled(pluginId: String, providers: List<ContentProvider>, firstInstall: Boolean) {
        if (firstInstall) disableOtherLanguageSources(providers, providerStates)
        runCatching { apkLoader.deleteStaleJars(pluginsDir) }
    }

    override fun onUninstalled(pluginId: String) {
        signatures.putString(pluginId, null)
        runCatching { apkLoader.deleteStaleJars(pluginsDir) }
    }

    private fun loadProvider(file: Path, entryClassName: String): ContentProvider {
        val jar = file.toFile()
        if (jar.canWrite() && !jar.setReadOnly()) throw LocalizedException(Res.string.plugin_error_read_only)
        val classLoader = URLClassLoader(arrayOf(jar.toURI().toURL()), javaClass.classLoader)
        val loadedClass = classLoader.loadClass(entryClassName)
        val provider = loadedClass.getDeclaredConstructor().newInstance() as? ContentProvider
            ?: throw LocalizedException(Res.string.plugin_error_not_provider, entryClassName)
        checkApiVersion(provider)
        provider.attach(contextFor(provider.metadata.id))
        return provider
    }

    override fun storageFor(providerId: String): KeyValueStorage {
        val file = (paths.files / "plugin_prefs" / "${safeId(providerId)}.properties").toFile()
        return PropertiesStorage(file)
    }

    private fun contextFor(providerId: String): ProviderContext {
        val safeId = safeId(providerId)
        val storage = storageFor(providerId)
        val version = appVersion
        return object : ProviderContext {
            override val storage = storage
            override val cacheDir = (paths.cache / "plugins" / safeId).toFile().apply { mkdirs() }
            override val httpClient = okHttpClient
            override val logger = object : ProviderLogger {
                override fun debug(message: String) = AppLog.d("Plugin:$safeId", message)
                override fun warn(message: String, error: Throwable?) = AppLog.w("Plugin:$safeId", message, error)
            }
            override val appVersion = version
        }
    }
}

private class PropertiesStorage(private val file: File) : KeyValueStorage {
    private val properties = Properties().apply {
        if (file.exists()) runCatching { file.inputStream().use { load(it) } }
    }

    @Synchronized
    override fun getString(key: String): String? = properties.getProperty(key)

    @Synchronized
    override fun putString(key: String, value: String?) {
        if (value == null) properties.remove(key) else properties.setProperty(key, value)
        file.parentFile?.mkdirs()
        file.outputStream().use { properties.store(it, null) }
    }

    @Synchronized
    override fun keys(): Set<String> = properties.stringPropertyNames()
}
