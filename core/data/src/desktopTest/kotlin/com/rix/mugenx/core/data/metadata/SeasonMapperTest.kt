package com.rix.mugenx.core.data.metadata

import com.rix.mugenx.core.data.metadata.SeasonMapper.Mapping
import com.rix.mugenx.core.data.metadata.SeasonMapper.ProviderSeason
import com.rix.mugenx.core.data.tmdb.TmdbSeasonSummaryDto
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import com.rix.mugenx.core.data.tmdb.TmdbEpisodeDto
import com.rix.mugenx.core.data.tmdb.TmdbEpisodeGroupDto
import com.rix.mugenx.core.data.tmdb.TmdbMatching
import java.time.LocalDate

class SeasonMapperTest {

    private fun season(n: Int, count: Int, year: Int) = TmdbSeasonSummaryDto(seasonNumber = n, episodeCount = count, airDate = "$year-04-01", name = "Stagione $n")

    private val jjk = listOf(season(0, 3, 2021), season(1, 24, 2020), season(2, 23, 2023), season(3, 12, 2026))

    private fun one(count: Int, from: Int = 1) = listOf(ProviderSeason(1, (from until from + count).toList()))

    @Test
    fun seasonMarkersAreRead() {
        assertEquals(SeasonMapper.SeasonTitle("Jujutsu Kaisen", 3, true), SeasonMapper.seasonTitle("Jujutsu Kaisen 3: Shimetsu Kaiyuu - Zenpen"))
        assertEquals(null, SeasonMapper.seasonTitle("Kaiju No. 8: Hoshina no Kyujitsu").season)
        assertEquals(SeasonMapper.SeasonTitle("Jujutsu Kaisen", 2, true), SeasonMapper.seasonTitle("Jujutsu Kaisen 2"))
        assertEquals(SeasonMapper.SeasonTitle("Jujutsu Kaisen", 2, true), SeasonMapper.seasonTitle("Jujutsu Kaisen 2nd Season (ITA)"))
        assertEquals(SeasonMapper.SeasonTitle("Spy x Family", 3, true), SeasonMapper.seasonTitle("Spy x Family Season 3"))
        assertEquals(SeasonMapper.SeasonTitle("Overlord", 4, true), SeasonMapper.seasonTitle("Overlord IV"))
        assertEquals(SeasonMapper.SeasonTitle("Shingeki no Kyojin", null, true), SeasonMapper.seasonTitle("Shingeki no Kyojin: The Final Season"))
        assertEquals(SeasonMapper.SeasonTitle("Mob Psycho 100", null, false), SeasonMapper.seasonTitle("Mob Psycho 100"))
        assertEquals(SeasonMapper.SeasonTitle("Kaiju No. 8", null, false), SeasonMapper.seasonTitle("Kaiju No. 8"))
        assertEquals(SeasonMapper.SeasonTitle("One Piece", null, false), SeasonMapper.seasonTitle("One Piece (ITA)"))
    }

    @Test
    fun aTitleNamingItsSeasonGetsThatSeason() {
        assertEquals(Mapping.OneSeason(2), SeasonMapper.map(one(23), jjk, hint = 2, year = 2023))
        assertEquals(2 to 5, SeasonMapper.locate(Mapping.OneSeason(2), 1, 5, jjk))
    }

    @Test
    fun episodesNumberedFromThePreviousSeasonStillFit() {
        assertEquals(Mapping.OneSeason(2, offset = 24), SeasonMapper.map(one(23, from = 25), jjk, hint = 2, year = 2023))
        assertEquals(2 to 1, SeasonMapper.locate(Mapping.OneSeason(2, offset = 24), 1, 25, jjk))
    }

    @Test
    fun withoutAMarkerTheYearPicksTheSeason() {
        assertEquals(Mapping.OneSeason(1), SeasonMapper.map(one(24), jjk, hint = null, year = 2020))
        assertEquals(Mapping.OneSeason(3), SeasonMapper.map(one(12), jjk, hint = null, year = 2026, hasMarker = true))
    }

