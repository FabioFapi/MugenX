package com.rix.mugenx.core.network

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import kotlinx.serialization.Serializable

/**
 * Typed, serializable copy of the DataStore preferences used by the full backup. Every value
 * keeps its key and type so it can be written back exactly; unknown types are skipped.
 * Device-specific keys (the player volume; picture-in-picture, which does different things on
 * phones and computers; the biometric lock of older versions, still saved on the devices that had
 * it on) are never exported, restored or synced.
 */

@Serializable
data class SettingsBackupEntry(
    val key: String,
    val type: String,
    val value: String? = null,
    val values: List<String>? = null,
)

private val DEVICE_SPECIFIC_KEYS = setOf("biometric_lock", "player_volume", "picture_in_picture")

fun isDeviceSpecificSetting(key: String): Boolean = key in DEVICE_SPECIFIC_KEYS

internal fun Preferences.toBackupEntries(): List<SettingsBackupEntry> =
    asMap().mapNotNull { (key, value) ->
        if (key.name in DEVICE_SPECIFIC_KEYS) return@mapNotNull null
        when (value) {
            is Boolean -> SettingsBackupEntry(key.name, "boolean", value.toString())
            is Int -> SettingsBackupEntry(key.name, "int", value.toString())
            is Long -> SettingsBackupEntry(key.name, "long", value.toString())
            is Float -> SettingsBackupEntry(key.name, "float", value.toString())
            is Double -> SettingsBackupEntry(key.name, "double", value.toString())
            is String -> SettingsBackupEntry(key.name, "string", value)
            is Set<*> -> SettingsBackupEntry(key.name, "string_set", values = value.filterIsInstance<String>().sorted())
            else -> null
        }
    }.sortedBy { it.key }

internal fun MutablePreferences.applyBackupEntries(entries: List<SettingsBackupEntry>) {
    entries.forEach { entry ->
        if (entry.key in DEVICE_SPECIFIC_KEYS) return@forEach
        val raw = entry.value
        when (entry.type) {
            "boolean" -> raw?.toBooleanStrictOrNull()?.let { this[booleanPreferencesKey(entry.key)] = it }
            "int" -> raw?.toIntOrNull()?.let { this[intPreferencesKey(entry.key)] = it }
            "long" -> raw?.toLongOrNull()?.let { this[longPreferencesKey(entry.key)] = it }
            "float" -> raw?.toFloatOrNull()?.let { this[floatPreferencesKey(entry.key)] = it }
            "double" -> raw?.toDoubleOrNull()?.let { this[doublePreferencesKey(entry.key)] = it }
            "string" -> raw?.let { this[stringPreferencesKey(entry.key)] = it }
            "string_set" -> entry.values?.let { this[stringSetPreferencesKey(entry.key)] = it.toSet() }
        }
    }
}
