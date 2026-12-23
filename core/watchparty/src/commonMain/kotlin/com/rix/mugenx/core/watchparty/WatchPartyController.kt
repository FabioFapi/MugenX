package com.rix.mugenx.core.watchparty

import com.rix.mugenx.core.common.currentTimeMillis
import com.rix.mugenx.core.data.ProviderAggregator
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.player.PlaybackStatus
import com.rix.mugenx.core.player.PlayerController
import com.rix.mugenx.core.player.SharedPlayback
import com.rix.mugenx.core.player.StreamSource
import com.rix.mugenx.core.player.toStreamSource
import com.rix.mugenx.core.providerapi.PlaybackSource
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.resources.UiText
import io.ktor.client.HttpClient
import io.ktor.client.plugins.websocket.DefaultClientWebSocketSession
import io.ktor.client.plugins.websocket.WebSockets
import io.ktor.client.plugins.websocket.webSocket
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.statement.bodyAsText
import io.ktor.http.encodeURLParameter
import io.ktor.websocket.CloseReason
import io.ktor.websocket.Frame
import io.ktor.websocket.close
import io.ktor.websocket.readText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs

/**
 * Watch party: creates or joins a room on the rooms Worker and keeps this device's playback in
 * step with the room.
 *
 * The host sends what it plays ("load": the MediaItem, plus its stream as a fallback) and its
 * playback state ("state": position, play/pause, speed) on every change and every few seconds.
 * A guest resolves the item through its own providers (links may be tied to the device that
 * requested them; the host's stream is used only when that fails) and hands it to the player
 * through [guestPlayback], then follows the host's state: same play/pause and speed, with the
 * drift from where the host is now (extrapolated on a clock shared through the server, see
 * [ClockSync]) corrected by [DriftCorrector]: small drift by playing slightly faster or slower,
 * large drift by one seek ahead of the host and a short wait, so guests are not stalled again and
 * again by correction seeks. While in a room the player hides its buffering indicator
 * ([SharedPlayback.inRoom]).
 *
 * Guests report how they are doing ([RoomMessage.Status]); the host shows it per member and,
 * after an episode change or a seek, keeps the room paused until everyone is ready at the same
 * position ([StartBarrier]), then schedules one start time on the server clock for everyone.
 *
 * The room lives as long as its host. A host that leaves closes it for everyone; one that only
 * disconnects has a short time to come back before the server closes it. Guests are then out of the
 * room and, when they were watching what the room watched, their player is stopped
 * ([stopPlayback]).
 *
 * Changes made on a guest are sent to the host as requests when the host lets guests control
 * playback, otherwise they are undone. Player changes made by the sync itself are not mistaken for
 * the user's ([LocalChangeDetector.ignoreUntil]). The connection is retried with backoff while in
 * the room; the player is only touched on the main thread.
 */

enum class RoomStatus { IDLE, CREATING, CONNECTING, CONNECTED, RECONNECTING }

data class WatchPartyState(
    val status: RoomStatus = RoomStatus.IDLE,
    val code: String? = null,
    val isHost: Boolean = false,
    val clientId: String? = null,
    val members: List<RoomMember> = emptyList(),
    val guestsCanControl: Boolean = false,
    val loadingEpisode: Boolean = false,
    val roomTitle: String? = null,
    val outOfSync: Boolean = false,
    val error: UiText? = null,
    val invite: String? = null,
    val waitingFor: List<String> = emptyList(),
    val memberSync: Map<String, MemberSync> = emptyMap(),
    val unreadChat: Int = 0,
) {
    val inRoom: Boolean get() = code != null
    val hostOnline: Boolean get() = members.any { it.isHost }
}

data class ChatMessage(val id: Long, val name: String, val text: String, val mine: Boolean)

data class RoomReaction(val id: Long, val emoji: String, val name: String, val mine: Boolean)

data class GuestPlayback(val item: MediaItem, val sources: List<StreamSource>)

