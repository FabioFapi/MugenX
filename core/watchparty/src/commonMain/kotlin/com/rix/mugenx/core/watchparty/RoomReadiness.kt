package com.rix.mugenx.core.watchparty

import kotlin.math.abs

/**
 * Host side of the guests' [RoomMessage.Status] reports: how each guest is doing (shown in the
 * room panel) and the "wait for everyone" start ([StartBarrier]). Pure logic, tested apart.
 */

data class GuestReport(val name: String, val status: RoomMessage.Status, val receivedAtMs: Long)

enum class MemberSyncStatus { IN_SYNC, BEHIND, AHEAD, BUFFERING, LOADING, ELSEWHERE }

data class MemberSync(val status: MemberSyncStatus, val driftMs: Long = 0L)

object RoomReadiness {
    const val REPORT_STALE_MS = 8_000L

    const val IN_SYNC_MS = 1_000L

    const val READY_TOLERANCE_MS = 1_500L

    const val EPISODE_WAIT_MS = 20_000L
    const val SEEK_WAIT_MS = 8_000L

    const val START_LEAD_MS = 800L

    fun isFresh(report: GuestReport, nowMs: Long): Boolean = nowMs - report.receivedAtMs <= REPORT_STALE_MS

    fun memberSync(status: RoomMessage.Status, roomItemKey: String?): MemberSync {
        val drift = status.driftMs ?: 0L
        return when {
            status.loading -> MemberSync(MemberSyncStatus.LOADING)
            roomItemKey != null && status.itemKey != roomItemKey -> MemberSync(MemberSyncStatus.ELSEWHERE)
            status.buffering || !status.ready -> MemberSync(MemberSyncStatus.BUFFERING)
            abs(drift) <= IN_SYNC_MS -> MemberSync(MemberSyncStatus.IN_SYNC)
            drift < 0 -> MemberSync(MemberSyncStatus.BEHIND, -drift)
            else -> MemberSync(MemberSyncStatus.AHEAD, drift)
        }
    }

    fun isReadyAt(status: RoomMessage.Status, roomItemKey: String?, targetMs: Long): Boolean =
        status.itemKey == roomItemKey && status.ready && !status.buffering && !status.loading &&
            abs(status.positionMs - targetMs) <= READY_TOLERANCE_MS
}

sealed interface BarrierStep {
    data object Idle : BarrierStep

    data class Hold(val waitingFor: List<String>) : BarrierStep

    data class Start(val positionMs: Long) : BarrierStep
}

class StartBarrier {
    private enum class Phase { IDLE, HOST_LOADING, WAITING }

    private var phase = Phase.IDLE
    private var maxWaitMs = 0L
    private var waitStartedAt = 0L

    var targetMs: Long = 0L
        private set

    val isActive: Boolean get() = phase != Phase.IDLE

    val isWaitingForGuests: Boolean get() = phase == Phase.WAITING

    fun begin(maxWaitMs: Long) {
        phase = Phase.HOST_LOADING
        this.maxWaitMs = maxWaitMs
    }

    fun cancel() {
        phase = Phase.IDLE
    }

    fun update(
        nowMs: Long,
        hostReady: Boolean,
        hostPositionMs: Long,
        roomItemKey: String?,
        guests: Collection<GuestReport>,
        startNow: Boolean = false,
    ): BarrierStep {
        when (phase) {
            Phase.IDLE -> return BarrierStep.Idle
            Phase.HOST_LOADING -> {
                if (!hostReady) return BarrierStep.Hold(emptyList())
                phase = Phase.WAITING
                waitStartedAt = nowMs
                targetMs = hostPositionMs
            }
            Phase.WAITING -> Unit
        }
        val waiting = guests.filterNot { RoomReadiness.isReadyAt(it.status, roomItemKey, targetMs) }.map { it.name }
        if (waiting.isEmpty() || startNow || nowMs - waitStartedAt >= maxWaitMs) {
            phase = Phase.IDLE
            return BarrierStep.Start(targetMs)
        }
        return BarrierStep.Hold(waiting)
    }
}
