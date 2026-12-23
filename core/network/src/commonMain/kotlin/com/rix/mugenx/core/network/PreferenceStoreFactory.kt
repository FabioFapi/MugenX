package com.rix.mugenx.core.network

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences

/**
 * Creates a separate DataStore file by name (AniList account, automatic backup…). Call it once
 * per name (from a Koin single): DataStore allows a single instance per file.
 */
fun interface PreferenceStoreFactory {
    fun create(name: String): DataStore<Preferences>
}
