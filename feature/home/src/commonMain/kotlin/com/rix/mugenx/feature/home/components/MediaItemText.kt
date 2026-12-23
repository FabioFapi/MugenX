package com.rix.mugenx.feature.home.components

import com.rix.mugenx.core.common.formatDecimal

import androidx.compose.runtime.Composable
import org.jetbrains.compose.resources.stringResource
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.ui.text.labelRes
import com.rix.mugenx.core.ui.component.displayScore

/**
 * Text helpers for media items: type label and the metadata line
 * ("Anime · 2024 · ★ 8.4") with only the parts the provider supplied.
 */

@Composable
internal fun MediaItem.metadataLine(): String = listOfNotNull(
    stringResource(type.labelRes()),
    year?.toString(),
    displayScore()?.let { "★ ${formatDecimal(it, 1)}" },
).joinToString(" · ")
