package com.rix.mugenx.core.data

import com.rix.mugenx.core.common.AppLog
import com.rix.mugenx.core.data.linux.LinuxNotifications
import com.rix.mugenx.core.data.linux.LinuxStatusNotifier
import java.awt.Color
import java.awt.MenuItem
import java.awt.PopupMenu
import java.awt.event.ActionListener
import java.awt.SystemTray
import java.awt.TrayIcon
import javax.imageio.ImageIO
import java.awt.image.BufferedImage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

/**
 * Desktop scheduler: periodic jobs run on coroutine timers while the app is open (desktop apps
 * have no system job scheduler that survives the process). The first run happens shortly after
 * start-up, then every interval.
 */
class CoroutineScheduler : BackgroundScheduler, KoinComponent {
    private val runner: BackgroundJobRunner by inject()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val jobs = mutableMapOf<BackgroundJob, Pair<Long, Job>>()

    @Synchronized
    override fun schedulePeriodic(job: BackgroundJob, intervalHours: Long, constraints: JobConstraints, replace: Boolean) {
        val existing = jobs[job]
        if (existing != null && existing.second.isActive && (!replace || existing.first == intervalHours)) return
        existing?.second?.cancel()
        jobs[job] = intervalHours to scope.launch {
            delay(FIRST_RUN_DELAY_MS)
            while (isActive) {
                runCatching { runner.run(job) }.onFailure { AppLog.w(TAG, "job $job failed", it) }
                delay(intervalHours * 3_600_000L)
            }
        }
    }

    @Synchronized
    override fun cancel(job: BackgroundJob) {
        jobs.remove(job)?.second?.cancel()
    }

    override fun runOnce(job: BackgroundJob, constraints: JobConstraints) {
        scope.launch { runCatching { runner.run(job) }.onFailure { AppLog.w(TAG, "job $job failed", it) } }
    }

    private companion object {
        const val TAG = "CoroutineScheduler"
        const val FIRST_RUN_DELAY_MS = 60_000L
    }
}

object DesktopTray {
    private val image: BufferedImage by lazy {
        Thread.currentThread().contextClassLoader.getResourceAsStream("app_icon.png")
            ?.use { ImageIO.read(it) }
            ?: BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB).apply {
                createGraphics().run {
                    color = Color(0xB9, 0x8F, 0x1C)
                    fillOval(0, 0, 16, 16)
                    dispose()
                }
            }
    }

    private val linux: LinuxStatusNotifier? by lazy { LinuxStatusNotifier.start(image) }

    private val awt: TrayIcon? by lazy {
        if (linux != null) return@lazy null
        runCatching {
            if (!SystemTray.isSupported()) return@runCatching null
            TrayIcon(image, "MugenX").also {
                it.isImageAutoSize = true
                SystemTray.getSystemTray().add(it)
            }
        }.onFailure { AppLog.w("DesktopTray", "system tray unavailable", it) }.getOrNull()
    }

    fun init() {
        if (linux == null) awt
        if (!available) AppLog.d("DesktopTray", "no system tray on this desktop")
    }

    val available: Boolean get() = linux != null || awt != null

    private var openListener: ActionListener? = null

    fun setMenu(openLabel: String, quitLabel: String, onOpen: () -> Unit, onQuit: () -> Unit) {
        linux?.let { it.setMenu(openLabel, quitLabel, onOpen, onQuit); return }
        val tray = awt ?: return
        tray.popupMenu = PopupMenu().apply {
            add(MenuItem(openLabel).apply { addActionListener { onOpen() } })
            addSeparator()
            add(MenuItem(quitLabel).apply { addActionListener { onQuit() } })
        }
        openListener?.let(tray::removeActionListener)
        openListener = ActionListener { onOpen() }.also(tray::addActionListener)
    }

    fun message(title: String, text: String): Boolean {
        if (LinuxNotifications.notify(title, text)) return true
        val tray = awt ?: return false
        tray.displayMessage(title, text, TrayIcon.MessageType.INFO)
        return true
    }

    fun remove() {
        linux?.remove()
        val tray = awt ?: return
        runCatching { SystemTray.getSystemTray().remove(tray) }
    }
}

class TrayNotifier : AppNotifier {
    override suspend fun notify(channel: NotificationChannelKind, id: Int, title: String, text: String, bigText: String) {
        withContext(Dispatchers.Default) {
            if (!DesktopTray.message(title, bigText)) AppLog.d("Notification", "$title: $bigText")
        }
    }
}
