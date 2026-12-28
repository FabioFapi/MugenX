package com.rix.mugenx.core.data

import com.rix.mugenx.core.common.startOfDayEpochMillis
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.model.MediaType
import com.rix.mugenx.core.model.ScheduledRelease
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus

/**
 * The days of the calendar widget: today always, then only the ones with releases.
 */
class AgendaTest {
    private val zone = TimeZone.of("Europe/Rome")
    private val today = LocalDate(2026, 12, 30)

    private fun release(name: String, day: Int, hour: Int, hasTime: Boolean = true) = ScheduledRelease(
        MediaItem(name, "s", MediaType.ANIME, name, null, null, null),
        today.plus(day, DateTimeUnit.DAY).startOfDayEpochMillis(zone) + hour * 3_600_000L,
        hasTime,
    )

    @Test
    fun daysAreInOrderAndTheReleasesOfADayByTime() {
        val days = agendaOf(
            listOf(release("next year", 3, 1), release("no time", 1, 12, hasTime = false), release("late", 1, 23), release("early", 1, 0), release("past", -1, 5)),
            today, zone,
        )
        assertEquals(
            listOf(today to emptyList(), LocalDate(2026, 12, 31) to listOf("early", "late", "no time"), LocalDate(2027, 1, 2) to listOf("next year")),
            days.map { day -> day.date to day.releases.map { it.item.title } },
        )
    }
}
