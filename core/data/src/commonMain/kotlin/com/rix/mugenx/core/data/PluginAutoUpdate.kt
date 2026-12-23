package com.rix.mugenx.core.data

import com.rix.mugenx.core.network.SettingsRepository
import com.rix.mugenx.core.resources.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString

/**
 * Automatic plugin updates. PluginUpdateScheduler follows the "update plugins automatically"
 * setting and keeps a periodic background job (network required) scheduled or cancelled;
 * PluginAutoUpdateJob reads every repository, installs the compatible newer versions and posts a
 * notification listing the plugins it updated.
 */

class PluginUpdateScheduler(
    private val scheduler: BackgroundScheduler,
    private val settings: SettingsRepository,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    fun start() {
        scope.launch {
            settings.preferences.map { it.pluginAutoUpdate }.distinctUntilChanged().collect { enabled ->
                if (enabled) {
                    scheduler.schedulePeriodic(BackgroundJob.PLUGIN_UPDATE, INTERVAL_HOURS, JobConstraints(requiresNetwork = true))
                } else {
                    scheduler.cancel(BackgroundJob.PLUGIN_UPDATE)
                }
            }
        }
    }

    private companion object {
        const val INTERVAL_HOURS = 12L
    }
}

class PluginAutoUpdateJob(
    private val updater: PluginUpdater,
    private val settings: SettingsRepository,
    private val notifier: AppNotifier,
) {
    suspend fun run() {
        if (!settings.preferences.value.pluginAutoUpdate) return
        val updates = updater.availableUpdates(updater.catalog())
        val updated = updater.updateAll(updates)
        if (updated.isEmpty()) return
        val text = updated.joinToString(", ")
        notifier.notify(
            channel = NotificationChannelKind.PLUGIN_UPDATES,
            id = NOTIFICATION_ID,
            title = getString(Res.string.plugin_updates_notification_title),
            text = text,
        )
    }

    private companion object {
        const val NOTIFICATION_ID = 4300
    }
}
