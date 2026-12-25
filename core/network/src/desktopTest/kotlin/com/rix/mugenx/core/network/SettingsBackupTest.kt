package com.rix.mugenx.core.network

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.mutablePreferencesOf
import kotlin.test.Test
import kotlin.test.assertEquals

/** Settings that belong to one device stay out of backups and cloud sync, in both directions. */
class SettingsBackupTest {
    private val pip = booleanPreferencesKey("picture_in_picture")
    private val pureBlack = booleanPreferencesKey("pure_black")

    @Test
    fun deviceSettingsAreNotExported() {
        val exported = mutablePreferencesOf(pip to false, pureBlack to true).toBackupEntries()
        assertEquals(listOf("pure_black"), exported.map { it.key })
    }

    @Test
    fun deviceSettingsAreNotReplaced() {
        val device = mutablePreferencesOf(pip to true, pureBlack to false)
        device.applyBackupEntries(
            listOf(
                SettingsBackupEntry("picture_in_picture", "boolean", "false"),
                SettingsBackupEntry("pure_black", "boolean", "true"),
            ),
        )
        assertEquals(true, device[pip])
        assertEquals(true, device[pureBlack])
    }
}
