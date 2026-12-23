package com.rix.mugenx.core.data.apkext

import com.rix.mugenx.core.data.APK_VERSION_LABELS
import com.rix.mugenx.core.data.countedSeasons
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.model.MediaType
import com.rix.mugenx.core.model.SearchQuery
import com.rix.mugenx.core.model.Season
import com.rix.mugenx.core.providerapi.KeyValueStorage
import com.rix.mugenx.core.providerapi.PlaybackSource
import com.rix.mugenx.core.providerapi.ProviderContext
import com.rix.mugenx.core.providerapi.ProviderLogger
import eu.kanade.tachiyomi.animesource.AnimeCatalogueSource
import eu.kanade.tachiyomi.animesource.model.AnimeFilter
import eu.kanade.tachiyomi.animesource.model.AnimeFilterList
import eu.kanade.tachiyomi.animesource.model.AnimesPage
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.animesource.model.SEpisode
import eu.kanade.tachiyomi.animesource.model.Video
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient

/** Subtitled and dubbed versions as extensions write them. */
class ApkVersionsTest {

    @Test
    fun versionsAreReadWhereEachExtensionWritesThem() {
        assertEquals(listOf("ITA", "SUB"), versionsOfEpisode("ITA, JPN"))
        assertEquals(listOf("SUB"), versionsOfEpisode("Japanese"))
        assertEquals(emptyList(), versionsOfEpisode("SomeGroup, JPN"))
        assertEquals(emptyList(), versionsOfEpisode(null))
        assertEquals("ITA", versionOfVideo("1080p (1920x1080) - 4,50 Mbps - ITA"))
        assertEquals("GER", versionOfVideo("(Deutscher Dub) ServerA 720p (1280x720) - 1,70 Mbps"))
        assertEquals("SUB ENG", versionOfVideo("(Englischer Sub) ServerB - 720p (1280x720) - 1,70 Mbps"))
        assertEquals("DUB", versionOfVideo("DUB ServerC"))
        assertEquals("SUB", versionOfVideo("ServerF [JAP]"))
        assertNull(versionOfVideo("ServerD - 720p (960x720) - 1,25 Mbps"))
        assertEquals(VersionedTitle("Naruto", "ITA"), versionedTitle("Naruto (ITA)"))
        assertEquals(VersionedTitle("Black Clover", "GER"), versionedTitle("Black Clover Ger Dub"))
        assertEquals(VersionedTitle("One Piece", "SUB"), versionedTitle("One Piece VOSTFR"))
        for (title in listOf("Hunter x Hunter (2011)", "Oshi no Ko", "The French", "Dragon Ball Z", "Sub")) {
            assertEquals(VersionedTitle(title, null), versionedTitle(title).copy(name = title), title)
        }
    }

    @Test
    fun theSourceListNamesServerAndVersion() {
        assertNull(videoLabel("1080p (1920x1080) - 4,50 Mbps - ITA", chosen = "ITA"))
        assertEquals("GER · ServerA", videoLabel("(Deutscher Dub) ServerA 720p (1280x720) - 1,70 Mbps", chosen = null))
        assertEquals("SUB · ServerE", videoLabel("SUB ServerE", chosen = null))
        assertEquals("ServerD", videoLabel("ServerD - 720p (960x720) - 1,25 Mbps", chosen = null))
        assertEquals("Example Server", videoLabel("Example Server", chosen = null))
    }

    @Test
    fun versionsOfOneTitleAreOneCard() {
        fun card(title: String) = MediaItem(title, "p", MediaType.ANIME, title, null, null, null)
        val merged = mergeVersions(listOf("One Piece (ITA)", "Bleach", "One Piece", "Naruto (ITA)").map(::card), onlyDubsNamed = true)
        assertEquals(listOf("One Piece" to listOf("SUB", "ITA"), "Bleach" to listOf("SUB"), "Naruto" to listOf("ITA")), merged.map { it.title to it.badges })
        assertEquals("One Piece", merged.first().id)
        val plain = listOf("Bleach", "Bleach", "Naruto").map(::card)
        assertEquals(plain, mergeVersions(plain, onlyDubsNamed = false))
    }

