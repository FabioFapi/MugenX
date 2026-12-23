package com.rix.mugenx.feature.settings.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rix.mugenx.core.common.formatDecimal
import com.rix.mugenx.core.common.languageDisplayName
import com.rix.mugenx.core.network.AppPreferences
import com.rix.mugenx.core.network.BufferSizeOption
import com.rix.mugenx.core.network.MIN_WATCHED_PERCENT
import com.rix.mugenx.core.network.ResizeModeOption
import com.rix.mugenx.core.network.SUBTITLES_OFF
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.ui.component.SettingsChoiceItem
import com.rix.mugenx.core.ui.component.SettingsGroup
import com.rix.mugenx.core.ui.component.SettingsListItem
import com.rix.mugenx.core.ui.component.SettingsSegmentedItem
import com.rix.mugenx.core.ui.component.SettingsSliderItem
import com.rix.mugenx.core.ui.component.SettingsSwitchItem
import com.rix.mugenx.core.ui.device.LocalIsDesktop
import com.rix.mugenx.core.ui.device.LocalIsTv
import com.rix.mugenx.core.ui.platform.PlatformBackHandler
import com.rix.mugenx.feature.settings.SettingsResetAction
import com.rix.mugenx.feature.settings.SettingsSubScreen
import com.rix.mugenx.feature.settings.platform.rememberVideoPlayers
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import kotlin.math.roundToInt

/**
 * Player settings, in groups: playback (default speed, next episode, AniSkip, when an episode
 * counts as watched), preferred audio and subtitle languages, subtitle style (its own page, with a
 * live preview), gestures and controls, video (resize, decoding, picture-in-picture, background,
 * buffer) and the external player with the app to use. The header action puts the page back to its
 * defaults. The streaming cache is in Downloads and storage.
 */

private val SpeedOptions = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)

private val LanguageOptions = listOf("ja", "en", "it", "es", "fr", "de", "pt", "ru", "ar", "ko", "zh", "hi")

@Composable
private fun ResizeModeOption.label(): String = stringResource(
    when (this) {
        ResizeModeOption.FIT -> Res.string.settings_resize_fit
        ResizeModeOption.FILL -> Res.string.settings_resize_fill
        ResizeModeOption.ZOOM -> Res.string.settings_resize_zoom
    },
)

@Composable
private fun BufferSizeOption.label(): String = stringResource(
    when (this) {
        BufferSizeOption.SHORT -> Res.string.settings_buffer_short
        BufferSizeOption.MEDIUM -> Res.string.settings_buffer_medium
        BufferSizeOption.LONG -> Res.string.settings_buffer_long
    },
)

internal fun speedText(speed: Float): String {
    val hundredths = (speed * 100).roundToInt()
    val decimals = when {
        hundredths % 10 != 0 -> 2
        hundredths % 100 != 0 -> 1
        else -> 0
    }
    return formatDecimal(speed.toDouble(), decimals)
}

@Composable
private fun languageLabel(code: String?): String = when (code) {
    null -> stringResource(Res.string.settings_language_auto)
    SUBTITLES_OFF -> stringResource(Res.string.settings_subtitles_off)
    else -> languageDisplayName(code)
}

@Composable
fun PlayerSettingsScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: PlayerSettingsViewModel = koinViewModel(),
) {
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    var editingSubtitles by rememberSaveable { mutableStateOf(false) }
    PlatformBackHandler(enabled = editingSubtitles) { editingSubtitles = false }
    val fade = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()

    AnimatedContent(
        targetState = editingSubtitles,
        transitionSpec = { fadeIn(fade) togetherWith fadeOut(fade) },
        modifier = modifier,
        label = "player-settings-page",
    ) { subtitles ->
        if (subtitles) {
            SubtitleStyleScreen(
                style = preferences.subtitleStyle,
                onStyleChange = viewModel::setSubtitleStyle,
                onReset = viewModel::resetSubtitleStyle,
                onBack = { editingSubtitles = false },
            )
        } else {
            PlayerSettingsContent(
                preferences = preferences,
                viewModel = viewModel,
                onBack = onBack,
                onEditSubtitles = { editingSubtitles = true },
            )
        }
    }
}

