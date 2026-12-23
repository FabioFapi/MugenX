@file:OptIn(ExperimentalSerializationApi::class)

package com.rix.mugenx.core.data

import com.rix.mugenx.core.data.importer.gunzip
import com.rix.mugenx.core.data.importer.isGzip
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNames
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.protobuf.ProtoBuf
import kotlinx.serialization.protobuf.ProtoNumber

/**
 * Repositories of APK anime extensions (the format of similar anime apps), turned into a
 * RepositoryManifest of ExtensionFormat.APK entries. Three layouts exist:
 * - legacy: "index.min.json" (a JSON array of extensions, files under apk/ and icon/) next to
 *   "repo.json" (name and signing key in "meta", optionally "index_v2" pointing to a store);
 * - store: one document, JSON or protobuf, with the repository details and either the extension
 *   list or the address of a separate list ("extensionListUrl").
 * Any of them may be gzip-compressed. The extension library version comes from the index
 * ("extensionLib") or, in the legacy layout, from the version name ("14.12" → library 14).
 */
internal object ApkExtensionIndex {
    val SUPPORTED_LIBS = listOf(14.0, 16.0, 17.0)

    fun isSupportedLib(version: String?): Boolean = version?.toDoubleOrNull() in SUPPORTED_LIBS

    private val protoBuf = ProtoBuf

    suspend fun read(
        url: String,
        bytes: ByteArray,
        json: Json,
        fetch: suspend (String) -> ByteArray,
    ): RepositoryManifest? {
        val raw = if (isGzip(bytes)) gunzip(bytes) else bytes
        return when (raw.firstSignificantChar()) {
            '[' -> legacyList(url, raw, json, fetch)
            '{' -> {
                val obj = runCatching { json.parseToJsonElement(raw.decodeToString()).jsonObject }.getOrNull() ?: return null
                when {
                    "meta" in obj -> legacyRepo(url, obj, json, fetch)
                    "badgeLabel" in obj || "extensionList" in obj || "extensionListUrl" in obj ->
                        store(json.decodeFromJsonElement(Store.serializer(), obj), json, fetch)
                    else -> null
                }
            }
            else -> runCatching { protoBuf.decodeFromByteArray(Store.serializer(), raw) }.getOrNull()
                ?.takeIf { it.name.isNotBlank() }
                ?.let { store(it, json, fetch) }
        }
    }

    private suspend fun legacyRepo(url: String, obj: JsonObject, json: Json, fetch: suspend (String) -> ByteArray): RepositoryManifest {
        val repo = json.decodeFromJsonElement(LegacyRepo.serializer(), obj)
        repo.indexV2?.let { v2 ->
            runCatching { read(v2, fetch(v2), json, fetch) }.getOrNull()?.let { return it }
        }
        val base = url.substringBefore('?').removeSuffix("/repo.json")
        val list = json.decodeFromString<List<LegacyExtension>>(unzipped(fetch("$base/index.min.json")).decodeToString())
        return RepositoryManifest(name = repo.meta.name, providers = list.map { it.toEntry(base, repo.meta.signingKeyFingerprint) })
    }

    private suspend fun legacyList(url: String, raw: ByteArray, json: Json, fetch: suspend (String) -> ByteArray): RepositoryManifest {
        val base = url.substringBefore('?').substringBeforeLast('/')
        val meta = runCatching { json.decodeFromString<LegacyRepo>(unzipped(fetch("$base/repo.json")).decodeToString()).meta }.getOrNull()
        val list = json.decodeFromString<List<LegacyExtension>>(raw.decodeToString())
        return RepositoryManifest(
            name = meta?.name ?: base.substringAfter("://").substringBefore('/'),
            providers = list.map { it.toEntry(base, meta?.signingKeyFingerprint) },
        )
    }

    private suspend fun store(store: Store, json: Json, fetch: suspend (String) -> ByteArray): RepositoryManifest {
        val extensions = store.extensionList?.extensions
            ?: store.extensionListUrl?.let { listUrl ->
                val raw = unzipped(fetch(listUrl))
                if (raw.firstSignificantChar() == '{') {
                    json.decodeFromString<ExtensionList>(raw.decodeToString()).extensions
                } else {
                    protoBuf.decodeFromByteArray(ExtensionList.serializer(), raw).extensions
                }
            }
            ?: emptyList()
        return RepositoryManifest(name = store.name, providers = extensions.map { it.toEntry(store.signingKey) })
    }

    private fun unzipped(bytes: ByteArray) = if (isGzip(bytes)) gunzip(bytes) else bytes

    private fun ByteArray.firstSignificantChar(): Char? =
        asSequence().take(64).map { it.toInt().toChar() }.firstOrNull { !it.isWhitespace() && it != '﻿' }

