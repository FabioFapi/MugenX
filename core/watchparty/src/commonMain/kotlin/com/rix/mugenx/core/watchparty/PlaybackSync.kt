package com.rix.mugenx.core.watchparty

import com.rix.mugenx.core.watchparty.RoomMessage.State
import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * Pure synchronization logic, kept apart from the network and the player so it can be tested:
 * the clock offset to the server, where the host's playback is now, and the detection of changes
 * made on this device (play/pause, seek, speed).
 */

class ClockSync(private val window: Int = 8) {
    private val samples = ArrayDeque<Pair<Long, Long>>()

    var offsetMs: Long = 0L
        private set

    val hasSample: Boolean get() = samples.isNotEmpty()

    fun onPong(sentAtLocal: Long, receivedAtLocal: Long, serverTime: Long) {
        val roundTrip = (receivedAtLocal - sentAtLocal).coerceAtLeast(0L)
        val offset = serverTime - (sentAtLocal + roundTrip / 2)
        samples.addLast(roundTrip to offset)
        while (samples.size > window) samples.removeFirst()
        offsetMs = samples.minBy { it.first }.second
    }

    fun seed(localNow: Long, serverTime: Long) {
        if (samples.isEmpty()) offsetMs = serverTime - localNow
    }

    fun serverNow(localNow: Long): Long = localNow + offsetMs
}

object PlaybackSync {
    const val HARD_SEEK_THRESHOLD_MS = 5_000L

    const val RATE_START_MS = 250L
    const val RATE_STOP_MS = 60L

    const val SMALL_RATE = 0.05f
    const val LARGE_RATE = 0.10f
    const val LARGE_DRIFT_MS = 2_000L

    const val START_TOLERANCE_MS = 300L

    const val PAUSED_SEEK_THRESHOLD_MS = 1_000L

    const val DEFAULT_SEEK_LATENCY_MS = 1_500L
    const val MIN_SEEK_LATENCY_MS = 300L
    const val MAX_SEEK_LATENCY_MS = 8_000L

    const val SEEK_MARGIN_MS = 300L

    const val SEEK_SETTLE_MS = 300L

    const val MAX_HOLD_MS = 10_000L

    const val SEEK_COOLDOWN_MS = 4_000L
    const val MAX_SEEK_COOLDOWN_MS = 32_000L
    const val SEEK_BACKOFF_WINDOW_MS = 20_000L

    const val JUMP_THRESHOLD_MS = 2_000L

    fun expectedPosition(state: State, serverNow: Long): Long {
        if (!state.playing || state.buffering) return state.positionMs
        val elapsed = (serverNow - state.at).coerceAtLeast(0L)
        return state.positionMs + (elapsed * state.speed).roundToLong()
    }
}

data class SyncInput(
    val nowMs: Long,
    val expectedMs: Long,
    val hostPlaying: Boolean,
    val hostBuffering: Boolean,
    val localPositionMs: Long,
    val localBuffering: Boolean,
    val durationMs: Long,
    val hostStartsInMs: Long = 0L,
)

data class SyncDecision(val rate: Float = 1f, val seekTo: Long? = null, val hold: Boolean = false)

class DriftCorrector {
    private var pendingTarget: Long? = null
    private var seekStartedAt = 0L
    private var holdStartedAt = 0L
    private var latencyMeasured = true
    private var rateActive = false
    private var cooldownMs = PlaybackSync.SEEK_COOLDOWN_MS
    private var cooldownUntil = 0L
    private var lastHardSeekAt = Long.MIN_VALUE / 2

    var seekLatencyMs: Long = PlaybackSync.DEFAULT_SEEK_LATENCY_MS
        private set

    val isSeeking: Boolean get() = pendingTarget != null

    fun reset() {
        pendingTarget = null
        rateActive = false
        latencyMeasured = true
        cooldownMs = PlaybackSync.SEEK_COOLDOWN_MS
        cooldownUntil = 0L
        lastHardSeekAt = Long.MIN_VALUE / 2
    }

