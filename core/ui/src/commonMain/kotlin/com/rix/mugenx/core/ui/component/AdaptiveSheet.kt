package com.rix.mugenx.core.ui.component

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.rix.mugenx.core.resources.Res
import com.rix.mugenx.core.resources.common_back
import com.rix.mugenx.core.ui.device.LocalIsDesktop
import com.rix.mugenx.core.ui.device.LocalIsTv
import com.rix.mugenx.core.ui.platform.BackPriority
import com.rix.mugenx.core.ui.platform.PlatformBackHandler
import com.rix.mugenx.core.ui.platform.windowSizeDp
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource

enum class SheetPresentation {
    Dialog,

    Screen,
}

/**
 * A temporary panel above the current screen. On phones it is a modal bottom sheet; on TV and
 * desktop (mouse, keyboard and D-pad, wide windows) it is shown as [presentation] instead, with
 * Back / Escape closing it and, on TV, the D-pad focus moved inside it when it opens.
 *
 * [title] and [subtitle] are drawn as the panel header (the top bar in [SheetPresentation.Screen]),
 * so [content] starts with the panel body. [content] is laid out in a column of bounded height:
 * long bodies scroll themselves (verticalScroll or a lazy list).
 *
 * [initialFocus], when given, is the element that receives the TV focus on open (for a form, its
 * first text field); otherwise the first focusable element of [content] does.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdaptiveSheet(
    title: String,
    onDismissRequest: () -> Unit,
    presentation: SheetPresentation,
    subtitle: String? = null,
    skipPartiallyExpanded: Boolean = false,
    initialFocus: FocusRequester? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val isTv = LocalIsTv.current
    val isDesktop = LocalIsDesktop.current
    if (!isTv && !isDesktop) {
        ModalBottomSheet(
            onDismissRequest = onDismissRequest,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = skipPartiallyExpanded),
        ) {
            SheetHeader(title, subtitle, Modifier.padding(horizontal = 24.dp).padding(bottom = 8.dp))
            content()
        }
        return
    }

    PlatformBackHandler(enabled = isDesktop, priority = BackPriority.DIALOG, onBack = onDismissRequest)
    val groupFocus = remember { FocusRequester() }
    var bodyHasFocus by remember { mutableStateOf(false) }
    if (isTv) {
        LaunchedEffect(Unit) {
            val target = initialFocus ?: groupFocus
            repeat(FocusAttempts) {
                withFrameNanos { }
                if (bodyHasFocus) return@LaunchedEffect
                runCatching { target.requestFocus() }
                delay(FocusRetryMs)
            }
        }
    }
    val bodyModifier = Modifier
        .onFocusChanged { bodyHasFocus = it.hasFocus }
        .focusRequester(groupFocus)
        .focusGroup()

    when (presentation) {
        SheetPresentation.Dialog -> Dialog(
            onDismissRequest = onDismissRequest,
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            val maxHeight = windowSizeDp().height * 0.85f
            Surface(
                shape = MaterialTheme.shapes.extraLarge,
                tonalElevation = 6.dp,
                modifier = Modifier.fillMaxWidth(0.9f).widthIn(max = 640.dp).heightIn(max = maxHeight),
            ) {
                Column(modifier = Modifier.padding(vertical = 24.dp)) {
                    SheetHeader(title, subtitle, Modifier.padding(horizontal = 24.dp).padding(bottom = 8.dp))
                    Column(modifier = bodyModifier, content = content)
                }
            }
        }

        SheetPresentation.Screen -> Dialog(
            onDismissRequest = onDismissRequest,
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                Column(modifier = Modifier.fillMaxSize().safeDrawingPadding()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                    ) {
                        IconButton(onClick = onDismissRequest) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(Res.string.common_back))
                        }
                        SheetHeader(title, subtitle, Modifier.padding(start = 8.dp))
                    }
                    Column(
                        modifier = bodyModifier.fillMaxWidth().widthIn(max = 960.dp).align(Alignment.CenterHorizontally),
                        content = content,
                    )
                }
            }
        }
    }
}

private const val FocusAttempts = 20
private const val FocusRetryMs = 50L

@Composable
private fun SheetHeader(title: String, subtitle: String?, modifier: Modifier) {
    Column(modifier = modifier) {
        Text(title, style = MaterialTheme.typography.titleLarge)
        if (subtitle != null) {
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
