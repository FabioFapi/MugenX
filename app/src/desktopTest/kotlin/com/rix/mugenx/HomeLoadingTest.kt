package com.rix.mugenx

import com.rix.mugenx.core.common.AppPaths
import com.rix.mugenx.core.data.CategoryStep
import com.rix.mugenx.core.data.HomeLayoutRepository
import com.rix.mugenx.core.data.HomeLayoutRow
import com.rix.mugenx.core.data.LibraryRepository
import com.rix.mugenx.core.database.InstalledPluginEntity
import com.rix.mugenx.core.database.InstalledPluginDao
import com.rix.mugenx.core.data.profile.ProfileRepository
import com.rix.mugenx.core.data.ProviderRegistry
import com.rix.mugenx.core.data.AdultContentRepository
import com.rix.mugenx.core.data.OwnRow
import com.rix.mugenx.core.data.ProviderAggregator
import com.rix.mugenx.core.model.CatalogNode
import com.rix.mugenx.core.model.ProviderCatalog
import com.rix.mugenx.feature.home.HomeData
import com.rix.mugenx.feature.home.HomeRow
import com.rix.mugenx.feature.home.layout.HomeLayoutViewModel
import org.koin.core.Koin
import com.rix.mugenx.core.data.LibraryStatus
import com.rix.mugenx.core.data.PluginLoader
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
import com.rix.mugenx.core.ui.state.dataOrNull
import com.rix.mugenx.core.watchparty.WatchPartyConfig
import com.rix.mugenx.feature.home.HomeViewModel
import java.io.File
import java.nio.file.Files
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okio.Path.Companion.toOkioPath
import org.koin.dsl.koinApplication
import org.koin.dsl.module

/** What Home asks of the sources, and the user's own rows, through the app's own object graph. */
class HomeLoadingTest {
    private class Source(val id: String, sections: Int, val empty: Set<String> = emptySet()) : ContentProvider {
        val names = (1..sections).map { "s$it" }
        val asked = CopyOnWriteArrayList<String>()
        val details = CopyOnWriteArrayList<String>()
        override val metadata = ProviderMetadata(id, id, setOf(ProviderCapability.HOME_SECTIONS, ProviderCapability.DETAILS), apiVersion = 6)

        fun title(name: String) = MediaItem(name, id, MediaType.ANIME, name, null, null, null)

        override suspend fun homeSections() = names.map { HomeSectionDef(it, it) }
        override suspend fun loadHomeSection(sectionId: String, page: Int): PagedResult<MediaItem> {
            asked += sectionId
            return PagedResult(if (sectionId in empty) emptyList() else (1..20).map { title("$sectionId-$it") }, 1, false)
        }
        override suspend fun search(query: SearchQuery): PagedResult<MediaItem> {
            val genre = query.filters["genre"]?.single() ?: return PagedResult(emptyList(), 1, false)
            asked += "genre $genre"
            return PagedResult((1..20).map { title("$genre-${query.page}-$it") }, query.page, true)
        }
        override suspend fun catalog() = ProviderCatalog(
            listOf(CatalogNode("genres", "Genre", children = listOf("Horror", "Music").map { CatalogNode(it.lowercase(), it, mapOf("genre" to setOf(it))) })),
        )
        override suspend fun loadDetails(item: MediaItem): MediaDetails {
            details += item.id
            val at = if (item.id == "today") System.currentTimeMillis() else null
            return MediaDetails(item, null, emptyList(), emptyList(), nextEpisodeAtEpochMillis = at)
        }
        override suspend fun loadLinks(item: MediaItem): List<PlaybackSource> = emptyList()
    }

    private suspend fun <T> Flow<T>.until(check: (T) -> Boolean): T = withTimeout(15_000) { first(check) }

    private fun home(vararg sources: Source, block: suspend (HomeViewModel, LibraryRepository) -> Unit) =
        homeWithKoin(*sources) { viewModel, koin -> block(viewModel, koin.get()) }

    private fun homeWithKoin(vararg sources: Source, block: suspend (HomeViewModel, Koin) -> Unit) = runBlocking {
        val root = Files.createTempDirectory("home").toFile()
        val app = koinApplication {
            modules(
                appModules(UpdateConfig("", 1, "1", false), WatchPartyConfig("")) +
                    module { single { AppPaths(root.toOkioPath(), File(root, "cache").toOkioPath(), File(root, "downloads").toOkioPath()) } },
            )
        }
        try {
            @Suppress("UNCHECKED_CAST")
            val loaded = PluginLoader::class.java.getDeclaredField("_loadedProviders").apply { isAccessible = true }
                .get(app.koin.get<PluginLoader>()) as MutableStateFlow<List<ContentProvider>>
            loaded.value = sources.toList()
            val viewModel = app.koin.get<HomeViewModel>()
            coroutineScope {
                launch(Dispatchers.Default) { viewModel.uiState.collect {} }
                launch(Dispatchers.Default) { viewModel.selectedHomeProviderId.collect {} }
                block(viewModel, app.koin)
                coroutineContext.cancelChildren()
            }
        } finally {
            app.close()
            root.deleteRecursively()
        }
    }

