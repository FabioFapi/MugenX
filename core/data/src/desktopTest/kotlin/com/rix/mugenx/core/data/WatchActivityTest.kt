package com.rix.mugenx.core.data

import com.rix.mugenx.core.database.PlaybackProgressEntity
import com.rix.mugenx.core.database.WatchActivityEntity
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class WatchActivityTest {

    @Test
    fun countsPlaybackButNotSeeks() {
        assertEquals(5_000, WatchActivity.watchedBetween(60_000, 0, 65_000, 5_000))
        assertEquals(10_000, WatchActivity.watchedBetween(60_000, 0, 70_000, 5_000))
        assertEquals(0, WatchActivity.watchedBetween(60_000, 0, 145_000, 5_000))
        assertEquals(0, WatchActivity.watchedBetween(60_000, 0, 30_000, 5_000))
        assertEquals(0, WatchActivity.watchedBetween(600_000, 0, 1_200_000, 3 * 86_400_000L))
        assertEquals(5_000, WatchActivity.watchedBetween(600_000, 0, 605_000, 3 * 86_400_000L))
    }

    private fun progress(itemId: String, seriesId: String?, positionMs: Long, at: Long) = PlaybackProgressEntity(
        providerId = "p", itemId = itemId, title = "Show · $itemId", posterUrl = null, type = "EPISODE",
        positionMs = positionMs, durationMs = 1_400_000, updatedAtEpochMillis = at, seriesId = seriesId, seriesTitle = "Show",
    )

    @Test
    fun estimateGroupsPositionsByTitleDayAndHour() {
        val at = 1_700_000_000_000L
        val rows = WatchActivity.estimateFrom(
            listOf(progress("e1", "s", 1_400_000, at), progress("e2", "s", 600_000, at + 60_000), progress("e3", "s", 0, at)),
        )
        val row = rows.single()
        assertEquals("s", row.titleId)
        assertEquals("Show", row.title)
        assertEquals(2_000_000, row.watchedMs)
    }

    private val today = LocalDate(2026, 11, 28)
    private fun day(back: Int) = today.toEpochDays().toInt() - back
    private fun activity(back: Int, minutes: Long, hour: Int = 21, title: String = "s") =
        WatchActivityEntity(day(back), hour, "p", title, title, minutes * 60_000, 0)

    @Test
    fun streaksChartAndWeekComparison() {
        val rows = listOf(
            activity(0, 30), activity(1, 45), activity(2, 20),
            activity(5, 60), activity(6, 60), activity(7, 60), activity(8, 60),
            activity(10, 90, hour = 9),
            activity(40, 500),
        )
        val stats = WatchActivity.stats(rows, today)
        assertEquals(3, stats.currentStreak)
        assertEquals(4, stats.bestStreak)
        assertEquals(30, stats.last30Days.size)
        assertEquals(today, stats.last30Days.last().date)
        assertEquals(30 * 60_000L, stats.last30Days.last().watchedMs)
        assertEquals((30 + 45 + 20 + 60 + 60) * 60_000L, stats.last7DaysMs)
        assertEquals((60 + 60 + 90) * 60_000L, stats.previous7DaysMs)
        assertEquals(DayPart.NIGHT, DayPart.of(23))
        assertEquals(DayPart.EVENING, stats.favoriteDayPart)
        assertEquals((30 + 45 + 20 + 60 * 4 + 90 + 500) * 60_000L, stats.totalMs)
    }

    @Test
    fun streakSurvivesUntilTheEndOfTodayAndBreaksAfter() {
        assertEquals(2, WatchActivity.stats(listOf(activity(1, 30), activity(2, 30)), today).currentStreak)
        assertEquals(0, WatchActivity.stats(listOf(activity(2, 30), activity(3, 30)), today).currentStreak)
        assertEquals(0, WatchActivity.stats(listOf(WatchActivityEntity(day(0), 20, "p", "s", "s", 30_000, 0)), today).currentStreak)
    }

    @Test
    fun favouriteDayIsTheWeekdayWithMostTime() {
        val saturday = LocalDate(2026, 11, 28)
        val stats = WatchActivity.stats(listOf(activity(0, 100), activity(1, 10), activity(7, 100)), saturday)
        assertEquals(DayOfWeek.SATURDAY, stats.favoriteWeekday)
        assertNull(WatchActivity.stats(emptyList(), today).favoriteWeekday)
    }
}
