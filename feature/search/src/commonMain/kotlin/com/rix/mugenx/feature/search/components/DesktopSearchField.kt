package com.rix.mugenx.feature.search.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.ui.component.withTitleArt
import com.rix.mugenx.core.ui.platform.BackPriority
import com.rix.mugenx.core.ui.platform.PlatformBackHandler
import com.rix.mugenx.feature.search.SearchStage
import com.rix.mugenx.feature.search.SearchUiState
import org.jetbrains.compose.resources.stringResource

/**
 * Desktop search field: a real text field in the page header with a menu under it, as in desktop
 * apps. With the field empty the menu lists recent searches and recently opened titles; while
 * typing, the suggested searches, the matching titles (each with its source) and a last row that
 * searches the text in every source. Up and Down move through the menu, Enter picks the row or
 * submits the text, Escape closes the menu, then clears the text, then leaves the field.
 */
@Composable
internal fun DesktopSearchField(
    field: TextFieldState,
    state: SearchUiState,
    actions: SearchActions,
    focusRequester: FocusRequester,
    modifier: Modifier = Modifier,
) {
    val focusManager = LocalFocusManager.current
    var focused by remember { mutableStateOf(false) }
    var dismissed by remember { mutableStateOf(true) }
    var highlighted by remember { mutableIntStateOf(-1) }
    var fieldWidth by remember { mutableIntStateOf(0) }
    var fieldHeight by remember { mutableIntStateOf(0) }

    val rows = remember(state.stage, state.query, state.history, state.visibleRecentItems, state.suggestionTexts, state.suggestionItems) {
        suggestionRows(state)
    }
    var lastQuery by remember { mutableStateOf(state.query) }
    LaunchedEffect(state.query) {
        highlighted = -1
        if (state.query != lastQuery) dismissed = false
        lastQuery = state.query
    }
    val expanded = focused && !dismissed && rows.isNotEmpty() && state.run == null

    LaunchedEffect(state.refocusTick) {
        if (state.refocusTick > 0) runCatching { focusRequester.requestFocus() }
    }

    fun pick(row: SuggestionRow) {
        when (row) {
            is SuggestionRow.History -> actions.onSearchFromHistory(row.text)
            is SuggestionRow.Query -> actions.onSubmit(row.text)
            is SuggestionRow.Title -> actions.onOpenItem(row.item)
            is SuggestionRow.Everywhere -> actions.onSubmit(row.text)
        }
    }

    PlatformBackHandler(enabled = focused, priority = BackPriority.FOCUSED_FIELD) {
        when {
            expanded -> dismissed = true
            field.text.isNotEmpty() -> field.clearText()
            else -> focusManager.clearFocus()
        }
    }

    Box(modifier = modifier) {
        OutlinedTextField(
            state = field,
            lineLimits = TextFieldLineLimits.SingleLine,
            placeholder = { Text(stringResource(Res.string.search_placeholder), maxLines = 1, overflow = TextOverflow.Ellipsis) },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            trailingIcon = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    when {
                        state.showBarProgress -> Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        }
                        field.text.isNotEmpty() -> IconButton(onClick = { field.clearText() }) {
                            Icon(Icons.Filled.Close, contentDescription = stringResource(Res.string.common_clear))
                        }
                    }
                    IconButton(onClick = actions.onOpenFilters) {
                        Icon(Icons.Filled.Tune, contentDescription = stringResource(Res.string.search_filters))
                    }
                }
            },
            shape = MaterialTheme.shapes.extraLarge,
            colors = OutlinedTextFieldDefaults.colors(
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                unfocusedBorderColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .onSizeChanged {
                    fieldWidth = it.width
                    fieldHeight = it.height
                }
                .focusRequester(focusRequester)
                .onFocusChanged {
                    focused = it.isFocused
                    if (!it.isFocused) dismissed = true
                }
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            if (awaitPointerEvent(PointerEventPass.Initial).type == PointerEventType.Press) dismissed = false
                        }
                    }
                }
                .onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    if (event.key == Key.Enter || event.key == Key.NumPadEnter) {
                        val row = rows.getOrNull(highlighted)
                        if (expanded && row != null) pick(row) else actions.onSubmit(field.text.toString())
                        return@onPreviewKeyEvent true
                    }
                    if (!expanded) {
                        if (event.key == Key.DirectionDown && rows.isNotEmpty() && state.run == null) {
                            dismissed = false
                            return@onPreviewKeyEvent true
                        }
                        return@onPreviewKeyEvent false
                    }
                    when (event.key) {
                        Key.DirectionDown -> {
                            highlighted = (highlighted + 1).coerceAtMost(rows.lastIndex)
                            true
                        }
                        Key.DirectionUp -> {
                            highlighted = (highlighted - 1).coerceAtLeast(-1)
                            true
                        }
                        else -> false
                    }
                },
        )

        if (expanded) {
            val width = with(LocalDensity.current) { fieldWidth.toDp() }
            Popup(
                offset = IntOffset(0, fieldHeight + with(LocalDensity.current) { 6.dp.roundToPx() }),
                properties = PopupProperties(focusable = false),
                onDismissRequest = { dismissed = true },
            ) {
                SuggestionMenu(
                    rows = rows,
                    state = state,
                    highlighted = highlighted,
                    onPick = ::pick,
                    modifier = Modifier.width(width),
                )
            }
        }
    }
}

