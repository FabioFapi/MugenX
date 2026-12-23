package com.rix.mugenx.core.data.apkext

import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.model.MediaType
import com.rix.mugenx.core.providerapi.PlaybackSource
import eu.kanade.tachiyomi.animesource.model.AnimeFilterList
import eu.kanade.tachiyomi.animesource.model.Hoster
import eu.kanade.tachiyomi.animesource.model.HttpServer
import eu.kanade.tachiyomi.animesource.model.SEpisode
import eu.kanade.tachiyomi.animesource.model.Video
import eu.kanade.tachiyomi.animesource.online.AnimeHttpSource
import fi.iki.elonen.NanoHTTPD
import java.net.URI
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import okhttp3.Headers
import okhttp3.OkHttpClient

/** The videos of an episode from the servers of an extension, some of which do not work. */
class ApkLinksTest {

    private class Site(private val servers: Map<String, () -> List<Video>>) : AnimeHttpSource() {
        override val name = "Site"
        override val lang = "es"
        override val baseUrl = "https://site"
        override val supportsLatest = false
        override val client = OkHttpClient()
        override fun headersBuilder() = Headers.Builder()
        var serversCreated = 0

        override suspend fun getHosterList(episode: SEpisode) = servers.keys.map { Hoster(hosterName = it) }
        override suspend fun getVideoList(hoster: Hoster) = servers.getValue(hoster.hosterName)()
        override fun createHttpServer() = object : HttpServer() {
            init { serversCreated++ }
            override fun serve(session: IHTTPSession): Response = NanoHTTPD.newFixedLengthResponse("served ${session.uri}")
        }
    }

    private fun video(url: String) = Video(videoUrl = url, videoTitle = "Video")

    private fun links(site: Site) = runBlocking {
        ApkSourceProvider(site, "apk:test:1", "Site", 16.0)
            .loadLinks(MediaItem("/1", "apk:test:1", MediaType.EPISODE, "Naruto · 1", null, null, null))
            .map { (it as PlaybackSource.Media3Playable).uri }
    }

    @Test
    fun aServerThatHangsDoesNotHoldBackTheOthers() {
        val start = System.nanoTime()
        val found = links(
            Site(
                mapOf(
                    "Hung" to { Thread.sleep(40_000); listOf(video("https://hung/a.mp4")) },
                    "Broken" to { error("404") },
                    "Good" to { listOf(video("https://good/a.mp4")) },
                ),
            ),
        )
        assertEquals(listOf("https://good/a.mp4"), found)
        assertTrue((System.nanoTime() - start) / 1_000_000_000 < 15)
    }

    @Test
    fun serversAreTriedAgainOnlyWhenNoneGaveAVideo() {
        var tries = 0
        assertEquals(listOf("https://a/a.mp4"), links(Site(mapOf("Random" to { if (++tries == 1) emptyList() else listOf(video("https://a/a.mp4")) }))))
        assertEquals(2, tries)
        tries = 0
        links(Site(mapOf("Empty" to { tries++; emptyList() }, "Good" to { listOf(video("https://a/a.mp4")) })))
        assertEquals(1, tries)
    }

    @Test
    fun videosOfTheLocalServerPlayThroughItAfterTheOthers() {
        val site = Site(mapOf("Local" to { listOf(video("http://localhost:1/_kp/a.m3u8"), video("http://localhost:1/_kp/b.m3u8")) }, "Far" to { listOf(video("https://far/a.mp4")) }))
        val found = links(site)
        assertEquals("https://far/a.mp4", found.first())
        assertEquals(listOf("served /_kp/a.m3u8", "served /_kp/b.m3u8"), found.drop(1).map { URI(it).toURL().readText() })
        assertTrue(found.drop(1).all { it.startsWith("http://127.0.0.1:") })
        assertEquals(1, site.serversCreated)
    }
}
