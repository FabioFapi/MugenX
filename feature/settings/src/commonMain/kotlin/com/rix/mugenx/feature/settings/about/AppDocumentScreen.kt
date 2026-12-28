package com.rix.mugenx.feature.settings.about

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.unit.dp
import com.rix.mugenx.core.ui.component.SettingsCard
import com.rix.mugenx.core.ui.component.SettingsGroup
import com.rix.mugenx.core.ui.device.LocalIsTv
import com.rix.mugenx.feature.settings.SettingsSubScreen
import com.rix.mugenx.feature.settings.resources.Res as DocumentRes

/**
 * A page of About that shows one of the documents packed with the app, a card for each section.
 * On TV every line takes the focus, so the remote can scroll the text.
 */

@Composable
internal fun AppDocumentScreen(title: String, file: String, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val sections by produceState(emptyList<DocumentSection>(), file) {
        value = parseDocument(DocumentRes.readBytes(file).decodeToString())
    }
    SettingsSubScreen(title = title, onBack = onBack, modifier = modifier, showBackInTwoPane = true) {
        sections.forEach { section ->
            SettingsGroup(title = section.title) {
                SettingsCard { section.lines.forEach { DocumentLineText(it) } }
            }
        }
    }
}

@Composable
private fun DocumentLineText(line: DocumentLine) {
    val isTv = LocalIsTv.current
    var focused by remember { mutableStateOf(false) }
    val highlight = if (focused) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0f)
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .then(if (isTv) Modifier.onFocusChanged { focused = it.isFocused }.focusable() else Modifier)
            .background(highlight, MaterialTheme.shapes.small)
            .padding(vertical = 4.dp, horizontal = if (isTv) 8.dp else 0.dp),
    ) {
        if (line.bullet) Text("•", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
        Text(line.text, style = MaterialTheme.typography.bodyMedium)
    }
}
