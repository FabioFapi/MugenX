package com.rix.mugenx.feature.calendar

import com.rix.mugenx.core.model.ScheduledRelease
import com.rix.mugenx.core.common.startOfDayEpochMillis
import com.rix.mugenx.core.common.toLocalDate
import com.rix.mugenx.core.common.toLocalDateTime
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus
import kotlinx.datetime.plus

/**
 * Calendar model: a week of seven days, each with the releases of the enabled providers on that
 * day in the local time zone, plus the pure helpers that build it (week start, time window,
 * grouping by day, position of the "now" marker).
 */

const val DaysInWeek = 7

data class CalendarEntry(
    val providerId: String,
    val providerName: String,
    val release: ScheduledRelease,
) {
    val key: String
        get() = "$providerId/${release.item.id}/${release.episodeNumber}/${release.airingAtEpochMillis}"
}

data class CalendarDay(val date: LocalDate, val entries: List<CalendarEntry>) {
    val timed: List<CalendarEntry> get() = entries.filter { it.release.hasTime }
    val untimed: List<CalendarEntry> get() = entries.filterNot { it.release.hasTime }
}

data class CalendarWeek(
    val start: LocalDate,
    val days: List<CalendarDay>,
    val failedProviders: List<String> = emptyList(),
    val derivedFrom: String? = null,
) {
    val end: LocalDate get() = start.plus(DaysInWeek - 1, DateTimeUnit.DAY)

    val providers: List<Pair<String, String>>
        get() = days.flatMap { it.entries }.map { it.providerId to it.providerName }.distinct()
}

fun weekStartOf(date: LocalDate, firstDayOfWeek: DayOfWeek): LocalDate {
    val back = (date.dayOfWeek.isoDayNumber - firstDayOfWeek.isoDayNumber + DaysInWeek) % DaysInWeek
    return date.minus(back, DateTimeUnit.DAY)
}

fun weekWindow(start: LocalDate, zone: TimeZone): Pair<Long, Long> =
    start.startOfDayEpochMillis(zone) to start.plus(DaysInWeek, DateTimeUnit.DAY).startOfDayEpochMillis(zone)

fun buildWeek(
    start: LocalDate,
    entries: List<CalendarEntry>,
    zone: TimeZone,
    failedProviders: List<String> = emptyList(),
    derivedFrom: String? = null,
): CalendarWeek {
    val byDay = entries
        .distinctBy { it.key }
        .sortedWith(
            compareBy<CalendarEntry>({ !it.release.hasTime }, { it.release.airingAtEpochMillis })
                .thenBy { it.release.item.title.lowercase() },
        )
        .groupBy { it.release.airingAtEpochMillis.toLocalDate(zone) }
    val days = (0 until DaysInWeek).map { offset ->
        val date = start.plus(offset, DateTimeUnit.DAY)
        CalendarDay(date, byDay[date].orEmpty())
    }
    return CalendarWeek(start, days, failedProviders, derivedFrom)
}

fun nowMarkerIndex(timed: List<CalendarEntry>, nowEpochMillis: Long): Int? =
    timed.indexOfFirst { it.release.airingAtEpochMillis > nowEpochMillis }.takeIf { it >= 0 }

data class FollowedTitles(val keys: Set<String> = emptySet(), val titles: Set<String> = emptySet()) {
    fun contains(entry: CalendarEntry): Boolean {
        val item = entry.release.item
        return "${item.sourceProviderId}/${item.id}" in keys ||
            "${entry.providerId}/${item.id}" in keys ||
            normalizeTitle(item.title) in titles
    }

    companion object {
        fun key(providerId: String, itemId: String) = "$providerId/$itemId"
    }
}

fun normalizeTitle(title: String): String = title.lowercase().filter { it.isLetterOrDigit() }

data class HourRow(val hour: Int, val slots: Int)

fun hourRows(days: List<CalendarDay>, zone: TimeZone): List<HourRow> {
    val hoursByDay = days.map { day -> day.timed.map { it.release.airingAtEpochMillis.toLocalDateTime(zone).hour } }
    val all = hoursByDay.flatten()
    if (all.isEmpty()) return emptyList()
    return all.distinct().sorted().map { hour ->
        HourRow(hour, hoursByDay.maxOf { hours -> hours.count { it == hour } })
    }
}

fun versionLabels(badges: List<String>): List<String> =
    badges.mapNotNull { badge -> badge.trim().split(' ').firstOrNull()?.takeIf { it.isNotBlank() }?.uppercase() }.distinct()