    @Test
    fun longRunningTitlesAreNumberedAcrossSeasons() {
        val onePiece = listOf(season(1, 61, 1999), season(2, 16, 2001), season(3, 14, 2001))
        assertEquals(Mapping.Absolute, SeasonMapper.map(one(90), onePiece, hint = null, year = 1999))
        assertEquals(2 to 1, SeasonMapper.locate(Mapping.Absolute, 1, 62, onePiece))
        assertEquals(3 to 13, SeasonMapper.locate(Mapping.Absolute, 1, 90, onePiece))
        assertNull(SeasonMapper.locate(Mapping.Absolute, 1, 200, onePiece))
    }

    @Test
    fun seriesSitesKeepTheirSeasonNumbers() {
        val provider = listOf(ProviderSeason(1, (1..24).toList()), ProviderSeason(2, (1..10).toList()))
        assertEquals(Mapping.SameNumbers, SeasonMapper.map(provider, jjk, hint = null, year = 2020))
    }

    @Test
    fun aSeasonTmdbDoesNotHaveIsNotGuessed() {
        assertEquals(Mapping.None, SeasonMapper.map(one(12), jjk, hint = 5, year = 2030))
        assertEquals(Mapping.None, SeasonMapper.map(one(12), jjk, hint = null, year = 2015))
    }

    private val longSeason = (1..24).map { TmdbEpisodeDto("2020-10-03".plusWeeks(it - 1), it, 1) } +
        (25..47).map { TmdbEpisodeDto("2023-07-06".plusWeeks(it - 25), it, 1) } +
        (48..59).map { TmdbEpisodeDto("2026-01-09".plusWeeks(it - 48), it, 1) }

    @Test
    fun partsOfALongSeasonAreFoundByTheirAirDates() {
        assertEquals(SeasonMapper.Part(2, 2023, -24), SeasonMapper.part(longSeason, one(23).single(), hint = 2, year = 2023))
        assertEquals(SeasonMapper.Part(3, 2026, -47), SeasonMapper.part(longSeason, one(12).single(), hint = null, year = 2026))
        assertEquals(SeasonMapper.Part(2, 2023, 0), SeasonMapper.part(longSeason, one(23, from = 25).single(), hint = 2, year = 2023))

        assertNull(SeasonMapper.part(longSeason, one(30).single(), hint = 2, year = 2023))
    }

    private val tokyoRevengers = listOf(season(0, 44, 2021), season(1, 63, 2021))

    private val tokyoRevengersEpisodes = (1..24).map { TmdbEpisodeDto("2021-04-11".plusWeeks(it - 1), it, 1) } +
        (25..37).map { TmdbEpisodeDto("2023-01-08".plusWeeks(it - 25), it, 1) } +
        (38..50).map { TmdbEpisodeDto("2023-10-04".plusWeeks(it - 38), it, 1) } +
        (51..63).map { TmdbEpisodeDto("2026-10-03".plusWeeks(it - 51), it, 1) }

    @Test
    fun aShorterListFirstAiredLaterIsNotTheStartOfOneLongSeason() {
        assertEquals(Mapping.LaterPart, SeasonMapper.map(one(13), tokyoRevengers, hint = null, year = 2023))
        assertEquals(Mapping.LaterPart, SeasonMapper.map(one(13), tokyoRevengers, hint = null, year = 2025))
        assertNull(SeasonMapper.locate(Mapping.LaterPart, 1, 1, tokyoRevengers))
        assertEquals(Mapping.OneSeason(1), SeasonMapper.map(one(24), tokyoRevengers, hint = null, year = 2021))
        assertEquals(Mapping.OneSeason(1), SeasonMapper.map(one(13), tokyoRevengers, hint = null, year = null))
        assertEquals(Mapping.OneSeason(1), SeasonMapper.map(one(10), listOf(season(1, 12, 2019)), hint = null, year = 2022))
    }

