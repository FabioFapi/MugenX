package com.rix.mugenx.feature.settings.stats

import com.rix.mugenx.core.data.ContinueWatchingEntry
import com.rix.mugenx.core.data.HistoryEntry
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.model.MediaType
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class HistoryGroupingTest {
    private fun item(id: String, type: MediaType = MediaType.EPISODE) =
        MediaItem(id = id, sourceProviderId = "p", type = type, title = id, posterUrl = null, backdropUrl = null, year = null)

    private val frieren = item("frieren", MediaType.ANIME)
    private val dandadan = item("dandadan", MediaType.ANIME)

    private fun ep(id: String, series: MediaItem?, at: Long, version: String? = "SUB") =
        HistoryEntry(ContinueWatchingEntry(item(id), 1, 2, series = series, version = version), at)

    private val dayOf = { at: Long -> LocalDate(2026, 11, 1 + (at / 1_000).toInt()) }

    @Test
    fun consecutiveEpisodesOfASeriesBecomeOneRow() {
        val days = groupHistory(listOf(ep("f7", frieren, 1_900), ep("f6", frieren, 1_800), ep("f5", frieren, 1_700)), dayOf)
        assertEquals(1, days.single().groups.size)
        assertEquals(listOf("f7", "f6", "f5"), days.single().groups.single().entries.map { it.entry.item.id })
    }

    @Test
    fun anotherTitleInBetweenSplitsTheRun() {
        val days = groupHistory(listOf(ep("f7", frieren, 1_900), ep("d1", dandadan, 1_800), ep("f6", frieren, 1_700)), dayOf)
        assertEquals(listOf(1, 1, 1), days.single().groups.map { it.entries.size })
    }

    @Test
    fun differentDaysVersionsAndMoviesStayApart() {
        val movie = HistoryEntry(ContinueWatchingEntry(item("howl", MediaType.MOVIE), 1, 2), 2_500)
        val days = groupHistory(
            listOf(movie, ep("f7", frieren, 2_400), ep("f6", frieren, 2_300, version = "ITA"), ep("f5", frieren, 1_900)),
            dayOf,
        )
        assertEquals(listOf(LocalDate(2026, 11, 3), LocalDate(2026, 11, 2)), days.map { it.date })
        assertEquals(listOf(1, 1, 1), days.first().groups.map { it.entries.size })
        assertEquals(1, days.last().groups.single().entries.size)
    }
}
