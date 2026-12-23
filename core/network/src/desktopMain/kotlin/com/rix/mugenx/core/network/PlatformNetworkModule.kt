package com.rix.mugenx.core.network

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import com.rix.mugenx.core.common.AppPaths
import java.io.File
import okio.Path.Companion.toOkioPath
import org.koin.core.module.Module
import org.koin.dsl.module

private const val APP_DIR_NAME = "MugenX"

/** Folder name used before the rename to MugenX: its data is moved over on the first start. */
private const val LEGACY_APP_DIR_NAME = "MugenX"

internal fun desktopAppPaths(): AppPaths {
    val os = System.getProperty("os.name").orEmpty().lowercase()
    val home = File(System.getProperty("user.home"))
    val (files, cache) = when {
        os.contains("win") -> {
            val roaming = System.getenv("APPDATA")?.let(::File) ?: File(home, "AppData/Roaming")
            val local = System.getenv("LOCALAPPDATA")?.let(::File) ?: File(home, "AppData/Local")
            File(roaming, APP_DIR_NAME) to File(local, "$APP_DIR_NAME/cache")
        }
        os.contains("mac") -> File(home, "Library/Application Support/$APP_DIR_NAME") to File(home, "Library/Caches/$APP_DIR_NAME")
        else -> {
            val data = System.getenv("XDG_DATA_HOME")?.takeIf { it.isNotBlank() }?.let(::File) ?: File(home, ".local/share")
            val cacheRoot = System.getenv("XDG_CACHE_HOME")?.takeIf { it.isNotBlank() }?.let(::File) ?: File(home, ".cache")
            File(data, APP_DIR_NAME) to File(cacheRoot, APP_DIR_NAME)
        }
    }
    moveLegacyDir(files)
    val downloads = File(files, "downloads")
    listOf(files, cache, downloads).forEach { it.mkdirs() }
    return AppPaths(files.toOkioPath(), cache.toOkioPath(), downloads.toOkioPath())
}

actual val platformNetworkModule: Module = module {
    single { desktopAppPaths() }
    single<DataStore<Preferences>> {
        val paths: AppPaths = get()
        PreferenceDataStoreFactory.createWithPath(produceFile = { paths.files / "$SETTINGS_STORE_NAME.preferences_pb" })
    }
    single<PreferenceStoreFactory> {
        val paths: AppPaths = get()
        PreferenceStoreFactory { name ->
            PreferenceDataStoreFactory.createWithPath(produceFile = { paths.files / "datastore" / "$name.preferences_pb" })
        }
    }
    single { OkHttpFactory.okHttpClient(get()) }
    single { OkHttpFactory.ktorClient(get(), get()) }
}

private fun moveLegacyDir(dir: File) {
    val legacy = File(dir.parentFile, dir.name.replace(APP_DIR_NAME, LEGACY_APP_DIR_NAME))
    if (dir.exists() || !legacy.isDirectory) return
    runCatching { legacy.renameTo(dir) }
}
