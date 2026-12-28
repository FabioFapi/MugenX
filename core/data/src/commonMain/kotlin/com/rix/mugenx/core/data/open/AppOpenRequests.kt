package com.rix.mugenx.core.data.open

import com.rix.mugenx.core.common.decodeUrlComponent
import com.rix.mugenx.core.common.encodeUrlComponent
import com.rix.mugenx.core.model.MediaItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json

/**
 * What a widget opens in the app: a title's page, a video of Continue watching, the calendar or the
 * new episodes. It travels as a mugenx://open link, which only the app's own widgets use: the
 * manifest does not offer it to browsers and other apps. [AppOpenRequests] holds it until the app
 * shows it.
 */
sealed interface AppOpen {
    data class Title(val item: MediaItem) : AppOpen
    data class Resume(val entryKey: String) : AppOpen
    data object Calendar : AppOpen
    data object NewEpisodes : AppOpen
    data object Home : AppOpen

    fun toLink(): String = when (this) {
        is Title -> "$PREFIX$TITLE?${encodeUrlComponent(json.encodeToString(MediaItem.serializer(), item))}"
        is Resume -> "$PREFIX$RESUME?${encodeUrlComponent(entryKey)}"
        Calendar -> PREFIX + CALENDAR
        NewEpisodes -> PREFIX + NEW_EPISODES
        Home -> PREFIX + HOME
    }

    companion object {
        private const val PREFIX = "mugenx://open/"
        private const val TITLE = "title"
        private const val RESUME = "resume"
        private const val CALENDAR = "calendar"
        private const val NEW_EPISODES = "episodes"
        private const val HOME = "home"
        private val json = Json { ignoreUnknownKeys = true }

        internal fun isLink(uri: String?): Boolean = uri?.startsWith(PREFIX) == true

        fun parse(uri: String?): AppOpen? {
            if (uri == null || !isLink(uri)) return null
            val value = runCatching { decodeUrlComponent(uri.substringAfter('?', "")) }.getOrNull().orEmpty()
            return when (uri.removePrefix(PREFIX).substringBefore('?')) {
                TITLE -> runCatching { Title(json.decodeFromString(MediaItem.serializer(), value)) }.getOrNull()
                RESUME -> value.takeIf { it.isNotEmpty() }?.let(::Resume)
                CALENDAR -> Calendar
                NEW_EPISODES -> NewEpisodes
                HOME -> Home
                else -> null
            }
        }
    }
}

class AppOpenRequests {
    private val _pending = MutableStateFlow<AppOpen?>(null)
    val pending: StateFlow<AppOpen?> = _pending.asStateFlow()

    fun handle(uri: String?): Boolean {
        if (!AppOpen.isLink(uri)) return false
        AppOpen.parse(uri)?.let { _pending.value = it }
        return true
    }

    fun consume(request: AppOpen) {
        _pending.compareAndSet(request, null)
    }
}