    @Test
    fun twoArcsOfOneYearAreNotToldApartByGuessing() {
        assertNull(SeasonMapper.part(tokyoRevengersEpisodes, one(13).single(), hint = null, year = 2023))
        assertEquals(SeasonMapper.Part(2, 2023, -24), SeasonMapper.part(tokyoRevengersEpisodes, one(13).single(), hint = null, year = 2023, month = 1))
        assertEquals(SeasonMapper.Part(3, 2023, -37), SeasonMapper.part(tokyoRevengersEpisodes, one(13).single(), hint = null, year = 2023, month = 10))
        assertNull(SeasonMapper.part(tokyoRevengersEpisodes, one(13).single(), hint = null, year = 2023, month = 4))
        assertEquals(SeasonMapper.Part(4, 2026, -50), SeasonMapper.part(tokyoRevengersEpisodes, one(13).single(), hint = null, year = 2026))
        val uneven = tokyoRevengersEpisodes.filter { it.episodeNumber <= 43 }
        assertEquals(SeasonMapper.Part(2, 2023, -24), SeasonMapper.part(uneven, one(13).single(), hint = null, year = 2023))
    }

    @Test
    fun tmdbSeasonsGroupCutsALongSeason() {
        fun group(order: Int, numbers: IntRange, season: Int = 1) =
            TmdbEpisodeGroupDto(order, numbers.map { TmdbEpisodeDto(null, it, season) })
        val groups = listOf(group(0, 1..24, season = 0), group(2, 25..37), group(1, 1..24), group(3, 38..50))
        assertEquals(listOf(1, 25, 38), SeasonMapper.groupStarts(groups, 1))
        assertNull(SeasonMapper.groupStarts(listOf(group(1, 1..24), group(2, 26..37)), 1))
        assertNull(SeasonMapper.groupStarts(listOf(group(1, 1..24)), 1))
        assertEquals(
            SeasonMapper.Part(2, 2023, -24),
            SeasonMapper.part(tokyoRevengersEpisodes, one(13).single(), hint = 2, year = 2023, starts = listOf(1, 25, 38, 51)),
        )
    }

    @Test
    fun anArcIsTheSeriesNameWithASubtitle() {
        assertTrue(TmdbMatching.isArcOf("Tokyo Revengers: Tenjiku-hen (ITA)", "Tokyo Revengers"))
        assertFalse(TmdbMatching.isArcOf("Tokyo Revengers (ITA)", "Tokyo Revengers"))
        assertFalse(TmdbMatching.isArcOf("Re:Zero", "Re:Zero"))
    }

    private val fireForce = listOf(season(1, 24, 2019), season(2, 24, 2020), season(3, 25, 2025))
    private val fireForceThree = (1..12).map { TmdbEpisodeDto("2025-04-04".plusWeeks(it - 1), it, 3) } +
        (13..25).map { TmdbEpisodeDto("2025-10-03".plusWeeks(it - 13), it, 3) }

    @Test
    fun aPartOfASeasonIsToldByItsLength() {
        assertEquals(Mapping.OneSeason(3), SeasonMapper.map(one(13), fireForce, hint = null, year = 2025, hasMarker = true))
        assertEquals(SeasonMapper.Part(1, 2025, 0), SeasonMapper.part(fireForceThree, one(12).single(), hint = null, year = 2025))
        assertEquals(SeasonMapper.Part(2, 2025, -12), SeasonMapper.part(fireForceThree, one(13).single(), hint = null, year = 2025))
        assertEquals(SeasonMapper.Part(2, 2025, -12), SeasonMapper.part(fireForceThree, one(13).single(), hint = null, year = null))
        assertEquals(SeasonMapper.Part(2, 2025, -12), SeasonMapper.part(fireForceThree, one(13).single(), hint = 2, year = null))
        assertTrue(SeasonMapper.splits(fireForceThree))
        assertTrue(SeasonMapper.isPartOf(13, fireForce[2]))
        assertFalse(SeasonMapper.isPartOf(24, fireForce[1]))
        assertFalse(SeasonMapper.isPartOf(25, fireForce[2]))
    }

