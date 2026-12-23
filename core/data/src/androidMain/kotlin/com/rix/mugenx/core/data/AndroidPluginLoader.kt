package com.rix.mugenx.core.data

import android.content.Context
import android.util.Log
import com.rix.mugenx.core.common.AppPaths
import com.rix.mugenx.core.data.apkext.ApkExtensionLoader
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
import dalvik.system.DexClassLoader
import io.ktor.client.HttpClient
import java.io.File
import okhttp3.OkHttpClient
import okio.Path

/**
 * Android plugins: dex jars run through a DexClassLoader, settings in SharedPreferences. Also
 * loads APK anime extensions (ApkExtensionLoader), one provider per source. An APK extension must
 * keep the signing certificate it was first installed with, and the one its repository declares.
 */
class AndroidPluginLoader(
    private val context: Context,
    private val okHttpClient: OkHttpClient,
    httpClient: HttpClient,
    dao: InstalledPluginDao,
    paths: AppPaths,
    private val providerStates: ProviderStateDao,
) : PluginLoader(httpClient, dao, paths) {
    private val apkLoader by lazy { ApkExtensionLoader(context, okHttpClient) }
    private val signatures by lazy { context.getSharedPreferences("apk_extension_signatures", Context.MODE_PRIVATE) }

    init {
        start()
    }

    override fun loadProviders(file: Path, entryClassName: String, pluginId: String): List<ContentProvider> {
        if (entryClassName != APK_ENTRY_CLASS) return listOf(loadProvider(file, entryClassName))
        val apk = file.toFile()
        if (apk.canWrite() && !apk.setReadOnly()) throw LocalizedException(Res.string.plugin_error_read_only)
        val loaded = apkLoader.load(apk)
        val known = signatures.getString(pluginId, null)
        if (known != null && !sameFingerprint(known, loaded.signature)) {
            throw LocalizedException(Res.string.plugin_error_signature_changed)
        }
        signatures.edit().putString(pluginId, loaded.signature).apply()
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
    }

    override fun onUninstalled(pluginId: String) {
        signatures.edit().remove(pluginId).apply()
    }

    private fun loadProvider(file: Path, entryClassName: String): ContentProvider {
        val jar = file.toFile()
        if (jar.canWrite() && !jar.setReadOnly()) throw LocalizedException(Res.string.plugin_error_read_only)

        val classLoader = DexClassLoader(jar.absolutePath, context.codeCacheDir.absolutePath, null, javaClass.classLoader)
        val loadedClass = classLoader.loadClass(entryClassName)
        val provider = loadedClass.getDeclaredConstructor().newInstance() as? ContentProvider
            ?: throw LocalizedException(Res.string.plugin_error_not_provider, entryClassName)
        checkApiVersion(provider)
        provider.attach(contextFor(provider.metadata.id))
        return provider
    }

    override fun storageFor(providerId: String): KeyValueStorage {
        val prefs = context.getSharedPreferences("plugin_${safeId(providerId)}", Context.MODE_PRIVATE)
        return object : KeyValueStorage {
            override fun getString(key: String): String? = prefs.getString(key, null)
            override fun putString(key: String, value: String?) {
                prefs.edit().apply { if (value == null) remove(key) else putString(key, value) }.apply()
            }
            override fun keys(): Set<String> = prefs.all.keys
        }
    }

    private fun contextFor(providerId: String): ProviderContext {
        val safeId = safeId(providerId)
        val appVersion = runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull().orEmpty()
        val storage = storageFor(providerId)
        return object : ProviderContext {
            override val storage = storage
            override val cacheDir = File(context.cacheDir, "plugins/$safeId").apply { mkdirs() }
            override val httpClient = okHttpClient
            override val logger = object : ProviderLogger {
                override fun debug(message: String) {
                    Log.d("Plugin:$safeId", message)
                }
                override fun warn(message: String, error: Throwable?) {
                    Log.w("Plugin:$safeId", message, error)
                }
            }
            override val appVersion = appVersion
        }
    }
}
