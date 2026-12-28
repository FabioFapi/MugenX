package com.rix.mugenx

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import com.rix.mugenx.core.common.AppPaths
import com.rix.mugenx.core.data.LibraryRepository
import com.rix.mugenx.core.data.LibraryStatus
import com.rix.mugenx.core.data.PlaybackProgressRepository
import com.rix.mugenx.core.data.PluginLoader
import com.rix.mugenx.core.data.SeriesContext
import com.rix.mugenx.core.data.UpcomingReleasesRepository
import com.rix.mugenx.core.data.open.AppOpen
import com.rix.mugenx.core.data.open.AppOpenRequests
import com.rix.mugenx.core.data.update.UpdateConfig
import com.rix.mugenx.core.model.MediaDetails
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.model.MediaType
import com.rix.mugenx.core.model.PagedResult
import com.rix.mugenx.core.model.SearchQuery
import com.rix.mugenx.core.providerapi.ContentProvider
import com.rix.mugenx.core.providerapi.PlaybackSource
import com.rix.mugenx.core.providerapi.ProviderCapability
import com.rix.mugenx.core.providerapi.ProviderMetadata
import com.rix.mugenx.core.ui.device.LocalIsDesktop
import com.rix.mugenx.core.watchparty.WatchPartyConfig
import java.io.File
import java.nio.file.Files
import java.util.Locale
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okio.Path.Companion.toOkioPath
import org.koin.core.Koin
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module

/**
 * What the Android widgets rely on, in the app's own object graph: the saved releases of the
 * followed titles, and a tap on a widget that reaches the right place of the app.
 */
@OptIn(ExperimentalTestApi::class)
class WidgetSupportTest {
    private val root = Files.createTempDirectory("widgets").toFile()
    private val tomorrow = System.currentTimeMillis() + 24 * 3_600_000L
    private val asked = CopyOnWriteArrayList<String>()
    @Volatile private var working = true

    private fun title(name: String) = MediaItem("$name-id", "one", MediaType.TV_SHOW, name, null, null, null)

    private inner class Source : ContentProvider {
        override val metadata = ProviderMetadata("one", "One", setOf(ProviderCapability.DETAILS), apiVersion = 6)
        override suspend fun search(query: SearchQuery) = PagedResult(emptyList<MediaItem>(), 1, false)
        override suspend fun loadDetails(item: MediaItem): MediaDetails {
            check(working)
            return MediaDetails(item, "Plot of ${item.title}", emptyList(), emptyList(), nextEpisodeAtEpochMillis = tomorrow)
        }
        override suspend fun loadLinks(item: MediaItem): List<PlaybackSource> {
            asked += item.id
            return emptyList()
        }
    }

    private fun app(): Koin {
        Locale.setDefault(Locale.ITALIAN)
        val koin = startKoin {
            modules(
                appModules(UpdateConfig("", 1, "1", false), WatchPartyConfig("")) +
                    module { single { AppPaths(root.toOkioPath(), File(root, "cache").toOkioPath(), File(root, "downloads").toOkioPath()) } },
            )
        }.koin
        @Suppress("UNCHECKED_CAST")
        val loaded = PluginLoader::class.java.getDeclaredField("_loadedProviders").apply { isAccessible = true }
            .get(koin.get<PluginLoader>()) as MutableStateFlow<List<ContentProvider>>
        loaded.value = listOf(Source())
        return koin
    }

    @AfterTest
    fun close() {
        stopKoin()
        root.deleteRecursively()
    }

    @Test
    fun theReleasesOfFollowedTitlesAreSaved() = runBlocking<Unit> {
        val koin = app()
        val library = koin.get<LibraryRepository>()
        val upcoming = koin.get<UpcomingReleasesRepository>()
        suspend fun shown() = upcoming.observe().first()?.map { it.item.title }?.sorted()
        library.setStatus(title("Watching"), LibraryStatus.WATCHING)
        library.setStatus(title("Dropped"), LibraryStatus.DROPPED)
        assertNull(shown())
        assertEquals(true, upcoming.outdated.first())
        withTimeout(20_000) { upcoming.refresh() }
        assertEquals(listOf("Watching"), shown())
        assertEquals(false, upcoming.outdated.first())

        library.setStatus(title("Planned"), LibraryStatus.PLAN_TO_WATCH)
        assertEquals(true, upcoming.outdated.first())
        working = false
        withTimeout(20_000) { upcoming.refresh() }
        assertEquals(listOf("Watching"), shown(), "a source that does not answer keeps the releases of before")

        library.setStatus(title("Watching"), LibraryStatus.DROPPED)
        assertEquals(emptyList(), shown())
    }

    private fun tap(open: AppOpen, prepare: suspend (Koin) -> Unit = {}, check: androidx.compose.ui.test.ComposeUiTest.() -> Unit) {
        val koin = app()
        runBlocking { prepare(koin) }
        val requests = koin.get<AppOpenRequests>()
        runDesktopComposeUiTest(width = 900, height = 700) {
            requests.handle(open.toLink())
            setContent { CompositionLocalProvider(LocalIsDesktop provides true) { MugenXRoot(onExit = {}) } }
            check()
            waitUntil(timeoutMillis = 10_000) { requests.pending.value == null }
        }
    }

    @Test
    fun aTitleOpensItsPage() = tap(AppOpen.Title(title("Example"))) { waitUntilAtLeastOneExists(hasText("Plot of Example"), 20_000) }

    @Test
    fun newEpisodesOpenTheUpdatesOfTheLibrary() = tap(AppOpen.NewEpisodes) {
        waitUntilAtLeastOneExists(hasText("Nessun nuovo episodio", substring = true), 20_000)
    }

    @Test
    fun continueWatchingAsksForTheVideoOnce() {
        val episode = title("Example").copy(id = "episode", type = MediaType.EPISODE)
        val open = AppOpen.Resume("one/Example-id/")
        tap(open, prepare = { it.get<PlaybackProgressRepository>().save(episode, 50_000, 100_000, SeriesContext(title("Example"))) }) {
            waitUntil(timeoutMillis = 20_000) { asked.isNotEmpty() }
            waitForIdle()
        }
        assertEquals(listOf("episode"), asked.toList())
    }
}
