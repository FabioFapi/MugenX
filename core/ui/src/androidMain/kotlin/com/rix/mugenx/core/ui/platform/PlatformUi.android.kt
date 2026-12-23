package com.rix.mugenx.core.ui.platform

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.rix.mugenx.core.common.ioDispatcher
import kotlinx.coroutines.withContext

@Composable
actual fun platformDynamicColorScheme(dark: Boolean): ColorScheme? {
    if (!dynamicColorSupported) return null
    val context = LocalContext.current
    return if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
}

actual val dynamicColorSupported: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

actual val isMacOs: Boolean = false

@Composable
actual fun windowSizeDp(): DpSize {
    val configuration = LocalConfiguration.current
    return DpSize(configuration.screenWidthDp.dp, configuration.screenHeightDp.dp)
}

@Composable
actual fun PlatformBackHandler(enabled: Boolean, priority: Int, onBack: () -> Unit) {
    BackHandler(enabled = enabled, onBack = onBack)
}

@Composable
actual fun rememberOpenFileLauncher(
    mimeTypes: List<String>,
    extensions: List<String>,
    onResult: (PickedFile?) -> Unit,
): () -> Unit {
    val context = LocalContext.current.applicationContext
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) {
            onResult(null)
            return@rememberLauncherForActivityResult
        }
        val name = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        } ?: uri.lastPathSegment.orEmpty()
        onResult(
            PickedFile(name, uri.toString()) {
                withContext(ioDispatcher) {
                    context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: ByteArray(0)
                }
            },
        )
    }
    return remember(launcher, mimeTypes) { { launcher.launch(mimeTypes.toTypedArray()) } }
}

@Composable
actual fun rememberSaveFileLauncher(
    mimeType: String,
    onResult: (SaveTarget?) -> Unit,
): (suggestedName: String) -> Unit {
    val context = LocalContext.current.applicationContext
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(mimeType)) { uri: Uri? ->
        if (uri == null) {
            onResult(null)
            return@rememberLauncherForActivityResult
        }
        onResult(
            SaveTarget(uri.lastPathSegment.orEmpty()) { bytes ->
                withContext(ioDispatcher) {
                    context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(bytes) }
                }
            },
        )
    }
    return remember(launcher) { { name: String -> launcher.launch(name) } }
}

@Composable
actual fun rememberPickFolderLauncher(onResult: (String?) -> Unit): () -> Unit {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
        onResult(uri?.toString())
    }
    return remember(launcher) { { launcher.launch(null) } }
}

@Composable
actual fun rememberShareText(): (String) -> Unit {
    val context = LocalContext.current
    return remember(context) {
        { text: String ->
            val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
            context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
}

@Composable
actual fun rememberExternalLauncher(): ExternalLauncher {
    val context = LocalContext.current
    return remember(context) {
        object : ExternalLauncher {
            override fun openVideo(uri: String, mimeType: String?, title: String?, headers: Map<String, String>, player: String?) {
                val intent = Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse(uri), mimeType ?: "video/*").apply {
                    title?.let { putExtra("title", it) }
                    if (headers.isNotEmpty()) putExtra("headers", headers.flatMap { listOf(it.key, it.value) }.toTypedArray())
                }
                if (player != null && runCatching { context.startActivity(Intent(intent).setPackage(player)) }.isSuccess) return
                runCatching { context.startActivity(intent) }
            }

            override fun openUri(uri: String) {
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(uri))) }
            }
        }
    }
}

@Composable
actual fun rememberNotificationPermissionGate(): (action: () -> Unit) -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    return remember(context, launcher) {
        { action: () -> Unit ->
            if (Build.VERSION.SDK_INT >= 33 &&
                androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) !=
                android.content.pm.PackageManager.PERMISSION_GRANTED
            ) {
                launcher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
            }
            action()
        }
    }
}

@Composable
actual fun rememberVoiceSearchLauncher(onResult: (String) -> Unit): (() -> Unit)? {
    val context = LocalContext.current
    val language = LocalConfiguration.current.locales[0].toLanguageTag()
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        result.data?.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let(onResult)
    }
    val intent = remember(language) {
        Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE, language)
    }
    val available = remember(context) { intent.resolveActivity(context.packageManager) != null }
    return if (available) {
        { runCatching { launcher.launch(intent) } }
    } else {
        null
    }
}

