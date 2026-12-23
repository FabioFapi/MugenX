package com.rix.mugenx.core.data.importer

import com.rix.mugenx.core.data.LibraryStatus
import com.rix.mugenx.core.model.MediaType
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.resources.LocalizedException

/**
 * A backup made by another app (compressed protobuf or JSON), reduced to what MugenX can use: the
 * saved titles with their status, categories, watched episodes, resume position and AniList /
 * MyAnimeList ids. Titles still point to the other app's sources: ExternalImportRepository ties
 * each one to a title of an installed provider before importing it.
 */

enum class ExternalBackupFormat(val label: String) { PROTOBUF("Protobuf"), JSON("JSON") }

data class ExternalBackup(
    val format: ExternalBackupFormat,
    val titles: List<ExternalTitle>,
    val categories: List<String>,
)

data class ExternalTitle(
    val key: String,
    val title: String,
    val posterUrl: String?,
    val year: Int?,
    val type: MediaType?,
    val status: LibraryStatus,
    val categories: List<String> = emptyList(),
    val watchedEpisodes: Set<Int> = emptySet(),
    val season: Int? = null,
    val resume: ExternalResume? = null,
    val aniListId: Int? = null,
    val malId: Int? = null,
    val sourceName: String? = null,
) {
    val lastWatchedEpisode: Int? get() = watchedEpisodes.maxOrNull()
}

data class ExternalResume(val season: Int?, val episode: Int?, val positionMs: Long, val durationMs: Long)

object ExternalBackups {
    fun parse(fileName: String, bytes: ByteArray): ExternalBackup {
        val name = fileName.lowercase()
        val backup = when {
            isGzip(bytes) || name.endsWith(".proto.gz") -> ProtobufBackupParser.parse(bytes)
            looksLikeJson(bytes) -> JsonBackupParser.parse(bytes.decodeToString())
            else -> throw LocalizedException(Res.string.import_error_unknown_format)
        }
        if (backup.titles.isEmpty()) throw LocalizedException(Res.string.import_error_empty, backup.format.label)
        return backup
    }

    private fun looksLikeJson(bytes: ByteArray): Boolean =
        bytes.asSequence().take(64).map { it.toInt().toChar() }.firstOrNull { !it.isWhitespace() && it != '﻿' } == '{'
}

internal expect fun isGzip(bytes: ByteArray): Boolean

internal expect fun gunzip(bytes: ByteArray): ByteArray
