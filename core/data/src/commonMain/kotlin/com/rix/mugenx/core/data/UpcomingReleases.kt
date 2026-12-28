package com.rix.mugenx.core.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.rix.mugenx.core.common.currentLocaleTag
import com.rix.mugenx.core.common.currentTimeMillis
import com.rix.mugenx.core.common.toLocalDate
import com.rix.mugenx.core.common.today
import com.rix.mugenx.core.database.ActiveProfileSource
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.model.MediaType
import com.rix.mugenx.core.model.ScheduledRelease
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * What comes out in the next two weeks among the titles the active profile follows (started, or in
 * the library as watching, planned or on hold), kept on disk for the calendar widget, which must
 * show it at once and without the app. [refresh] asks the sources again; the releases of a title
 * whose source did not answer stay those of before. [outdated] tells when the followed titles
 * are no longer the ones the saved releases were looked for.
 */
class UpcomingReleasesRepository(
    private val store: DataStore<Preferences>,
    private val activeProfile: ActiveProfileSource,
    library: LibraryRepository,
    progress: PlaybackProgressRepository,
    private val aggregator: ProviderAggregator,
    private val externalSchedule: ExternalScheduleRepository,
) {
    @Serializable
    private data class Saved(val savedAt: Long, val titles: Set<String>, val releases: List<ScheduledRelease>)

    private val lock = Mutex()

    private val followed: Flow<List<MediaItem>> = combine(library.observeWatchlist(), progress.observeContinueWatching()) { saved, watching ->
        (watching.mapNotNull { it.series } + saved.filter { it.status in FollowedStatuses }.map { it.item })
            .filter { it.type != MediaType.MOVIE }
            .distinctBy { it.key }
            .take(MAX_TITLES)
    }

    private val savedOfProfile: Flow<Saved?> =
        combine(store.data, activeProfile.activeProfileId) { all, profile -> decode(all[stringPreferencesKey(profile)]) }

    fun observe(): Flow<List<ScheduledRelease>?> = combine(savedOfProfile, followed) { saved, titles ->
        val keys = titles.mapTo(mutableSetOf()) { it.key }
        saved?.releases?.filter { it.item.key in keys }
    }.distinctUntilChanged()

    val outdated: Flow<Boolean> = combine(savedOfProfile, followed) { saved, titles ->
        saved == null || saved.titles != titles.mapTo(mutableSetOf()) { it.key }
    }.distinctUntilChanged()

    suspend fun refresh() = lock.withLock {
        val profile = activeProfile.activeProfileId.first()
        val titles = followed.first()
        val keys = titles.mapTo(mutableSetOf()) { it.key }
        val old = savedOfProfile.first()
        if (old != null && old.titles == keys && currentTimeMillis() - old.savedAt in 0 until JUST_SAVED_MS) return@withLock
        val releases = if (titles.isEmpty()) emptyList() else {
            aggregator.awaitInstalled()
            val found = FollowedReleases(aggregator, externalSchedule)
                .upcoming(today(), WEEKS, titles, TimeZone.currentSystemDefault(), currentLocaleTag())
            val unanswered = found.unanswered.mapTo(mutableSetOf()) { it.key }
            found.releases.map { release ->
                val own = titles.firstOrNull { it.key == release.item.key || it.sameTitle(release.item) }
                if (own == null) release else release.copy(item = own)
            } + old?.releases.orEmpty().filter { it.item.key in unanswered }
        }
        if (activeProfile.activeProfileId.first() != profile) return@withLock
        store.edit { it[stringPreferencesKey(profile)] = json.encodeToString(Saved.serializer(), Saved(currentTimeMillis(), keys, releases)) }
    }

    private fun MediaItem.sameTitle(other: MediaItem) =
        sourceProviderId == other.sourceProviderId && title.trim().equals(other.title.trim(), ignoreCase = true)

    private val MediaItem.key: String get() = "$sourceProviderId/$id"

    private fun decode(text: String?): Saved? = text?.let { runCatching { json.decodeFromString(Saved.serializer(), it) }.getOrNull() }

    companion object {
        const val STORE_NAME = "upcoming_releases"
        private const val WEEKS = 2
        private const val MAX_TITLES = 60
        private const val JUST_SAVED_MS = 10 * 60_000L
        private val json = Json { ignoreUnknownKeys = true }
    }
}

data class AgendaDay(val date: LocalDate, val releases: List<ScheduledRelease>)

fun agendaOf(releases: List<ScheduledRelease>, today: LocalDate, zone: TimeZone): List<AgendaDay> {
    val byDay = releases
        .sortedWith(compareBy({ !it.hasTime }, { it.airingAtEpochMillis }, { it.item.title.lowercase() }))
        .groupBy { it.airingAtEpochMillis.toLocalDate(zone) }
    return (byDay.keys.filter { it > today } + today).sorted().map { AgendaDay(it, byDay[it].orEmpty()) }
}