    private suspend fun HomeViewModel.shown(asked: Int, source: String) =
        uiState.until { state -> state.dataOrNull?.let { it.sectionsAsked == asked && it.sections.first().providerId == source } == true }.dataOrNull!!

    @Test
    fun onlyTheSelectedSourceIsAskedAFewSectionsAtATime() {
        val one = Source("one", 9, empty = setOf("s5", "s6"))
        val two = Source("two", 3)
        home(one, two) { viewModel, _ ->
            viewModel.selectHomeProvider("one")
            assertEquals(listOf("s1", "s2", "s3", "s4"), viewModel.shown(4, "one").sections.map { it.id })
            delay(300)
            assertEquals(4, one.asked.size)

            viewModel.loadMoreSections()
            viewModel.shown(6, "one")
            viewModel.loadMoreSections()
            assertEquals(listOf("s1", "s2", "s3", "s4", "s7", "s8"), viewModel.shown(8, "one").sections.map { it.id })
            assertEquals(emptyList(), two.asked.toList())

            viewModel.selectHomeProvider("two")
            assertEquals(false, viewModel.shown(3, "two").hasMoreSections)
            viewModel.selectHomeProvider("one")
            assertEquals(6, viewModel.shown(8, "one").sections.size)
            assertEquals(8, one.asked.size, "coming back does not load it again")

            viewModel.load()
            viewModel.shown(4, "one")
            assertEquals(12, one.asked.size)
        }
    }

    @Test
    fun whenTheFirstSectionsAreEmptyTheOthersAreLoaded() {
        val source = Source("one", 7, empty = setOf("s1", "s2", "s3", "s4"))
        home(source) { viewModel, _ -> assertEquals(listOf("s5", "s6", "s7"), viewModel.shown(7, "one").sections.map { it.id }) }
        val silent = Source("one", 6, empty = (1..6).map { "s$it" }.toSet())
        home(silent) { viewModel, _ ->
            viewModel.uiState.until { it is LoadState.Error }
            assertEquals(6, silent.asked.size)
        }
    }

    @Test
    fun theUsersOwnRows() {
        val source = Source("one", 2)
        home(source) { viewModel, library ->
            library.setStatus(source.title("today"), LibraryStatus.WATCHING)
            library.setStatus(source.title("another day"), LibraryStatus.WATCHING)
            library.setStatus(source.title("planned"), LibraryStatus.PLAN_TO_WATCH)
            library.setStatus(source.title("done"), LibraryStatus.COMPLETED)
            assertEquals(listOf("planned"), viewModel.planToWatch.until { it.isNotEmpty() }.map { it.id })
            assertEquals(listOf("today"), viewModel.airingToday.until { it.isNotEmpty() }.map { it.item.id })
            assertEquals(setOf("today", "another day"), source.details.toSet())
            assertEquals(2, source.details.size)
        }
    }

    @Test
    fun adultSourcesAndTheirTitlesAreHiddenUntilTheProfileShowsThem() {
        val safe = Source("safe", 2)
        val adult = Source("apk:adult:1", 2)
        homeWithKoin(adult, safe) { viewModel, koin ->
            val library = koin.get<LibraryRepository>()
            val registry = koin.get<ProviderRegistry>()
            val content = koin.get<AdultContentRepository>()
            val profiles = koin.get<ProfileRepository>()
            koin.get<InstalledPluginDao>().upsert(InstalledPluginEntity("apk:adult", "Adult", "r", "d", "c", "f", true, 0, nsfw = true))
            library.setStatus(safe.title("plan"), LibraryStatus.PLAN_TO_WATCH)
            library.setStatus(adult.title("plan"), LibraryStatus.PLAN_TO_WATCH)
            suspend fun visible(vararg ids: String) {
                registry.enabledProvidersFlow().until { list -> list.map { it.metadata.id }.toSet() == ids.toSet() }
                library.observeWatchlist().until { list -> list.map { it.item.sourceProviderId }.toSet() == ids.toSet() }
            }

            visible("safe")
            viewModel.shown(2, "safe")
            content.setShown(true)
            visible("safe", "apk:adult:1")
            viewModel.selectHomeProvider("apk:adult:1")
            viewModel.shown(2, "apk:adult:1")

            content.setShown(false)
            visible("safe")
            viewModel.shown(2, "safe")
            content.setShown(true)

            profiles.select(profiles.create("Anna", 1).id)
            registry.enabledProvidersFlow().until { list -> list.map { it.metadata.id } == listOf("safe") }
        }
    }

