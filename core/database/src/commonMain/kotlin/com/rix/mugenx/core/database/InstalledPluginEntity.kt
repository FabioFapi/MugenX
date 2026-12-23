package com.rix.mugenx.core.database

import androidx.room.Entity
import kotlinx.serialization.Serializable

/**
 * Room entity of an installed provider plugin: where it was downloaded from, how to load it
 * and the installed version (null for plugins installed before versions were recorded).
 */

@Serializable
@Entity(tableName = "installed_plugin", primaryKeys = ["providerId"])
data class InstalledPluginEntity(
    val providerId: String,
    val displayName: String,
    val repositoryUrl: String,
    val downloadUrl: String,
    val entryClassName: String,
    val localFilePath: String,
    val enabled: Boolean,
    val installedAtEpochMillis: Long,
    val version: String? = null,
)
