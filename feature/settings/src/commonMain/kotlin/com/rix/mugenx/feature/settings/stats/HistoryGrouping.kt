package com.rix.mugenx.feature.settings.stats

import com.rix.mugenx.core.common.toLocalDate
import com.rix.mugenx.core.data.HistoryEntry
import kotlinx.datetime.LocalDate

/**
 * The history as shown: by day (newest first), and within a day the episodes of one series (same
 * version) played back to back collapsed into one row, so a binge is one line, not eight with the
 * same cover. Movies and episodes of different series stay one row each.
 */

data class HistoryGroup(val entries: List<HistoryEntry>) {
    val latest: HistoryEntry get() = entries.first()
    val key: String get() = latest.key
    val isGroup: Boolean get() = entries.size > 1
}

data class HistoryDay(val date: LocalDate, val groups: List<HistoryGroup>)

fun groupHistory(entries: List<HistoryEntry>, dayOf: (Long) -> LocalDate = { it.toLocalDate() }): List<HistoryDay> =
    entries.groupBy { dayOf(it.watchedAtEpochMillis) }
        .map { (day, dayEntries) -> HistoryDay(day, collapse(dayEntries)) }

private fun collapse(entries: List<HistoryEntry>): List<HistoryGroup> {
    val groups = mutableListOf<MutableList<HistoryEntry>>()
    for (entry in entries) {
        val current = groups.lastOrNull()
        if (current != null && sameSeries(current.first(), entry)) current += entry else groups += mutableListOf(entry)
    }
    return groups.map { HistoryGroup(it) }
}

private fun sameSeries(a: HistoryEntry, b: HistoryEntry): Boolean {
    val seriesA = a.entry.series ?: return false
    val seriesB = b.entry.series ?: return false
    return seriesA.id == seriesB.id &&
        seriesA.sourceProviderId == seriesB.sourceProviderId &&
        a.entry.version == b.entry.version
}
