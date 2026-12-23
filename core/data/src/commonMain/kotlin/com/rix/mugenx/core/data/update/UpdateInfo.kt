package com.rix.mugenx.core.data.update

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/**
 * Description of the latest published release, read from the version.json file written by
 * scripts/release/release.sh, for example:
 * {"versionCode": 6, "versionName": "0.6.0", "changelog": "…",
 *  "packages": {
 *    "android":        {"file": "mugenx.apk", "tag": "v0.6.0", "sha256": "…", "size": 1,
 *                       "versionCode": 6, "versionName": "0.6.0", "changelog": "…"},
 *    "linux-appimage": {"file": "mugenx-linux-x86_64.AppImage", "tag": "v0.5.0", …},
 *    "windows-msi":    {"file": "mugenx-windows.msi", …},
 *    "macos-dmg":      {"file": "mugenx-macos.dmg", …}}}
 * A version may leave some platforms out, so [parse] reads version, name, notes and tag of the
 * running platform's package (AppInstaller.packageKey), falling back to the top-level ones. The
 * tag is the release that holds the file: [packageUrl] downloads it from there, also when a newer
 * version comes out in the meantime. parse returns null when a required field is missing or
 * invalid, or when there is no package for the platform.
 */

data class UpdateInfo(
    val versionCode: Int,
    val versionName: String,
    val file: String,
    val sha256: String,
    val size: Long,
    val changelog: String,
    val tag: String? = null,
) {
    fun packageUrl(baseUrl: String): String {
        val base = baseUrl.trimEnd('/')
        val release = if (tag != null && base.endsWith(LATEST_RELEASE)) base.removeSuffix(LATEST_RELEASE) + "/releases/download/$tag" else base
        return "$release/$file"
    }

    fun isNewerThan(currentVersionCode: Int, currentVersionName: String): Boolean =
        versionCode > currentVersionCode ||
            (versionCode == currentVersionCode && compareVersionNames(versionName, currentVersionName) > 0)

    companion object {
        const val ANDROID = "android"

        private const val LATEST_RELEASE = "/releases/latest/download"
        private val SHA256_REGEX = Regex("[0-9a-f]{64}")
        private val FILE_REGEX = Regex("[A-Za-z0-9][A-Za-z0-9._-]*")
        private val TAG_REGEX = Regex("v[0-9][A-Za-z0-9._-]*")

        internal fun compareVersionNames(a: String, b: String): Int {
            fun parts(name: String) = name.substringBefore('-').split('.').map { part -> part.filter(Char::isDigit).toIntOrNull() ?: 0 }
            val left = parts(a)
            val right = parts(b)
            return (0 until maxOf(left.size, right.size))
                .map { (left.getOrElse(it) { 0 }).compareTo(right.getOrElse(it) { 0 }) }
                .firstOrNull { it != 0 } ?: 0
        }

        private fun JsonObject.string(key: String): String = this[key]?.jsonPrimitive?.contentOrNull.orEmpty()

        fun parse(json: String, packageKey: String = ANDROID): UpdateInfo? = runCatching {
            val o = Json.parseToJsonElement(json).jsonObject
            val pkg = (o["packages"] as? JsonObject)?.get(packageKey) as? JsonObject
            val versionCode = (pkg?.get("versionCode") ?: o["versionCode"])?.jsonPrimitive?.intOrNull?.takeIf { it > 0 }
                ?: return null
            val (fileKey, source) = when {
                pkg != null -> "file" to pkg
                packageKey == ANDROID -> "apk" to o
                else -> return null
            }
            val file = source.string(fileKey).takeIf { it.matches(FILE_REGEX) && !it.contains("..") } ?: return null
            val sha = source.string("sha256").lowercase().takeIf { it.matches(SHA256_REGEX) } ?: return null
            UpdateInfo(
                versionCode = versionCode,
                versionName = pkg?.string("versionName")?.ifBlank { null } ?: o.string("versionName").ifBlank { "?" },
                file = file,
                sha256 = sha,
                size = source["size"]?.jsonPrimitive?.longOrNull ?: -1L,
                changelog = (pkg?.takeIf { "changelog" in it }?.string("changelog") ?: o.string("changelog")).trim(),
                tag = source.string("tag").takeIf { it.matches(TAG_REGEX) && !it.contains("..") },
            )
        }.getOrNull()
    }
}
