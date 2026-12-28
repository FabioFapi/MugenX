package com.rix.mugenx.core.ui.shortcut

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.ui.platform.isMacOs
import org.jetbrains.compose.resources.StringResource

data class KeyCombo(
    val key: Key,
    val primary: Boolean = false,
    val control: Boolean = false,
    val shift: Boolean = false,
    val alt: Boolean = false,
    val label: String? = null,
    val listed: Boolean = true,
) {
    fun matches(event: KeyEvent, mac: Boolean = isMacOs): Boolean = event.key == key &&
        event.isCtrlPressed == (control || (primary && !mac)) &&
        event.isMetaPressed == (primary && mac) &&
        event.isShiftPressed == shift &&
        event.isAltPressed == alt
}

enum class ShortcutSection(val titleRes: StringResource) {
    GENERAL(Res.string.shortcut_section_general),
    NAVIGATION(Res.string.shortcut_section_navigation),
    TITLE(Res.string.shortcut_section_title),
    MINI_PLAYER(Res.string.shortcut_section_mini_player),
    PLAYER(Res.string.shortcut_section_player),
}

private fun hidden(keys: List<Key>, shift: Boolean = false) = keys.map { KeyCombo(it, shift = shift, listed = false) }

private val DigitKeys = listOf(Key.Zero, Key.One, Key.Two, Key.Three, Key.Four, Key.Five, Key.Six, Key.Seven, Key.Eight, Key.Nine)
private val NumPadKeys = listOf(
    Key.NumPad0, Key.NumPad1, Key.NumPad2, Key.NumPad3, Key.NumPad4,
    Key.NumPad5, Key.NumPad6, Key.NumPad7, Key.NumPad8, Key.NumPad9,
)

fun digitOf(key: Key): Int? = (DigitKeys.indexOf(key).takeIf { it >= 0 } ?: NumPadKeys.indexOf(key)).takeIf { it >= 0 }

/**
 * Every keyboard shortcut of the desktop app, in one place: the window and the player look their
 * keys up here, and the list shown to the user is made from it.
 *
 * All but the [ShortcutSection.PLAYER] ones work wherever the focus is, also in a text field, so
 * they always have a modifier or a function key. The player's are plain keys, taken by the full
 * player while it is open.
 */