    @Test
    fun descriptionGivesYearScoreAndLanguage() {
        val saturn = readDescription("Titolo Alternativo: Boruto\n\nLingua: Giapponese\n\nDescrizione: Segue le vicende di Boruto.\nNota: resta qui.\nFine.\n\nTipo: TV\n\nStagione: Primavera 2017\n\nVoto: ★5.27/10 (62)\n\n")
        assertEquals("Segue le vicende di Boruto.\nNota: resta qui.\nFine.", saturn.synopsis)
        assertEquals(listOf(2017, 5.27, "SUB"), listOf(saturn.year, saturn.score, saturn.version))
        val kaa = readDescription("In 1999 it began.\n\nType: TV\nYear: 2023\nAudio: Japanese, English")
        assertEquals(listOf("In 1999 it began.", 2023, null), listOf(kaa.synopsis, kaa.year, kaa.version))
        assertNull(readDescription(null).synopsis)
    }

    @Test
    fun episodeNamesLoseTheirNumber() {
        assertEquals("Departure", episodeName("Ep. 220 - Departure", 220))
        assertEquals("Das Ende der Reise", episodeName("Staffel 1 Folge 1 : Das Ende der Reise", 1))
        assertNull(episodeName("Episode: 293", 293))
        assertNull(episodeName("Épisode 3", 3))
        assertEquals("Episode 12.5", episodeName("Episode 12.5", 12))
        assertEquals("Film 6 : Heroes", episodeName("Film 6 : Heroes", 6))
    }

    @Test
    fun newEpisodesAreCountedOnOneVersion() {
        fun labels(provider: String, vararg labels: String?) =
            countedSeasons(MediaItem("1", provider, MediaType.ANIME, "Naruto", null, null, null), labels.map { Season(1, emptyList(), it) }).map { it.label }
        assertEquals(listOf<String?>("ITA"), labels("apk:x", "ITA", "SUB"))
        assertEquals(listOf<String?>("Naruto Filme", "Naruto Staffel 1"), labels("apk:x", "Naruto Filme", "Naruto Staffel 1"))
        assertEquals(listOf<String?>(null), labels("apk:x", null))
        assertEquals(listOf<String?>("SUB", "ITA"), labels("native", "SUB", "ITA"))
        assertEquals(APK_VERSION_LABELS, VERSION_NAMES.values.toSet())
    }

    private class Site(override val lang: String, private val titles: Map<String, List<String?>>, private val videos: List<String>) : AnimeCatalogueSource {
        override val id = 1L
        override val name = "Site"
        override val supportsLatest = false
        var searches = 0

        private class Audio : AnimeFilter.Select<String>("Audio", arrayOf("Tutti", "Giapponese", "Italiano"))
        override fun getFilterList() = AnimeFilterList(Audio())

        private fun page(query: String) =
            AnimesPage(titles.keys.filter { query.lowercase() in it.lowercase() }.map { t -> SAnime.create().apply { url = "/$t"; title = t } }, false)

        override suspend fun getPopularAnime(page: Int) = page("")
        override suspend fun getSearchAnime(page: Int, query: String, filters: AnimeFilterList) = page(query).also { searches++ }
        @Deprecated("") override suspend fun getAnimeDetails(anime: SAnime) = SAnime.create().apply { title = anime.url.drop(1); author = "Studio" }
        @Deprecated("") override suspend fun getEpisodeList(anime: SAnime) = titles.getValue(anime.url.drop(1)).mapIndexed { i, versions ->
            SEpisode.create().apply { url = "${anime.url}/${i + 1}"; name = "Episode ${i + 1}"; episode_number = i + 1f; scanlator = versions }
        }.reversed()
        @Deprecated("") override suspend fun getVideoList(episode: SEpisode) = videos.map { Video("p", it, "https://host/$it.mp4") }
    }