@Immutable
private sealed interface SuggestionRow {
    data class History(val text: String) : SuggestionRow
    data class Query(val text: String) : SuggestionRow
    data class Title(val item: MediaItem) : SuggestionRow
    data class Everywhere(val text: String) : SuggestionRow
}

private const val MaxMenuHistory = 6
private const val MaxMenuRecentItems = 4
private const val MaxMenuQueries = 4

private fun suggestionRows(state: SearchUiState): List<SuggestionRow> = when (state.stage) {
    SearchStage.LANDING ->
        state.history.take(MaxMenuHistory).map(SuggestionRow::History) +
            state.visibleRecentItems.take(MaxMenuRecentItems).map(SuggestionRow::Title)
    SearchStage.TYPING -> {
        val text = state.query.trim()
        state.suggestionTexts.filterNot { it.equals(text, ignoreCase = true) }.take(MaxMenuQueries).map(SuggestionRow::Query) +
            state.suggestionItems.map(SuggestionRow::Title) +
            SuggestionRow.Everywhere(text)
    }
    SearchStage.RESULTS -> emptyList()
}

@Composable
private fun SuggestionMenu(
    rows: List<SuggestionRow>,
    state: SearchUiState,
    highlighted: Int,
    onPick: (SuggestionRow) -> Unit,
    modifier: Modifier = Modifier,
) {
    val sourceNames = remember(state.searchableProviders) { state.searchableProviders.associate { it.id to it.name } }
    val listState = rememberLazyListState()
    LaunchedEffect(highlighted) { if (highlighted >= 0) listState.animateScrollToItem(highlighted) }

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 3.dp,
        shadowElevation = 8.dp,
        modifier = modifier,
    ) {
        Column {
            LazyColumn(state = listState, modifier = Modifier.heightIn(max = 560.dp).padding(vertical = 6.dp)) {
                itemsIndexed(rows, key = { index, row -> "$index/${row.hashCode()}" }) { index, row ->
                    val header = sectionHeader(rows, index, state.stage)
                    if (header != null) MenuHeader(header)
                    MenuRow(
                        row = row,
                        query = state.query.trim(),
                        sourceName = (row as? SuggestionRow.Title)?.let { sourceNames[it.item.sourceProviderId] },
                        highlighted = index == highlighted,
                        onClick = { onPick(row) },
                    )
                }
            }
            HorizontalDivider()
            Text(
                text = stringResource(Res.string.catalog_suggestions_keys),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
    }
}

@Composable
private fun sectionHeader(rows: List<SuggestionRow>, index: Int, stage: SearchStage): String? {
    val row = rows[index]
    val previous = rows.getOrNull(index - 1)
    if (previous != null && previous::class == row::class) return null
    return when (row) {
        is SuggestionRow.History -> stringResource(Res.string.search_recent)
        is SuggestionRow.Query -> stringResource(Res.string.search_suggestions)
        is SuggestionRow.Title -> stringResource(
            if (stage == SearchStage.LANDING) Res.string.catalog_recent_items else Res.string.search_suggested_results,
        )
        is SuggestionRow.Everywhere -> null
    }
}

@Composable
private fun MenuHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 4.dp),
    )
}

@Composable
private fun MenuRow(
    row: SuggestionRow,
    query: String,
    sourceName: String?,
    highlighted: Boolean,
    onClick: () -> Unit,
) {
    val background = if (highlighted) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp)
            .background(background, MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        when (row) {
            is SuggestionRow.History -> {
                MenuIcon { Icon(Icons.Filled.History, contentDescription = null) }
                Text(highlightedText(row.text, query), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            }
            is SuggestionRow.Query -> {
                MenuIcon { Icon(Icons.Filled.Search, contentDescription = null) }
                Text(highlightedText(row.text, query), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            }
            is SuggestionRow.Title -> {
                PosterThumbnail(row.item)
                Column(modifier = Modifier.weight(1f)) {
                    Text(highlightedText(row.item.withTitleArt().title, query), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        text = row.item.metaLine(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
                sourceName?.let { SourceLabel(it) }
            }
            is SuggestionRow.Everywhere -> {
                MenuIcon { Icon(Icons.Filled.Search, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
                Text(
                    text = stringResource(Res.string.catalog_search_everywhere, row.text),
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun MenuIcon(content: @Composable () -> Unit) {
    Box(modifier = Modifier.width(40.dp).heightIn(min = 36.dp), contentAlignment = Alignment.Center) { content() }
}

@Composable
private fun SourceLabel(name: String) {
    Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.surfaceContainerHighest) {
        Text(
            text = name,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}

@Composable
private fun highlightedText(text: String, query: String) = buildAnnotatedString {
    val at = if (query.isEmpty()) -1 else text.indexOf(query, ignoreCase = true)
    if (at < 0) {
        append(text)
    } else {
        append(text.substring(0, at))
        withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)) {
            append(text.substring(at, at + query.length))
        }
        append(text.substring(at + query.length))
    }
}
