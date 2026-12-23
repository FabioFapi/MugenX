package com.rix.mugenx.core.player

import kotlin.math.roundToInt

/**
 * Where the app's volume level (0..[PlayerController.maxVolume], past 1 boosted) ends up on each
 * platform. PlayerController keeps the one level every control shows and changes; this applies it.
 *
 * - Desktop ([AppVolumeOutput]): the app's own volume, saved, never the OS one.
 * - Android (SystemVolumeOutput): the system media volume up to 100% and past
 *   it a boost of the player's own audio; the level follows the system whenever it is read again.
 */
interface VolumeOutput {
    val saved: Boolean

    val boostEndsWithPlayer: Boolean

    fun read(current: Float): Float?

    fun apply(level: Float, engine: PlayerEngine)
}

object AppVolumeOutput : VolumeOutput {
    override val saved = true
    override val boostEndsWithPlayer = false

    override fun read(current: Float): Float? = null

    override fun apply(level: Float, engine: PlayerEngine) {
        engine.volume = level.coerceAtMost(1f)
        engine.volumeBoost = level.coerceAtLeast(1f)
    }
}

abstract class SystemStepVolumeOutput : VolumeOutput {
    final override val saved = false
    final override val boostEndsWithPlayer = true

    protected abstract val maxStep: Int
    protected abstract val step: Int
    protected abstract fun setStep(step: Int)

    final override fun read(current: Float): Float? {
        val max = maxStep.coerceAtLeast(1)
        val now = step
        if (now >= max && current > 1f) return null
        if ((current.coerceIn(0f, 1f) * max).roundToInt() == now && current <= 1f) return null
        return now.toFloat() / max
    }

    final override fun apply(level: Float, engine: PlayerEngine) {
        val max = maxStep.coerceAtLeast(1)
        val wanted = (level.coerceIn(0f, 1f) * max).roundToInt().coerceIn(0, max)
        if (wanted != step) setStep(wanted)
        engine.volume = 1f
        engine.volumeBoost = level.coerceAtLeast(1f)
    }
}