    private fun provider(site: Site) = ApkSourceProvider(site, "apk:test:1", "Site", 14.0).apply {
        attach(object : ProviderContext {
            override val storage = object : KeyValueStorage {
                private val map = HashMap<String, String>()
                override fun getString(key: String): String? = map[key]
                override fun putString(key: String, value: String?) { if (value == null) map.remove(key) else map[key] = value }
                override fun keys(): Set<String> = map.keys
            }
            override val cacheDir = File("unused")
            override val httpClient = OkHttpClient()
            override val logger = object : ProviderLogger {
                override fun debug(message: String) = Unit
                override fun warn(message: String, error: Throwable?) = Unit
            }
            override val appVersion = "test"
        })
    }

    private suspend fun ApkSourceProvider.uris(item: MediaItem) =
        loadLinks(item).map { (it as PlaybackSource.Media3Playable).uri.removePrefix("https://host/").removeSuffix(".mp4") }

    @Test
    fun anEpisodeInTwoLanguagesPlaysTheChosenOne() = runBlocking {
        val site = Site("it", mapOf("Naruto" to listOf("ITA, JPN", "ITA, JPN", "JPN")), listOf("1080p - ITA", "1080p - JPN", "720p - ITA"))
        val provider = provider(site)
        val details = provider.loadDetails(provider.loadHomeSection("popular", 1).items.single())
        assertEquals(listOf("SUB" to 3, "ITA" to 2), details.seasons.map { it.label to it.episodes.size })
        val (sub, ita) = details.seasons.map { it.episodes.first() }
        assertEquals("/Naruto/1", sub.item.id)
        assertEquals("Naruto · Episode 1", sub.item.title)
        assertNull(sub.title)
        assertEquals(listOf("1080p - JPN"), provider.uris(sub.item))
        assertEquals(listOf("1080p - ITA", "720p - ITA"), provider.uris(ita.item))
        assertEquals(0, site.searches)
        assertEquals(listOf(listOf("Studio"), emptyList()), listOf(details.genres, details.cast))
    }

    @Test
    fun aTitlePerLanguageIsOneTitleWithBoth() = runBlocking {
        val site = Site("it", mapOf("Naruto (ITA)" to listOf(null), "Naruto" to listOf(null, null), "Naruto Shippuden (ITA)" to listOf(null)), listOf("Server"))
        val provider = provider(site)
        val items = provider.search(SearchQuery("naruto")).items
        assertEquals(listOf("Naruto" to listOf("SUB", "ITA"), "Naruto Shippuden" to listOf("ITA")), items.map { it.title to it.badges })
        val details = provider.loadDetails(items.first())
        assertEquals(listOf("SUB" to "/Naruto/1", "ITA" to "/Naruto (ITA)/1"), details.seasons.map { it.label to it.episodes.first().item.id })
        val dub = provider.loadDetails(items.first().copy(id = "/Naruto (ITA)", title = "Naruto (ITA)"))
        assertEquals(listOf("ITA", "SUB"), dub.seasons.map { it.label })
        assertEquals("Naruto", dub.item.title)
        assertEquals(listOf<String?>("ITA"), provider.loadDetails(items.last()).seasons.map { it.label })
    }

    @Test
    fun whenOnlyTheVideosSayItTheSameLanguageIsTriedFirst() = runBlocking {
        val provider = provider(Site("es", mapOf("Naruto" to listOf(null)), listOf("DUB Mega", "SUB ServerE", "DUB HLS")))
        val details = provider.loadDetails(provider.loadHomeSection("popular", 1).items.single())
        assertEquals(listOf<String?>(null), details.seasons.map { it.label })
        assertEquals(listOf("DUB Mega", "DUB HLS", "SUB ServerE"), provider.uris(details.seasons.single().episodes.single().item))
    }

    @Test
    fun theHomeHasTheDubbedTitles() = runBlocking {
        val provider = provider(Site("it", mapOf("Naruto" to listOf(null)), emptyList()))
        val dubbed = provider.homeSections()[1]
        assertEquals(listOf("ITA"), provider.loadHomeSection(dubbed.id, 1).items.single().badges)
        assertEquals(1, provider(Site("en", mapOf("Naruto" to listOf(null)), emptyList())).homeSections().size)
    }
}
