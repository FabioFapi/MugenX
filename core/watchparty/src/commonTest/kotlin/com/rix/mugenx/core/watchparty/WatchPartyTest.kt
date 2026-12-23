package com.rix.mugenx.core.watchparty

import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.model.MediaType
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RoomProtocolTest {

    private val item = MediaItem(
        id = "ep-1",
        sourceProviderId = "demo",
        type = MediaType.EPISODE,
        title = "Episode 1",
        posterUrl = null,
        backdropUrl = null,
        year = 2024,
    )

    @Test
    fun encodesTheTypeField() {
        val text = RoomProtocol.encode(RoomMessage.Ping(42))
        assertTrue("\"type\":\"ping\"" in text, text)
    }

    @Test
    fun loadSurvivesARoundTrip() {
        val load = RoomMessage.Load(item, "Episode 1", SharedSource("https://x/video.m3u8", "application/x-mpegURL", mapOf("Referer" to "https://x")))
        assertEquals(load, RoomProtocol.decode(RoomProtocol.encode(load)))
        assertEquals("demo/ep-1", load.itemKey)
    }

    @Test
    fun decodesTheWorkerWelcomeWithStoredMessages() {
        val stateJson = """{"type":"state","itemKey":"demo/ep-1","positionMs":12000,"playing":true,"speed":1,"at":1000,"from":"host-1","serverTime":1001}"""
        val loadJson = RoomProtocol.encode(RoomMessage.Load(item, "Episode 1")).dropLast(1) + ""","from":"host-1","serverTime":999}"""
        val text = """{"type":"welcome","clientId":"guest-1","isHost":false,"members":[{"clientId":"host-1","name":"Host","isHost":true}],"load":$loadJson,"state":$stateJson,"serverTime":2000}"""
        val welcome = assertIs<RoomMessage.Welcome>(RoomProtocol.decode(text))
        assertEquals("demo/ep-1", welcome.load?.itemKey)
        assertEquals(12_000, welcome.state?.positionMs)
        assertTrue(welcome.members.single().isHost)
    }

    @Test
    fun decodesRelayedRequestWithSender() {
        val request = assertIs<RoomMessage.Request>(RoomProtocol.decode("""{"type":"request","action":"seek","positionMs":5000,"from":"g","serverTime":1}"""))
        assertEquals(RequestAction.SEEK, request.action)
        assertEquals("g", request.from)
    }

    @Test
    fun ignoresUnknownMessages() {
        assertNull(RoomProtocol.decode("""{"type":"poll","question":"?"}"""))
        assertNull(RoomProtocol.decode("not json"))
        assertIs<RoomMessage.HostLeft>(RoomProtocol.decode("""{"type":"hostLeft","serverTime":5}"""))
    }

    @Test
    fun decodesChatReactionsAndClosing() {
        val chat = assertIs<RoomMessage.Chat>(RoomProtocol.decode("""{"type":"chat","text":"ciao","name":"Ana","from":"g1","serverTime":5}"""))
        assertEquals("ciao", chat.text)
        assertEquals("g1", chat.from)
        val reaction = assertIs<RoomMessage.Reaction>(RoomProtocol.decode("""{"type":"reaction","emoji":"🔥","from":"g1","serverTime":5}"""))
        assertTrue(reaction.emoji in RoomProtocol.REACTIONS)
        assertEquals(RoomMessage.Close, RoomProtocol.decode("""{"type":"close","serverTime":5}"""))
        assertEquals("""{"type":"close"}""", RoomProtocol.encode(RoomMessage.Close))
        assertEquals(RoomMessage.HostChanged, RoomProtocol.decode("""{"type":"hostChanged","clientId":"g1","name":"Ana","serverTime":5}"""))
    }

    @Test
    fun normalizesRoomCodes() {
        assertEquals("K7P2QX", RoomProtocol.normalizeCode(" k7p-2qx "))
        assertNull(RoomProtocol.normalizeCode("K7P2Q0"))
        assertNull(RoomProtocol.normalizeCode("ABC"))
    }
}

