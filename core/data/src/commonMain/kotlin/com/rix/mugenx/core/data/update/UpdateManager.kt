package com.rix.mugenx.core.data.update

import com.rix.mugenx.core.common.AppLog
import com.rix.mugenx.core.common.AppPaths
import com.rix.mugenx.core.common.ioDispatcher
import com.rix.mugenx.core.common.systemFileSystem
import com.rix.mugenx.core.network.SettingsRepository
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.resources.UiText
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentLength
import io.ktor.http.isSuccess
import io.ktor.utils.io.readAvailable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okio.HashingSink
import okio.IOException
import okio.Path
import okio.buffer
import okio.use
import org.jetbrains.compose.resources.getString

/**
 * In-app update of the release build, on every platform:
 * 1. reads version.json from the latest GitHub release (UpdateConfig.baseUrl) and picks the
 *    package of this platform ([AppInstaller.packageKey]: APK, MSI, DMG or AppImage);
 * 2. downloads the package with progress and checks its SHA-256 fingerprint;
 * 3. hands it to the platform [AppInstaller] (on Android PackageInstaller: the system asks the
 *    user to confirm; on desktop the OS installer is started and the app closes).
 * UpdateConfig comes from the app module: updates are disabled in debug builds (on desktop also
 * when running from sources) and when no address is configured. UpdateState is shown in the
 * settings (menu and App updates page). The silent check at app start, which can be turned off
 * (AppPreferences.appUpdateCheck), also raises promptVisible: the app then offers the new version
 * in a dialog, once per version until the app is started again.
 */

data class UpdateConfig(
    val baseUrl: String,
    val currentVersionCode: Int,
    val currentVersionName: String,
    val isDebugBuild: Boolean,
) {
    val enabled: Boolean get() = !isDebugBuild && baseUrl.isNotBlank()
}

sealed interface UpdateState {
    data object Disabled : UpdateState
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(val info: UpdateInfo) : UpdateState
    data class Downloading(val info: UpdateInfo, val progress: Float) : UpdateState

    data class NeedsConfirmation(val info: UpdateInfo, val confirm: () -> Unit) : UpdateState
    data class Installing(val info: UpdateInfo) : UpdateState
    data class Error(val message: UiText, val info: UpdateInfo? = null) : UpdateState
}

sealed interface InstallOutcome {
    data class NeedsUserAction(val confirm: () -> Unit) : InstallOutcome
    data object Success : InstallOutcome
    data object Aborted : InstallOutcome
    data class Failure(val message: String) : InstallOutcome
}

interface AppInstaller {
    val supported: Boolean

    val packageKey: String

    fun install(packageFile: Path)
}

