package com.rix.mugenx.core.database

import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** The table of TMDB's answers on a real database file. */
class TmdbResponseDatabaseTest {
    private val folder = File.createTempFile("mugenx-db", "").apply { delete(); mkdirs() }
    private val file = File(folder, DATABASE_FILE_NAME)

    private fun open() = DatabaseModule.composeStreamDatabase(Room.databaseBuilder<MugenXDatabase>(file.absolutePath))

    @AfterTest
    fun clean() { folder.deleteRecursively() }

    @Test
    fun updatingFromVersion13KeepsTheUsersData() = runBlocking<Unit> {
        open().run {
            tmdbMatchDao().upsert(TmdbMatchEntity("p", "i", "tv", 1, null, true, "Dark", null, null, 2017, "it-IT", 5))
            close()
        }
        BundledSQLiteDriver().open(file.absolutePath).run {
            execSQL("DROP TABLE `tmdb_response`")
            execSQL("PRAGMA user_version = 13")
            close()
        }
        open().run {
            assertEquals("Dark", tmdbMatchDao().get("p", "i")?.title)
            tmdbResponseDao().upsert(TmdbResponseEntity("tv/1", null, 0, 1))
            assertNotNull(tmdbResponseDao().get("tv/1"))
            close()
        }
    }

    @Test
    fun updatingFromVersion14ForgetsOnlyTheAutomaticMatches() = runBlocking<Unit> {
        open().run {
            tmdbMatchDao().upsert(TmdbMatchEntity("p", "auto", "movie", 1, null, false, "Wrong", null, null, 2021, "it-IT", 5))
            tmdbMatchDao().upsert(TmdbMatchEntity("p", "chosen", "tv", 2, null, true, "Dark", null, null, 2017, "it-IT", 5))
            close()
        }
        BundledSQLiteDriver().open(file.absolutePath).run {
            execSQL("PRAGMA user_version = 14")
            close()
        }
        open().run {
            assertNull(tmdbMatchDao().get("p", "auto"))
            assertEquals("Dark", tmdbMatchDao().get("p", "chosen")?.title)
            close()
        }
    }

    @Test
    fun oldAndExceedingAnswersAreDeleted() = runBlocking<Unit> {
        val db = open()
        val dao = db.tmdbResponseDao()
        (1..4).forEach { dao.upsert(TmdbResponseEntity("k$it", "x".repeat(10), 10, it.toLong())) }
        dao.deleteSavedBefore(2)
        assertNull(dao.get("k1"))
        dao.trimToSize(20)
        assertEquals(listOf(null, "k3", "k4"), listOf("k2", "k3", "k4").map { dao.get(it)?.requestKey })
        db.close()
    }
}