class WatchPartyConfigTest {

    @Test
    fun normalizesServerAddresses() {
        assertEquals("https://rooms.example.workers.dev", WatchPartyConfig.normalizeServerUrl(" https://rooms.example.workers.dev/ "))
        assertEquals("https://x.dev/secret", WatchPartyConfig.normalizeServerUrl("https://x.dev/secret"))
        assertNull(WatchPartyConfig.normalizeServerUrl("rooms.example.dev"))
        assertNull(WatchPartyConfig.normalizeServerUrl("https://"))
        assertNull(WatchPartyConfig.normalizeServerUrl("https://a b.dev"))
    }

    @Test
    fun noServerUnlessTheBuildHasOne() {
        assertNull(WatchPartyConfig().defaultServerUrl)
        assertEquals("https://mine.dev", WatchPartyConfig("https://mine.dev/").defaultServerUrl)
    }

    @Test
    fun invitesCarryServerAndCode() {
        val invite = RoomProtocol.invite("https://rooms.me.workers.dev/key123", "K7P2QX")
        assertEquals("https://rooms.me.workers.dev/key123/rooms/K7P2QX", invite)
        val message = "Join my room on MugenX: open Settings and paste this invite\n$invite"
        assertEquals(RoomProtocol.Invite("https://rooms.me.workers.dev/key123", "K7P2QX"), RoomProtocol.parseInvite(message))
        assertEquals(RoomProtocol.Invite(null, "K7P2QX"), RoomProtocol.parseInvite(" k7p2qx "))
        assertNull(RoomProtocol.parseInvite("https://rooms.me.workers.dev/rooms/K7P2Q0"))
        assertNull(RoomProtocol.parseInvite("hello"))
    }
}

class PlaybackSyncTest {

    private fun state(positionMs: Long, playing: Boolean, at: Long, speed: Float = 1f, buffering: Boolean = false) =
        RoomMessage.State(itemKey = "p/i", positionMs = positionMs, playing = playing, buffering = buffering, speed = speed, at = at)

    @Test
    fun extrapolatesOnlyWhilePlaying() {
        assertEquals(15_000, PlaybackSync.expectedPosition(state(10_000, playing = true, at = 1_000), serverNow = 6_000))
        assertEquals(20_000, PlaybackSync.expectedPosition(state(10_000, playing = true, at = 1_000, speed = 2f), serverNow = 6_000))
        assertEquals(10_000, PlaybackSync.expectedPosition(state(10_000, playing = false, at = 1_000), serverNow = 6_000))
        assertEquals(10_000, PlaybackSync.expectedPosition(state(10_000, playing = true, at = 1_000, buffering = true), serverNow = 6_000))
    }

    @Test
    fun clockKeepsTheFastestRoundTrip() {
        val clock = ClockSync()
        clock.onPong(sentAtLocal = 0, receivedAtLocal = 400, serverTime = 10_300)
        clock.onPong(sentAtLocal = 1_000, receivedAtLocal = 1_020, serverTime = 11_060)
        assertEquals(10_050, clock.offsetMs)
        assertEquals(15_050, clock.serverNow(5_000))
    }

    @Test
    fun welcomeSeedGivesWayToMeasuredRoundTrips() {
        val clock = ClockSync()
        clock.seed(localNow = 0, serverTime = 10_200)
        assertEquals(10_200, clock.offsetMs)
        assertFalse(clock.hasSample)
        clock.onPong(sentAtLocal = 1_000, receivedAtLocal = 1_400, serverTime = 11_250)
        assertEquals(10_050, clock.offsetMs)
        clock.seed(localNow = 0, serverTime = 99_999)
        assertEquals(10_050, clock.offsetMs)
    }
}

/**
 * The guest's sync against a simulated player whose seeks stall it for [seekLatencyMs] (an HLS
 * stream fetching the segment it seeks to), checked every 500 ms like WatchPartyController.
 */
