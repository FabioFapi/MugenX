package com.rix.mugenx.feature.widgets

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.clickable
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.rix.mugenx.core.common.startOfDayEpochMillis
import com.rix.mugenx.core.common.today
import com.rix.mugenx.core.data.open.AppOpen
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus

/**
 * The calendar as a list of days, each with the followed titles that come out on it: the day on the
 * left, as in a diary, and a block for every release, which opens its title. Today is always
 * there, and moves on at midnight: every drawing sets an alarm for the next one, which does not
 * wake the device.
 */
class CalendarWidget : AppWidget<AgendaContent>() {
    override fun content() = contents.agenda()

    override fun onDraw(context: Context) {
        val receiver = ComponentName(context, CalendarWidgetReceiver::class.java)
        val ids = AppWidgetManager.getInstance(context).getAppWidgetIds(receiver)
        val update = Intent(AppWidgetManager.ACTION_APPWIDGET_UPDATE).setComponent(receiver).putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
        val alarm = PendingIntent.getBroadcast(context, 0, update, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val midnight = today().plus(1, DateTimeUnit.DAY).startOfDayEpochMillis(TimeZone.currentSystemDefault())
        context.getSystemService(AlarmManager::class.java).set(AlarmManager.RTC, midnight + AFTER_MIDNIGHT_MS, alarm)
    }

    @Composable
    override fun Content(content: AgendaContent) = WidgetFrame(R.drawable.widget_ic_calendar, content.heading, AppOpen.Calendar) {
        if (content.empty != null) {
            WidgetMessage(content.empty, AppOpen.Calendar)
        } else {
            LazyColumn(modifier = GlanceModifier.fillMaxSize()) {
                items(content.rows) { row -> AgendaRow(row, content.nothingToday) }
            }
        }
    }

    private companion object {
        const val AFTER_MIDNIGHT_MS = 5_000L
    }
}

class CalendarWidgetReceiver : AppWidgetReceiver() {
    override val glanceAppWidget = CalendarWidget()
}

@Composable
private fun AgendaRow(row: AgendaRow, nothingToday: String) {
    Column(modifier = GlanceModifier.fillMaxWidth()) {
        row.month?.let {
            Text(
                it,
                modifier = GlanceModifier.padding(start = DayWidth + 8.dp, top = 6.dp, bottom = 6.dp),
                style = TextStyle(color = GlanceTheme.colors.primary, fontSize = 13.sp, fontWeight = FontWeight.Medium),
            )
        }
        Row(modifier = GlanceModifier.fillMaxWidth().padding(bottom = 6.dp)) {
            Box(modifier = GlanceModifier.width(DayWidth), contentAlignment = Alignment.TopCenter) {
                if (row.firstOfDay) DayLabel(row)
            }
            Spacer(GlanceModifier.width(8.dp))
            val event = row.event
            if (event == null) {
                Text(
                    nothingToday,
                    modifier = GlanceModifier.fillMaxWidth().padding(vertical = 14.dp).clickable(openInApp(AppOpen.Calendar)),
                    style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 13.sp),
                )
            } else {
                EventBlock(event, row.isToday)
            }
        }
    }
}

@Composable
private fun DayLabel(row: AgendaRow) {
    val color = if (row.isToday) GlanceTheme.colors.primary else GlanceTheme.colors.onSurfaceVariant
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(row.weekday, maxLines = 1, style = TextStyle(color = color, fontSize = 11.sp, fontWeight = FontWeight.Medium))
        Box(modifier = GlanceModifier.size(30.dp), contentAlignment = Alignment.Center) {
            if (row.isToday) {
                Image(
                    ImageProvider(R.drawable.widget_circle),
                    contentDescription = null,
                    modifier = GlanceModifier.size(30.dp),
                    colorFilter = ColorFilter.tint(GlanceTheme.colors.primary),
                )
            }
            Text(
                row.day,
                maxLines = 1,
                style = TextStyle(
                    color = if (row.isToday) GlanceTheme.colors.onPrimary else GlanceTheme.colors.onSurface,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                ),
            )
        }
    }
}

@Composable
private fun EventBlock(event: AgendaEvent, isToday: Boolean) {
    val colors = GlanceTheme.colors
    val container = if (isToday) colors.primaryContainer else colors.secondaryContainer
    val text = if (isToday) colors.onPrimaryContainer else colors.onSecondaryContainer
    Column(
        modifier = GlanceModifier.fillMaxWidth().background(container).cornerRadius(12.dp)
            .padding(horizontal = 12.dp, vertical = 7.dp).clickable(openInApp(event.open)),
    ) {
        Text(event.title, maxLines = 1, style = TextStyle(color = text, fontSize = 14.sp, fontWeight = FontWeight.Medium))
        event.detail?.let { Text(it, maxLines = 1, style = TextStyle(color = text, fontSize = 12.sp)) }
    }
}

private val DayWidth = 36.dp