@Composable
private fun PlayerSettingsContent(
    preferences: AppPreferences,
    viewModel: PlayerSettingsViewModel,
    onBack: () -> Unit,
    onEditSubtitles: () -> Unit,
) {
    val isTv = LocalIsTv.current
    val isDesktop = LocalIsDesktop.current
    SettingsSubScreen(
        title = stringResource(Res.string.settings_player),
        onBack = onBack,
        actions = { SettingsResetAction(onReset = viewModel::resetToDefaults) },
    ) {
        SettingsGroup(title = stringResource(Res.string.settings_playback)) {
            SettingsChoiceItem(
                title = stringResource(Res.string.settings_default_speed),
                options = SpeedOptions,
                selected = preferences.playbackSpeed,
                optionLabel = { stringResource(Res.string.settings_speed_value, speedText(it)) },
                onSelect = viewModel::setPlaybackSpeed,
            )
            SettingsSwitchItem(
                title = stringResource(Res.string.settings_autoplay_next),
                subtitle = stringResource(Res.string.settings_autoplay_next_summary),
                checked = preferences.autoplayNext,
                onCheckedChange = viewModel::setAutoplayNext,
            )
            SettingsSwitchItem(
                title = stringResource(Res.string.settings_aniskip_auto),
                subtitle = stringResource(Res.string.settings_aniskip_auto_summary),
                checked = preferences.aniSkipAuto,
                onCheckedChange = viewModel::setAniSkipAuto,
            )
            SettingsSliderItem(
                title = stringResource(Res.string.settings_watched_threshold),
                subtitle = stringResource(Res.string.settings_watched_threshold_summary),
                value = preferences.watchedPercent.toFloat(),
                onValueChange = { viewModel.setWatchedPercent(it.roundToInt()) },
                valueRange = MIN_WATCHED_PERCENT.toFloat()..100f,
                steps = (100 - MIN_WATCHED_PERCENT) / 5 - 1,
                valueLabel = { percentText(it.roundToInt()) },
            )
        }

        SettingsGroup(
            title = stringResource(Res.string.settings_languages),
            footer = stringResource(Res.string.settings_languages_footer),
        ) {
            SettingsChoiceItem(
                title = stringResource(Res.string.settings_audio_language),
                options = listOf<String?>(null) + LanguageOptions,
                selected = preferences.preferredAudioLanguage,
                optionLabel = { languageLabel(it) },
                onSelect = viewModel::setPreferredAudioLanguage,
            )
            SettingsChoiceItem(
                title = stringResource(Res.string.settings_subtitle_language),
                options = listOf<String?>(null, SUBTITLES_OFF) + LanguageOptions,
                selected = preferences.preferredSubtitleLanguage,
                optionLabel = { languageLabel(it) },
                onSelect = viewModel::setPreferredSubtitleLanguage,
            )
        }

        SettingsGroup(title = stringResource(Res.string.settings_subtitles)) {
            SettingsListItem(
                title = stringResource(Res.string.settings_subtitle_style),
                subtitle = subtitleStyleSummary(preferences.subtitleStyle),
                onClick = onEditSubtitles,
            )
        }

        SettingsGroup(title = stringResource(Res.string.settings_controls)) {
            if (!isTv) {
                SettingsSwitchItem(
                    title = stringResource(Res.string.settings_swipe_seek),
                    subtitle = stringResource(Res.string.settings_swipe_seek_summary),
                    checked = preferences.swipeSeek,
                    onCheckedChange = viewModel::setSwipeSeek,
                )
                SettingsSwitchItem(
                    title = stringResource(Res.string.settings_gestures),
                    subtitle = stringResource(Res.string.settings_gestures_summary),
                    checked = preferences.playerGestures,
                    onCheckedChange = viewModel::setPlayerGestures,
                )
                SettingsSwitchItem(
                    title = stringResource(Res.string.settings_long_press_speed),
                    subtitle = stringResource(Res.string.settings_long_press_speed_summary),
                    checked = preferences.longPressSpeedUp,
                    onCheckedChange = viewModel::setLongPressSpeedUp,
                )
                SettingsSwitchItem(
                    title = stringResource(Res.string.settings_double_tap_seek),
                    subtitle = stringResource(Res.string.settings_double_tap_seek_summary),
                    checked = preferences.doubleTapSeek,
                    onCheckedChange = viewModel::setDoubleTapSeek,
                )
            }
            SettingsSegmentedItem(
                title = stringResource(Res.string.settings_seek_seconds),
                options = listOf(5, 10, 15, 30),
                selected = preferences.seekSeconds,
                optionLabel = { stringResource(Res.string.settings_seconds_value, it) },
                onSelect = viewModel::setSeekSeconds,
            )
        }

        SettingsGroup(title = stringResource(Res.string.settings_video)) {
            SettingsSegmentedItem(
                title = stringResource(Res.string.settings_resize),
                options = ResizeModeOption.entries,
                selected = preferences.resizeMode,
                optionLabel = { it.label() },
                onSelect = viewModel::setResizeMode,
            )
            SettingsSwitchItem(
                title = stringResource(Res.string.settings_software_decoding),
                subtitle = stringResource(
                    if (isDesktop) Res.string.settings_software_decoding_summary_desktop
                    else Res.string.settings_software_decoding_summary,
                ),
                checked = isDesktop && preferences.preferSoftwareDecoding,
                onCheckedChange = viewModel::setPreferSoftwareDecoding,
                enabled = isDesktop,
            )
            SettingsSwitchItem(
                title = stringResource(Res.string.settings_pip),
                subtitle = stringResource(
                    if (isDesktop) Res.string.settings_pip_summary_desktop else Res.string.settings_pip_summary,
                ),
                checked = preferences.pictureInPicture,
                onCheckedChange = viewModel::setPictureInPicture,
            )
            if (!isDesktop) {
                SettingsSwitchItem(
                    title = stringResource(Res.string.settings_background_playback),
                    subtitle = stringResource(Res.string.settings_background_playback_summary),
                    checked = preferences.backgroundPlayback,
                    onCheckedChange = viewModel::setBackgroundPlayback,
                )
            }
            SettingsSegmentedItem(
                title = stringResource(Res.string.settings_buffer_size),
                options = BufferSizeOption.entries,
                selected = preferences.bufferSize,
                optionLabel = { it.label() },
                onSelect = viewModel::setBufferSize,
            )
        }

        ExternalPlayerGroup(preferences, viewModel)
    }
}

