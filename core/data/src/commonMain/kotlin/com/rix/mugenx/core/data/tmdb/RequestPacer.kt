package com.rix.mugenx.core.data.tmdb

import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Duration
import kotlin.time.TimeSource

/**
 * Spaces the requests to one service at least [spacing] apart, whoever makes them, and holds all
 * of them back when the service asks for a break ([pause]).
 */
internal class RequestPacer(private val spacing: Duration) {
    private val mutex = Mutex()
    private var next = TimeSource.Monotonic.markNow()

    suspend fun awaitTurn() {
        val turn = mutex.withLock {
            val now = TimeSource.Monotonic.markNow()
            val at = if (next > now) next else now
            next = at + spacing
            at
        }
        delay(-turn.elapsedNow())
    }

    suspend fun pause(duration: Duration) = mutex.withLock {
        val until = TimeSource.Monotonic.markNow() + duration
        if (until > next) next = until
    }
}
