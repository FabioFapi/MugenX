package com.rix.mugenx.core.network

import kotlinx.serialization.json.Json
import org.koin.core.module.Module
import org.koin.dsl.module

/**
 * Koin module for settings, HTTP clients and JSON configuration. The platform part
 * ([platformNetworkModule]) provides the DataStore file, the app directories (AppPaths), the
 * OkHttp client and the Ktor HttpClient built on it.
 */

val networkModule = module {
    includes(platformNetworkModule)
    single { SettingsRepository(get()) }
    single { NetworkModule.json() }
}

expect val platformNetworkModule: Module

object NetworkModule {
    fun json(): Json = Json { ignoreUnknownKeys = true }
}
