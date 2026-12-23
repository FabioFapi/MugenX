package com.rix.mugenx.core.data

import com.rix.mugenx.core.common.currentTimeMillis
import com.rix.mugenx.core.database.ReleaseReminderDao
import com.rix.mugenx.core.database.ReleaseReminderEntity
import com.rix.mugenx.core.model.ScheduledRelease
import com.rix.mugenx.core.resources.Res
import com.rix.mugenx.core.resources.calendar_episode
import com.rix.mugenx.core.resources.reminder_notification_text
import com.rix.mugenx.core.resources.reminder_notification_title
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.jetbrains.compose.resources.getString

/**
 * Release reminders set from the calendar (the bell on a release): when the episode airs, a
 * system notification says it is out. Reminders are stored in the database; [ReminderAlarms] wakes
 * the app at the airing time on each platform (WorkManager on Android, timers while the app runs
 * on desktop) and calls [fire], which notifies once and forgets the reminder.
 */

data class ReminderKey(val providerId: String, val itemId: String, val episodeNumber: Int) {
    val id: String get() = "$providerId\u0000$itemId\u0000$episodeNumber"

    companion object {
        fun of(providerId: String, release: ScheduledRelease) =
            ReminderKey(providerId, release.item.id, release.episodeNumber ?: NO_EPISODE)

        fun parse(id: String): ReminderKey? = id.split('\u0000').takeIf { it.size == 3 }?.let { (provider, item, episode) ->
            episode.toIntOrNull()?.let { ReminderKey(provider, item, it) }
        }

        const val NO_EPISODE = -1
    }
}

interface ReminderAlarms {
    fun schedule(key: ReminderKey, atEpochMillis: Long)

    fun cancel(key: ReminderKey)
}

class ReleaseReminderRepository(
    private val dao: ReleaseReminderDao,
    private val alarms: ReminderAlarms,
    private val notifier: AppNotifier,
    private val everyDao: suspend () -> List<ReleaseReminderDao> = { listOf(dao) },
) {
    fun observeKeys(): Flow<Set<ReminderKey>> =
        dao.observeAll().map { list -> list.mapTo(mutableSetOf()) { ReminderKey(it.providerId, it.itemId, it.episodeNumber) } }

    suspend fun toggle(providerId: String, release: ScheduledRelease) {
        val key = ReminderKey.of(providerId, release)
        if (dao.get(key.providerId, key.itemId, key.episodeNumber) != null) {
            dao.delete(key.providerId, key.itemId, key.episodeNumber)
            if (everyDao().none { it.get(key.providerId, key.itemId, key.episodeNumber) != null }) alarms.cancel(key)
            return
        }
        if (release.airingAtEpochMillis <= currentTimeMillis()) return
        dao.upsert(
            ReleaseReminderEntity(
                providerId = key.providerId,
                itemId = key.itemId,
                episodeNumber = key.episodeNumber,
                title = release.item.title,
                posterUrl = release.item.posterUrl,
                airingAtEpochMillis = release.airingAtEpochMillis,
                createdAtEpochMillis = currentTimeMillis(),
            ),
        )
        alarms.schedule(key, release.airingAtEpochMillis)
    }

    suspend fun fire(key: ReminderKey) {
        val waiting = everyDao().mapNotNull { dao -> dao.get(key.providerId, key.itemId, key.episodeNumber)?.let { dao to it } }
        waiting.forEach { (dao, _) -> dao.delete(key.providerId, key.itemId, key.episodeNumber) }
        val reminder = waiting.firstOrNull()?.second ?: return
        val episode = reminder.episodeNumber.takeIf { it != ReminderKey.NO_EPISODE }?.let { getString(Res.string.calendar_episode, it) }
        val text = episode?.let { getString(Res.string.reminder_notification_text, reminder.title, it) } ?: reminder.title
        notifier.notify(
            channel = NotificationChannelKind.RELEASE_REMINDERS,
            id = key.id.hashCode(),
            title = getString(Res.string.reminder_notification_title),
            text = text,
        )
    }

    suspend fun restore() {
        val now = currentTimeMillis()
        everyDao().flatMap { dao -> dao.getAll().map { dao to it } }.forEach { (dao, reminder) ->
            val key = ReminderKey(reminder.providerId, reminder.itemId, reminder.episodeNumber)
            when {
                reminder.airingAtEpochMillis > now -> alarms.schedule(key, reminder.airingAtEpochMillis)
                now - reminder.airingAtEpochMillis <= MISSED_WINDOW_MS -> fire(key)
                else -> dao.delete(key.providerId, key.itemId, key.episodeNumber)
            }
        }
    }

    private companion object {
        const val MISSED_WINDOW_MS = 12 * 3_600_000L
    }
}