class UpdateManager(
    private val client: HttpClient,
    private val paths: AppPaths,
    private val installer: AppInstaller,
    val config: UpdateConfig,
    private val settings: SettingsRepository,
) {
    private val baseUrl = config.baseUrl.trimEnd('/')
    val enabled: Boolean = config.enabled && installer.supported

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val _state = MutableStateFlow<UpdateState>(if (enabled) UpdateState.Idle else UpdateState.Disabled)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    private val _promptVisible = MutableStateFlow(false)
    val promptVisible: StateFlow<Boolean> = _promptVisible.asStateFlow()
    private var promptedVersionCode: Int? = null

    fun checkAtStartup() {
        if (!settings.preferences.value.appUpdateCheck) return
        check(silent = true)
    }

    fun check(silent: Boolean = false) {
        if (!enabled) return
        val current = _state.value
        if (current is UpdateState.Checking || current is UpdateState.Downloading || current is UpdateState.Installing) return
        _state.value = UpdateState.Checking
        scope.launch {
            _state.value = try {
                val info = fetchInfo()
                if (info.isNewerThan(config.currentVersionCode, config.currentVersionName)) {
                    if (silent) prompt(info)
                    UpdateState.Available(info)
                } else {
                    UpdateState.UpToDate
                }
            } catch (e: Exception) {
                AppLog.w(TAG, "update check failed", e)
                if (silent) UpdateState.Idle else UpdateState.Error(UiText.Res(Res.string.update_error_check, e.reason()))
            }
        }
    }

    fun dismissPrompt() {
        _promptVisible.value = false
    }

    private fun prompt(info: UpdateInfo) {
        if (promptedVersionCode == info.versionCode) return
        promptedVersionCode = info.versionCode
        _promptVisible.value = true
    }

    fun downloadAndInstall(info: UpdateInfo) {
        if (!enabled) return
        _state.value = UpdateState.Downloading(info, 0f)
        scope.launch {
            try {
                val file = download(info) { p -> _state.value = UpdateState.Downloading(info, p) }
                _state.value = UpdateState.Installing(info)
                withContext(ioDispatcher) { installer.install(file) }
            } catch (e: Exception) {
                AppLog.w(TAG, "update failed", e)
                _state.value = UpdateState.Error(UiText.Res(Res.string.update_error_download, e.reason()), info)
            }
        }
    }

    fun onInstallResult(outcome: InstallOutcome) {
        val info = when (val s = _state.value) {
            is UpdateState.Installing -> s.info
            is UpdateState.NeedsConfirmation -> s.info
            else -> null
        }
        _state.value = when (outcome) {
            is InstallOutcome.NeedsUserAction ->
                if (info != null) UpdateState.NeedsConfirmation(info, outcome.confirm) else UpdateState.Idle
            InstallOutcome.Success, InstallOutcome.Aborted -> UpdateState.Idle
            is InstallOutcome.Failure -> UpdateState.Error(UiText.Res(Res.string.update_error_install, outcome.message), info)
        }
    }

    fun confirmationShown(info: UpdateInfo) {
        if (_state.value is UpdateState.NeedsConfirmation) _state.value = UpdateState.Installing(info)
    }

    private suspend fun fetchInfo(): UpdateInfo = withContext(ioDispatcher) {
        val response = client.get("$baseUrl/version.json") { header("Cache-Control", "no-cache") }
        if (response.status == HttpStatusCode.NotFound) throw IOException(getString(Res.string.update_error_not_published))
        if (!response.status.isSuccess()) throw IOException("HTTP ${response.status.value}")
        UpdateInfo.parse(response.bodyAsText(), installer.packageKey) ?: throw IOException(getString(Res.string.update_error_invalid_info))
    }

    private suspend fun download(info: UpdateInfo, onProgress: (Float) -> Unit): Path = withContext(ioDispatcher) {
        val fs = systemFileSystem
        val dir = paths.cache / "updates"
        fs.deleteRecursively(dir)
        fs.createDirectories(dir)
        val file = dir / info.file

        val sha = client.prepareGet(info.packageUrl(baseUrl)).execute { response ->
            if (!response.status.isSuccess()) throw IOException("HTTP ${response.status.value}")
            val total = response.contentLength()?.takeIf { it > 0 } ?: info.size
            val channel = response.bodyAsChannel()
            val hashing = HashingSink.sha256(fs.sink(file))
            hashing.buffer().use { output ->
                val buffer = ByteArray(64 * 1024)
                var done = 0L
                var lastReport = 0f
                while (true) {
                    val n = channel.readAvailable(buffer, 0, buffer.size)
                    if (n < 0) break
                    if (n == 0) continue
                    output.write(buffer, 0, n)
                    done += n
                    if (total > 0) {
                        val p = (done.toFloat() / total).coerceIn(0f, 1f)
                        if (p - lastReport >= 0.01f) {
                            lastReport = p
                            withContext(Dispatchers.Main) { onProgress(p) }
                        }
                    }
                }
            }
            hashing.hash.hex()
        }

        if (sha != info.sha256) {
            fs.delete(file)
            throw IOException(getString(Res.string.update_error_checksum))
        }
        file
    }

    private fun Throwable.reason(): String = message?.takeIf { it.isNotBlank() } ?: this::class.simpleName.orEmpty()

    companion object {
        private const val TAG = "UpdateManager"
    }
}
