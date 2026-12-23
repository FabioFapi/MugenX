@file:OptIn(ExperimentalSerializationApi::class)

package com.rix.mugenx.core.data.importer

import com.rix.mugenx.core.data.LibraryStatus
import com.rix.mugenx.core.model.MediaType
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.resources.LocalizedException
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.protobuf.ProtoBuf
import kotlinx.serialization.protobuf.ProtoNumber

/**
 * Backups in gzip-compressed protobuf. Only the anime side is
 * read; the field numbers below are those of that format. Current backups keep anime
 * in fields 501-503, older ("legacy") ones in 3, 4 and 103: both are read. Unknown fields (manga,
 * preferences, extensions…) are skipped by the decoder.
 *
 * Mapping:
 * - only titles in the library (favorite) are imported;
 * - status: every episode seen → completed, some → watching, none → plan to watch (the format has
 *   no status of its own);
 * - categories: BackupAnime.categories holds the `order` of the BackupCategory;
 * - resume: the episode seen last (history) that is started but not finished;
 * - ids: tracking with syncId 2 is AniList, 1 is MyAnimeList (tracker ids of the format).
 */
internal object ProtobufBackupParser {
    private const val SYNC_MYANIMELIST = 1
    private const val SYNC_ANILIST = 2

    fun parse(bytes: ByteArray): ExternalBackup {
        val raw = if (isGzip(bytes)) runCatching { gunzip(bytes) }.getOrElse { throw LocalizedException(Res.string.import_error_corrupt) } else bytes
        val backup = runCatching { ProtoBuf.decodeFromByteArray(TbBackup.serializer(), raw) }
            .getOrElse { throw LocalizedException(Res.string.import_error_corrupt) }

        val anime = backup.anime.ifEmpty { backup.legacyAnime }
        val categories = backup.categories.ifEmpty { backup.legacyCategories }.sortedBy { it.order }
        val categoryByOrder = categories.associate { it.order to it.name }
        val sourceNames = (backup.sources.ifEmpty { backup.legacySources }).associate { it.sourceId to it.name }

        val titles = anime.filter { it.favorite && it.title.isNotBlank() }.mapIndexed { index, a ->
            val seen = a.episodes.filter { it.seen }.mapNotNull { it.number() }.toSet()
            val total = a.episodes.mapNotNull { it.number() }.toSet()
            ExternalTitle(
                key = "protobuf:${a.source}:${a.url}:$index",
                title = a.title.trim(),
                posterUrl = a.thumbnailUrl?.takeIf { it.isNotBlank() },
                year = null,
                type = MediaType.ANIME,
                status = when {
                    total.isNotEmpty() && seen.containsAll(total) -> LibraryStatus.COMPLETED
                    seen.isNotEmpty() -> LibraryStatus.WATCHING
                    else -> LibraryStatus.PLAN_TO_WATCH
                },
                categories = a.categories.mapNotNull { categoryByOrder[it] }.filter { it.isNotBlank() },
                watchedEpisodes = seen,
                resume = a.resume(),
                aniListId = a.trackerId(SYNC_ANILIST),
                malId = a.trackerId(SYNC_MYANIMELIST),
                sourceName = sourceNames[a.source],
            )
        }
        return ExternalBackup(ExternalBackupFormat.PROTOBUF, titles, categories.map { it.name }.filter { it.isNotBlank() })
    }

    private fun TbEpisode.number(): Int? = episodeNumber.takeIf { it > 0f && it % 1f == 0f }?.toInt()

    private fun TbAnime.trackerId(syncId: Int): Int? = tracking.firstOrNull { it.syncId == syncId }
        ?.let { t -> t.mediaId.takeIf { it > 0 }?.toInt() ?: t.mediaIdInt.takeIf { it > 0 } }

    private fun TbAnime.resume(): ExternalResume? {
        val lastReadByUrl = history.associate { it.url to it.lastRead }
        val episode = episodes
            .filter { !it.seen && it.lastSecondSeen > 0 && it.number() != null }
            .maxByOrNull { lastReadByUrl[it.url] ?: 0L }
            ?: return null
        val ms = if (episode.totalSeconds in 1..MAX_SECONDS_VALUE) 1000L else 1L
        return ExternalResume(
            season = null,
            episode = episode.number(),
            positionMs = episode.lastSecondSeen * ms,
            durationMs = episode.totalSeconds * ms,
        )
    }

    private const val MAX_SECONDS_VALUE = 36_000L
}

@Serializable
internal class TbBackup(
    @ProtoNumber(3) val legacyAnime: List<TbAnime> = emptyList(),
    @ProtoNumber(4) val legacyCategories: List<TbCategory> = emptyList(),
    @ProtoNumber(103) val legacySources: List<TbSource> = emptyList(),
    @ProtoNumber(501) val anime: List<TbAnime> = emptyList(),
    @ProtoNumber(502) val categories: List<TbCategory> = emptyList(),
    @ProtoNumber(503) val sources: List<TbSource> = emptyList(),
)

@Serializable
internal class TbAnime(
    @ProtoNumber(1) val source: Long = 0,
    @ProtoNumber(2) val url: String = "",
    @ProtoNumber(3) val title: String = "",
    @ProtoNumber(9) val thumbnailUrl: String? = null,
    @ProtoNumber(16) val episodes: List<TbEpisode> = emptyList(),
    @ProtoNumber(17) val categories: List<Long> = emptyList(),
    @ProtoNumber(18) val tracking: List<TbTracking> = emptyList(),
    @ProtoNumber(100) val favorite: Boolean = true,
    @ProtoNumber(104) val history: List<TbHistory> = emptyList(),
)

@Serializable
internal class TbEpisode(
    @ProtoNumber(1) val url: String = "",
    @ProtoNumber(4) val seen: Boolean = false,
    @ProtoNumber(6) val lastSecondSeen: Long = 0,
    @ProtoNumber(9) val episodeNumber: Float = 0f,
    @ProtoNumber(16) val totalSeconds: Long = 0,
)

@Serializable
internal class TbTracking(
    @ProtoNumber(1) val syncId: Int = 0,
    @ProtoNumber(3) val mediaIdInt: Int = 0,
    @ProtoNumber(100) val mediaId: Long = 0,
)

@Serializable
internal class TbHistory(
    @ProtoNumber(1) val url: String = "",
    @ProtoNumber(2) val lastRead: Long = 0,
)

@Serializable
internal class TbCategory(
    @ProtoNumber(1) val name: String = "",
    @ProtoNumber(2) val order: Long = 0,
)

@Serializable
internal class TbSource(
    @ProtoNumber(1) val name: String = "",
    @ProtoNumber(2) val sourceId: Long = 0,
)
