package com.rix.mugenx.feature.home.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.rix.mugenx.core.ui.component.TvSafeHorizontal
import com.rix.mugenx.core.ui.device.LocalIsTv

/** Margin after a row's last item: on TV the rows run to the screen's edge and end inside the safe area. */
@Composable
internal fun shelfEndPadding(): Dp = if (LocalIsTv.current) TvSafeHorizontal else 16.dp
