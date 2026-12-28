package com.rix.mugenx.feature.widgets

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.rix.mugenx.core.data.open.AppOpen

/**
 * The widgets made of titles: Continue watching, whose rows resume the video where it was left, and
 * New episodes, whose rows open the title's page. One row high, they show the first title only.
 */
class ContinueWatchingWidget : AppWidget<TitlesContent>() {
    override fun content() = contents.continueWatching()

    @Composable
    override fun Content(content: TitlesContent) = Titles(
        content = content,
        icon = R.drawable.widget_ic_play,
        pictureWidth = WidgetContents.WIDE_WIDTH_DP.dp,
        pictureHeight = WidgetContents.WIDE_HEIGHT_DP.dp,
        heading = AppOpen.Home,
    )
}

class NewEpisodesWidget : AppWidget<TitlesContent>() {
    override fun content() = contents.newEpisodes()

    @Composable
    override fun Content(content: TitlesContent) = Titles(
        content = content,
        icon = R.drawable.widget_ic_new,
        pictureWidth = WidgetContents.POSTER_WIDTH_DP.dp,
        pictureHeight = WidgetContents.POSTER_HEIGHT_DP.dp,
        heading = AppOpen.NewEpisodes,
    )
}

class ContinueWatchingWidgetReceiver : AppWidgetReceiver() {
    override val glanceAppWidget = ContinueWatchingWidget()
}

class NewEpisodesWidgetReceiver : AppWidgetReceiver() {
    override val glanceAppWidget = NewEpisodesWidget()
}

@Composable
private fun Titles(content: TitlesContent, icon: Int, pictureWidth: Dp, pictureHeight: Dp, heading: AppOpen) {
    val first = content.rows.firstOrNull()
    if (LocalSize.current.height < OneRowMaxHeight) {
        Box(
            modifier = GlanceModifier.fillMaxSize().background(GlanceTheme.colors.widgetBackground).appWidgetBackground()
                .cornerRadius(android.R.dimen.system_app_widget_background_radius).padding(horizontal = 12.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (first == null) WidgetMessage(content.empty, heading) else TitleRow(first, icon, pictureWidth * ONE_ROW_SCALE, pictureHeight * ONE_ROW_SCALE)
        }
        return
    }
    WidgetFrame(icon, content.heading, heading) {
        if (first == null) {
            WidgetMessage(content.empty, heading)
        } else {
            LazyColumn(modifier = GlanceModifier.fillMaxSize()) {
                items(content.rows) { row ->
                    Box(modifier = GlanceModifier.fillMaxWidth().padding(bottom = 10.dp)) { TitleRow(row, icon, pictureWidth, pictureHeight) }
                }
            }
        }
    }
}

@Composable
private fun TitleRow(row: TitleRow, icon: Int, pictureWidth: Dp, pictureHeight: Dp) {
    Row(modifier = GlanceModifier.fillMaxWidth().clickable(openInApp(row.open)), verticalAlignment = Alignment.CenterVertically) {
        val picture = GlanceModifier.size(pictureWidth, pictureHeight).cornerRadius(10.dp)
        if (row.picture != null) {
            Image(ImageProvider(row.picture), contentDescription = null, modifier = picture, contentScale = ContentScale.Crop)
        } else {
            Box(modifier = picture.background(GlanceTheme.colors.secondaryContainer), contentAlignment = Alignment.Center) {
                Image(
                    ImageProvider(icon),
                    contentDescription = null,
                    modifier = GlanceModifier.size(20.dp),
                    colorFilter = ColorFilter.tint(GlanceTheme.colors.onSecondaryContainer),
                )
            }
        }
        Spacer(GlanceModifier.width(12.dp))
        Column(modifier = GlanceModifier.defaultWeight()) {
            Text(
                row.title,
                maxLines = 1,
                style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 14.sp, fontWeight = FontWeight.Medium),
            )
            row.detail?.let {
                Text(it, maxLines = 1, style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 12.sp))
            }
            row.progress?.let {
                Spacer(GlanceModifier.height(6.dp))
                LinearProgressIndicator(
                    progress = it,
                    modifier = GlanceModifier.fillMaxWidth().height(4.dp),
                    color = GlanceTheme.colors.primary,
                    backgroundColor = GlanceTheme.colors.secondaryContainer,
                )
            }
        }
    }
}

private val OneRowMaxHeight = 110.dp
private const val ONE_ROW_SCALE = 0.8f
