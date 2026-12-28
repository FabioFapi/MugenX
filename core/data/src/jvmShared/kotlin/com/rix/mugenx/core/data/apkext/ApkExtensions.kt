package com.rix.mugenx.core.data.apkext

import com.rix.mugenx.core.data.ApkExtensionIndex
import com.rix.mugenx.core.database.ProviderStateDao
import com.rix.mugenx.core.database.ProviderStateEntity
import com.rix.mugenx.core.providerapi.ContentProvider
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.resources.LocalizedException
import eu.kanade.tachiyomi.animesource.AnimeCatalogueSource
import eu.kanade.tachiyomi.animesource.AnimeSource
import eu.kanade.tachiyomi.animesource.AnimeSourceFactory
import java.util.Locale

/*
 * The parts of loading an APK anime extension that do not depend on how the APK is read: Android
 * reads it with PackageManager and runs its dex, desktop reads it with apk-parser/apksig and runs
 * it converted to JVM bytecode (DesktopApkExtensionLoader).
 *
 * An extension declares the feature [EXTENSION_FEATURE] and, in the metadata [METADATA_SOURCE_CLASS],
 * its source classes (";"-separated, a leading "." is relative to the package); each is an
 * AnimeSource or an AnimeSourceFactory. The extension library version is the part of the version
 * name before the last dot ("14.12" → 14), and [METADATA_NSFW] is 1 for adult ones. Unsigned APKs are refused.
 */

internal const val EXTENSION_FEATURE = "tachiyomi.animeextension"
internal const val METADATA_SOURCE_CLASS = "tachiyomi.animeextension.class"
internal const val METADATA_NSFW = "tachiyomi.animeextension.nsfw"

internal data class LoadedApkExtension(
    val packageName: String,
    val name: String,
    val libVersion: String,
    val signature: String,
    val sources: List<AnimeSource>,
    val nsfw: Boolean,
)

internal fun extensionLibVersion(versionName: String?): String {
    val libVersion = versionName?.substringBeforeLast('.')?.takeIf { it.isNotBlank() }
        ?: throw LocalizedException(Res.string.plugin_error_not_extension)
    if (!ApkExtensionIndex.isSupportedLib(libVersion)) {
        throw LocalizedException(Res.string.plugin_error_lib_unsupported, libVersion)
    }
    return libVersion
}

internal fun extensionSourceClasses(declared: String?, packageName: String): List<String> =
    declared?.split(';')
        ?.map { it.trim() }
        ?.filter { it.isNotEmpty() }
        ?.map { if (it.startsWith('.')) packageName + it else it }
        .orEmpty()
        .ifEmpty { throw LocalizedException(Res.string.plugin_error_not_extension) }

internal fun instantiateSources(classNames: List<String>, classLoader: ClassLoader): List<AnimeSource> {
    val sources = classNames.flatMap { className ->
        when (val instance = Class.forName(className, false, classLoader).getDeclaredConstructor().newInstance()) {
            is AnimeSource -> listOf(instance)
            is AnimeSourceFactory -> instance.createSources()
            else -> throw LocalizedException(Res.string.plugin_error_not_provider, className)
        }
    }
    if (sources.isEmpty()) throw LocalizedException(Res.string.plugin_error_not_extension)
    return sources
}

internal fun extensionName(label: String): String = Regex("""^\w+: """).replace(label, "")

internal fun apkProviders(loaded: LoadedApkExtension, pluginId: String): List<ContentProvider> {
    val multiple = loaded.sources.size > 1
    return loaded.sources.map { source ->
        val lang = (source as? AnimeCatalogueSource)?.lang.orEmpty()
        val name = when {
            !multiple -> source.name
            loaded.sources.count { it.name == source.name } > 1 && lang.isNotBlank() -> "${source.name} (${lang.uppercase()})"
            else -> source.name
        }
        ApkSourceProvider(
            source = source,
            providerId = "$pluginId:${source.id}",
            displayName = name,
            libVersion = loaded.libVersion.toDoubleOrNull() ?: 0.0,
            adultContent = loaded.nsfw,
        )
    }
}

internal fun sameFingerprint(a: String, b: String): Boolean =
    a.replace(":", "").equals(b.replace(":", ""), ignoreCase = true)

internal suspend fun disableOtherLanguageSources(providers: List<ContentProvider>, providerStates: ProviderStateDao) {
    if (providers.size <= 1) return
    val preferred = setOf(Locale.getDefault().language, "en", "all", "")
    val keep = providers.filter { (it as? ApkSourceProvider)?.language in preferred }
    if (keep.isEmpty()) return
    providers.filterNot { it in keep }.forEach { providerStates.upsert(ProviderStateEntity(it.metadata.id, enabled = false)) }
}
