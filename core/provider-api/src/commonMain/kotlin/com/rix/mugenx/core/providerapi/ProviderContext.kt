package com.rix.mugenx.core.providerapi

/**
 * Services the app gives a provider when attaching it: HTTP, private key-value storage and
 * logging. Free of Android types so providers and their tests can run on a plain JVM.
 */

expect class ProviderHttpClient

expect class ProviderFile

interface ProviderContext {
    val storage: KeyValueStorage

    val cacheDir: ProviderFile

    val httpClient: ProviderHttpClient

    val logger: ProviderLogger

    val appVersion: String
}

interface KeyValueStorage {
    fun getString(key: String): String?

    fun putString(key: String, value: String?)

    fun keys(): Set<String>
}

interface ProviderLogger {
    fun debug(message: String)

    fun warn(message: String, error: Throwable? = null)
}
