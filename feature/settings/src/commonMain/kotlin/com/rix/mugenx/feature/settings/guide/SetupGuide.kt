package com.rix.mugenx.feature.settings.guide

import androidx.compose.animation.core.tween
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.ui.device.LocalIsDesktop
import com.rix.mugenx.core.ui.device.LocalIsTv
import com.rix.mugenx.core.ui.platform.BackPriority
import com.rix.mugenx.core.ui.platform.PlatformBackHandler
import com.rix.mugenx.feature.settings.platform.rememberCopyText
import com.rix.mugenx.feature.settings.platform.rememberOpenAuthPage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * Full-window setup guides of the settings screens that need a service of the user's (cloud sync on
 * Google Drive, WebDAV or Supabase, watch-together rooms on a Cloudflare Worker), opened from an info button in the screen
 * header ([SetupGuideButton]).
 *
 * Layouts:
 * - phone / narrow window: one column of section cards, close button in the top bar;
 * - wide window (tablet, desktop): table of contents on the left that scrolls to a section and
 *   follows the reading position, text column of readable width on the right;
 * - TV: one column with overscan-safe margins, no close button (the remote's Back closes it), the
 *   D-pad scrolls the text (plain text is not focusable, so it could not be reached otherwise),
 *   and no copy / open buttons: links and commands are shown in full, to be used from a computer.
 * Copy buttons put commands, keys and the SQL script on the clipboard (phone, desktop).
 */

sealed interface GuideBlock {
    data class Paragraph(val text: String) : GuideBlock

    data class Steps(val steps: List<String>) : GuideBlock

    data class Code(val code: String, val label: String? = null) : GuideBlock

    data class Note(val text: String, val warning: Boolean = false) : GuideBlock

    data class Link(val label: String, val url: String) : GuideBlock
}

class GuideSection(val title: String, val icon: ImageVector, val blocks: List<GuideBlock>)

@Composable
fun SetupGuideButton(guide: @Composable (onDismiss: () -> Unit) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    IconButton(onClick = { open = true }) {
        Icon(Icons.Outlined.Info, contentDescription = stringResource(Res.string.guide_open))
    }
    if (open) guide { open = false }
}

@Composable
fun SetupGuideDialog(
    title: String,
    subtitle: String,
    sections: List<GuideSection>,
    onDismissRequest: () -> Unit,
) {
    val isTv = LocalIsTv.current
    val isDesktop = LocalIsDesktop.current
    PlatformBackHandler(enabled = isDesktop, priority = BackPriority.DIALOG, onBack = onDismissRequest)

    Dialog(onDismissRequest = onDismissRequest, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        SetupGuideLayout(title, subtitle, sections, isTv = isTv, onClose = onDismissRequest)
    }
}

@Composable
internal fun SetupGuideLayout(
    title: String,
    subtitle: String,
    sections: List<GuideSection>,
    isTv: Boolean,
    onClose: () -> Unit,
) {
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize().safeDrawingPadding()) {
            val wide = !isTv && maxWidth >= WideMinWidth
            val scroll = rememberScrollState()
            val sectionTops = remember(sections) { mutableStateListOf<Int>().apply { repeat(sections.size) { add(0) } } }
            val scope = rememberCoroutineScope()
            val readingOffset = with(LocalDensity.current) { 48.dp.roundToPx() }
            val current by remember(sections) {
                derivedStateOf {
                    if (scroll.maxValue > 0 && scroll.value >= scroll.maxValue) {
                        sections.lastIndex
                    } else {
                        sectionTops.indexOfLast { it <= scroll.value + readingOffset }.coerceAtLeast(0)
                    }
                }
            }

            Column(modifier = Modifier.fillMaxSize()) {
                GuideTopBar(title = title, subtitle = subtitle, isTv = isTv, onClose = onClose)
                HorizontalDivider()
                if (wide) {
                    Row(modifier = Modifier.fillMaxSize()) {
                        GuideIndex(
                            sections = sections,
                            current = current,
                            onSelect = { index -> scope.launch { scroll.animateScrollTo(sectionTops[index]) } },
                            modifier = Modifier.width(IndexWidth).fillMaxHeight(),
                        )
                        VerticalDivider()
                        GuideBody(sections, sectionTops, scroll, isTv = false, horizontalPadding = 32.dp, modifier = Modifier.weight(1f))
                    }
                } else {
                    GuideBody(
                        sections,
                        sectionTops,
                        scroll,
                        isTv = isTv,
                        horizontalPadding = if (isTv) TvHorizontalPadding else 16.dp,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }
}

@Composable
private fun GuideTopBar(title: String, subtitle: String, isTv: Boolean, onClose: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = if (isTv) TvHorizontalPadding else 8.dp, vertical = if (isTv) 16.dp else 8.dp),
    ) {
        if (!isTv) {
            IconButton(onClick = onClose) {
                Icon(Icons.Outlined.Close, contentDescription = stringResource(Res.string.guide_close))
            }
            Spacer(Modifier.width(8.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (isTv) {
            Text(
                stringResource(Res.string.guide_tv_hint),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 16.dp),
            )
        }
    }
}

@Composable
private fun GuideIndex(sections: List<GuideSection>, current: Int, onSelect: (Int) -> Unit, modifier: Modifier) {
    Column(modifier = modifier.verticalScroll(rememberScrollState()).padding(12.dp)) {
        Text(
            stringResource(Res.string.guide_contents),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp),
        )
        sections.forEachIndexed { index, section ->
            NavigationDrawerItem(
                label = { Text(section.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                icon = { Icon(section.icon, contentDescription = null) },
                selected = index == current,
                onClick = { onSelect(index) },
            )
        }
    }
}

@Composable
private fun GuideBody(
    sections: List<GuideSection>,
    sectionTops: MutableList<Int>,
    scroll: androidx.compose.foundation.ScrollState,
    isTv: Boolean,
    horizontalPadding: androidx.compose.ui.unit.Dp,
    modifier: Modifier,
) {
    val scope = rememberCoroutineScope()
    val focus = remember { FocusRequester() }
    var hasFocus by remember { mutableStateOf(false) }
    if (isTv) {
        LaunchedEffect(Unit) {
            repeat(FocusAttempts) {
                withFrameNanos { }
                if (hasFocus) return@LaunchedEffect
                runCatching { focus.requestFocus() }
                delay(FocusRetryMs)
            }
        }
    }
    val keyScroll = Modifier.onPreviewKeyEvent { event ->
        if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
        val page = scroll.viewportSize.coerceAtLeast(1)
        val delta = when (event.key) {
            Key.DirectionDown -> page * 0.4f
            Key.DirectionUp -> -page * 0.4f
            Key.PageDown -> page * 0.9f
            Key.PageUp -> -page * 0.9f
            else -> return@onPreviewKeyEvent false
        }
        scope.launch { scroll.animateScrollBy(delta, tween(ScrollAnimationMs)) }
        true
    }

    Box(modifier = modifier, contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(if (isTv) Modifier.focusRequester(focus).onFocusChanged { hasFocus = it.hasFocus }.then(keyScroll).focusable() else Modifier)
                .verticalScroll(scroll)
                .padding(horizontal = horizontalPadding, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                modifier = Modifier.widthIn(max = MaxTextWidth).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                sections.forEachIndexed { index, section ->
                    GuideSectionCard(
                        section = section,
                        isTv = isTv,
                        modifier = Modifier.onPlaced { sectionTops[index] = it.positionInParent().y.toInt() },
                    )
                }
                Spacer(Modifier.size(if (isTv) 96.dp else 24.dp))
            }
        }
    }
}

@Composable
private fun GuideSectionCard(section: GuideSection, isTv: Boolean, modifier: Modifier) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer) {
                    Icon(
                        section.icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(8.dp).size(20.dp),
                    )
                }
                Spacer(Modifier.width(12.dp))
                Text(
                    section.title,
                    style = if (isTv) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            section.blocks.forEach { block -> GuideBlockView(block, isTv) }
        }
    }
}

