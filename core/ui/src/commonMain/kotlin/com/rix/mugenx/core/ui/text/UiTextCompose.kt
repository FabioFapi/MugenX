package com.rix.mugenx.core.ui.text

import androidx.compose.runtime.Composable
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import com.rix.mugenx.core.resources.UiText

/**
 * Resolves a UiText to a string in the current app language from Compose.
 */

@Composable
fun UiText.asString(): String = when (this) {
    is UiText.Res -> {
        val resolved = args.map { if (it is UiText) it.asString() else it }
        stringResource(id, *resolved.toTypedArray())
    }
    is UiText.Plural -> pluralStringResource(id, count, *args.toTypedArray())
    is UiText.Raw -> text
}