    fun update(input: SyncInput): SyncDecision {
        val now = input.nowMs
        val pending = pendingTarget
        if (pending != null) {
            val settled = !input.localBuffering && now - seekStartedAt >= PlaybackSync.SEEK_SETTLE_MS
            if (!settled) return SyncDecision(hold = true)
            if (!latencyMeasured) {
                latencyMeasured = true
                val measured = (now - seekStartedAt).coerceIn(PlaybackSync.MIN_SEEK_LATENCY_MS, PlaybackSync.MAX_SEEK_LATENCY_MS)
                seekLatencyMs = (seekLatencyMs + measured) / 2
                holdStartedAt = now
            }
            val waitedTooLong = now - holdStartedAt > PlaybackSync.MAX_HOLD_MS
            if (!input.hostPlaying || input.expectedMs >= pending || waitedTooLong) {
                pendingTarget = null
                rateActive = input.hostPlaying
            } else {
                return SyncDecision(hold = true)
            }
        }

        if (input.hostPlaying && input.hostStartsInMs > 0) {
            rateActive = false
            val drift = abs(input.localPositionMs - input.expectedMs)
            val ready = !input.localBuffering && input.durationMs > 0
            if (drift > PlaybackSync.START_TOLERANCE_MS && ready) {
                return SyncDecision(seekTo = clampTarget(input.expectedMs, input.durationMs), hold = true)
            }
            return SyncDecision(hold = true)
        }

        if (!input.hostPlaying) {
            rateActive = false
            val drift = abs(input.localPositionMs - input.expectedMs)
            val ready = !input.localBuffering && input.durationMs > 0
            if (drift > PlaybackSync.PAUSED_SEEK_THRESHOLD_MS && now >= cooldownUntil && ready) {
                cooldownUntil = now + PlaybackSync.SEEK_COOLDOWN_MS
                return SyncDecision(seekTo = clampTarget(input.expectedMs, input.durationMs))
            }
            return SyncDecision()
        }

        if (input.hostBuffering) {
            rateActive = false
            return SyncDecision(hold = true)
        }

        if (input.localBuffering || input.durationMs <= 0) return SyncDecision()

        val drift = input.localPositionMs - input.expectedMs
        val distance = abs(drift)
        if (distance > PlaybackSync.HARD_SEEK_THRESHOLD_MS && now >= cooldownUntil && input.durationMs > 0) {
            cooldownMs = if (now - lastHardSeekAt < PlaybackSync.SEEK_BACKOFF_WINDOW_MS) {
                (cooldownMs * 2).coerceAtMost(PlaybackSync.MAX_SEEK_COOLDOWN_MS)
            } else {
                PlaybackSync.SEEK_COOLDOWN_MS
            }
            lastHardSeekAt = now
            cooldownUntil = now + cooldownMs
            val target = clampTarget(input.expectedMs + seekLatencyMs + PlaybackSync.SEEK_MARGIN_MS, input.durationMs)
            pendingTarget = target
            seekStartedAt = now
            latencyMeasured = false
            rateActive = false
            return SyncDecision(seekTo = target, hold = true)
        }

        rateActive = if (rateActive) distance > PlaybackSync.RATE_STOP_MS else distance > PlaybackSync.RATE_START_MS
        if (!rateActive) return SyncDecision()
        val step = if (distance > PlaybackSync.LARGE_DRIFT_MS) PlaybackSync.LARGE_RATE else PlaybackSync.SMALL_RATE
        return SyncDecision(rate = if (drift > 0) 1f - step else 1f + step)
    }

    private fun clampTarget(targetMs: Long, durationMs: Long): Long =
        if (durationMs > 0) targetMs.coerceIn(0L, (durationMs - 1_000L).coerceAtLeast(0L)) else targetMs.coerceAtLeast(0L)
}

data class PlayerSample(
    val atMs: Long,
    val positionMs: Long,
    val playing: Boolean,
    val advancing: Boolean,
    val buffering: Boolean,
    val speed: Float,
)

enum class LocalChange { PLAY_PAUSE, SEEK, SPEED, BUFFERING }

class LocalChangeDetector {
    private var last: PlayerSample? = null
    private var ignoreUntilMs = 0L

    fun ignoreUntil(timeMs: Long) {
        ignoreUntilMs = maxOf(ignoreUntilMs, timeMs)
    }

    fun reset() {
        last = null
    }

    fun sample(current: PlayerSample): Set<LocalChange> {
        val previous = last
        last = current
        if (previous == null || current.atMs < ignoreUntilMs) return emptySet()
        val changes = mutableSetOf<LocalChange>()
        if (current.playing != previous.playing) changes += LocalChange.PLAY_PAUSE
        if (current.speed != previous.speed) changes += LocalChange.SPEED
        if (current.buffering != previous.buffering) changes += LocalChange.BUFFERING
        val elapsed = (current.atMs - previous.atMs).coerceAtLeast(0L)
        val expected = previous.positionMs + if (previous.advancing) (elapsed * previous.speed).roundToLong() else 0L
        if (abs(current.positionMs - expected) > PlaybackSync.JUMP_THRESHOLD_MS) changes += LocalChange.SEEK
        return changes
    }
}