class DriftCorrectorTest {

    private class Host(var positionMs: Long, var playing: Boolean = true, var buffering: Boolean = false)

    private class Guest(var positionMs: Long, private val seekLatencyMs: Long) {
        var playing = true
        var rate = 1f
        var seeks = 0
        var stalledMs = 0L
        private var bufferingUntil = Long.MIN_VALUE

        fun buffering(now: Long) = now < bufferingUntil

        fun advance(now: Long, dt: Long) {
            if (buffering(now)) stalledMs += dt else if (playing) positionMs += (dt * rate).toLong()
        }

        fun apply(decision: SyncDecision, host: Host, now: Long) {
            decision.seekTo?.let {
                positionMs = it
                bufferingUntil = now + seekLatencyMs
                seeks++
            }
            rate = decision.rate
            playing = host.playing && !decision.hold
        }
    }

    private val duration = 24 * 60_000L

    private fun run(host: Host, guest: Guest, seconds: Int, script: (Long, Host) -> Unit = { _, _ -> }): DriftCorrector {
        val corrector = DriftCorrector()
        var t = 0L
        while (t < seconds * 1_000L) {
            t += TICK
            script(t, host)
            if (host.playing && !host.buffering) host.positionMs += TICK
            guest.advance(t, TICK)
            val decision = corrector.update(
                SyncInput(
                    nowMs = t,
                    expectedMs = host.positionMs,
                    hostPlaying = host.playing,
                    hostBuffering = host.buffering,
                    localPositionMs = guest.positionMs,
                    localBuffering = guest.buffering(t),
                    durationMs = duration,
                ),
            )
            guest.apply(decision, host, t)
        }
        return corrector
    }

    @Test
    fun smallDriftIsRecoveredByRateWithoutAnyStall() {
        val host = Host(60_000)
        val guest = Guest(58_400, seekLatencyMs = 3_000)
        run(host, guest, seconds = 60)
        assertEquals(0, guest.seeks)
        assertEquals(0, guest.stalledMs)
        assertTrue(abs(guest.positionMs - host.positionMs) <= PlaybackSync.RATE_START_MS, "drift ${guest.positionMs - host.positionMs}")
    }

    @Test
    fun largeDriftTakesOneSeekThenPlaysInStep() {
        val host = Host(600_000)
        val guest = Guest(0, seekLatencyMs = 2_000)
        run(host, guest, seconds = 30)
        assertEquals(1, guest.seeks)
        assertTrue(abs(guest.positionMs - host.positionMs) <= 100, "drift ${guest.positionMs - host.positionMs}")
    }

    @Test
    fun hostSeekIsFollowedWithASingleSeek() {
        val host = Host(60_000)
        val guest = Guest(60_000, seekLatencyMs = 1_000)
        run(host, guest, seconds = 30) { t, h -> if (t == 10_000L) h.positionMs = 300_000 }
        assertEquals(1, guest.seeks)
        assertTrue(abs(guest.positionMs - host.positionMs) <= 100, "drift ${guest.positionMs - host.positionMs}")
    }

    @Test
    fun slowSeeksBackOffInsteadOfLooping() {
        val host = Host(600_000)
        val guest = Guest(580_000, seekLatencyMs = 7_000)
        val corrector = run(host, guest, seconds = 90)
        assertTrue(guest.seeks <= 3, "seeks ${guest.seeks}")
        assertTrue(corrector.seekLatencyMs > PlaybackSync.DEFAULT_SEEK_LATENCY_MS)
        assertTrue(abs(guest.positionMs - host.positionMs) <= PlaybackSync.RATE_START_MS, "drift ${guest.positionMs - host.positionMs}")
    }

