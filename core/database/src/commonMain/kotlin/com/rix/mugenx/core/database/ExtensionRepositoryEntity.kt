package com.rix.mugenx.core.database

import androidx.room.Entity

/**
 * Room entity of an extension repository added by the user.
 */

@Entity(tableName = "extension_repository", primaryKeys = ["url"])
data class ExtensionRepositoryEntity(
    val url: String,
    val name: String,
    val addedAtEpochMillis: Long,
)
