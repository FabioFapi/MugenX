package com.rix.mugenx.core.network

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.SharedPreferencesMigration
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore
import com.rix.mugenx.core.common.AppPaths
import okio.Path.Companion.toOkioPath
import java.io.File
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.Module
import org.koin.dsl.module

private val Context.settingsStore: DataStore<Preferences> by preferencesDataStore(
    name = SETTINGS_STORE_NAME,
    produceMigrations = { context -> listOf(SharedPreferencesMigration(context, SETTINGS_STORE_NAME)) },
)

actual val platformNetworkModule: Module = module {
    single<DataStore<Preferences>> { androidContext().settingsStore }
    single {
        val context = androidContext()
        AppPaths(
            files = context.filesDir.toOkioPath(),
            cache = context.cacheDir.toOkioPath(),
            downloads = File(context.getExternalFilesDir(null) ?: context.filesDir, "downloads").toOkioPath(),
        )
    }
    single<PreferenceStoreFactory> {
        val context = androidContext().applicationContext
        PreferenceStoreFactory { name ->
            PreferenceDataStoreFactory.create(produceFile = { context.preferencesDataStoreFile(name) })
        }
    }
    single { OkHttpFactory.okHttpClient(get()) }
    single { OkHttpFactory.ktorClient(get(), get()) }
}