    @Test
    fun guestWaitsWhileTheHostBuffers() {
        val host = Host(60_000)
        val guest = Guest(60_000, seekLatencyMs = 2_000)
        run(host, guest, seconds = 30) { t, h -> h.buffering = t in 10_000L..13_000L }
        assertEquals(0, guest.seeks)
        assertTrue(abs(guest.positionMs - host.positionMs) <= PlaybackSync.RATE_START_MS, "drift ${guest.positionMs - host.positionMs}")
    }

    @Test
    fun pausedHostIsMatchedExactly() {
        val host = Host(30_000, playing = false)
        val guest = Guest(33_000, seekLatencyMs = 2_000)
        run(host, guest, seconds = 10)
        assertEquals(1, guest.seeks)
        assertEquals(30_000, guest.positionMs)
        assertFalse(guest.playing)
    }

    private companion object {
        const val TICK = 500L
    }
}

class LocalChangeDetectorTest {

    private fun sample(at: Long, pos: Long, playing: Boolean = true, speed: Float = 1f) =
        PlayerSample(atMs = at, positionMs = pos, playing = playing, advancing = playing, buffering = false, speed = speed)

    @Test
    fun normalPlaybackIsNoChange() {
        val detector = LocalChangeDetector()
        detector.sample(sample(0, 10_000))
        assertTrue(detector.sample(sample(500, 10_500)).isEmpty())
    }

    @Test
    fun detectsPauseSeekAndSpeed() {
        val detector = LocalChangeDetector()
        detector.sample(sample(0, 10_000))
        assertEquals(setOf(LocalChange.PLAY_PAUSE), detector.sample(sample(500, 10_500, playing = false)))
        assertEquals(setOf(LocalChange.SEEK), detector.sample(sample(1_000, 60_000, playing = false)))
        assertEquals(setOf(LocalChange.SPEED), detector.sample(sample(1_500, 60_000, playing = false, speed = 1.5f)))
    }

    @Test
    fun changesMadeByTheSyncAreIgnored() {
        val detector = LocalChangeDetector()
        detector.sample(sample(0, 10_000))
        detector.ignoreUntil(1_000)
        assertTrue(detector.sample(sample(500, 90_000, playing = false)).isEmpty())
        assertTrue(detector.sample(sample(1_000, 90_000, playing = false)).isEmpty())
    }
}

class RoomReadinessTest {

    private fun status(
        itemKey: String? = "p/ep2",
        positionMs: Long = 60_000,
        ready: Boolean = true,
        buffering: Boolean = false,
        loading: Boolean = false,
        driftMs: Long? = 0,
        from: String = "g1",
    ) = RoomMessage.Status(itemKey, positionMs, playing = false, buffering = buffering, ready = ready, loading = loading, driftMs = driftMs, from = from)

    private fun report(name: String, status: RoomMessage.Status, at: Long = 0) = GuestReport(name, status, at)

    @Test
    fun statusSurvivesARoundTripAndOldHostsSkipNothingElse() {
        val text = """{"type":"status","itemKey":"p/ep2","positionMs":5000,"playing":true,"buffering":false,"ready":true,"from":"g1","serverTime":3}"""
        val decoded = assertIs<RoomMessage.Status>(RoomProtocol.decode(text))
        assertEquals("g1", decoded.from)
        assertEquals(decoded, RoomProtocol.decode(RoomProtocol.encode(decoded)))
        val state = assertIs<RoomMessage.State>(RoomProtocol.decode("""{"type":"state","itemKey":"p/ep2","positionMs":1,"playing":true,"at":2}"""))
        assertTrue(state.waitingFor.isEmpty())
    }

    @Test
    fun mapsReportsToMemberStatus() {
        assertEquals(MemberSyncStatus.IN_SYNC, RoomReadiness.memberSync(status(driftMs = 400), "p/ep2").status)
        assertEquals(MemberSync(MemberSyncStatus.BEHIND, 3_000), RoomReadiness.memberSync(status(driftMs = -3_000), "p/ep2"))
        assertEquals(MemberSync(MemberSyncStatus.AHEAD, 2_000), RoomReadiness.memberSync(status(driftMs = 2_000), "p/ep2"))
        assertEquals(MemberSyncStatus.BUFFERING, RoomReadiness.memberSync(status(buffering = true), "p/ep2").status)
        assertEquals(MemberSyncStatus.LOADING, RoomReadiness.memberSync(status(loading = true, itemKey = "p/ep1"), "p/ep2").status)
        assertEquals(MemberSyncStatus.ELSEWHERE, RoomReadiness.memberSync(status(itemKey = "p/other"), "p/ep2").status)
    }

