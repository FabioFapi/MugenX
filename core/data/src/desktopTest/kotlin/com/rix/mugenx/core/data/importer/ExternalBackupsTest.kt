@file:OptIn(ExperimentalSerializationApi::class)

package com.rix.mugenx.core.data.importer

import com.rix.mugenx.core.data.LibraryStatus
import com.rix.mugenx.core.model.MediaType
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.protobuf.ProtoBuf
import kotlinx.serialization.protobuf.ProtoNumber
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class ExternalBackupsTest {

    @Serializable
    private class FullBackup(
        @ProtoNumber(1) val manga: List<FullAnime> = emptyList(),
        @ProtoNumber(104) val preferences: List<Pref> = emptyList(),
        @ProtoNumber(500) val isLegacy: Boolean = false,
        @ProtoNumber(501) val anime: List<FullAnime> = emptyList(),
        @ProtoNumber(502) val categories: List<TbCategory> = emptyList(),
        @ProtoNumber(503) val sources: List<TbSource> = emptyList(),
    )

    @Serializable
    private class Pref(@ProtoNumber(1) val key: String, @ProtoNumber(2) val value: String)

    @Serializable
    private class FullAnime(
        @ProtoNumber(1) val source: Long,
        @ProtoNumber(2) val url: String,
        @ProtoNumber(3) val title: String,
        @ProtoNumber(5) val author: String? = null,
        @ProtoNumber(7) val genre: List<String> = emptyList(),
        @ProtoNumber(8) val status: Int = 0,
        @ProtoNumber(9) val thumbnailUrl: String? = null,
        @ProtoNumber(16) val episodes: List<TbEpisode> = emptyList(),
        @ProtoNumber(17) val categories: List<Long> = emptyList(),
        @ProtoNumber(18) val tracking: List<TbTracking> = emptyList(),
        @ProtoNumber(100) val favorite: Boolean = true,
        @ProtoNumber(104) val history: List<TbHistory> = emptyList(),
    )

    private fun gzip(bytes: ByteArray): ByteArray =
        ByteArrayOutputStream().also { out -> GZIPOutputStream(out).use { it.write(bytes) } }.toByteArray()

    private fun ep(n: Int, seen: Boolean, position: Long = 0, total: Long = 0) =
        TbEpisode(url = "/ep/$n", seen = seen, lastSecondSeen = position, episodeNumber = n.toFloat(), totalSeconds = total)

    @Test
    fun readsProtobufBackup() {
        val backup = FullBackup(
            manga = listOf(FullAnime(9, "/m", "A manga")),
            preferences = listOf(Pref("theme", "dark")),
            anime = listOf(
                FullAnime(
                    source = 42, url = "/frieren", title = "Frieren", author = "x", genre = listOf("Fantasy"),
                    thumbnailUrl = "https://img/f.jpg",
                    episodes = listOf(ep(1, true), ep(2, true), ep(3, false, position = 600_000, total = 1_440_000), ep(4, false)),
                    categories = listOf(1),
                    tracking = listOf(TbTracking(syncId = 2, mediaId = 154587), TbTracking(syncId = 1, mediaIdInt = 52991)),
                    history = listOf(TbHistory("/ep/3", 1000)),
                ),
                FullAnime(source = 42, url = "/done", title = "Done", episodes = listOf(ep(1, true), ep(2, true))),
                FullAnime(source = 42, url = "/old", title = "Not in library", favorite = false),
            ),
            categories = listOf(TbCategory("Weekly", 1), TbCategory("Later", 2)),
            sources = listOf(TbSource("ExampleSource", 42)),
        )
        val parsed = ExternalBackups.parse("backup.gz", gzip(ProtoBuf.encodeToByteArray(FullBackup.serializer(), backup)))

        assertEquals(ExternalBackupFormat.PROTOBUF, parsed.format)
        assertEquals(listOf("Weekly", "Later"), parsed.categories)
        assertEquals(listOf("Frieren", "Done"), parsed.titles.map { it.title })
        val frieren = parsed.titles[0]
        assertEquals(LibraryStatus.WATCHING, frieren.status)
        assertEquals(setOf(1, 2), frieren.watchedEpisodes)
        assertEquals(listOf("Weekly"), frieren.categories)
        assertEquals(154587, frieren.aniListId)
        assertEquals(52991, frieren.malId)
        assertEquals("ExampleSource", frieren.sourceName)
        assertEquals(MediaType.ANIME, frieren.type)
        assertEquals(ExternalResume(null, 3, 600_000, 1_440_000), frieren.resume)
        assertEquals(LibraryStatus.COMPLETED, parsed.titles[1].status)
    }

    @Test
    fun readsLegacyProtobufFields() {
        val legacy = ProtoBuf.encodeToByteArray(
            TbBackup.serializer(),
            TbBackup(legacyAnime = listOf(TbAnime(title = "Old one")), legacyCategories = listOf(TbCategory("A", 0))),
        )
        val parsed = ExternalBackups.parse("old.gz", gzip(legacy))
        assertEquals(listOf("Old one"), parsed.titles.map { it.title })
    }

    @Test
    fun mangaOnlyBackupIsEmpty() {
        val bytes = gzip(ProtoBuf.encodeToByteArray(FullBackup.serializer(), FullBackup(manga = listOf(FullAnime(1, "/m", "M")))))
        assertFailsWith<Exception> { ExternalBackups.parse("manga.gz", bytes) }
    }

    private fun quoted(json: String) = "\"" + json.replace("\"", "\\\"") + "\""

    @Test
    fun readsJsonBackup() {
        val bookmark = """{"bookmarkedTime":1,"id":777,"latestUpdatedTime":2,"name":"Frieren","url":"https://site/frieren","apiName":"ExampleSource","type":"Anime","posterUrl":"https://img/p.jpg","year":2023,"syncData":{"anilist":"154587","MAL":"52991"}}"""
        val movie = """{"favoritesTime":1,"id":888,"name":"Your Name","url":"u","apiName":"Site","type":"AnimeMovie","year":2016}"""
        val resume = """{"parentId":777,"episodeId":9001,"episode":5,"season":1,"updateTime":3,"isFromDownload":false}"""
        val text = """
            {"datastore":{
              "_Int":{"0/result_watch_state/777":0},
              "_String":{
                "0/result_watch_state_data/777":${quoted(bookmark)},
                "0/result_favorites_state_data/777":${quoted(bookmark)},
                "1/result_favorites_state_data/888":${quoted(movie)},
                "0/result_resume_watching_2/777":${quoted(resume)},
                "0/video_pos_dur/9001":${quoted("""{"position":300000,"duration":1400000}""")},
                "0/some_other_key":"x"
              }
            },"settings":{"_Bool":{"x":true}}}
        """.trimIndent()

        val parsed = ExternalBackups.parse("backup_2026_12_01.txt", text.encodeToByteArray())

        assertEquals(ExternalBackupFormat.JSON, parsed.format)
        assertEquals(setOf("Frieren", "Your Name"), parsed.titles.map { it.title }.toSet())
        val frieren = parsed.titles.first { it.title == "Frieren" }
        assertEquals(LibraryStatus.WATCHING, frieren.status)
        assertEquals(MediaType.ANIME, frieren.type)
        assertEquals(2023, frieren.year)
        assertEquals(154587, frieren.aniListId)
        assertEquals(52991, frieren.malId)
        assertEquals(setOf(1, 2, 3, 4), frieren.watchedEpisodes)
        assertEquals(ExternalResume(1, 5, 300_000, 1_400_000), frieren.resume)
        assertEquals(listOf(JsonBackupParser.FAVORITES_CATEGORY), frieren.categories)
        val movieTitle = parsed.titles.first { it.title == "Your Name" }
        assertEquals(LibraryStatus.PLAN_TO_WATCH, movieTitle.status)
        assertNull(movieTitle.resume)
    }

    @Test
    fun rejectsUnknownFiles() {
        assertFailsWith<Exception> { ExternalBackups.parse("notes.txt", "hello".encodeToByteArray()) }
        assertFailsWith<Exception> { ExternalBackups.parse("x.json", """{"version":4,"watchlist":[]}""".encodeToByteArray()) }
    }
}
