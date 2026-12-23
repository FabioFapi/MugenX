@file:OptIn(ExperimentalSerializationApi::class)

package com.rix.mugenx.core.data

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.protobuf.ProtoBuf
import kotlinx.serialization.protobuf.ProtoNumber
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ApkExtensionIndexTest {
    private val json = Json { ignoreUnknownKeys = true }

    private val legacyIndex = """
        [{"name":"App: ExampleSource","pkg":"org.example.extension.it.demo","apk":"demo-v14.20.apk",
          "lang":"it","code":20,"version":"14.20","nsfw":0,
          "sources":[{"name":"ExampleSource","lang":"it","id":123,"baseUrl":"https://example.org"}]},
         {"name":"App: Old","pkg":"x.old","apk":"old.apk","lang":"en","code":1,"version":"12.1","nsfw":1}]
    """.trimIndent()

    private val legacyRepo = """{"meta":{"name":"Test repo","shortName":"T","website":"https://t","signingKeyFingerprint":"AB:CD"}}"""

    private fun fetcher(files: Map<String, String>): suspend (String) -> ByteArray =
        { url -> files[url]?.encodeToByteArray() ?: error("404 $url") }

    @Test
    fun readsLegacyIndex() = runBlocking {
        val base = "https://raw.example/repo"
        val manifest = ApkExtensionIndex.read(
            "$base/index.min.json",
            legacyIndex.encodeToByteArray(),
            json,
            fetcher(mapOf("$base/repo.json" to legacyRepo)),
        )!!
        assertEquals("Test repo", manifest.name)
        val aw = manifest.providers.first()
        assertEquals("apk:org.example.extension.it.demo", aw.id)
        assertEquals("ExampleSource", aw.displayName)
        assertEquals("$base/apk/demo-v14.20.apk", aw.downloadUrl)
        assertEquals(ExtensionFormat.APK, aw.format)
        assertEquals("14", aw.extensionLib)
        assertEquals("AB:CD", aw.signingKey)
        assertTrue(aw.isCompatible)
        assertFalse(manifest.providers[1].isCompatible)
        assertTrue(manifest.providers[1].nsfw)
    }

    @Test
    fun readsLegacyRepoFile() = runBlocking {
        val base = "https://raw.example/repo"
        val manifest = ApkExtensionIndex.read(
            "$base/repo.json",
            legacyRepo.encodeToByteArray(),
            json,
            fetcher(mapOf("$base/index.min.json" to legacyIndex)),
        )!!
        assertEquals(2, manifest.providers.size)
    }

    @Test
    fun readsJsonStore() = runBlocking {
        val store = """
            {"name":"Store","badgeLabel":"S","signingKey":"ff","contact":{"website":"https://s"},
             "extensionList":{"extensions":[{"name":"Src","packageName":"p.src",
               "resources":{"apkUrl":"https://s/a.apk","iconUrl":"https://s/a.png"},
               "extensionLib":"17","versionCode":3,"versionName":"17.3","contentWarning":"CONTENT_WARNING_SAFE",
               "sources":[{"id":1,"name":"Src","language":"en"},{"id":2,"name":"Src","language":"it"}]}]}}
        """.trimIndent()
        val manifest = ApkExtensionIndex.read("https://s/index.json", store.encodeToByteArray(), json, fetcher(emptyMap()))!!
        val entry = manifest.providers.single()
        assertEquals("Store", manifest.name)
        assertEquals("all", entry.language)
        assertEquals("17", entry.extensionLib)
        assertEquals("https://s/a.apk", entry.downloadUrl)
        assertTrue(entry.isCompatible)
    }

    @Serializable
    private class PbStore(
        @ProtoNumber(1) val name: String,
        @ProtoNumber(2) val badgeLabel: String,
        @ProtoNumber(3) val signingKey: String,
        @ProtoNumber(101) val extensionList: PbList,
    )

    @Serializable
    private class PbList(@ProtoNumber(1) val extensions: List<PbExtension>)

    @Serializable
    private class PbExtension(
        @ProtoNumber(1) val name: String,
        @ProtoNumber(2) val packageName: String,
        @ProtoNumber(3) val resources: PbResources,
        @ProtoNumber(4) val extensionLib: String,
        @ProtoNumber(5) val versionCode: Long,
        @ProtoNumber(6) val versionName: String,
        @ProtoNumber(7) val contentWarning: Int,
    )

    @Serializable
    private class PbResources(@ProtoNumber(1) val apkUrl: String, @ProtoNumber(2) val iconUrl: String)

    @Test
    fun readsProtobufStore() = runBlocking {
        val bytes = ProtoBuf.encodeToByteArray(
            PbStore.serializer(),
            PbStore("Proto", "P", "aa", PbList(listOf(PbExtension("E", "p.e", PbResources("https://p/e.apk", ""), "16", 1, "16.1", 3)))),
        )
        val entry = ApkExtensionIndex.read("https://p/index.pb", bytes, json, fetcher(emptyMap()))!!.providers.single()
        assertEquals("apk:p.e", entry.id)
        assertEquals("16", entry.extensionLib)
        assertTrue(entry.nsfw)
    }

    @Test
    fun ignoresOtherManifests() = runBlocking {
        val own = """{"name":"Mine","providers":[]}"""
        assertNull(ApkExtensionIndex.read("https://x/manifest.json", own.encodeToByteArray(), json, fetcher(emptyMap())))
    }
}