    @Test
    fun partMarkersAreRead() {
        assertEquals(2, SeasonMapper.partNumber("Enen no Shouboutai: San no Shou Part 2"))
        assertEquals("Part 2", SeasonMapper.partLabel("Enen no Shouboutai: San no Shou Part 2"))
        assertEquals(2, SeasonMapper.partNumber("Fire Force 3 Parte 2 (ITA)"))
        assertNull(SeasonMapper.partNumber("Fire Force 3"))
        assertNull(SeasonMapper.partNumber("Kaiju No. 8"))
    }

    @Test
    fun aTitleMadeOfSeveralSeasonsIsTheirRun() {
        val fairyTail = listOf(48 to 2009, 48 to 2010, 54 to 2011, 25 to 2012, 51 to 2014, 39 to 2015, 12 to 2016, 51 to 2018)
            .mapIndexed { i, (count, year) -> season(i + 1, count, year) }
        assertEquals(Mapping.SeasonRun(5), SeasonMapper.map(one(102), fairyTail, hint = 2, year = 2014))
        assertEquals(Mapping.SeasonRun(5), SeasonMapper.map(one(102), fairyTail, hint = null, year = 2014))
        assertEquals(5 to 1, SeasonMapper.locate(Mapping.SeasonRun(5), 1, 1, fairyTail))
        assertEquals(6 to 1, SeasonMapper.locate(Mapping.SeasonRun(5), 1, 52, fairyTail))
        assertEquals(7 to 12, SeasonMapper.locate(Mapping.SeasonRun(5), 1, 102, fairyTail))
        assertEquals(Mapping.None, SeasonMapper.map(one(100), fairyTail, hint = 2, year = 2014))
        assertEquals(Mapping.Absolute, SeasonMapper.map(one(175), fairyTail, hint = null, year = 2009))
    }

    @Test
    fun anOvaIsNotAPartOfTheSeasonOfItsYear() {
        val later = LocalDate.parse("2026-12-01").toEpochDay()
        assertNull(SeasonMapper.part(fireForceThree, one(2).single(), hint = null, year = 2025, today = later))
        val justBegun = LocalDate.parse("2025-10-11").toEpochDay()
        assertEquals(2, SeasonMapper.aired(fireForceThree.drop(12), justBegun))
        assertEquals(SeasonMapper.Part(2, 2025, -12), SeasonMapper.part(fireForceThree, one(2).single(), hint = 2, year = 2025, today = justBegun))
        assertTrue(SeasonMapper.isExtra(2, 25))
        assertFalse(SeasonMapper.isExtra(2, 2))
        assertFalse(SeasonMapper.isExtra(13, 25))
    }

    @Test
    fun anOvaIsFoundAmongTheSpecialsByItsDate() {
        val specials = listOf("2015-03-04", "2016-05-02", "2017-08-04", "2020-01-22", "2020-01-22")
            .mapIndexed { i, date -> TmdbEpisodeDto(date, i + 1, 0) }
        assertEquals(Mapping.Specials(4), SeasonMapper.specials(specials, one(2).single(), "2020-01-10"))
        assertEquals(0 to 5, SeasonMapper.locate(Mapping.Specials(4), 1, 2, jjk))
        assertNull(SeasonMapper.specials(specials, one(1).single(), "2020-01-10"))
        assertNull(SeasonMapper.specials(specials, one(2).single(), "2020-06-10"))
        assertNull(SeasonMapper.specials(specials, one(2).single(), null))
    }

    @Test
    fun seasonNamesAreReadable() {
        assertEquals("Jujutsu Kaisen – Stagione 2", seasonName("Jujutsu Kaisen", "Stagione 2", 2))
        assertEquals("Jujutsu Kaisen – Shibuya Incident", seasonName("Jujutsu Kaisen", "Shibuya Incident", 2))
    }
}

private fun String.plusWeeks(weeks: Int): String = LocalDate.parse(this).plusWeeks(weeks.toLong()).toString()