@Composable
private fun GuideBlockView(block: GuideBlock, isTv: Boolean) {
    val bodyStyle = if (isTv) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge
    when (block) {
        is GuideBlock.Paragraph -> Text(block.text, style = bodyStyle)

        is GuideBlock.Steps -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            block.steps.forEachIndexed { index, step ->
                Row {
                    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.size(28.dp)) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                "${index + 1}",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(step, style = bodyStyle, modifier = Modifier.weight(1f).padding(top = 2.dp))
                }
            }
        }

        is GuideBlock.Code -> CodeBlock(block, isTv)

        is GuideBlock.Note -> Surface(
            shape = MaterialTheme.shapes.medium,
            color = if (block.warning) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer,
            contentColor = if (block.warning) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(modifier = Modifier.padding(12.dp)) {
                Icon(
                    if (block.warning) Icons.Outlined.WarningAmber else Icons.Outlined.Lightbulb,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(12.dp))
                Text(block.text, style = if (isTv) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.bodyMedium)
            }
        }

        is GuideBlock.Link -> if (isTv) {
            Column {
                Text(block.label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Text(block.url, style = bodyStyle.copy(fontFamily = FontFamily.Monospace))
            }
        } else {
            val open = rememberOpenAuthPage()
            OutlinedButton(onClick = { runCatching { open(block.url) } }) {
                Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(block.label)
            }
        }
    }
}

@Composable
private fun CodeBlock(block: GuideBlock.Code, isTv: Boolean) {
    val copy = rememberCopyText()
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(CopiedFeedbackMs)
            copied = false
        }
    }
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column {
            if (block.label != null || !isTv) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 12.dp, end = 4.dp)) {
                    Text(
                        block.label.orEmpty(),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f).padding(vertical = if (isTv) 8.dp else 0.dp),
                    )
                    if (!isTv) {
                        IconButton(onClick = { copy(block.code); copied = true }, enabled = block.code.isNotEmpty()) {
                            Icon(
                                if (copied) Icons.Outlined.Check else Icons.Outlined.ContentCopy,
                                contentDescription = stringResource(if (copied) Res.string.guide_copied else Res.string.guide_copy),
                                tint = if (copied) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            val bounded = if (isTv) Modifier else Modifier.heightIn(max = CodeMaxHeight).verticalScroll(rememberScrollState())
            Box(modifier = bounded.horizontalScroll(rememberScrollState()).padding(start = 12.dp, end = 12.dp, bottom = 12.dp, top = if (isTv && block.label == null) 12.dp else 0.dp)) {
                SelectionContainer {
                    Text(
                        block.code,
                        style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                        softWrap = false,
                    )
                }
            }
        }
    }
}

private val WideMinWidth = 840.dp
private val IndexWidth = 280.dp
private val MaxTextWidth = 760.dp
private val TvHorizontalPadding = 48.dp
private val CodeMaxHeight = 280.dp
private const val FocusAttempts = 20
private const val FocusRetryMs = 50L
private const val ScrollAnimationMs = 200
private const val CopiedFeedbackMs = 2000L
