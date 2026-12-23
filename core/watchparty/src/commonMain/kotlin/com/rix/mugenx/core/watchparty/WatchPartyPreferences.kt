package com.rix.mugenx.core.watchparty

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlin.random.Random

const val WATCH_PARTY_STORE_NAME = "watch_party"

data class WatchPartyConfig(val buildServerUrl: String = "") {
    val defaultServerUrl: String? get() = normalizeServerUrl(buildServerUrl)

    companion object {

        fun normalizeServerUrl(input: String): String? {
            val url = input.trim().trimEnd('/')
            val valid = (url.startsWith("https://") || url.startsWith("http://")) &&
                url.substringAfter("://").isNotBlank() && url.none { it.isWhitespace() }
            return url.takeIf { valid }
        }
    }
}

/**
 * The watch party settings of this device, without accounts: a random id created once (so a
 * reconnection replaces the old connection instead of adding a member), the nickname last used
 * and the address of the user's rooms server (empty: none).
 */
class WatchPartyPreferences(private val store: DataStore<Preferences>) {

    val nickname: Flow<String> = store.data.map { it[NICKNAME].orEmpty() }

    val customServerUrl: Flow<String> = store.data.map { it[CUSTOM_SERVER].orEmpty() }

    suspend fun clientId(): String {
        store.data.first()[CLIENT_ID]?.let { return it }
        val id = Random.nextBytes(12).joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }
        store.edit { it[CLIENT_ID] = id }
        return id
    }

    suspend fun setNickname(name: String) {
        store.edit { it[NICKNAME] = name }
    }

    suspend fun setCustomServerUrl(url: String) {
        store.edit { it[CUSTOM_SERVER] = url }
    }

    private companion object {
        val CLIENT_ID = stringPreferencesKey("client_id")
        val NICKNAME = stringPreferencesKey("nickname")
        val CUSTOM_SERVER = stringPreferencesKey("custom_server")
    }
}
