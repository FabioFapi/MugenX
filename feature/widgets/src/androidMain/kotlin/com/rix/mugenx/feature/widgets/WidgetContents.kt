package com.rix.mugenx.feature.widgets

import android.content.Context
import android.graphics.Bitmap
import android.text.format.DateFormat
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.size.Scale
import coil3.toBitmap
import com.rix.mugenx.core.common.today
import com.rix.mugenx.core.data.AgendaDay
import com.rix.mugenx.core.data.PlaybackProgressRepository
import com.rix.mugenx.core.data.TitleUpdatesRepository
import com.rix.mugenx.core.data.UpcomingReleasesRepository
import com.rix.mugenx.core.data.agendaOf
import com.rix.mugenx.core.data.metadata.TitleMetadataRepository
import com.rix.mugenx.core.data.metadata.withCardArt
import com.rix.mugenx.core.data.open.AppOpen
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.model.ScheduledRelease
import com.rix.mugenx.core.resources.*
import java.time.format.TextStyle
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toJavaLocalDate
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString

/**
 * What the widgets show, ready to be drawn: texts in the app's language and pictures already
 * loaded, since a widget can do neither by itself. It all comes from the repositories of the
 * app, so it follows the active profile and leaves out the 18+ content that profile hides. A
 * picture or a TMDB name that does not arrive in time is left out.
 */
data class TitleRow(
    val title: String,
    val detail: String?,
    val picture: Bitmap?,
    val open: AppOpen,
    val progress: Float? = null,
)

data class TitlesContent(val heading: String, val rows: List<TitleRow>, val empty: String)

data class AgendaEvent(val title: String, val detail: String?, val open: AppOpen)

data class AgendaRow(
    val weekday: String,
    val day: String,
    val isToday: Boolean,
    val firstOfDay: Boolean,
    val month: String?,
    val event: AgendaEvent?,
)

data class AgendaContent(val heading: String, val rows: List<AgendaRow>, val nothingToday: String, val empty: String?)

