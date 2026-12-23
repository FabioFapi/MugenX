package com.rix.mugenx.feature.calendar

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.model.MediaType
import com.rix.mugenx.core.model.ScheduledRelease
import com.rix.mugenx.core.resources.Res
import com.rix.mugenx.core.resources.allStringResources
import com.rix.mugenx.core.ui.component.LocalTitleArt
import com.rix.mugenx.core.ui.component.TitleArtSource
import com.rix.mugenx.core.ui.device.LocalIsTv
import com.rix.mugenx.core.ui.theme.MugenXTheme
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import org.jetbrains.compose.resources.getString

/** The agenda on a 960x540 screen (a television's size in dp), on the last day of a full week. */
@OptIn(ExperimentalTestApi::class)
class AgendaTvTest {
    private val zone = TimeZone.UTC
    private val monday = LocalDate(2026, 3, 2)
    private val sunday = LocalDate(2026, 3, 8)

    private fun at(day: Int, hour: Int, minute: Int) = LocalDateTime(2026, 3, day, hour, minute).toInstant(zone).toEpochMilliseconds()

    private val entries = (2..8).flatMap { day ->
        (0 until 25).map { i ->
            val item = MediaItem("d$day-$i", "test", MediaType.ANIME, "Titolo $day.$i", null, null, null)
            CalendarEntry("test", "Test", ScheduledRelease(item, at(day, i / 2 + 8, i % 2 * 30), episodeNumber = 1))
        }
    }

    @Test
    fun openingOnTodayAsksOnlyForWhatIsOnTheScreen() = runComposeUiTest {
        val asked = mutableListOf<String>()
        val art = object : TitleArtSource {
            @Composable
            override fun artOf(item: MediaItem): MediaItem {
                androidx.compose.runtime.LaunchedEffect(item.id) { asked += item.id }
                return item
            }
        }
        Res.allStringResources.filterKeys { it.startsWith("calendar_") }.values.forEach { getString(it) }
        val week = buildWeek(monday, entries, zone)
        setContent {
            CompositionLocalProvider(LocalIsTv provides true, LocalTitleArt provides art) {
                MugenXTheme {
                    Surface {
                        Box(Modifier.size(960.dp, 540.dp)) {
                            Agenda(week.days, sunday, zone, CardContext(at(8, 14, 10), FollowedTitles(), emptySet(), false, {}, {}), true, 0)
                        }
                    }
                }
            }
        }
        waitForIdle()
        println("ASKED ${asked.size} titles=${asked.distinct().size}")
        onNodeWithText("Titolo 8.13").assertIsDisplayed()
        assertTrue(asked.size <= 15, "asked ${asked.size}")
    }
}
