package com.rix.mugenx.feature.widgets

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.components.Scaffold
import androidx.glance.appwidget.components.TitleBar
import androidx.glance.appwidget.provideContent
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import com.rix.mugenx.core.data.open.AppOpen
import com.rix.mugenx.core.network.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

/**
 * What the widgets have in common: the content is ready before the first drawing and then followed
 * for as long as Glance keeps the widget alive, in the colors of the app; a heading that opens
 * the matching part of the app; the message of an empty widget. A tap opens the app with a
 * [AppOpen] link.
 */
abstract class AppWidget<T> : GlanceAppWidget(), KoinComponent {
    protected val contents: WidgetContents by inject()
    private val settings: SettingsRepository by inject()

    override val sizeMode: SizeMode = SizeMode.Exact

    protected abstract fun content(): Flow<T>

    protected open fun onDraw(context: Context) = Unit

    @Composable
    protected abstract fun Content(content: T)

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        onDraw(context)
        val shown = combine(content(), settings.preferences.map(WidgetTheme::of).distinctUntilChanged(), ::Pair)
        val first = shown.first()
        provideContent {
            val (content, theme) = remember { shown }.collectAsState(first).value
            WidgetTheme(theme) { Content(content) }
        }
    }
}

abstract class AppWidgetReceiver : GlanceAppWidgetReceiver(), KoinComponent {
    private val updates: WidgetUpdates by inject()

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action in PlacingActions) updates.findPlaced()
    }

    private companion object {
        val PlacingActions = setOf(
            AppWidgetManager.ACTION_APPWIDGET_UPDATE,
            AppWidgetManager.ACTION_APPWIDGET_DELETED,
            AppWidgetManager.ACTION_APPWIDGET_DISABLED,
        )
    }
}

@Composable
internal fun WidgetFrame(@DrawableRes icon: Int, heading: String, open: AppOpen, content: @Composable () -> Unit) {
    Scaffold(
        titleBar = {
            TitleBar(
                startIcon = ImageProvider(icon),
                title = heading,
                iconColor = GlanceTheme.colors.primary,
                modifier = GlanceModifier.clickable(openInApp(open)),
            )
        },
        content = content,
    )
}

@Composable
internal fun WidgetMessage(text: String, open: AppOpen) {
    Box(modifier = GlanceModifier.fillMaxSize().padding(8.dp).clickable(openInApp(open)), contentAlignment = Alignment.Center) {
        Text(text, style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 14.sp, textAlign = TextAlign.Center))
    }
}

@Composable
internal fun openInApp(open: AppOpen): Action {
    val context = LocalContext.current
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(open.toLink()))
        .setComponent(context.packageManager.getLaunchIntentForPackage(context.packageName)?.component)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    return actionStartActivity(intent)
}
