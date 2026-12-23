package com.rix.mugenx.core.ui.shortcut

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.runComposeUiTest
import com.rix.mugenx.core.ui.device.LocalIsDesktop
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(InternalComposeUiApi::class, ExperimentalTestApi::class)
class AppShortcutTest {
    private fun press(key: Key, ctrl: Boolean = false, meta: Boolean = false, alt: Boolean = false, shift: Boolean = false) =
        KeyEvent(
            key = key,
            type = KeyEventType.KeyDown,
            isCtrlPressed = ctrl,
            isMetaPressed = meta,
            isAltPressed = alt,
            isShiftPressed = shift,
        )

    private fun KeyCombo.pressed(mac: Boolean) =
        listOf(key, control || (primary && !mac), primary && mac, alt, shift)

    @Test
    fun noTwoShortcutsShareTheirKeys() {
        for (mac in listOf(false, true)) {
            val byKeys = AppShortcut.entries.flatMap { shortcut -> shortcut.combos(mac).map { it.pressed(mac) to shortcut } }
            val shared = byKeys.groupBy({ it.first }, { it.second }).filterValues { it.size > 1 }
            assertTrue(shared.isEmpty(), "mac=$mac: ${shared.values}")
        }
    }

    @Test
    fun windowShortcutsCannotBeTypedInATextField() {
        for (mac in listOf(false, true)) {
            AppShortcut.entries.filter { it.section != ShortcutSection.PLAYER }.forEach { shortcut ->
                shortcut.combos(mac).forEach { combo ->
                    val safe = combo.primary || combo.control || combo.alt || combo.key in setOf(Key.F1, Key.F5, Key.F11, Key.Escape)
                    assertTrue(safe, "$shortcut")
                }
            }
        }
    }

    @Test
    fun primaryKeyIsCtrlOnWindowsAndLinuxAndCommandOnMac() {
        assertEquals(AppShortcut.SEARCH, AppShortcut.ofWindow(press(Key.F, ctrl = true), mac = false))
        assertNull(AppShortcut.ofWindow(press(Key.F, meta = true), mac = false))
        assertEquals(AppShortcut.SEARCH, AppShortcut.ofWindow(press(Key.F, meta = true), mac = true))
        assertNull(AppShortcut.ofWindow(press(Key.F, ctrl = true), mac = true))
        assertEquals(AppShortcut.FULLSCREEN, AppShortcut.ofWindow(press(Key.F, ctrl = true, meta = true), mac = true))
        assertEquals(AppShortcut.NEXT_TAB, AppShortcut.ofWindow(press(Key.Tab, ctrl = true), mac = true))
        assertNull(AppShortcut.ofWindow(press(Key.E, ctrl = true, alt = true), mac = false))
    }

    @Test
    fun playerKeysNeedNoModifier() {
        assertEquals(AppShortcut.NEXT_SUBTITLES, AppShortcut.ofPlayer(press(Key.C, shift = true), mac = false))
        assertEquals(AppShortcut.SEEK_PERCENT, AppShortcut.ofPlayer(press(Key.NumPad7), mac = false))
        assertNull(AppShortcut.ofPlayer(press(Key.C, ctrl = true), mac = false))
        assertEquals(7, digitOf(Key.NumPad7))
        assertNull(digitOf(Key.A))
    }

    @Test
    fun theListShowsEveryShortcutOfBothSystems() = runComposeUiTest {
        var mac by mutableStateOf(false)
        setContent {
            MaterialTheme { Column(Modifier.verticalScroll(rememberScrollState())) { ShortcutList(mac) } }
        }
        waitForIdle()
        assertTrue(onAllNodesWithText("⌘").fetchSemanticsNodes().isEmpty())
        mac = true
        waitForIdle()
        assertTrue(onAllNodesWithText("⌘").fetchSemanticsNodes().isNotEmpty())
    }

    @Test
    fun theLatestHandlerOnScreenRunsAndCoveredScreensDoNot() = runComposeUiTest {
        val ran = mutableListOf<String>()
        var second by mutableStateOf(true)
        var enabled by mutableStateOf(true)
        setContent {
            CompositionLocalProvider(LocalIsDesktop provides true, LocalShortcutsEnabled provides enabled) {
                ShortcutHandler(AppShortcut.REFRESH) { ran += "first" }
                if (second) ShortcutHandler(AppShortcut.REFRESH) { ran += "second" }
            }
        }
        runOnIdle { assertTrue(ShortcutDispatcher.dispatch(AppShortcut.REFRESH)) }
        second = false
        runOnIdle { assertTrue(ShortcutDispatcher.dispatch(AppShortcut.REFRESH)) }
        enabled = false
        runOnIdle { assertFalse(ShortcutDispatcher.dispatch(AppShortcut.REFRESH)) }
        assertEquals(listOf("second", "first"), ran)
    }
}
