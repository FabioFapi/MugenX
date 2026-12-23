package com.rix.mugenx.core.ui.shortcut

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.ui.component.AdaptiveSheet
import com.rix.mugenx.core.ui.component.SettingsGroup
import com.rix.mugenx.core.ui.component.SettingsListItem
import com.rix.mugenx.core.ui.component.SheetPresentation
import com.rix.mugenx.core.ui.platform.isMacOs
import com.rix.mugenx.core.ui.theme.MugenXTheme
import org.jetbrains.compose.resources.stringResource

@Composable
fun ShortcutHelpHost() {
    var shown by remember { mutableStateOf(false) }
    ShortcutHandler(AppShortcut.HELP) { shown = true }
    if (!shown) return
    AdaptiveSheet(
        title = stringResource(Res.string.settings_shortcuts),
        onDismissRequest = { shown = false },
        presentation = SheetPresentation.Dialog,
    ) {
        Column(modifier = Modifier.verticalScroll(rememberScrollState())) { ShortcutList() }
    }
}

/** Every shortcut with its keys, by section; the caller scrolls it. */
@Composable
fun ShortcutList(mac: Boolean = isMacOs) {
    ShortcutSection.entries.forEach { section ->
        SettingsGroup(title = stringResource(section.titleRes)) {
            AppShortcut.entries.filter { it.section == section }.forEach { shortcut ->
                val combos = shortcut.combos(mac).filter { it.listed }
                if (combos.isNotEmpty()) {
                    SettingsListItem(title = stringResource(shortcut.labelRes), trailing = { Combos(combos, mac) })
                }
            }
        }
    }
}

@Composable
private fun Combos(combos: List<KeyCombo>, mac: Boolean) {
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        combos.forEach { combo ->
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                keyNames(combo, mac).forEach { KeyCap(it) }
            }
        }
    }
}

@Composable
private fun KeyCap(name: String) {
    Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.surfaceContainerHighest) {
        Text(
            text = name,
            style = MaterialTheme.typography.labelLarge,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(min = 32.dp).heightIn(min = 28.dp).padding(horizontal = 8.dp, vertical = 5.dp),
        )
    }
}

@Composable
private fun keyNames(combo: KeyCombo, mac: Boolean): List<String> = buildList {
    if (mac) {
        if (combo.control) add("⌃")
        if (combo.alt) add("⌥")
        if (combo.shift) add("⇧")
        if (combo.primary) add("⌘")
    } else {
        if (combo.control || combo.primary) add(stringResource(Res.string.shortcut_key_ctrl))
        if (combo.alt) add("Alt")
        if (combo.shift) add(stringResource(Res.string.shortcut_key_shift))
    }
    add(combo.label ?: keyName(combo.key))
}

@Composable
private fun keyName(key: Key): String = when (key) {
    Key.Spacebar -> stringResource(Res.string.shortcut_key_space)
    Key.Enter -> stringResource(Res.string.shortcut_key_enter)
    Key.MoveHome -> stringResource(Res.string.shortcut_key_home)
    else -> KeyNames.getValue(key)
}

private val KeyNames: Map<Key, String> = mapOf(
    Key.Escape to "Esc", Key.Tab to "Tab", Key.Backspace to "⌫",
    Key.F1 to "F1", Key.F5 to "F5", Key.F11 to "F11",
    Key.DirectionLeft to "←", Key.DirectionRight to "→", Key.DirectionUp to "↑", Key.DirectionDown to "↓",
    Key.Comma to ",", Key.Slash to "/", Key.LeftBracket to "[",
    Key.One to "1", Key.Two to "2", Key.Three to "3", Key.Four to "4", Key.Five to "5",
    Key.A to "A", Key.C to "C", Key.D to "D", Key.E to "E", Key.F to "F", Key.G to "G", Key.H to "H", Key.I to "I",
    Key.J to "J", Key.K to "K", Key.L to "L", Key.M to "M", Key.N to "N", Key.P to "P", Key.Q to "Q", Key.R to "R",
    Key.S to "S", Key.T to "T", Key.V to "V", Key.W to "W", Key.X to "X",
)

@Preview
@Composable
private fun ShortcutListPreview() {
    MugenXTheme { Column { ShortcutList(mac = false) } }
}
