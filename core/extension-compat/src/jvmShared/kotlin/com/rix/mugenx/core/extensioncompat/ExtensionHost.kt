package com.rix.mugenx.core.extensioncompat

import android.app.Application
import eu.kanade.tachiyomi.AppInfo
import eu.kanade.tachiyomi.network.JavaScriptEngine
import eu.kanade.tachiyomi.network.NetworkHelper
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.protobuf.ProtoBuf
import okhttp3.OkHttpClient
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.InjektScope
import uy.kohesive.injekt.api.addSingleton
import uy.kohesive.injekt.api.addSingletonFactory

/**
 * Prepares what APK extensions take from the app before the first one is loaded: the Injekt
 * registry with the Application, the HTTP client (NetworkHelper), Json and ProtoBuf, and the app
 * version. Idempotent.
 */
object ExtensionHost {
    @Volatile
    private var ready = false

    @OptIn(ExperimentalSerializationApi::class)
    @Synchronized
    fun init(application: Application, client: OkHttpClient, versionCode: Int, versionName: String) {
        if (ready) return
        NetworkHelper.baseClient = client
        AppInfo.set(versionCode, versionName)
        Injekt = InjektScope(ConcurrentRegistrar())
        Injekt.addSingleton(application)
        Injekt.addSingletonFactory { NetworkHelper(application) }
        Injekt.addSingletonFactory { JavaScriptEngine(application) }
        Injekt.addSingletonFactory {
            Json {
                ignoreUnknownKeys = true
                explicitNulls = false
            }
        }
        Injekt.addSingletonFactory<ProtoBuf> { ProtoBuf }
        ready = true
    }
}
