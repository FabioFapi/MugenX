package com.rix.mugenx.feature.settings.platform

import android.content.ClipData
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.appcompat.app.AppCompatDelegate
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import androidx.core.os.LocaleListCompat
import com.rix.mugenx.core.common.AppLog
import com.rix.mugenx.core.resources.*
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource

@Composable
actual fun rememberOpenAuthPage(): (url: String) -> Unit {
    val context = LocalContext.current
    return remember(context) { { url: String -> CustomTabsIntent.Builder().build().launchUrl(context, Uri.parse(url)) } }
}

@Composable
actual fun rememberBatteryOptimization(): BatteryOptimization? {
    val context = LocalContext.current
    return remember(context) {
        BatteryOptimization(
            isIgnoring = { context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName) },
            request = {
                runCatching {
                    context.startActivity(
                        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}")),
                    )
                }.onFailure { context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
            },
        )
    }
}

actual fun applyAppLanguage(tag: String?) {
    AppCompatDelegate.setApplicationLocales(
        if (tag == null) LocaleListCompat.getEmptyLocaleList() else LocaleListCompat.forLanguageTags(tag),
    )
}

actual fun readAppLog(): String =
    ProcessBuilder("logcat", "-d", "-t", "500", "--pid=${android.os.Process.myPid()}")
        .redirectErrorStream(true)
        .start()
        .inputStream
        .bufferedReader()
        .readText()

actual fun backupFolderLabel(folder: String): String =
    runCatching { android.provider.DocumentsContract.getTreeDocumentId(Uri.parse(folder)) }.getOrNull() ?: folder

@Composable
actual fun rememberCopyText(): (text: String) -> Unit {
    val context = LocalContext.current
    return remember(context) {
        { text: String ->
            val clipboard = context.getSystemService(android.content.ClipboardManager::class.java)
            clipboard?.setPrimaryClip(android.content.ClipData.newPlainText("MugenX", text))
        }
    }
}

@Composable
actual fun rememberVideoPlayers(): List<VideoPlayerApp> {
    val context = LocalContext.current
    return remember(context) {
        val packageManager = context.packageManager
        val intent = Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse("https://example.com/video.mp4"), "video/*")
        val apps = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            packageManager.queryIntentActivities(intent, 0)
        }
        apps.map { it.activityInfo.packageName to it.loadLabel(packageManager).toString() }
            .filter { (packageName, _) -> packageName != context.packageName }
            .distinctBy { (packageName, _) -> packageName }
            .map { (packageName, label) -> VideoPlayerApp(packageName, label) }
            .sortedBy { it.label.lowercase() }
    }
}

@Composable
actual fun rememberShareApp(versionName: String): (suspend () -> Boolean)? {
    val context = LocalContext.current
    val title = stringResource(Res.string.settings_share_apk)
    return remember(context, versionName, title) {
        val installed = context.applicationInfo
        if (!installed.splitSourceDirs.isNullOrEmpty()) return@remember null
        suspend {
            try {
                val apk = withContext(Dispatchers.IO) {
                    val folder = File(context.cacheDir, "shared").apply { deleteRecursively(); mkdirs() }
                    File(installed.sourceDir).copyTo(File(folder, "MugenX-$versionName.apk"))
                }
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", apk)
                val send = Intent(Intent.ACTION_SEND)
                    .setType("application/vnd.android.package-archive")
                    .putExtra(Intent.EXTRA_STREAM, uri)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                send.clipData = ClipData.newRawUri(apk.name, uri)
                context.startActivity(Intent.createChooser(send, title))
                true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLog.w("ShareApp", "sharing the APK failed", e)
                false
            }
        }
    }
}

actual fun systemDescription(): String =
    "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) · ${Build.MANUFACTURER} ${Build.MODEL} · ${Build.SUPPORTED_ABIS.firstOrNull().orEmpty()}"