    @Test
    fun barrierWaitsForTheHostThenForEveryGuest() {
        val barrier = StartBarrier()
        barrier.begin(RoomReadiness.EPISODE_WAIT_MS)
        val loading = listOf(report("Ana", status(itemKey = "p/ep1", ready = false, loading = true)), report("Bo", status()))
        assertEquals(BarrierStep.Hold(emptyList()), barrier.update(0, hostReady = false, hostPositionMs = 0, roomItemKey = "p/ep2", guests = loading))
        assertEquals(BarrierStep.Hold(listOf("Ana")), barrier.update(1_000, hostReady = true, hostPositionMs = 60_000, roomItemKey = "p/ep2", guests = loading))
        val ready = listOf(report("Ana", status(positionMs = 60_200)), report("Bo", status()))
        assertEquals(BarrierStep.Start(60_000), barrier.update(4_000, hostReady = true, hostPositionMs = 60_000, roomItemKey = "p/ep2", guests = ready))
        assertFalse(barrier.isActive)
    }

    @Test
    fun barrierGivesUpAfterTheMaximumWaitOrWhenTheHostPlays() {
        val stuck = listOf(report("Ana", status(buffering = true)))
        val timeout = StartBarrier().apply { begin(RoomReadiness.SEEK_WAIT_MS) }
        timeout.update(0, hostReady = true, hostPositionMs = 10_000, roomItemKey = "p/ep2", guests = stuck)
        assertIs<BarrierStep.Hold>(timeout.update(7_000, hostReady = true, hostPositionMs = 10_000, roomItemKey = "p/ep2", guests = stuck))
        assertEquals(BarrierStep.Start(10_000), timeout.update(8_000, hostReady = true, hostPositionMs = 10_000, roomItemKey = "p/ep2", guests = stuck))

        val manual = StartBarrier().apply { begin(RoomReadiness.SEEK_WAIT_MS) }
        manual.update(0, hostReady = true, hostPositionMs = 10_000, roomItemKey = "p/ep2", guests = stuck)
        assertEquals(BarrierStep.Start(10_000), manual.update(500, hostReady = true, hostPositionMs = 10_000, roomItemKey = "p/ep2", guests = stuck, startNow = true))
    }

    @Test
    fun guestAtTheWrongPositionIsNotReady() {
        val barrier = StartBarrier().apply { begin(RoomReadiness.SEEK_WAIT_MS) }
        val far = listOf(report("Ana", status(positionMs = 30_000)))
        assertEquals(BarrierStep.Hold(listOf("Ana")), barrier.update(0, hostReady = true, hostPositionMs = 60_000, roomItemKey = "p/ep2", guests = far))
    }

    @Test
    fun guestWaitsForAScheduledStartAtTheStartPosition() {
        val corrector = DriftCorrector()
        fun input(local: Long, startsIn: Long) = SyncInput(
            nowMs = 0, expectedMs = 60_000, hostPlaying = true, hostBuffering = false,
            localPositionMs = local, localBuffering = false, durationMs = 1_440_000, hostStartsInMs = startsIn,
        )
        assertEquals(SyncDecision(seekTo = 60_000, hold = true), corrector.update(input(local = 58_000, startsIn = 800)))
        assertEquals(SyncDecision(hold = true), corrector.update(input(local = 60_100, startsIn = 400)))
        assertEquals(SyncDecision(), corrector.update(input(local = 60_100, startsIn = 0)))
    }
}
