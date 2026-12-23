package com.rix.mugenx.core.player

import android.content.Context
import android.media.AudioManager
import android.util.Log

/** [SystemStepVolumeOutput] on Android's media volume (STREAM_MUSIC). */
class SystemVolumeOutput(context: Context) : SystemStepVolumeOutput() {
    private val audio = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    override val maxStep: Int get() = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
    override val step: Int get() = audio.getStreamVolume(AudioManager.STREAM_MUSIC)

    override fun setStep(step: Int) {
        runCatching { audio.setStreamVolume(AudioManager.STREAM_MUSIC, step, 0) }
            .onFailure { Log.w("SystemVolumeOutput", "media volume not changed", it) }
    }
}