@Composable
private fun ExternalPlayerGroup(preferences: AppPreferences, viewModel: PlayerSettingsViewModel) {
    val players = rememberVideoPlayers()
    val chosen = preferences.externalPlayer
    val options = listOf<String?>(null) + players.map { it.id } + listOfNotNull(chosen?.takeIf { id -> players.none { it.id == id } })
    val systemLabel = stringResource(
        if (LocalIsDesktop.current) Res.string.settings_external_player_default_app else Res.string.settings_external_player_ask,
    )
    SettingsGroup(title = stringResource(Res.string.settings_external_player)) {
        SettingsSwitchItem(
            title = stringResource(Res.string.settings_external_player_use),
            subtitle = stringResource(Res.string.settings_external_player_summary),
            checked = preferences.useExternalPlayer,
            onCheckedChange = viewModel::setUseExternalPlayer,
        )
        SettingsChoiceItem(
            title = stringResource(Res.string.settings_external_player_app),
            options = options,
            selected = chosen,
            optionLabel = { id -> if (id == null) systemLabel else players.firstOrNull { it.id == id }?.label ?: id },
            optionSummary = { id -> players.firstOrNull { it.id == id }?.id?.takeIf { LocalIsDesktop.current } },
            onSelect = viewModel::setExternalPlayer,
            enabled = preferences.useExternalPlayer,
            description = if (players.isEmpty()) stringResource(Res.string.settings_external_player_none_found) else null,
        )
    }
}

@Composable
internal fun percentText(percent: Int): String = stringResource(Res.string.settings_percent_value, percent)