@Composable
actual fun rememberIsOnline(): Boolean {
    val context = LocalContext.current
    val manager = remember(context) { context.getSystemService(android.net.ConnectivityManager::class.java) }
    var online by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(manager.isOnlineNow()) }
    androidx.compose.runtime.DisposableEffect(manager) {
        val callback = object : android.net.ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: android.net.Network) {
                online = manager.isOnlineNow()
            }

            override fun onLost(network: android.net.Network) {
                online = manager.isOnlineNow()
            }

            override fun onCapabilitiesChanged(network: android.net.Network, capabilities: android.net.NetworkCapabilities) {
                online = manager.isOnlineNow()
            }
        }
        runCatching { manager.registerDefaultNetworkCallback(callback) }
        onDispose { runCatching { manager.unregisterNetworkCallback(callback) } }
    }
    return online
}

private fun android.net.ConnectivityManager?.isOnlineNow(): Boolean {
    val manager = this ?: return true
    val capabilities = manager.getNetworkCapabilities(manager.activeNetwork) ?: return false
    return capabilities.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
}

@Composable
actual fun StatusBarIconsEffect(lightIcons: Boolean) {
    val view = androidx.compose.ui.platform.LocalView.current
    if (view.isInEditMode) return
    androidx.compose.runtime.DisposableEffect(lightIcons) {
        val window = view.context.findActivity()?.window ?: return@DisposableEffect onDispose {}
        val controller = androidx.core.view.WindowCompat.getInsetsController(window, view)
        val previous = controller.isAppearanceLightStatusBars
        controller.isAppearanceLightStatusBars = !lightIcons
        onDispose { controller.isAppearanceLightStatusBars = previous }
    }
}

@Composable
actual fun SystemBarsAppearanceEffect(darkTheme: Boolean) {
    val view = androidx.compose.ui.platform.LocalView.current
    if (view.isInEditMode) return
    androidx.compose.runtime.DisposableEffect(darkTheme) {
        val window = view.context.findActivity()?.window
        if (window != null) {
            val controller = androidx.core.view.WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !darkTheme
            controller.isAppearanceLightNavigationBars = !darkTheme
        }
        onDispose {}
    }
}

private tailrec fun android.content.Context.findActivity(): android.app.Activity? = when (this) {
    is android.app.Activity -> this
    is android.content.ContextWrapper -> baseContext.findActivity()
    else -> null
}
actual val blurSupported: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

@Composable
actual fun AppVerticalScrollbar(state: androidx.compose.foundation.lazy.LazyListState, modifier: androidx.compose.ui.Modifier) = Unit

actual val platformSystemFontFamily: androidx.compose.ui.text.font.FontFamily? = null

private const val LOCAL_NETWORK_PERMISSION_SDK = 37

@Composable
actual fun rememberLocalNetworkPermission(onResult: (Boolean) -> Unit): () -> Unit {
    val context = LocalContext.current
    val currentOnResult by rememberUpdatedState(onResult)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { currentOnResult(it) }
    return {
        val granted = Build.VERSION.SDK_INT < LOCAL_NETWORK_PERMISSION_SDK ||
            androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.ACCESS_LOCAL_NETWORK) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
        if (granted) currentOnResult(true) else launcher.launch(android.Manifest.permission.ACCESS_LOCAL_NETWORK)
    }
}

/** The scanner of Google Play services: it runs in its own process, so the app needs no camera permission. */
@Composable
actual fun rememberQrScanner(onResult: (String?) -> Unit): (() -> Unit)? {
    val context = LocalContext.current
    val currentOnResult by rememberUpdatedState(onResult)
    val available = remember(context) {
        context.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_CAMERA_ANY) &&
            com.google.android.gms.common.GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(context) ==
            com.google.android.gms.common.ConnectionResult.SUCCESS
    }
    if (!available) return null
    return {
        val options = com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions.Builder()
            .setBarcodeFormats(com.google.mlkit.vision.barcode.common.Barcode.FORMAT_QR_CODE)
            .enableAutoZoom()
            .build()
        com.google.mlkit.vision.codescanner.GmsBarcodeScanning.getClient(context, options).startScan()
            .addOnSuccessListener { currentOnResult(it.rawValue) }
            .addOnFailureListener { currentOnResult(null) }
    }
}