@OptIn(ExperimentalCoroutinesApi::class)
class WidgetContents(
    private val context: Context,
    private val progress: PlaybackProgressRepository,
    private val updates: TitleUpdatesRepository,
    private val upcoming: UpcomingReleasesRepository,
    private val metadata: TitleMetadataRepository,
) {
    fun continueWatching(): Flow<TitlesContent> = progress.observeContinueWatching().mapLatest { entries ->
        TitlesContent(
            heading = getString(Res.string.home_continue_watching),
            rows = entries.take(MAX_ROWS).mapTogether { entry ->
                TitleRow(
                    title = entry.title,
                    detail = listOfNotNull(entry.version, entry.label).joinToString(" · ").ifEmpty { null },
                    picture = picture(entry.imageUrl, WIDE_WIDTH_DP, WIDE_HEIGHT_DP),
                    open = AppOpen.Resume(entry.key),
                    progress = if (entry.durationMs > 0) (entry.positionMs.toFloat() / entry.durationMs).coerceIn(0f, 1f) else 0f,
                )
            },
            empty = getString(Res.string.widget_continue_empty),
        )
    }

    fun newEpisodes(): Flow<TitlesContent> = updates.observeUpdates().mapLatest { found ->
        TitlesContent(
            heading = getString(Res.string.home_new_episodes),
            rows = found.sortedByDescending { it.foundAtEpochMillis }.take(MAX_ROWS).mapTogether { update ->
                val shown = update.item.named()
                val count = getPluralString(Res.plurals.updates_new_episodes, update.newEpisodes, update.newEpisodes)
                TitleRow(
                    title = shown.title,
                    detail = listOfNotNull(count, update.lastEpisodeLabel).joinToString(" · "),
                    picture = picture(shown.posterUrl, POSTER_WIDTH_DP, POSTER_HEIGHT_DP),
                    open = AppOpen.Title(update.item),
                )
            },
            empty = getString(Res.string.updates_empty),
        )
    }

    fun agenda(): Flow<AgendaContent> = upcoming.observe().mapLatest { releases ->
        val today = today()
        val days = agendaOf(releases.orEmpty(), today, TimeZone.currentSystemDefault())
        AgendaContent(
            heading = "${monthName(today).replaceFirstChar { it.titlecase(Locale.getDefault()) }} ${today.year}",
            rows = days.flatMapIndexed { index, day ->
                val month = monthName(day.date).takeIf { index > 0 && day.date.month != days[index - 1].date.month }
                rowsOf(day, today, month)
            },
            nothingToday = getString(Res.string.calendar_empty_day),
            empty = when {
                releases == null -> getString(Res.string.widget_calendar_loading)
                days.all { it.releases.isEmpty() } -> getString(Res.string.widget_calendar_empty)
                else -> null
            },
        )
    }

    private suspend fun rowsOf(day: AgendaDay, today: LocalDate, month: String?): List<AgendaRow> {
        fun row(event: AgendaEvent?, first: Boolean) = AgendaRow(
            weekday = day.date.toJavaLocalDate().dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()),
            day = day.date.day.toString(),
            isToday = day.date == today,
            firstOfDay = first,
            month = month.takeIf { first },
            event = event,
        )
        if (day.releases.isEmpty()) return listOf(row(null, first = true))
        return day.releases.mapTogether { event(it) }.mapIndexed { index, event -> row(event, first = index == 0) }
    }

    private suspend fun event(release: ScheduledRelease): AgendaEvent {
        val time = release.airingAtEpochMillis.takeIf { release.hasTime }?.let { DateFormat.getTimeFormat(context).format(Date(it)) }
        val episode = release.episodeNumber?.let { getString(Res.string.calendar_episode, it) } ?: release.note
        return AgendaEvent(
            title = release.item.named().title,
            detail = listOfNotNull(time, episode).joinToString(" · ").ifEmpty { null },
            open = AppOpen.Title(release.item),
        )
    }

    private fun monthName(date: LocalDate): String =
        date.toJavaLocalDate().month.getDisplayName(TextStyle.FULL_STANDALONE, Locale.getDefault())

    private suspend fun MediaItem.named(): MediaItem {
        val art = metadata.cachedCardArt(this) ?: withTimeoutOrNull(NAME_WAIT_MS) {
            runCatching { metadata.loadCardArt(this@named) }.onFailure { if (it is CancellationException) throw it }.getOrNull()
        }
        return art?.let(::withCardArt) ?: this
    }

    private suspend fun picture(url: String?, widthDp: Int, heightDp: Int): Bitmap? {
        if (url.isNullOrBlank()) return null
        val density = context.resources.displayMetrics.density.coerceAtMost(MAX_PICTURE_DENSITY)
        val request = ImageRequest.Builder(context)
            .data(url)
            .size((widthDp * density).roundToInt(), (heightDp * density).roundToInt())
            .scale(Scale.FILL)
            .allowHardware(false)
            .build()
        val result = withTimeoutOrNull(PICTURE_WAIT_MS) { SingletonImageLoader.get(context).execute(request) }
        return (result as? SuccessResult)?.image?.toBitmap()
    }

    private suspend fun <T, R> List<T>.mapTogether(transform: suspend (T) -> R): List<R> = coroutineScope {
        map { async { transform(it) } }.awaitAll()
    }

    companion object {
        const val WIDE_WIDTH_DP = 100
        const val WIDE_HEIGHT_DP = 56
        const val POSTER_WIDTH_DP = 40
        const val POSTER_HEIGHT_DP = 60
        private const val MAX_ROWS = 10
        private const val MAX_PICTURE_DENSITY = 3f
        private const val NAME_WAIT_MS = 2_000L
        private const val PICTURE_WAIT_MS = 6_000L
    }
}
