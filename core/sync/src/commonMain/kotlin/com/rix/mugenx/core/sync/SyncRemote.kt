package com.rix.mugenx.core.sync

import com.rix.mugenx.core.common.AppLog
import com.rix.mugenx.core.common.currentTimeMillis
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.random.Random
import okio.Buffer
import okio.ByteString.Companion.toByteString
import okio.GzipSink
import okio.GzipSource
import okio.IOException
import okio.buffer
import okio.use

/**
 * Where the records of an account are kept, as the sync engine sees it: the rows changed since a
 * cursor, and a place to send new ones. Supabase answers both by itself. A plain file storage does
 * not, so [FileRemote] does it on the device: every device writes only a file of its own, with the
 * records it changed last, and reads the others', so two of them can never overwrite each other.
 * The merged records are kept in a [SyncSnapshot] on the device, where the most recent change of a
 * record wins and gets a growing number, which is the cursor. Files are downloaded again only when
 * their revision changes; some servers make it from the size and the second of the write only, so each
 * write has a filler of another length.
 */

class SyncException(val kind: Kind, message: String) : IOException(message) {
    enum class Kind {
        INVALID_PROJECT, INVALID_CREDENTIALS, EMAIL_NOT_CONFIRMED, USER_EXISTS, WEAK_PASSWORD, SESSION_EXPIRED,
        MISSING_TABLE, RATE_LIMITED, INVALID_SERVER, INVALID_LOGIN, STORAGE_FULL, NOT_ALLOWED, CODE_EXPIRED, OTHER,
    }
}

internal interface SyncRemote {
    suspend fun pull(since: Long, limit: Int): List<SyncRow>

    suspend fun push(rows: List<SyncRow>)
}

internal class SupabaseRemote(
    private val api: SupabaseApi,
    private val project: SupabaseProject,
    private val session: SupabaseSession,
) : SyncRemote {
    override suspend fun pull(since: Long, limit: Int): List<SyncRow> = api.pull(project, session, since, limit)

    override suspend fun push(rows: List<SyncRow>) = rows.chunked(UPLOAD_SIZE).forEach { api.upsert(project, session, it) }

    private companion object {
        const val UPLOAD_SIZE = 500
    }
}

internal interface SyncFiles {
    suspend fun list(): Map<String, String>

    suspend fun read(name: String): ByteArray?

    suspend fun write(name: String, bytes: ByteArray)
}

@Serializable
data class SyncSnapshot(
    val last: Long = 0L,
    val writes: Int = 0,
    val revisions: Map<String, String> = emptyMap(),
    val rows: Map<String, SyncRow> = emptyMap(),
) {
    fun merge(incoming: List<SyncRow>): SyncSnapshot {
        var number = maxOf(last, currentTimeMillis())
        val merged = rows.toMutableMap()
        incoming.forEach { row ->
            val id = "${row.kind}|${row.key}"
            val stored = merged[id]
            if (stored == null || row.isAfter(stored)) merged[id] = row.copy(serverMs = ++number)
        }
        return copy(last = number, rows = merged)
    }

    private fun SyncRow.isAfter(other: SyncRow): Boolean =
        if (updatedAt != other.updatedAt) updatedAt > other.updatedAt else device.orEmpty() > other.device.orEmpty()
}

@Serializable
internal data class SyncFile(val rows: List<SyncRow>, val filler: String = "")

internal class FileRemote(
    private val files: SyncFiles,
    private val device: String,
    private val load: suspend () -> SyncSnapshot,
    private val save: suspend (SyncSnapshot) -> Unit,
) : SyncRemote {
    private val json = Json { ignoreUnknownKeys = true }
    private val ownFile = "$device$SUFFIX"

    override suspend fun pull(since: Long, limit: Int): List<SyncRow> =
        refresh().rows.values.filter { (it.serverMs ?: 0) >= since }.sortedBy { it.serverMs }.take(limit)

    override suspend fun push(rows: List<SyncRow>) {
        if (rows.isEmpty()) return
        write(refresh().merge(rows))
    }

    private suspend fun refresh(): SyncSnapshot {
        val saved = load()
        val listed = files.list().filterKeys { it.endsWith(SUFFIX) }
        var snapshot = saved
        listed.filter { (name, revision) -> saved.revisions[name] != revision }.forEach { (name, revision) ->
            val rows = files.read(name)?.let(::decode)
            if (rows == null) {
                AppLog.w(TAG, "unreadable file, tried again at the next sync")
            } else {
                snapshot = snapshot.merge(rows).let { it.copy(revisions = it.revisions + (name to revision)) }
            }
        }
        if (snapshot != saved) save(snapshot)
        if (ownFile !in listed && snapshot.rows.values.any { it.device == device }) write(snapshot)
        return snapshot
    }

    private suspend fun write(snapshot: SyncSnapshot) {
        val own = snapshot.rows.values.filter { it.device == device }.map { it.copy(serverMs = null) }
        val writes = snapshot.writes + 1
        val filler = Random.nextBytes(writes % FILLER_SIZES * FILLER_STEP).toByteString().hex()
        files.write(ownFile, encode(SyncFile(own, filler)))
        save(snapshot.copy(writes = writes))
    }

    private fun encode(file: SyncFile): ByteArray {
        val buffer = Buffer()
        GzipSink(buffer).buffer().use { it.writeUtf8(json.encodeToString(file)) }
        return buffer.readByteArray()
    }

    private fun decode(bytes: ByteArray): List<SyncRow>? = runCatching {
        val zipped = bytes.size > 2 && bytes[0] == 0x1f.toByte() && bytes[1] == 0x8b.toByte()
        val text = if (zipped) GzipSource(Buffer().write(bytes)).buffer().use { it.readUtf8() } else bytes.decodeToString()
        json.decodeFromString<SyncFile>(text).rows
    }.getOrNull()

    private companion object {
        const val TAG = "FileRemote"
        const val SUFFIX = ".json.gz"
        const val FILLER_SIZES = 16
        const val FILLER_STEP = 4
    }
}
