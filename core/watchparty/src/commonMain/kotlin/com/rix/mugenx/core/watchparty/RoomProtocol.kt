package com.rix.mugenx.core.watchparty

import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.player.StreamSource
import com.rix.mugenx.core.providerapi.SubtitleTrack
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Messages exchanged through the rooms Worker (proxy/rooms/src/index.js), JSON with a "type"
 * field. The Worker relays the host's messages to every guest and a guest's messages to the host,
 * adding "from" (sender clientId) and "serverTime"; it answers "ping" itself and sends "welcome",
 * "members", "hostLeft" and "error". Unknown types and fields are ignored, so newer app versions
 * can add messages without breaking older ones.
 */
@Serializable
sealed interface RoomMessage {

    @Serializable
    @SerialName("ping")
    data class Ping(val t: Long) : RoomMessage

    @Serializable
    @SerialName("pong")
    data class Pong(val t: Long? = null, val serverTime: Long) : RoomMessage

    @Serializable
    @SerialName("welcome")
    data class Welcome(
        val clientId: String,
        val isHost: Boolean,
        val members: List<RoomMember> = emptyList(),
        val load: Load? = null,
        val state: State? = null,
        val serverTime: Long = 0L,
    ) : RoomMessage

    @Serializable
    @SerialName("members")
    data class Members(val members: List<RoomMember>) : RoomMessage

    @Serializable
    @SerialName("hostLeft")
    data object HostLeft : RoomMessage

    @Serializable
    @SerialName("error")
    data class Error(val reason: String) : RoomMessage

    @Serializable
    @SerialName("load")
    data class Load(
        val item: MediaItem,
        val title: String,
        val source: SharedSource? = null,
    ) : RoomMessage {
        val itemKey: String get() = itemKey(item)
    }

    @Serializable
    @SerialName("state")
    data class State(
        val itemKey: String?,
        val positionMs: Long,
        val playing: Boolean,
        val buffering: Boolean = false,
        val speed: Float = 1f,
        val at: Long,
        val guestsCanControl: Boolean = false,
        val waitingFor: List<String> = emptyList(),
    ) : RoomMessage

    @Serializable
    @SerialName("status")
    data class Status(
        val itemKey: String?,
        val positionMs: Long,
        val playing: Boolean,
        val buffering: Boolean,
        val ready: Boolean,
        val loading: Boolean = false,
        val driftMs: Long? = null,
        val from: String? = null,
    ) : RoomMessage

    @Serializable
    @SerialName("chat")
    data class Chat(val text: String, val name: String? = null, val from: String? = null) : RoomMessage

    @Serializable
    @SerialName("reaction")
    data class Reaction(val emoji: String, val name: String? = null, val from: String? = null) : RoomMessage

    @Serializable
    @SerialName("close")
    data object Close : RoomMessage

    @Serializable
    @SerialName("hostChanged")
    data object HostChanged : RoomMessage

    @Serializable
    @SerialName("request")
    data class Request(val action: RequestAction, val positionMs: Long? = null, val from: String? = null) : RoomMessage
}

@Serializable
enum class RequestAction {
    @SerialName("play") PLAY,
    @SerialName("pause") PAUSE,
    @SerialName("seek") SEEK,
}

@Serializable
data class RoomMember(val clientId: String, val name: String, val isHost: Boolean = false)

@Serializable
data class SharedSource(
    val uri: String,
    val mimeType: String? = null,
    val headers: Map<String, String> = emptyMap(),
    val subtitles: List<SharedSubtitle> = emptyList(),
    val label: String? = null,
) {
    fun toStreamSource() = StreamSource(
        uri = uri,
        mimeType = mimeType,
        headers = headers,
        subtitles = subtitles.map { SubtitleTrack(it.uri, it.mimeType, it.language, it.label) },
        label = label,
    )

    companion object {
        fun from(source: StreamSource) = SharedSource(
            uri = source.uri,
            mimeType = source.mimeType,
            headers = source.headers,
            subtitles = source.subtitles.map { SharedSubtitle(it.uri, it.mimeType, it.language, it.label) },
            label = source.label,
        )
    }
}

@Serializable
data class SharedSubtitle(val uri: String, val mimeType: String, val language: String? = null, val label: String? = null)

@Serializable
data class CreatedRoom(val code: String, val hostToken: String)

fun itemKey(item: MediaItem): String = itemKey(item.sourceProviderId, item.id)

fun itemKey(providerId: String, itemId: String): String = "$providerId/$itemId"

object RoomProtocol {
    val json = Json {
        ignoreUnknownKeys = true
        classDiscriminator = "type"
        explicitNulls = false
    }

    fun encode(message: RoomMessage): String = json.encodeToString(RoomMessage.serializer(), message)

    fun decode(text: String): RoomMessage? = runCatching { json.decodeFromString(RoomMessage.serializer(), text) }.getOrNull()

    val REACTIONS = listOf("👍", "😂", "😮", "😢", "❤️", "🔥")

    const val MAX_CHAT_LENGTH = 300

    const val CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    const val CODE_LENGTH = 6

    data class Invite(val server: String?, val code: String)

    fun invite(server: String, code: String): String = "${server.trimEnd('/')}/rooms/$code"

    fun parseInvite(text: String): Invite? {
        Regex("""(https?://\S+?)/rooms/([A-Za-z0-9]{$CODE_LENGTH})\b""").find(text)?.let { match ->
            val code = normalizeCode(match.groupValues[2]) ?: return null
            return Invite(match.groupValues[1], code)
        }
        return normalizeCode(text)?.let { Invite(null, it) }
    }

    fun normalizeCode(input: String): String? {
        val code = input.trim().uppercase().filter { !it.isWhitespace() && it != '-' }
        return code.takeIf { it.length == CODE_LENGTH && it.all { c -> c in CODE_ALPHABET } }
    }
}
