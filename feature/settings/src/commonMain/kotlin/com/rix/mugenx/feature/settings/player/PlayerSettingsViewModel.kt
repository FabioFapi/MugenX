package com.rix.mugenx.feature.settings.player

import androidx.lifecycle.ViewModel
import com.rix.mugenx.core.network.AppPreferences
import com.rix.mugenx.core.network.BufferSizeOption
import com.rix.mugenx.core.network.ResizeModeOption
import com.rix.mugenx.core.network.SettingsRepository
import com.rix.mugenx.core.network.SettingsSection
import com.rix.mugenx.core.network.SubtitleStyle
import kotlinx.coroutines.flow.StateFlow

/** Player settings state backed by the SettingsRepository. */
class PlayerSettingsViewModel(
    private val settingsRepository: SettingsRepository,
) : ViewModel() {

    val preferences: StateFlow<AppPreferences> = settingsRepository.preferences

    fun setResizeMode(option: ResizeModeOption) = settingsRepository.setResizeMode(option)
    fun setPlaybackSpeed(speed: Float) = settingsRepository.setPlaybackSpeed(speed)
    fun setUseExternalPlayer(enabled: Boolean) = settingsRepository.setUseExternalPlayer(enabled)
    fun setExternalPlayer(player: String?) = settingsRepository.setExternalPlayer(player)
    fun setSubtitleStyle(style: SubtitleStyle) = settingsRepository.setSubtitleStyle(style)
    fun setPreferredAudioLanguage(code: String?) = settingsRepository.setPreferredAudioLanguage(code)
    fun setPreferredSubtitleLanguage(code: String?) = settingsRepository.setPreferredSubtitleLanguage(code)
    fun setBufferSize(option: BufferSizeOption) = settingsRepository.setBufferSize(option)
    fun setPreferSoftwareDecoding(enabled: Boolean) = settingsRepository.setPreferSoftwareDecoding(enabled)
    fun setAutoplayNext(enabled: Boolean) = settingsRepository.setAutoplayNext(enabled)
    fun setAniSkipAuto(enabled: Boolean) = settingsRepository.setAniSkipAuto(enabled)
    fun setWatchedPercent(percent: Int) = settingsRepository.setWatchedPercent(percent)
    fun setPictureInPicture(enabled: Boolean) = settingsRepository.setPictureInPicture(enabled)
    fun setBackgroundPlayback(enabled: Boolean) = settingsRepository.setBackgroundPlayback(enabled)
    fun setSwipeSeek(enabled: Boolean) = settingsRepository.setSwipeSeek(enabled)
    fun setPlayerGestures(enabled: Boolean) = settingsRepository.setPlayerGestures(enabled)
    fun setLongPressSpeedUp(enabled: Boolean) = settingsRepository.setLongPressSpeedUp(enabled)
    fun setDoubleTapSeek(enabled: Boolean) = settingsRepository.setDoubleTapSeek(enabled)
    fun setSeekSeconds(seconds: Int) = settingsRepository.setSeekSeconds(seconds)

    fun resetToDefaults() = settingsRepository.resetSection(SettingsSection.PLAYER)
    fun resetSubtitleStyle() = settingsRepository.resetSection(SettingsSection.SUBTITLES)
}
