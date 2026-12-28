package com.rix.mugenx.core.data.apkext

import com.android.apksig.ApkVerifier
import com.rix.mugenx.androidshim.AndroidShim
import com.rix.mugenx.core.extensioncompat.ExtensionHost
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.resources.LocalizedException
import java.io.File
import java.net.URLClassLoader
import java.security.MessageDigest
import javax.xml.parsers.DocumentBuilderFactory
import net.dongliu.apk.parser.ApkFile
import okhttp3.OkHttpClient
import org.w3c.dom.Element

/**
 * Loads APK anime extensions on desktop: the manifest is read with apk-parser, the signing
 * certificate with apksig (the same SHA-256 fingerprint Android computes), and the code runs
 * converted to JVM bytecode (ApkJarConverter) through a URLClassLoader whose parent is the app's,
 * which provides the extension API (core:extension-compat) and the Android classes it uses
 * (core:android-shim). Extension settings and cookies are kept in [dataDir].
 */
internal class DesktopApkExtensionLoader(
    private val okHttpClient: OkHttpClient,
    private val appVersion: String,
    private val dataDir: File,
) {
    fun load(apk: File): LoadedApkExtension {
        prepareHost()
        val manifest = readManifest(apk)
        val libVersion = extensionLibVersion(manifest.versionName)
        val signature = signatureOf(apk) ?: throw LocalizedException(Res.string.plugin_error_unsigned)
        val classNames = extensionSourceClasses(manifest.metaData[METADATA_SOURCE_CLASS], manifest.packageName)

        val jar = ApkJarConverter.jarFor(apk)
        val classLoader = URLClassLoader(arrayOf(jar.toURI().toURL()), javaClass.classLoader)
        return LoadedApkExtension(
            packageName = manifest.packageName,
            name = extensionName(manifest.label),
            libVersion = libVersion,
            signature = signature,
            sources = instantiateSources(classNames, classLoader),
            nsfw = manifest.metaData[METADATA_NSFW]?.let { runCatching { Integer.decode(it) }.getOrNull() } == 1,
        )
    }

    fun signatureOf(apk: File): String? {
        val result = runCatching { ApkVerifier.Builder(apk).build().verify() }.getOrNull() ?: return null
        if (!result.isVerified) return null
        val certificate = result.signerCertificates.lastOrNull() ?: return null
        return MessageDigest.getInstance("SHA-256").digest(certificate.encoded).joinToString("") { "%02x".format(it) }
    }

    fun deleteStaleJars(pluginsDir: File) = ApkJarConverter.deleteStale(pluginsDir)

    private class Manifest(
        val packageName: String,
        val versionName: String?,
        val label: String,
        val metaData: Map<String, String>,
    )

    private fun readManifest(apk: File): Manifest {
        val parsed = runCatching {
            ApkFile(apk).use { file ->
                val meta = file.apkMeta
                if (meta.usesFeatures.none { it.name == EXTENSION_FEATURE }) return@use null
                val document = DocumentBuilderFactory.newInstance().apply {
                    setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
                }.newDocumentBuilder().parse(file.manifestXml.byteInputStream())
                val metaData = document.getElementsByTagName("meta-data").let { nodes ->
                    (0 until nodes.length).mapNotNull { i ->
                        val element = nodes.item(i) as? Element ?: return@mapNotNull null
                        val name = element.getAttribute("android:name").takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                        name to element.getAttribute("android:value")
                    }.toMap()
                }
                Manifest(meta.packageName, meta.versionName, meta.label ?: meta.packageName, metaData)
            }
        }.getOrNull()
        return parsed ?: throw LocalizedException(Res.string.plugin_error_not_extension)
    }

    private fun prepareHost() {
        ExtensionHost.init(
            application = AndroidShim.init(dataDir),
            client = okHttpClient,
            versionCode = 0,
            versionName = appVersion,
        )
    }
}
