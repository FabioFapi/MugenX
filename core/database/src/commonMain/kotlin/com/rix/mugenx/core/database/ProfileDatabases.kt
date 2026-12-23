package com.rix.mugenx.core.database

import androidx.room.RoomDatabase
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

const val MAIN_PROFILE_ID = "main"

interface ActiveProfileSource {
    val activeProfileId: Flow<String>
}

fun interface DatabaseBuilderFactory {
    fun create(fileName: String): RoomDatabase.Builder<MugenXDatabase>
}

/**
 * A database per profile, all with the same tables. The main profile's is the app's own file, which
 * also holds what the profiles share (extensions, repositories, TMDB matches); the others only
 * use the personal tables: library, categories, progress, history, searches, reminders.
 *
 * The personal DAOs the app gets from Koin are those of ProfileDaos.kt, which follow the active
 * profile. [of] gives the database of a certain profile, for what concerns all of them (sync, backup).
 */
class ProfileDatabases(
    private val main: MugenXDatabase,
    private val active: ActiveProfileSource,
    private val open: (fileName: String) -> MugenXDatabase,
) {
    private val lock = Mutex()
    private val others = mutableMapOf<String, MugenXDatabase>()

    suspend fun of(profileId: String): MugenXDatabase {
        if (profileId == MAIN_PROFILE_ID) return main
        return lock.withLock { others.getOrPut(profileId) { open(fileNameOf(profileId)) } }
    }

    suspend fun clear(profileId: String) = of(profileId).profileDataDao().clear()

    @OptIn(ExperimentalCoroutinesApi::class)
    internal fun <T> observe(query: (MugenXDatabase) -> Flow<T>): Flow<T> = active.activeProfileId.flatMapLatest { query(of(it)) }

    internal suspend fun <T> run(query: suspend (MugenXDatabase) -> T): T = query(of(active.activeProfileId.first()))

    private fun fileNameOf(profileId: String): String {
        require(PROFILE_ID.matches(profileId)) { "Not a profile id: $profileId" }
        return "profile_$profileId.db"
    }

    companion object {
        val PROFILE_ID = Regex("[A-Za-z0-9]{1,40}")
    }
}
