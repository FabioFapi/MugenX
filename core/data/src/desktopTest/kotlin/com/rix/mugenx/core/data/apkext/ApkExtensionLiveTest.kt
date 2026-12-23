package com.rix.mugenx.core.data.apkext

import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.model.SearchQuery
import com.rix.mugenx.core.providerapi.ContentProvider
import com.rix.mugenx.core.providerapi.KeyValueStorage
import com.rix.mugenx.core.providerapi.PlaybackSource
import com.rix.mugenx.core.providerapi.ProviderContext
import com.rix.mugenx.core.providerapi.ProviderLogger
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient

/**
 * Loads real APK extensions on the JVM through the desktop loader: conversion, manifest,
 * signature, sources and settings; with APK_EXTENSIONS_NETWORK=1 also popular titles, details and
 * the videos of the first episode. Runs only with APK_EXTENSIONS set to APK files or folders
 * (separated by the path separator):
 * `APK_EXTENSIONS=~/apks ./gradlew :core:data:desktopTest --tests '*ApkExtensionLiveTest*'`.
 */
class ApkExtensionLiveTest {
    private val apks = System.getenv("APK_EXTENSIONS").orEmpty().split(File.pathSeparatorChar)
        .filter { it.isNotBlank() }
        .map(::File)
        .flatMap { if (it.isDirectory) it.listFiles { f -> f.extension == "apk" }.orEmpty().sorted() else listOf(it) }
    private val network = System.getenv("APK_EXTENSIONS_NETWORK") == "1"
    private val work = Files.createTempDirectory("apk-live").toFile()
    private val loader = DesktopApkExtensionLoader(OkHttpClient(), "test", File(work, "data"))

    @Test
    fun loadsExtensions() {
        if (apks.isEmpty()) return
        val failures = apks.mapNotNull { apk ->
            runCatching { check(apk) }.exceptionOrNull()?.let { "${apk.name}: $it" }
        }
        println("loaded ${apks.size - failures.size}/${apks.size}")
        failures.forEach { println("FAIL $it") }
        assertTrue(failures.isEmpty(), failures.joinToString("\n"))
    }

    private fun check(source: File) {
        val apk = source.copyTo(File(work, source.name), overwrite = true)
        val loaded = loader.load(apk)
        val providers = apkProviders(loaded, loaded.packageName)
        providers.forEach { it.attach(TestContext(it.metadata.id)) }
        val settings = providers.first().settings()
        println("${apk.name}: ${loaded.name} lib ${loaded.libVersion}, ${providers.size} sources, ${settings.size} settings")
        if (network) runBlocking { browse(providers.first { (it as ApkSourceProvider).language != "en" } ?: providers.first()) }
    }

    private suspend fun browse(provider: ContentProvider) {
        val popular = provider.loadHomeSection("popular", 1)
        val item = popular.items.first()
        val details = provider.loadDetails(item)
        val episode: MediaItem = details.seasons.flatMap { it.episodes }.firstOrNull()?.item ?: item
        val links = provider.loadLinks(episode)
        val first = links.filterIsInstance<PlaybackSource.Media3Playable>().firstOrNull()
        println("   ${popular.items.size} popular, '${item.title}': ${details.seasons.sumOf { it.episodes.size }} episodes, ${links.size} links ${first?.uri?.take(80).orEmpty()}")
        assertTrue(links.isNotEmpty(), "no links for ${episode.title}")

        val catalog = provider.catalog()!!
        println("   catalog: ${catalog.nodes.map { "${it.label}(${it.children.size})" }}")
        val category = catalog.nodes.firstOrNull { it.children.isNotEmpty() } ?: return
        val option = category.children.first()
        val found = provider.search(SearchQuery("", 1, option.filters)).items
        println("   ${category.label} > ${option.label}: ${found.size} e.g. ${found.take(3).map { it.title }}")
        assertTrue(found.isNotEmpty(), "nothing in ${category.label} > ${option.label}")
    }

    private inner class TestContext(id: String) : ProviderContext {
        override val storage = object : KeyValueStorage {
            private val map = HashMap<String, String>()
            override fun getString(key: String): String? = map[key]
            override fun putString(key: String, value: String?) {
                if (value == null) map.remove(key) else map[key] = value
            }
            override fun keys(): Set<String> = map.keys
        }
        override val cacheDir = File(work, "cache/$id").apply { mkdirs() }
        override val httpClient = OkHttpClient()
        override val logger = object : ProviderLogger {
            override fun debug(message: String) = println("   [$id] $message")
            override fun warn(message: String, error: Throwable?) = println("   [$id] WARN $message $error")
        }
        override val appVersion = "test"
    }
}
