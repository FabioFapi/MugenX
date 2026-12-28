package com.rix.mugenx.core.data.apkext

import android.app.Application
import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.pm.PackageInfoCompat
import com.rix.mugenx.core.extensioncompat.ExtensionHost
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.resources.LocalizedException
import dalvik.system.PathClassLoader
import okhttp3.OkHttpClient
import java.io.File
import java.security.MessageDigest

/**
 * Loads APK anime extensions (the format of similar anime apps) without installing them in the
 * system: the APK is read with PackageManager.getPackageArchiveInfo and its classes run through a
 * PathClassLoader whose parent is the app's, which provides the extension API (core:extension-compat).
 * What an extension declares is described in ApkExtensions.kt.
 */
internal class ApkExtensionLoader(
    private val context: Context,
    private val okHttpClient: OkHttpClient,
) {
    fun load(apk: File): LoadedApkExtension {
        prepareHost()
        val pm = context.packageManager
        val info = pm.getPackageArchiveInfo(apk.absolutePath, PACKAGE_FLAGS)
            ?.takeIf { it.isAnimeExtension() }
            ?: throw LocalizedException(Res.string.plugin_error_not_extension)
        val appInfo = info.applicationInfo ?: throw LocalizedException(Res.string.plugin_error_not_extension)
        appInfo.sourceDir = apk.absolutePath
        appInfo.publicSourceDir = apk.absolutePath

        val libVersion = extensionLibVersion(info.versionName)
        val signature = signatureOf(info) ?: throw LocalizedException(Res.string.plugin_error_unsigned)
        val metadata = appInfo.metaData ?: throw LocalizedException(Res.string.plugin_error_not_extension)
        val classNames = extensionSourceClasses(metadata.getString(METADATA_SOURCE_CLASS), info.packageName)

        val classLoader = PathClassLoader(apk.absolutePath, null, javaClass.classLoader)
        return LoadedApkExtension(
            packageName = info.packageName,
            name = extensionName(pm.getApplicationLabel(appInfo).toString()),
            libVersion = libVersion,
            signature = signature,
            sources = instantiateSources(classNames, classLoader),
            nsfw = metadata.getInt(METADATA_NSFW) == 1,
        )
    }

    fun signatureOf(apk: File): String? =
        context.packageManager.getPackageArchiveInfo(apk.absolutePath, PACKAGE_FLAGS)?.let(::signatureOf)

    private fun prepareHost() {
        val app = context.applicationContext as Application
        val pkg = runCatching { context.packageManager.getPackageInfo(context.packageName, 0) }.getOrNull()
        ExtensionHost.init(
            application = app,
            client = okHttpClient,
            versionCode = pkg?.let { PackageInfoCompat.getLongVersionCode(it).toInt() } ?: 0,
            versionName = pkg?.versionName.orEmpty(),
        )
    }

    private fun PackageInfo.isAnimeExtension(): Boolean = reqFeatures.orEmpty().any { it.name == EXTENSION_FEATURE }

    private fun signatureOf(info: PackageInfo): String? {
        val signers = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.signingInfo?.let { signing ->
                if (signing.hasMultipleSigners()) signing.apkContentsSigners else signing.signingCertificateHistory
            }
        } else {
            @Suppress("DEPRECATION")
            info.signatures
        }
        val last = signers?.lastOrNull() ?: return null
        return MessageDigest.getInstance("SHA-256").digest(last.toByteArray()).joinToString("") { "%02x".format(it) }
    }

    companion object {
        @Suppress("DEPRECATION")
        private val PACKAGE_FLAGS = PackageManager.GET_META_DATA or
            PackageManager.GET_CONFIGURATIONS or
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
    }
}