    @Test
    fun theChosenLayoutDecidesWhatIsShownAndLoaded() {
        val source = Source("one", 7)
        homeWithKoin(source) { viewModel, koin ->
            viewModel.shown(4, "one")
            val layouts = koin.get<HomeLayoutRepository>()
            val aggregator = koin.get<ProviderAggregator>()
            val defs = aggregator.homeSectionDefs("one")
            fun HomeData.names() = rows.map { (it as? HomeRow.Section)?.section?.title ?: (it as HomeRow.Own).row.name }
            suspend fun until(vararg names: String) = viewModel.uiState.until { it.dataOrNull?.names() == names.toList() }.dataOrNull!!

            until("CONTINUE_WATCHING", "NEW_EPISODES", "s1", "AIRING_TODAY", "PLAN_TO_WATCH", "s2", "s3", "s4")
            layouts.setOwnRowShown(OwnRow.AIRING_TODAY, false)
            layouts.edit("one", defs) { rows ->
                rows.map { if (it is HomeLayoutRow.Section && it.name == "s2") it.copy(enabled = false) else if (it is HomeLayoutRow.Section && it.name == "s3") it.copy(customTitle = "Third") else it }
            }
            until("CONTINUE_WATCHING", "NEW_EPISODES", "s1", "PLAN_TO_WATCH", "Third", "s4", "s5")
            assertEquals(listOf("s1", "s2", "s3", "s4", "s5"), source.asked.sorted(), "only the missing section is loaded")

            val horror = listOf(CategoryStep("genres", "Genre"), CategoryStep("horror", "Horror"))
            layouts.setCategoryShown("one", horror, true)
            layouts.edit("one", defs) { rows -> listOf(rows.last()) + rows.dropLast(1) }
            val data = until("Horror", "CONTINUE_WATCHING", "NEW_EPISODES", "s1", "PLAN_TO_WATCH", "Third", "s4", "s5")
            assertEquals("Horror-1-1", data.featured?.id)
            assertEquals(1, source.asked.count { it == "genre Horror" })
            val section = data.sections.first()
            assertEquals("Horror-2-1", aggregator.loadHomeSectionPage("one", section.id, 2).items.first().id)

            layouts.edit("one", defs) { rows -> rows.map { if (it is HomeLayoutRow.Section) it.copy(enabled = false) else it } }
            assertEquals(false, until("CONTINUE_WATCHING", "NEW_EPISODES", "PLAN_TO_WATCH").hasMoreSections)
            layouts.reset("one")
            until("CONTINUE_WATCHING", "NEW_EPISODES", "s1", "AIRING_TODAY", "PLAN_TO_WATCH", "s2", "s3", "s4", "s5")
        }
    }

    @Test
    fun aSourceThatDidNotAnswerIsAskedAgain() {
        val down = Source("down", 2, empty = setOf("s1", "s2"))
        home(down, Source("fine", 2)) { viewModel, _ ->
            viewModel.selectHomeProvider("down")
            viewModel.uiState.until { it is LoadState.Error }
            viewModel.selectHomeProvider("fine")
            viewModel.shown(2, "fine")
            viewModel.selectHomeProvider("down")
            viewModel.uiState.until { it is LoadState.Error }
            withTimeout(5_000) { while (down.asked.size < 4) delay(20) }
        }
    }

    @Test
    fun theLayoutPageEditsAnySource() {
        homeWithKoin(Source("one", 3), Source("two", 2)) { viewModel, koin ->
            viewModel.shown(3, "one")
            val page = HomeLayoutViewModel(koin.get(), koin.get(), koin.get())
            suspend fun until(vararg names: String) = page.uiState.until { state ->
                state.rows?.filterIsInstance<HomeLayoutRow.Section>()?.filter { it.enabled }?.map { it.title } == names.toList()
            }
            until("s1", "s2", "s3")
            page.setShown(page.uiState.value.rows!!.first { it.key == "section:s2" }, false)
            until("s1", "s3")
            page.rename(page.uiState.value.rows!!.first { it.key == "section:s3" } as HomeLayoutRow.Section, "Third")
            until("s1", "Third")
            page.reorder(listOf("section:s3", "section:s1"))
            until("Third", "s1")
            viewModel.uiState.until { state -> state.dataOrNull?.sections?.map { it.title } == listOf("Third", "s1") }
            page.selectSource("two")
            until("s1", "s2")
            assertEquals("one", viewModel.selectedHomeProviderId.value)
        }
    }
}
