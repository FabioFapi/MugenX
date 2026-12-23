package com.rix.mugenx

import com.rix.mugenx.core.common.AppPaths
import com.rix.mugenx.core.data.LibraryRepository
import com.rix.mugenx.core.data.LibraryStatus
import com.rix.mugenx.core.data.PluginLoader
import com.rix.mugenx.core.data.ProviderAggregator
import com.rix.mugenx.core.data.update.UpdateConfig
import com.rix.mugenx.core.model.HomeSectionDef
import com.rix.mugenx.core.model.MediaDetails
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.model.MediaType
import com.rix.mugenx.core.model.PagedResult
import com.rix.mugenx.core.model.SearchQuery
import com.rix.mugenx.core.providerapi.ContentProvider
import com.rix.mugenx.core.providerapi.PlaybackSource
import com.rix.mugenx.core.providerapi.ProviderCapability
import com.rix.mugenx.core.providerapi.ProviderMetadata
import com.rix.mugenx.core.ui.state.LoadState
import com.rix.mugenx.core.watchparty.WatchPartyConfig
import com.rix.mugenx.feature.calendar.CalendarViewModel
import com.rix.mugenx.feature.calendar.CalendarWeek
import com.rix.mugenx.feature.search.catalog.CatalogGridRef
import com.rix.mugenx.feature.search.catalog.CatalogGridViewModel
import java.io.File
import java.nio.file.Files
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okio.Path.Companion.toOkioPath
import org.koin.dsl.koinApplication
import org.koin.dsl.module

/**
 * What the Calendar and the catalog ask of a source, counted through the app's own object graph:
 * a television cannot keep up with pages loaded for a screen that is no longer there.
 */
class BackgroundWorkTest {
    private class Source : ContentProvider {
        val details = AtomicInteger()
        val pages = AtomicInteger()
        val finishedPages = AtomicInteger()
        private val active = AtomicInteger()
        val mostAtOnce = AtomicInteger()
        override val metadata = ProviderMetadata("slow", "Slow", setOf(ProviderCapability.HOME_SECTIONS, ProviderCapability.DETAILS), apiVersion = 6)

        fun title(name: String) = MediaItem(name, "slow", MediaType.ANIME, name, null, null, null)

        override suspend fun search(query: SearchQuery): PagedResult<MediaItem> {
            pages.incrementAndGet()
            delay(400)
            finishedPages.incrementAndGet()
            return PagedResult(listOf(title("found")), query.page, false)
        }

        override suspend fun loadDetails(item: MediaItem): MediaDetails {
            details.incrementAndGet()
            mostAtOnce.accumulateAndGet(active.incrementAndGet(), ::maxOf)
            try {
                delay(60)
            } finally {
                active.decrementAndGet()
            }
            return MediaDetails(item, null, emptyList(), emptyList(), nextEpisodeAtEpochMillis = System.currentTimeMillis())
        }

        override suspend fun loadLinks(item: MediaItem): List<PlaybackSource> = emptyList()
        override suspend fun homeSections() = listOf(HomeSectionDef("all", "All"))
        override suspend fun loadHomeSection(sectionId: String, page: Int) = PagedResult((1..40).map { title("catalog$it") }, 1, false)
    }

    @Test
    fun nothingIsLoadedForAScreenThatIsGone() = runBlocking {
        val root = Files.createTempDirectory("work").toFile()
        val source = Source()
        val app = koinApplication {
            modules(
                appModules(UpdateConfig("", 1, "1", false), WatchPartyConfig("")) +
                    module { single { AppPaths(root.toOkioPath(), File(root, "cache").toOkioPath(), File(root, "downloads").toOkioPath()) } },
            )
        }
        try {
            val koin = app.koin
            @Suppress("UNCHECKED_CAST")
            val loaded = PluginLoader::class.java.getDeclaredField("_loadedProviders").apply { isAccessible = true }
                .get(koin.get<PluginLoader>()) as MutableStateFlow<List<ContentProvider>>
            loaded.value = listOf(source)
            val library = koin.get<LibraryRepository>()
            (1..3).forEach { library.setStatus(source.title("followed$it"), LibraryStatus.WATCHING) }
            calendar(koin.get(), source)
            catalog(koin.get(), source)
        } finally {
            app.close()
            root.deleteRecursively()
        }
    }

    private suspend fun calendar(viewModel: CalendarViewModel, source: Source) {
        fun size() = (viewModel.schedule.value as? LoadState.Success<CalendarWeek>)?.data?.days?.sumOf { it.entries.size } ?: 0
        suspend fun show(until: () -> Boolean) = withTimeout(15_000) {
            val page = launch(Dispatchers.Default) { viewModel.schedule.collect {} }
            while (!until()) delay(10)
            page.cancel()
        }
        delay(300)
        assertEquals(0, source.details.get(), "nobody is looking at the Calendar yet")

        show { size() >= 3 }
        assertEquals(3, size())
        assertTrue(source.details.get() < 12, "after ${source.details.get()} pages")

        delay(150)
        val whenLeft = source.details.get()
        delay(500)
        assertEquals(whenLeft, source.details.get())

        show { size() == 43 }
        assertTrue(source.details.get() <= 43 + 4, "${source.details.get()} pages for 43 titles")
        assertTrue(source.mostAtOnce.get() <= 4)

        val complete = source.details.get()
        delay(100)
        show { size() == 43 }
        delay(300)
        assertEquals(complete, source.details.get())
    }

    private suspend fun catalog(aggregator: ProviderAggregator, source: Source) {
        val categories = (1..6).map { CatalogGridViewModel(CatalogGridRef("slow", mapOf("genre" to setOf("$it"))), aggregator) }
        categories.dropLast(1).forEach {
            it.onShown()
            delay(100)
            it.onHidden()
        }
        categories.last().onShown()
        withTimeout(5_000) { categories.last().uiState.first { it is LoadState.Success } }
        delay(500)
        assertEquals(1, source.finishedPages.get(), "only the category it stopped on")

        categories.first().onShown()
        withTimeout(5_000) { categories.first().uiState.first { it is LoadState.Success } }
        Unit
    }
}