private const val TICK_MS = 500L
private const val HEARTBEAT_MS = 3_000L
private const val PING_INTERVAL_MS = 20_000L
private const val IGNORE_AFTER_APPLY_MS = 1_200L
private const val AWAIT_HOST_MS = 2_500L
private const val LOAD_TIMEOUT_MS = 30_000L
private const val HOST_ONLY_NOTICE_MS = 5_000L
private const val MAX_BACKOFF_MS = 15_000L
private const val STATUS_INTERVAL_MS = 2_000L
private const val MAX_CHAT_LINES = 100
private const val REACTION_MIN_INTERVAL_MS = 400L
private const val SEEK_ALIGN_MS = 300L
private const val FAREWELL_TIMEOUT_MS = 1_500L

class WatchPartyController(
    private val config: WatchPartyConfig,
    httpClient: HttpClient,
    private val preferences: WatchPartyPreferences,
    private val playerController: PlayerController,
    private val aggregator: ProviderAggregator,
    private val sharedPlayback: SharedPlayback,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val client by lazy { httpClient.config { install(WebSockets) } }

    private val _state = MutableStateFlow(WatchPartyState())
    val state: StateFlow<WatchPartyState> = _state.asStateFlow()

    private val _notices = MutableSharedFlow<UiText>(extraBufferCapacity = 8)

    val notices: SharedFlow<UiText> = _notices.asSharedFlow()

    private val _chat = MutableStateFlow<List<ChatMessage>>(emptyList())

    val chat: StateFlow<List<ChatMessage>> = _chat.asStateFlow()

    private val _reactions = MutableSharedFlow<RoomReaction>(extraBufferCapacity = 16)

    val reactions: SharedFlow<RoomReaction> = _reactions.asSharedFlow()

    private var chatOpen = false
    private var nextLocalId = 0L
    private var lastReactionAt = 0L
    private var nickname = ""

    private val guestPlaybackChannel = Channel<GuestPlayback>(Channel.CONFLATED)

    val guestPlayback: Flow<GuestPlayback> = guestPlaybackChannel.receiveAsFlow()

    private val stopPlaybackChannel = Channel<Unit>(Channel.CONFLATED)

    val stopPlayback: Flow<Unit> = stopPlaybackChannel.receiveAsFlow()

    val serverUrl: StateFlow<String?> = preferences.customServerUrl
        .map { WatchPartyConfig.normalizeServerUrl(it) ?: config.defaultServerUrl }
        .stateIn(scope, SharingStarted.Eagerly, config.defaultServerUrl)

    val buildServerUrl: String? get() = config.defaultServerUrl

    private var roomServer = ""

    private var roomJob: Job? = null
    private var connection: Job? = null
    private var loadJob: Job? = null
    private var session: DefaultClientWebSocketSession? = null
    private var hostToken: String? = null
    private var roomLoad: RoomMessage.Load? = null
    private var hostState: RoomMessage.State? = null
    private var clock = ClockSync()
    private val detector = LocalChangeDetector()
    private val corrector = DriftCorrector()

    private var holding = false

    private var lastDriftMs: Long? = null
    private var lastStatusSentAt = 0L
    private var lastStatusKey: List<Any?>? = null

    private var guestStartJob: Job? = null

    private val guestReports = mutableMapOf<String, GuestReport>()
    private val barrier = StartBarrier()

    private var scheduledStart: Pair<Long, Long>? = null
    private var startJob: Job? = null
    private var lastStateSentAt = 0L
    private var seekCooldownUntil = 0L
    private var awaitingHostUntil = 0L
    private var lastHostOnlyNotice = 0L

    private val player get() = playerController.player.value

    fun createRoom(nickname: String) {
        if (_state.value.status != RoomStatus.IDLE) return
        val name = nickname.trim()
        if (name.isEmpty()) {
            _state.value = WatchPartyState(error = UiText.Res(Res.string.watchparty_error_name))
            return
        }
        _state.value = WatchPartyState(status = RoomStatus.CREATING)
        scope.launch {
            preferences.setNickname(name)
            roomServer = currentServer() ?: run {
                _state.value = WatchPartyState(error = UiText.Res(Res.string.watchparty_error_no_server))
                return@launch
            }
            val created = runCatching {
                val response = client.post("$roomServer/rooms")
                check(response.status.value == 201) { "HTTP ${response.status.value}" }
                RoomProtocol.json.decodeFromString(CreatedRoom.serializer(), response.bodyAsText())
            }.getOrElse { error ->
                if (error is CancellationException) throw error
                _state.value = WatchPartyState(error = UiText.Res(Res.string.watchparty_error_network))
                return@launch
            }
            hostToken = created.hostToken
            enter(created.code, name)
        }
    }

    fun joinRoom(invite: String, nickname: String) {
        if (_state.value.status != RoomStatus.IDLE) return
        val name = nickname.trim()
        val parsed = RoomProtocol.parseInvite(invite)
        when {
            name.isEmpty() -> _state.value = WatchPartyState(error = UiText.Res(Res.string.watchparty_error_name))
            parsed == null -> _state.value = WatchPartyState(error = UiText.Res(Res.string.watchparty_error_invite))
            else -> scope.launch {
                val server = parsed.server ?: currentServer() ?: run {
                    _state.value = WatchPartyState(error = UiText.Res(Res.string.watchparty_error_invite))
                    return@launch
                }
                preferences.setNickname(name)
                roomServer = server
                hostToken = null
                enter(parsed.code, name)
            }
        }
    }

    fun leaveRoom() {
        val farewell = detach() ?: return
        scope.launch { farewell() }
    }

    suspend fun leaveRoomAndWait() {
        detach()?.invoke()
    }

    private fun detach(): (suspend () -> Unit)? {
        val leaving = session
        val socketJob = connection
        val wasHost = _state.value.isHost
        connection = null
        session = null
        roomJob?.cancel()
        loadJob?.cancel()
        roomJob = null
        resetRoom()
        _chat.value = emptyList()
        _state.value = WatchPartyState()
        if (socketJob == null) return null
        return {
            if (leaving != null) {
                withTimeoutOrNull(FAREWELL_TIMEOUT_MS) {
                    runCatching {
                        if (wasHost) leaving.send(Frame.Text(RoomProtocol.encode(RoomMessage.Close)))
                        leaving.close(CloseReason(CloseReason.Codes.NORMAL, "Left"))
                        leaving.closeReason.await()
                    }
                }
            }
            socketJob.cancel()
        }
    }

    fun sendChat(text: String) {
        val line = text.trim().take(RoomProtocol.MAX_CHAT_LENGTH)
        if (line.isEmpty() || session == null) return
        send(RoomMessage.Chat(line, name = nickname))
        addChat(nickname, line, mine = true)
    }

    fun sendReaction(emoji: String) {
        val now = now()
        if (emoji !in RoomProtocol.REACTIONS || session == null || now - lastReactionAt < REACTION_MIN_INTERVAL_MS) return
        lastReactionAt = now
        send(RoomMessage.Reaction(emoji, name = nickname))
        _reactions.tryEmit(RoomReaction(nextLocalId++, emoji, nickname, mine = true))
    }

    fun setChatOpen(open: Boolean) {
        chatOpen = open
        if (open) _state.update { it.copy(unreadChat = 0) }
    }

    private fun addChat(name: String, text: String, mine: Boolean) {
        _chat.update { (it + ChatMessage(nextLocalId++, name, text, mine)).takeLast(MAX_CHAT_LINES) }
        if (!mine && !chatOpen) {
            _state.update { it.copy(unreadChat = it.unreadChat + 1) }
            _notices.tryEmit(UiText.Res(Res.string.watchparty_chat_notice, name, text))
        }
    }

    private fun memberName(clientId: String?, fallback: String?): String =
        fallback?.takeIf { it.isNotBlank() } ?: _state.value.members.firstOrNull { it.clientId == clientId }?.name ?: "?"

    private fun onChat(message: RoomMessage.Chat) {
        val text = message.text.trim().take(RoomProtocol.MAX_CHAT_LENGTH)
        if (text.isNotEmpty()) addChat(memberName(message.from, message.name), text, mine = false)
    }

    private fun onReaction(message: RoomMessage.Reaction) {
        if (message.emoji !in RoomProtocol.REACTIONS) return
        _reactions.tryEmit(RoomReaction(nextLocalId++, message.emoji, memberName(message.from, message.name), mine = false))
    }

    private fun closedByHost() {
        val current = _state.value
        val watchingRoom = current.loadingEpisode || (localItemKey() != null && localItemKey() == roomItemKey())
        leaveRoom()
        _notices.tryEmit(UiText.Res(Res.string.watchparty_closed))
        if (watchingRoom) stopPlaybackChannel.trySend(Unit)
    }

    fun clearError() {
        _state.update { it.copy(error = null) }
    }

    fun setGuestsCanControl(enabled: Boolean) {
        if (!_state.value.isHost) return
        _state.update { it.copy(guestsCanControl = enabled) }
        sendState()
    }

    fun watchWithRoom() {
        val load = roomLoad ?: return
        if (_state.value.isHost) return
        startGuestLoad(load, force = true)
    }

    fun setCustomServer(url: String) {
        if (_state.value.inRoom) return
        val normalized = if (url.isBlank()) "" else WatchPartyConfig.normalizeServerUrl(url) ?: return
        scope.launch { preferences.setCustomServerUrl(normalized) }
    }

    suspend fun checkServer(url: String): Boolean {
        val normalized = WatchPartyConfig.normalizeServerUrl(url) ?: return false
        return runCatching {
            val response = withTimeoutOrNull(10_000) { client.get("$normalized/health") }
            response?.status?.value == 200 && response.bodyAsText().trim() == "ok"
        }.getOrDefault(false)
    }

    private suspend fun currentServer(): String? =
        WatchPartyConfig.normalizeServerUrl(preferences.customServerUrl.first()) ?: config.defaultServerUrl

    private suspend fun enter(code: String, nickname: String) {
        val clientId = preferences.clientId()
        resetRoom()
        this.nickname = nickname
        _chat.value = emptyList()
        _state.value = WatchPartyState(
            status = RoomStatus.CONNECTING,
            code = code,
            clientId = clientId,
            isHost = hostToken != null,
            invite = RoomProtocol.invite(roomServer, code),
        )
        sharedPlayback.setInRoom(true)
        roomJob = scope.launch {
            launch { tickLoop() }
            launch { watchHostEpisode() }
        }
        connection = scope.launch(start = CoroutineStart.LAZY) { connectLoop(code, clientId, nickname) }.also { it.start() }
    }

    private fun resetRoom() {
        roomLoad = null
        hostState = null
        clock = ClockSync()
        detector.reset()
        lastStateSentAt = 0L
        seekCooldownUntil = 0L
        awaitingHostUntil = 0L
        guestReports.clear()
        barrier.cancel()
        startJob?.cancel()
        startJob = null
        scheduledStart = null
        lastStatusSentAt = 0L
        lastStatusKey = null
        releaseSync(resume = false)
        sharedPlayback.setFollowing(false)
        sharedPlayback.setInRoom(false)
    }

    private fun releaseSync(resume: Boolean) {
        corrector.reset()
        val p = player
        if (p.syncRate != 1f) p.syncRate = 1f
        if (holding && resume && hostState?.playing == true) p.play()
        holding = false
        lastDriftMs = null
        guestStartJob?.cancel()
        guestStartJob = null
    }

    private suspend fun connectLoop(code: String, clientId: String, nickname: String) {
        var failures = 0
        var connectedOnce = false
        val self = currentCoroutineContext()[Job]
        while (currentCoroutineIsActive()) {
            val outcome = runCatching {
                client.webSocket(socketUrl(code, clientId, nickname)) {
                    session = this
                    failures = 0
                    connectedOnce = true
                    val pinger = launch {
                        repeat(4) {
                            sendPing()
                            delay(300)
                        }
                        while (isActive) {
                            delay(PING_INTERVAL_MS)
                            sendPing()
                        }
                    }
                    try {
                        for (frame in incoming) {
                            if (connection !== self) break
                            if (frame is Frame.Text) RoomProtocol.decode(frame.readText())?.let(::onMessage)
                        }
                    } finally {
                        pinger.cancel()
                        if (connection === self) session = null
                    }
                }
            }
            if (connection !== self) return
            session = null
            val error = outcome.exceptionOrNull()
            if (error is CancellationException) throw error
            val httpCode = error?.message?.let { Regex("\\b(403|404)\\b").find(it)?.value }
            if (httpCode == "404" && connectedOnce) {
                closedByHost()
                return
            }
            val fatal = when {
                httpCode == "404" -> Res.string.watchparty_error_not_found
                httpCode == "403" -> Res.string.watchparty_error_full
                !connectedOnce && failures >= 2 -> Res.string.watchparty_error_network
                else -> null
            }
            if (fatal != null) {
                resetRoom()
                _state.value = WatchPartyState(error = UiText.Res(fatal))
                roomJob?.cancel()
                connection = null
                return
            }
            failures++
            _state.update { it.copy(status = RoomStatus.RECONNECTING) }
            delay(minOf(MAX_BACKOFF_MS, 1_000L shl minOf(failures, 4)))
        }
    }

    private suspend fun currentCoroutineIsActive(): Boolean = currentCoroutineContext().isActive

    private fun socketUrl(code: String, clientId: String, nickname: String): String {
        val base = roomServer
            .replaceFirst("https://", "wss://")
            .replaceFirst("http://", "ws://")
        val token = hostToken?.let { "&token=${it.encodeURLParameter()}" }.orEmpty()
        return "$base/rooms/$code?clientId=${clientId.encodeURLParameter()}&name=${nickname.encodeURLParameter()}$token"
    }

    private fun send(message: RoomMessage) {
        session?.outgoing?.trySend(Frame.Text(RoomProtocol.encode(message)))
    }

    private fun sendPing() = send(RoomMessage.Ping(now()))

    private fun now(): Long = currentTimeMillis()

    private fun onMessage(message: RoomMessage) {
        when (message) {
            is RoomMessage.Pong -> message.t?.let { clock.onPong(it, now(), message.serverTime) }
            is RoomMessage.Welcome -> onWelcome(message)
            is RoomMessage.Members -> onMembers(message.members)
            RoomMessage.HostLeft -> if (!_state.value.isHost) _notices.tryEmit(UiText.Res(Res.string.watchparty_host_left))
            is RoomMessage.Load -> if (!_state.value.isHost) onLoad(message)
            is RoomMessage.State -> if (!_state.value.isHost) onHostState(message)
            is RoomMessage.Request -> if (_state.value.isHost) onGuestRequest(message)
            is RoomMessage.Status -> if (_state.value.isHost) onGuestStatus(message)
            is RoomMessage.Chat -> onChat(message)
            is RoomMessage.Reaction -> onReaction(message)
            RoomMessage.Close -> if (!_state.value.isHost) closedByHost()
            RoomMessage.HostChanged -> closedByHost()
            is RoomMessage.Ping, is RoomMessage.Error -> Unit
        }
    }

    private fun onWelcome(welcome: RoomMessage.Welcome) {
        if (welcome.serverTime > 0) clock.seed(now(), welcome.serverTime)
        _state.update { it.copy(status = RoomStatus.CONNECTED, isHost = welcome.isHost, members = welcome.members) }
        sharedPlayback.setFollowing(!welcome.isHost)
        detector.reset()
        if (welcome.isHost) {
            sendLoad()
            sendState()
        } else {
            hostToken = null
            welcome.load?.let(::onLoad)
            welcome.state?.let(::onHostState)
        }
    }

    private fun onMembers(members: List<RoomMember>) {
        val current = _state.value
        val before = current.members.associateBy { it.clientId }
        val after = members.associateBy { it.clientId }
        if (current.status == RoomStatus.CONNECTED) {
            members.filter { it.clientId !in before && it.clientId != current.clientId }
                .forEach { _notices.tryEmit(UiText.Res(Res.string.watchparty_member_joined, it.name)) }
            current.members.filter { it.clientId !in after && it.clientId != current.clientId && !it.isHost }
                .forEach { _notices.tryEmit(UiText.Res(Res.string.watchparty_member_left, it.name)) }
        }
        _state.update { it.copy(members = members) }
        if (current.isHost) {
            guestReports.keys.retainAll(after.keys)
            refreshMemberSync()
        }
    }

    private suspend fun watchHostEpisode() {
        playerController.nowPlaying
            .map { it?.let { playing -> itemKey(playing.providerId, playing.itemId) } }
            .distinctUntilChanged()
            .collect { key ->
                if (_state.value.isHost && session != null) {
                    sendLoad()
                    if (key == null) endBarrier() else beginBarrier(RoomReadiness.EPISODE_WAIT_MS)
                    sendState()
                }
            }
    }

    private fun sendLoad() {
        val playing = playerController.nowPlaying.value ?: return
        val item = playing.item ?: return
        _state.update { it.copy(roomTitle = playing.title) }
        send(
            RoomMessage.Load(
                item = item,
                title = playing.title,
                source = playerController.currentSource?.let(SharedSource::from),
            ),
        )
    }

    private fun sendState(playing: Boolean? = null, positionMs: Long? = null) {
        if (!_state.value.isHost) return
        val nowPlaying = playerController.nowPlaying.value
        val p = player
        lastStateSentAt = now()
        val scheduled = scheduledStart
        send(
            RoomMessage.State(
                itemKey = nowPlaying?.let { itemKey(it.providerId, it.itemId) },
                positionMs = scheduled?.first ?: (positionMs ?: p.currentPosition).coerceAtLeast(0L),
                playing = nowPlaying != null && (scheduled != null || (playing ?: p.playWhenReady.value)),
                buffering = scheduled == null && p.status.value == PlaybackStatus.BUFFERING,
                speed = p.speed.value,
                at = scheduled?.second ?: clock.serverNow(lastStateSentAt),
                guestsCanControl = _state.value.guestsCanControl,
                waitingFor = _state.value.waitingFor,
            ),
        )
    }

    private fun onGuestRequest(request: RoomMessage.Request) {
        if (!_state.value.guestsCanControl || playerController.nowPlaying.value == null) return
        when (request.action) {
            RequestAction.PLAY -> {
                player.play()
                sendState(playing = true)
            }
            RequestAction.PAUSE -> {
                player.pause()
                sendState(playing = false)
            }
            RequestAction.SEEK -> request.positionMs?.let {
                player.seekTo(it)
                sendState(positionMs = it)
            }
        }
    }

    private fun onGuestStatus(status: RoomMessage.Status) {
        val from = status.from ?: return
        val name = _state.value.members.firstOrNull { it.clientId == from }?.name ?: return
        guestReports[from] = GuestReport(name, status, now())
        refreshMemberSync()
        if (barrier.isActive) stepBarrier(emptySet())
    }

    private fun freshGuestReports(nowMs: Long): Map<String, GuestReport> {
        val guests = _state.value.members.filterNot { it.isHost }.map { it.clientId }.toSet()
        return guestReports.filter { (id, report) -> id in guests && RoomReadiness.isFresh(report, nowMs) }
    }

    private fun refreshMemberSync() {
        val key = localItemKey()
        val sync = freshGuestReports(now()).mapValues { (_, report) -> RoomReadiness.memberSync(report.status, key) }
        if (sync != _state.value.memberSync) _state.update { it.copy(memberSync = sync) }
    }

    private fun beginBarrier(maxWaitMs: Long) {
        if (freshGuestReports(now()).isEmpty()) return
        startJob?.cancel()
        scheduledStart = null
        barrier.begin(maxWaitMs)
        holdHost()
    }

    private fun endBarrier() {
        barrier.cancel()
        startJob?.cancel()
        scheduledStart = null
        setWaitingFor(emptyList())
    }

    private fun holdHost() {
        val p = player
        if (p.playWhenReady.value) {
            p.pause()
            detector.ignoreUntil(now() + IGNORE_AFTER_APPLY_MS)
        }
    }

    private fun stepBarrier(changes: Set<LocalChange>) {
        if (playerController.nowPlaying.value == null) {
            endBarrier()
            return
        }
        val p = player
        val now = now()
        if (LocalChange.SEEK in changes) barrier.begin(RoomReadiness.SEEK_WAIT_MS)
        val startNow = barrier.isWaitingForGuests && LocalChange.PLAY_PAUSE in changes && p.playWhenReady.value
        if (!startNow) holdHost()
        val step = barrier.update(
            nowMs = now,
            hostReady = p.duration > 0 && p.status.value != PlaybackStatus.BUFFERING,
            hostPositionMs = p.currentPosition,
            roomItemKey = localItemKey(),
            guests = freshGuestReports(now).values,
            startNow = startNow,
        )
        when (step) {
            BarrierStep.Idle -> Unit
            is BarrierStep.Hold -> setWaitingFor(step.waitingFor)
            is BarrierStep.Start -> scheduleStart(step.positionMs)
        }
    }

    private fun scheduleStart(positionMs: Long) {
        val p = player
        if (p.playWhenReady.value) p.pause()
        if (abs(p.currentPosition - positionMs) > SEEK_ALIGN_MS) p.seekTo(positionMs)
        scheduledStart = positionMs to clock.serverNow(now()) + RoomReadiness.START_LEAD_MS
        detector.ignoreUntil(now() + RoomReadiness.START_LEAD_MS + IGNORE_AFTER_APPLY_MS)
        setWaitingFor(emptyList(), announce = false)
        sendState()
        startJob?.cancel()
        startJob = scope.launch {
            delay(RoomReadiness.START_LEAD_MS)
            scheduledStart = null
            player.play()
            detector.ignoreUntil(now() + IGNORE_AFTER_APPLY_MS)
            sendState(playing = true)
        }
    }

    private fun setWaitingFor(names: List<String>, announce: Boolean = true) {
        if (names == _state.value.waitingFor) return
        _state.update { it.copy(waitingFor = names) }
        if (announce && _state.value.isHost) sendState()
    }

    private fun onLoad(load: RoomMessage.Load) {
        roomLoad = load
        _state.update { it.copy(roomTitle = load.title) }
        startGuestLoad(load, force = false)
    }

    private fun startGuestLoad(load: RoomMessage.Load, force: Boolean) {
        if (!force && localItemKey() == load.itemKey) {
            updateOutOfSync()
            return
        }
        loadJob?.cancel()
        releaseSync(resume = false)
        loadJob = scope.launch {
            _state.update { it.copy(loadingEpisode = true, outOfSync = false) }
            val links = withContext(Dispatchers.Default) { aggregator.loadLinks(load.item) }
            val local = links.filterIsInstance<PlaybackSource.Media3Playable>().map { it.toStreamSource() }
            val fallback = load.source?.toStreamSource()?.takeIf { shared -> local.none { it.uri == shared.uri } }
            val sources = local + listOfNotNull(fallback)
            if (sources.isEmpty()) {
                val reason = links.filterIsInstance<PlaybackSource.Unplayable>().firstOrNull()?.reason.orEmpty()
                _notices.tryEmit(UiText.Res(Res.string.watchparty_cannot_play, reason))
                _state.update { it.copy(loadingEpisode = false) }
                updateOutOfSync()
                return@launch
            }
            guestPlaybackChannel.send(GuestPlayback(load.item, sources))
            withTimeoutOrNull(LOAD_TIMEOUT_MS) {
                playerController.nowPlaying.first { it != null && itemKey(it.providerId, it.itemId) == load.itemKey }
            }
            _state.update { it.copy(loadingEpisode = false) }
            detector.reset()
            updateOutOfSync()
            hostState?.let(::applyHostState)
        }
    }

    private fun onHostState(state: RoomMessage.State) {
        hostState = state
        awaitingHostUntil = 0L
        _state.update { it.copy(guestsCanControl = state.guestsCanControl, waitingFor = state.waitingFor) }
        updateOutOfSync()
        if (canFollow()) applyHostState(state)
    }

    private fun localItemKey(): String? = playerController.nowPlaying.value?.let { itemKey(it.providerId, it.itemId) }

    private fun roomItemKey(): String? = hostState?.itemKey ?: roomLoad?.itemKey

    private fun updateOutOfSync() {
        val current = _state.value
        val roomKey = roomItemKey()
        val outOfSync = !current.isHost && !current.loadingEpisode && roomKey != null && localItemKey() != roomKey
        if (outOfSync != current.outOfSync) _state.update { it.copy(outOfSync = outOfSync) }
    }

    private fun canFollow(): Boolean {
        val current = _state.value
        return !current.isHost && current.status == RoomStatus.CONNECTED && current.hostOnline &&
            !current.loadingEpisode && !current.outOfSync && hostState != null
    }

    private fun applyHostState(state: RoomMessage.State) {
        if (!canFollow() || state.itemKey == null || localItemKey() != state.itemKey) return
        val p = player
        val now = now()
        var changed = false
        if (state.speed != p.speed.value) {
            p.setSpeed(state.speed)
            changed = true
        }
        val duration = p.duration
        val serverNow = clock.serverNow(now)
        val expected = PlaybackSync.expectedPosition(state, serverNow)
            .let { if (duration > 0) it.coerceIn(0L, duration) else it.coerceAtLeast(0L) }
        val startsIn = if (state.playing) (state.at - serverNow).coerceAtLeast(0L) else 0L
        lastDriftMs = p.currentPosition - expected
        val decision = corrector.update(
            SyncInput(
                nowMs = now,
                expectedMs = expected,
                hostPlaying = state.playing,
                hostBuffering = state.buffering,
                localPositionMs = p.currentPosition,
                localBuffering = p.status.value == PlaybackStatus.BUFFERING,
                durationMs = duration,
                hostStartsInMs = startsIn,
            ),
        )
        if (startsIn > 0) {
            guestStartJob?.cancel()
            guestStartJob = scope.launch {
                delay(startsIn)
                hostState?.let(::applyHostState)
            }
        }
        decision.seekTo?.let {
            p.seekTo(it)
            changed = true
        }
        p.syncRate = decision.rate
        holding = decision.hold
        val shouldPlay = state.playing && !decision.hold
        if (shouldPlay != p.playWhenReady.value) {
            if (shouldPlay) p.play() else p.pause()
            changed = true
        }
        if (changed) detector.ignoreUntil(now + IGNORE_AFTER_APPLY_MS)
    }

    private fun onGuestLocalChanges(changes: Set<LocalChange>, sample: PlayerSample) {
        val userChanges = changes - LocalChange.BUFFERING
        if (userChanges.isEmpty()) return
        if (_state.value.guestsCanControl) {
            if (LocalChange.PLAY_PAUSE in userChanges) {
                send(RoomMessage.Request(if (sample.playing) RequestAction.PLAY else RequestAction.PAUSE))
            }
            if (LocalChange.SEEK in userChanges) send(RoomMessage.Request(RequestAction.SEEK, sample.positionMs))
            awaitingHostUntil = sample.atMs + AWAIT_HOST_MS
        } else if (sample.atMs - lastHostOnlyNotice > HOST_ONLY_NOTICE_MS) {
            lastHostOnlyNotice = sample.atMs
            _notices.tryEmit(UiText.Res(Res.string.watchparty_host_only))
        }
    }

    private fun sendStatus(sample: PlayerSample) {
        val current = _state.value
        if (!current.hostOnline) return
        val key = localItemKey()
        val roomKey = roomItemKey()
        val ready = key != null && key == roomKey && player.duration > 0 && !sample.buffering && !current.loadingEpisode
        val changeKey = listOf(key, sample.playing, sample.buffering, ready, current.loadingEpisode)
        val due = changeKey != lastStatusKey || current.waitingFor.isNotEmpty() ||
            sample.atMs - lastStatusSentAt >= STATUS_INTERVAL_MS
        if (!due) return
        lastStatusKey = changeKey
        lastStatusSentAt = sample.atMs
        send(
            RoomMessage.Status(
                itemKey = key,
                positionMs = sample.positionMs,
                playing = sample.playing,
                buffering = sample.buffering,
                ready = ready,
                loading = current.loadingEpisode,
                driftMs = if (canFollow()) lastDriftMs else null,
            ),
        )
    }

    private suspend fun tickLoop() {
        while (currentCoroutineIsActive()) {
            delay(TICK_MS)
            val p = player
            val sample = PlayerSample(
                atMs = now(),
                positionMs = p.currentPosition,
                playing = p.playWhenReady.value,
                advancing = p.isPlaying.value,
                buffering = p.status.value == PlaybackStatus.BUFFERING,
                speed = p.speed.value,
            )
            val current = _state.value
            val syncBusy = !current.isHost && (corrector.isSeeking || holding)
            val changes = if (syncBusy) {
                detector.reset()
                emptySet()
            } else {
                detector.sample(sample)
            }
            if (current.status != RoomStatus.CONNECTED) continue
            if (current.isHost) {
                if (barrier.isActive) {
                    stepBarrier(changes)
                } else if (LocalChange.SEEK in changes && p.playWhenReady.value && scheduledStart == null) {
                    beginBarrier(RoomReadiness.SEEK_WAIT_MS)
                }
                refreshMemberSync()
                if (changes.isNotEmpty() || sample.atMs - lastStateSentAt >= HEARTBEAT_MS) sendState()
                continue
            }
            updateOutOfSync()
            sendStatus(sample)
            if (!canFollow()) {
                if (holding || p.syncRate != 1f) releaseSync(resume = true)
                continue
            }
            onGuestLocalChanges(changes, sample)
            if (sample.atMs >= awaitingHostUntil) hostState?.let(::applyHostState)
        }
    }
}