    private fun cleanName(name: String): String = Regex("""^\w+: """).replace(name, "")

    private fun languageOf(langs: Collection<String>): String? = langs.toSet().let { if (it.size == 1) it.first() else "all" }

    @Serializable
    private data class LegacyRepo(
        @SerialName("index_v2") val indexV2: String? = null,
        val meta: Meta,
    ) {
        @Serializable
        data class Meta(
            val name: String,
            val shortName: String? = null,
            val website: String? = null,
            val signingKeyFingerprint: String? = null,
        )
    }

    @Serializable
    private data class LegacyExtension(
        val name: String,
        val pkg: String,
        val apk: String,
        val lang: String,
        val code: Long,
        val version: String,
        val nsfw: Int = 0,
        val sources: List<LegacySource>? = null,
    ) {
        fun toEntry(base: String, signingKey: String?) = ExtensionEntry(
            id = apkProviderId(pkg),
            displayName = cleanName(name),
            description = sources?.joinToString { it.name }?.takeIf { (sources.size) > 1 },
            downloadUrl = "$base/apk/$apk",
            format = ExtensionFormat.APK,
            version = version,
            language = lang,
            contentTypes = listOf(ANIME_CONTENT_TYPE),
            extensionLib = version.substringBeforeLast('.'),
            packageName = pkg,
            signingKey = signingKey,
            iconUrl = "$base/icon/$pkg.png",
            nsfw = nsfw == 1,
        )
    }

    @Serializable
    private data class LegacySource(val id: Long = 0, val lang: String = "", val name: String = "", val baseUrl: String = "")

    @Serializable
    private data class Store(
        @ProtoNumber(1) val name: String = "",
        @ProtoNumber(2) val badgeLabel: String = "",
        @ProtoNumber(3) val signingKey: String? = null,
        @ProtoNumber(101) val extensionList: ExtensionList? = null,
        @ProtoNumber(102) val extensionListUrl: String? = null,
    )

    @Serializable
    private data class ExtensionList(@ProtoNumber(1) val extensions: List<StoreExtension> = emptyList())

    @Serializable
    private data class StoreExtension(
        @ProtoNumber(1) val name: String = "",
        @ProtoNumber(2) val packageName: String = "",
        @ProtoNumber(3) val resources: Resources = Resources(),
        @ProtoNumber(4) val extensionLib: String = "",
        @ProtoNumber(5) val versionCode: Long = 0,
        @ProtoNumber(6) val versionName: String = "",
        @ProtoNumber(7) val contentWarning: ContentWarning = ContentWarning.UNSPECIFIED,
        @ProtoNumber(8) val isTorrent: Boolean = false,
        @ProtoNumber(9) val sources: List<StoreSource> = emptyList(),
    ) {
        fun toEntry(signingKey: String?) = ExtensionEntry(
            id = apkProviderId(packageName),
            displayName = cleanName(name),
            description = sources.map { it.name }.distinct().takeIf { it.size > 1 }?.joinToString(),
            downloadUrl = resources.apkUrl.takeIf { it.isNotBlank() && !isTorrent },
            format = ExtensionFormat.APK,
            version = versionName,
            language = languageOf(sources.map { it.language }),
            contentTypes = listOf(ANIME_CONTENT_TYPE),
            extensionLib = extensionLib,
            packageName = packageName,
            signingKey = signingKey,
            iconUrl = resources.iconUrl.takeIf { it.isNotBlank() },
            nsfw = contentWarning >= ContentWarning.MIXED,
        )
    }

    @Serializable
    private data class Resources(@ProtoNumber(1) val apkUrl: String = "", @ProtoNumber(2) val iconUrl: String = "")

    @Serializable
    private data class StoreSource(
        @ProtoNumber(1) val id: Long = 0,
        @ProtoNumber(2) val name: String = "",
        @ProtoNumber(3) val language: String = "",
    )

    @Serializable
    private enum class ContentWarning {
        @ProtoNumber(0)
        @SerialName("CONTENT_WARNING_UNSPECIFIED")
        @JsonNames("UNSPECIFIED")
        UNSPECIFIED,

        @ProtoNumber(1)
        @SerialName("CONTENT_WARNING_SAFE")
        @JsonNames("SAFE")
        SAFE,

        @ProtoNumber(2)
        @SerialName("CONTENT_WARNING_MIXED")
        @JsonNames("MIXED")
        MIXED,

        @ProtoNumber(3)
        @SerialName("CONTENT_WARNING_NSFW")
        @JsonNames("NSFW")
        NSFW,
    }

    private const val ANIME_CONTENT_TYPE = "Anime"
}

fun apkProviderId(packageName: String) = "apk:$packageName"
