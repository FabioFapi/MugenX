package com.rix.mugenx.feature.calendar

import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.model.MediaType
import com.rix.mugenx.core.model.ScheduledRelease
import com.rix.mugenx.core.common.startOfDayEpochMillis
import com.rix.mugenx.core.common.toEpochMillis
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.Test

class CalendarWeekTest {

    private val rome = TimeZone.of("Europe/Rome")

    private fun entry(id: String, at: LocalDateTime, hasTime: Boolean = true, provider: String = "p1") = CalendarEntry(
        providerId = provider,
        providerName = provider.uppercase(),
        release = ScheduledRelease(
            item = MediaItem(id, provider, MediaType.ANIME, "Anime $id", null, null, null),
            airingAtEpochMillis = at.toEpochMillis(rome),
            hasTime = hasTime,
            episodeNumber = 1,
        ),
    )

    @Test
    fun settimanaParteDalPrimoGiornoDellaLocale() {
        val thursday = LocalDate(2026, 11, 19)
        assertEquals(LocalDate(2026, 11, 16), weekStartOf(thursday, DayOfWeek.MONDAY))
        assertEquals(LocalDate(2026, 11, 15), weekStartOf(thursday, DayOfWeek.SUNDAY))
        assertEquals(LocalDate(2026, 11, 16), weekStartOf(LocalDate(2026, 11, 16), DayOfWeek.MONDAY))
    }

    @Test
    fun finestraCopreSetteGiorni() {
        val start = LocalDate(2026, 11, 16)
        val (from, to) = weekWindow(start, rome)
        assertEquals(start.startOfDayEpochMillis(rome), from)
        assertEquals(start.plus(7, DateTimeUnit.DAY).startOfDayEpochMillis(rome), to)
    }

    @Test
    fun usciteRaggruppatePerGiornoLocale() {
        val start = LocalDate(2026, 11, 16)
        val week = buildWeek(
            start,
            listOf(
                entry("a", LocalDateTime(2026, 11, 16, 23, 30)),
                entry("b", LocalDateTime(2026, 11, 16, 12, 0), hasTime = false),
                entry("c", LocalDateTime(2026, 11, 16, 0, 0)),
                entry("d", LocalDateTime(2026, 11, 17, 0, 15)),
                entry("e", LocalDateTime(2026, 11, 22, 18, 0), provider = "p2"),
            ),
            rome,
        )
        assertEquals(7, week.days.size)
        assertEquals(LocalDate(2026, 11, 22), week.end)
        assertEquals(listOf("c", "a", "b"), week.days[0].entries.map { it.release.item.id })
        assertEquals(listOf("c", "a"), week.days[0].timed.map { it.release.item.id })
        assertEquals(listOf("b"), week.days[0].untimed.map { it.release.item.id })
        assertEquals(listOf("d"), week.days[1].entries.map { it.release.item.id })
        assertEquals(listOf("e"), week.days[6].entries.map { it.release.item.id })
        assertEquals(listOf("p1" to "P1", "p2" to "P2"), week.providers)
    }

    @Test
    fun usciteDuplicateUnaVoltaSola() {
        val at = LocalDateTime(2026, 11, 18, 20, 0)
        val week = buildWeek(LocalDate(2026, 11, 16), listOf(entry("a", at), entry("a", at), entry("a", at, provider = "p2")), rome)
        assertEquals(2, week.days[2].entries.size)
    }

    @Test
    fun segnapostoOraPrimaDellaPrimaUscitaFutura() {
        val timed = listOf(
            entry("a", LocalDateTime(2026, 11, 19, 10, 0)),
            entry("b", LocalDateTime(2026, 11, 19, 14, 0)),
        )
        val noon = LocalDateTime(2026, 11, 19, 12, 0).toEpochMillis(rome)
        val night = LocalDateTime(2026, 11, 19, 23, 0).toEpochMillis(rome)
        assertEquals(1, nowMarkerIndex(timed, noon))
        assertNull(nowMarkerIndex(timed, night))
    }

    @Test
    fun lOreSenzaUsciteNonCompaionoNellaGriglia() {
        val start = LocalDate(2026, 11, 16)
        val week = buildWeek(
            start,
            listOf(
                entry("a", LocalDateTime(2026, 11, 16, 9, 30)),
                entry("b", LocalDateTime(2026, 11, 17, 9, 0)),
                entry("c", LocalDateTime(2026, 11, 17, 9, 45)),
                entry("d", LocalDateTime(2026, 11, 18, 22, 0)),
            ),
            rome,
        )
        assertEquals(listOf(HourRow(9, 2), HourRow(22, 1)), hourRows(week.days, rome))
    }

    @Test
    fun senzaUsciteConOrarioLaGrigliaEVuota() {
        val start = LocalDate(2026, 11, 16)
        val week = buildWeek(start, listOf(entry("a", LocalDateTime(2026, 11, 16, 12, 0), hasTime = false)), rome)
        assertEquals(emptyList(), hourRows(week.days, rome))
    }

    @Test
    fun leVersioniPerdonoIlNumeroDiEpisodi() {
        assertEquals(listOf("SUB", "ITA"), versionLabels(listOf("SUB 8", "ITA 776", "sub 9", " ")))
    }
}
