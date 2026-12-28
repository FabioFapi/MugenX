package com.rix.mugenx.feature.widgets

import android.appwidget.AppWidgetManager
import android.content.ComponentCallbacks
import android.content.ComponentName
import android.content.Context
import android.content.res.Configuration
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.updateAll
import com.rix.mugenx.core.common.AppLog
import com.rix.mugenx.core.data.BackgroundJob
import com.rix.mugenx.core.data.BackgroundScheduler
import com.rix.mugenx.core.data.JobConstraints
import com.rix.mugenx.core.data.PlaybackProgressRepository
import com.rix.mugenx.core.data.TitleUpdatesRepository
import com.rix.mugenx.core.data.UpcomingReleasesRepository
import com.rix.mugenx.core.network.SettingsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Keeps the widgets on the home screen up to date while the app's process lives: each kind is
 * drawn again when what it shows, the theme or the language changes, and nothing is followed
 * for a kind nobody has placed. The position of the video being watched counts in steps, or the
 * widget would be drawn every few seconds.
 *
 * With a calendar widget placed, its releases are looked for twice a day, also with the app closed,
 * and again when the followed titles change.
 */
enum class WidgetKind(internal val receiver: Class<out GlanceAppWidgetReceiver>, internal val create: () -> GlanceAppWidget) {
    CONTINUE_WATCHING(ContinueWatchingWidgetReceiver::class.java, ::ContinueWatchingWidget),
    NEW_EPISODES(NewEpisodesWidgetReceiver::class.java, ::NewEpisodesWidget),
    CALENDAR(CalendarWidgetReceiver::class.java, ::CalendarWidget),
}

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
class WidgetUpdates(
    private val context: Context,
    private val progress: PlaybackProgressRepository,
    private val updates: TitleUpdatesRepository,
    private val upcoming: UpcomingReleasesRepository,
    private val settings: SettingsRepository,
    private val scheduler: BackgroundScheduler,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val placed = MutableStateFlow<Set<WidgetKind>>(emptySet())
    private val languages = MutableStateFlow("")

    fun start() {
        languages.value = context.resources.configuration.locales.toLanguageTags()
        context.registerComponentCallbacks(object : ComponentCallbacks {
            override fun onConfigurationChanged(newConfig: Configuration) {
                languages.value = newConfig.locales.toLanguageTags()
            }

            @Deprecated("Deprecated in Java")
            override fun onLowMemory() = Unit
        })
        WidgetKind.entries.forEach { kind ->
            scope.launch {
                whilePlaced(kind) { combine(shownBy(kind), look) { content, look -> content to look }.distinctUntilChanged() }
                    .debounce(SETTLE_MS)
                    .collect { redraw(kind) }
            }
        }
        scope.launch {
            placed.map { WidgetKind.CALENDAR in it }.distinctUntilChanged().collect { shown ->
                if (shown) {
                    scheduler.schedulePeriodic(BackgroundJob.UPCOMING_RELEASES, RELEASES_EVERY_HOURS, NETWORK)
                } else if (checked) {
                    scheduler.cancel(BackgroundJob.UPCOMING_RELEASES)
                }
            }
        }
        scope.launch {
            whilePlaced(WidgetKind.CALENDAR) { upcoming.outdated }
                .debounce(FOLLOWED_SETTLE_MS)
                .collect { outdated -> if (outdated) scheduler.runOnce(BackgroundJob.UPCOMING_RELEASES, NETWORK) }
        }
        findPlaced()
    }

    @Volatile private var checked = false

    fun findPlaced() {
        val manager = AppWidgetManager.getInstance(context) as AppWidgetManager? ?: return
        checked = true
        placed.value = WidgetKind.entries.filterTo(mutableSetOf()) { manager.getAppWidgetIds(ComponentName(context, it.receiver)).isNotEmpty() }
    }

    private val look: Flow<Any> = combine(settings.preferences.map { WidgetTheme.of(it) }, languages, ::Pair).distinctUntilChanged()

    private fun shownBy(kind: WidgetKind): Flow<Any> = when (kind) {
        WidgetKind.CONTINUE_WATCHING -> progress.observeContinueWatching().map { entries ->
            entries.map { listOf(it.key, it.item.id, it.label, it.imageUrl, if (it.durationMs > 0) it.positionMs * STEPS / it.durationMs else 0) }
        }
        WidgetKind.NEW_EPISODES -> updates.observeUpdates()
        WidgetKind.CALENDAR -> upcoming.observe().map { it.orEmpty() }
    }

    private fun <T> whilePlaced(kind: WidgetKind, flow: () -> Flow<T>): Flow<T> =
        placed.map { kind in it }.distinctUntilChanged().flatMapLatest { shown -> if (shown) flow() else emptyFlow() }

    private suspend fun redraw(kind: WidgetKind) {
        try {
            kind.create().updateAll(context)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.w(TAG, "widget $kind not updated", e)
        }
    }

    private companion object {
        const val TAG = "WidgetUpdates"
        const val SETTLE_MS = 1_000L
        const val FOLLOWED_SETTLE_MS = 5_000L
        const val RELEASES_EVERY_HOURS = 12L
        const val STEPS = 20
        val NETWORK = JobConstraints(requiresNetwork = true)
    }
}
