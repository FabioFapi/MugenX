package com.rix.mugenx.core.data

import com.rix.mugenx.core.common.toLocalDateTime
import com.rix.mugenx.core.database.PlaybackProgressEntity
import com.rix.mugenx.core.database.WatchActivityEntity
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus

/**
 * Watch activity: how much was actually watched, when (local day and hour) and of which title.
 * Pure logic, kept apart from the database so it can be tested.
 */
object WatchActivity {
    const val MAX_SPEED = 2.5f

    const val MAX_SAVE_GAP_MS = 60_000L

    const val SLACK_MS = 1_500L

    const val STREAK_MIN_MS = 60_000L

    const val CHART_DAYS = 30

    fun watchedBetween(previousPositionMs: Long, previousAtMs: Long, positionMs: Long, nowMs: Long): Long {
        val delta = positionMs - previousPositionMs
        if (delta <= 0) return 0L
        val window = (nowMs - previousAtMs).coerceIn(0L, MAX_SAVE_GAP_MS)
        return if (delta <= window * MAX_SPEED + SLACK_MS) delta else 0L
    }

    fun titleId(row: PlaybackProgressEntity): String = row.seriesId ?: row.itemId

    fun titleName(row: PlaybackProgressEntity): String = row.seriesTitle ?: row.title.substringBefore(" · ")

    fun dayAndHour(epochMillis: Long): Pair<Int, Int> {
        val time = epochMillis.toLocalDateTime()
        return time.date.toEpochDays().toInt() to time.hour
    }

    fun estimateFrom(progress: List<PlaybackProgressEntity>): List<WatchActivityEntity> =
        progress.filter { it.durationMs > 0 && it.positionMs > 0 }
            .groupBy { row ->
                val (day, hour) = dayAndHour(row.updatedAtEpochMillis)
                ActivityKey(day, hour, row.providerId, titleId(row))
            }
            .map { (key, rows) ->
                WatchActivityEntity(
                    day = key.day,
                    hour = key.hour,
                    providerId = key.providerId,
                    titleId = key.titleId,
                    title = titleName(rows.first()),
                    watchedMs = rows.sumOf { it.positionMs.coerceAtMost(it.durationMs) },
                    updatedAtEpochMillis = rows.maxOf { it.updatedAtEpochMillis },
                )
            }

    fun stats(rows: List<WatchActivityEntity>, today: LocalDate): ActivityStats {
        val todayIndex = today.toEpochDays().toInt()
        val byDay = rows.groupBy { it.day }.mapValues { (_, dayRows) -> dayRows.sumOf { it.watchedMs } }
        val chart = (CHART_DAYS - 1 downTo 0).map { back ->
            DayActivity(today.minus(back, DateTimeUnit.DAY), byDay[todayIndex - back] ?: 0L)
        }
        val activeDays = byDay.filterValues { it >= STREAK_MIN_MS }.keys
        var streakEnd = if (todayIndex in activeDays) todayIndex else todayIndex - 1
        var current = 0
        while (streakEnd in activeDays) {
            current++
            streakEnd--
        }
        var best = 0
        var run = 0
        var previous: Int? = null
        activeDays.sorted().forEach { day ->
            run = if (previous == day - 1) run + 1 else 1
            best = maxOf(best, run)
            previous = day
        }
        fun sumDays(from: Int, to: Int) = (from..to).sumOf { byDay[it] ?: 0L }
        val byWeekday = rows.groupBy { LocalDate.fromEpochDays(it.day).dayOfWeek }
            .mapValues { (_, dayRows) -> dayRows.sumOf { it.watchedMs } }
        val byPart = rows.groupBy { DayPart.of(it.hour) }.mapValues { (_, partRows) -> partRows.sumOf { it.watchedMs } }
        return ActivityStats(
            totalMs = rows.sumOf { it.watchedMs },
            last30Days = chart,
            currentStreak = current,
            bestStreak = maxOf(best, current),
            last7DaysMs = sumDays(todayIndex - 6, todayIndex),
            previous7DaysMs = sumDays(todayIndex - 13, todayIndex - 7),
            favoriteWeekday = byWeekday.filterValues { it > 0 }.maxByOrNull { it.value }?.key,
            favoriteDayPart = byPart.filterValues { it > 0 }.maxByOrNull { it.value }?.key,
        )
    }

    private data class ActivityKey(val day: Int, val hour: Int, val providerId: String, val titleId: String)
}

data class DayActivity(val date: LocalDate, val watchedMs: Long)

enum class DayPart {
    MORNING, AFTERNOON, EVENING, NIGHT;

    companion object {
        fun of(hour: Int): DayPart = when (hour) {
            in 5..11 -> MORNING
            in 12..17 -> AFTERNOON
            in 18..22 -> EVENING
            else -> NIGHT
        }
    }
}

data class ActivityStats(
    val totalMs: Long,
    val last30Days: List<DayActivity>,
    val currentStreak: Int,
    val bestStreak: Int,
    val last7DaysMs: Long,
    val previous7DaysMs: Long,
    val favoriteWeekday: DayOfWeek?,
    val favoriteDayPart: DayPart?,
)