enum class AppShortcut(
    val section: ShortcutSection,
    val labelRes: StringResource,
    private val combos: List<KeyCombo>,
    private val macCombos: List<KeyCombo> = combos,
) {
    HELP(ShortcutSection.GENERAL, Res.string.shortcut_help, listOf(KeyCombo(Key.F1), KeyCombo(Key.Slash, primary = true))),
    SEARCH(ShortcutSection.GENERAL, Res.string.shortcut_search, listOf(KeyCombo(Key.F, primary = true), KeyCombo(Key.K, primary = true))),
    BACK(
        ShortcutSection.GENERAL,
        Res.string.common_back,
        listOf(KeyCombo(Key.Escape), KeyCombo(Key.DirectionLeft, alt = true)),
        listOf(KeyCombo(Key.Escape), KeyCombo(Key.LeftBracket, primary = true)),
    ),
    REFRESH(ShortcutSection.GENERAL, Res.string.shortcut_refresh, listOf(KeyCombo(Key.R, primary = true), KeyCombo(Key.F5))),
    FULLSCREEN(
        ShortcutSection.GENERAL,
        Res.string.player_fullscreen,
        listOf(KeyCombo(Key.F11)),
        listOf(KeyCombo(Key.F, primary = true, control = true), KeyCombo(Key.F11)),
    ),
    MINIMIZE(ShortcutSection.GENERAL, Res.string.shortcut_minimize, emptyList(), listOf(KeyCombo(Key.M, primary = true))),
    CLOSE_WINDOW(ShortcutSection.GENERAL, Res.string.shortcut_close_window, listOf(KeyCombo(Key.W, primary = true))),
    QUIT(ShortcutSection.GENERAL, Res.string.shortcut_quit, listOf(KeyCombo(Key.Q, primary = true))),

    HOME(ShortcutSection.NAVIGATION, Res.string.nav_home, listOf(KeyCombo(Key.One, primary = true), KeyCombo(Key.NumPad1, primary = true, listed = false))),
    CALENDAR(ShortcutSection.NAVIGATION, Res.string.nav_calendar, listOf(KeyCombo(Key.Two, primary = true), KeyCombo(Key.NumPad2, primary = true, listed = false))),
    SEARCH_TAB(ShortcutSection.NAVIGATION, Res.string.nav_search, listOf(KeyCombo(Key.Three, primary = true), KeyCombo(Key.NumPad3, primary = true, listed = false))),
    LIBRARY(ShortcutSection.NAVIGATION, Res.string.nav_library, listOf(KeyCombo(Key.Four, primary = true), KeyCombo(Key.NumPad4, primary = true, listed = false))),
    SETTINGS(ShortcutSection.NAVIGATION, Res.string.nav_settings, listOf(KeyCombo(Key.Five, primary = true), KeyCombo(Key.NumPad5, primary = true, listed = false), KeyCombo(Key.Comma, primary = true))),
    NEXT_TAB(ShortcutSection.NAVIGATION, Res.string.shortcut_next_tab, listOf(KeyCombo(Key.Tab, control = true))),
    PREVIOUS_TAB(ShortcutSection.NAVIGATION, Res.string.shortcut_previous_tab, listOf(KeyCombo(Key.Tab, control = true, shift = true))),
    NEXT_SECTION(ShortcutSection.NAVIGATION, Res.string.shortcut_next_section, listOf(KeyCombo(Key.DirectionDown, alt = true))),
    PREVIOUS_SECTION(ShortcutSection.NAVIGATION, Res.string.shortcut_previous_section, listOf(KeyCombo(Key.DirectionUp, alt = true))),
    TODAY(ShortcutSection.NAVIGATION, Res.string.shortcut_today, listOf(KeyCombo(Key.T, primary = true))),

    PLAY_TITLE(
        ShortcutSection.TITLE,
        Res.string.shortcut_play_title,
        listOf(KeyCombo(Key.Enter, primary = true), KeyCombo(Key.NumPadEnter, primary = true, listed = false)),
    ),
    SAVE_TITLE(ShortcutSection.TITLE, Res.string.shortcut_save_title, listOf(KeyCombo(Key.D, primary = true))),

    MINI_PLAY_PAUSE(ShortcutSection.MINI_PLAYER, Res.string.shortcut_play_pause, listOf(KeyCombo(Key.P, primary = true))),
    MINI_EXPAND(ShortcutSection.MINI_PLAYER, Res.string.shortcut_expand_player, listOf(KeyCombo(Key.E, primary = true))),
    MINI_NEXT(ShortcutSection.MINI_PLAYER, Res.string.player_next_episode, listOf(KeyCombo(Key.N, primary = true, shift = true))),
    MINI_PREVIOUS(ShortcutSection.MINI_PLAYER, Res.string.player_previous_episode, listOf(KeyCombo(Key.P, primary = true, shift = true))),
    MINI_MUTE(ShortcutSection.MINI_PLAYER, Res.string.player_mute, listOf(KeyCombo(Key.M, primary = true, shift = true))),
    MINI_CLOSE(ShortcutSection.MINI_PLAYER, Res.string.player_close, listOf(KeyCombo(Key.X, primary = true, shift = true))),

    PLAY_PAUSE(ShortcutSection.PLAYER, Res.string.shortcut_play_pause, listOf(KeyCombo(Key.Spacebar), KeyCombo(Key.K)) + hidden(listOf(Key.MediaPlayPause))),
    SEEK_BACK(ShortcutSection.PLAYER, Res.string.player_rewind, listOf(KeyCombo(Key.DirectionLeft), KeyCombo(Key.J))),
    SEEK_FORWARD(ShortcutSection.PLAYER, Res.string.player_forward, listOf(KeyCombo(Key.DirectionRight), KeyCombo(Key.L))),
    SEEK_BACK_MINUTE(ShortcutSection.PLAYER, Res.string.shortcut_seek_back_minute, listOf(KeyCombo(Key.DirectionLeft, primary = true))),
    SEEK_FORWARD_MINUTE(ShortcutSection.PLAYER, Res.string.shortcut_seek_forward_minute, listOf(KeyCombo(Key.DirectionRight, primary = true))),
    RESTART(ShortcutSection.PLAYER, Res.string.shortcut_restart, listOf(KeyCombo(Key.MoveHome))),
    SEEK_PERCENT(
        ShortcutSection.PLAYER,
        Res.string.shortcut_seek_percent,
        listOf(KeyCombo(Key.Zero, label = "0 – 9")) + hidden(DigitKeys.drop(1) + NumPadKeys),
    ),
    SKIP(ShortcutSection.PLAYER, Res.string.shortcut_skip, listOf(KeyCombo(Key.S))),
    NEXT_EPISODE(ShortcutSection.PLAYER, Res.string.player_next_episode, listOf(KeyCombo(Key.N)) + hidden(listOf(Key.N), shift = true)),
    PREVIOUS_EPISODE(ShortcutSection.PLAYER, Res.string.player_previous_episode, listOf(KeyCombo(Key.P)) + hidden(listOf(Key.P), shift = true)),
    VOLUME_UP(ShortcutSection.PLAYER, Res.string.shortcut_volume_up, listOf(KeyCombo(Key.DirectionUp))),
    VOLUME_DOWN(ShortcutSection.PLAYER, Res.string.shortcut_volume_down, listOf(KeyCombo(Key.DirectionDown))),
    MUTE(ShortcutSection.PLAYER, Res.string.player_mute, listOf(KeyCombo(Key.M))),
    SPEED_UP(
        ShortcutSection.PLAYER,
        Res.string.shortcut_speed_up,
        listOf(KeyCombo(Key.Plus, label = "+")) + hidden(listOf(Key.Equals, Key.NumPadAdd)) + hidden(listOf(Key.Plus, Key.Equals, Key.Period), shift = true),
    ),
    SPEED_DOWN(
        ShortcutSection.PLAYER,
        Res.string.shortcut_speed_down,
        listOf(KeyCombo(Key.Minus, label = "−")) + hidden(listOf(Key.NumPadSubtract)) + hidden(listOf(Key.Comma), shift = true),
    ),
    SPEED_RESET(ShortcutSection.PLAYER, Res.string.shortcut_speed_reset, listOf(KeyCombo(Key.Backspace))),
    SUBTITLES(ShortcutSection.PLAYER, Res.string.shortcut_subtitles, listOf(KeyCombo(Key.C))),
    NEXT_SUBTITLES(ShortcutSection.PLAYER, Res.string.shortcut_subtitles_next, listOf(KeyCombo(Key.C, shift = true))),
    SUBTITLES_EARLIER(ShortcutSection.PLAYER, Res.string.shortcut_subtitles_earlier, listOf(KeyCombo(Key.G))),
    SUBTITLES_LATER(ShortcutSection.PLAYER, Res.string.shortcut_subtitles_later, listOf(KeyCombo(Key.H))),
    NEXT_AUDIO(ShortcutSection.PLAYER, Res.string.shortcut_audio_next, listOf(KeyCombo(Key.A))),
    EPISODES_PANEL(ShortcutSection.PLAYER, Res.string.player_episodes, listOf(KeyCombo(Key.E))),
    TRACKS_PANEL(ShortcutSection.PLAYER, Res.string.player_subtitles_audio, listOf(KeyCombo(Key.T))),
    SOURCES_PANEL(ShortcutSection.PLAYER, Res.string.shortcut_sources_panel, listOf(KeyCombo(Key.Q))),
    SPEED_PANEL(ShortcutSection.PLAYER, Res.string.shortcut_speed_panel, listOf(KeyCombo(Key.V))),
    WATCH_PARTY_PANEL(ShortcutSection.PLAYER, Res.string.settings_watchparty, listOf(KeyCombo(Key.W))),
    RESIZE(ShortcutSection.PLAYER, Res.string.player_resize, listOf(KeyCombo(Key.R))),
    SCREENSHOT(ShortcutSection.PLAYER, Res.string.player_screenshot, listOf(KeyCombo(Key.S, shift = true))),
    PLAYER_FULLSCREEN(ShortcutSection.PLAYER, Res.string.player_fullscreen, listOf(KeyCombo(Key.F))),
    COLLAPSE(ShortcutSection.PLAYER, Res.string.player_collapse, listOf(KeyCombo(Key.I))),
    ;

    fun combos(mac: Boolean = isMacOs): List<KeyCombo> = if (mac) macCombos else combos

    companion object {
        fun ofPlayer(event: KeyEvent, mac: Boolean = isMacOs): AppShortcut? =
            entries.firstOrNull { it.section == ShortcutSection.PLAYER && it.matches(event, mac) }

        fun ofWindow(event: KeyEvent, mac: Boolean = isMacOs): AppShortcut? =
            entries.firstOrNull { it.section != ShortcutSection.PLAYER && it.matches(event, mac) }

        private fun AppShortcut.matches(event: KeyEvent, mac: Boolean) = combos(mac).any { it.matches(event, mac) }
    }
}
