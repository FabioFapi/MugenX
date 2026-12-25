package com.rix.mugenx.core.data

import com.rix.mugenx.core.common.startOfDayEpochMillis
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.model.ScheduledRelease
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus

/**
 * What comes out on a day among the titles the user follows, whichever source they are on. A
 * source that publishes a calendar is asked for its week: with releases in it, that calendar
 * decides, even when the day has none; otherwise the dates come from [DerivedCalendar]. One
 * release per title, those with a time first. Details are kept, so asking again after following
 * one more title only loads that one; not safe to call from several threads at once.
 */
class FollowedReleases(
    private val aggregator: ProviderAggregator,
    externalSchedule: ExternalScheduleRepository,
) {
    private val derived = DerivedCalendar(aggregator, externalSchedule)

    suspend fun on(day: LocalDate, titles: List<MediaItem>, zone: TimeZone, language: String): List<ScheduledRelease> {
        val from = day.startOfDayEpochMillis(zone)
        val to = day.plus(1, DateTimeUnit.DAY).startOfDayEpochMillis(zone)
        val weekEnd = day.plus(1, DateTimeUnit.WEEK).startOfDayEpochMillis(zone)
        val found = titles.groupBy { it.sourceProviderId }.flatMap { (providerId, followed) ->
            val week = aggregator.releaseCalendarOf(providerId, from, weekEnd)?.getOrNull().orEmpty()
            currentCoroutineContext().ensureActive()
            if (week.isEmpty()) {
                derived.followed(followed, from, to, zone, language)
            } else {
                val ids = followed.mapTo(mutableSetOf()) { it.id }
                val names = followed.mapTo(mutableSetOf()) { it.title.trim().lowercase() }
                week.filter { it.item.id in ids || it.item.title.trim().lowercase() in names }
            }
        }
        return found
            .filter { it.airingAtEpochMillis in from until to }
            .sortedWith(compareBy({ !it.hasTime }, { it.airingAtEpochMillis }))
            .distinctBy { it.item.sourceProviderId to it.item.id }
    }
}
