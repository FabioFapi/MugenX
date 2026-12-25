package com.rix.mugenx.feature.home.layout

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rix.mugenx.core.data.HomeLayoutRow
import com.rix.mugenx.core.data.OwnRow
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.ui.component.PosterGridPage
import com.rix.mugenx.core.ui.component.ProviderSwitcherInlineButton
import com.rix.mugenx.core.ui.component.ProviderSwitcherSheet
import com.rix.mugenx.core.ui.component.SettingsConfirmDialog
import com.rix.mugenx.core.ui.device.LocalIsTv
import com.rix.mugenx.core.ui.modifier.focusHighlightRow
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/**
 * "Customize Home": the rows of Home in their order, each with a switch; the source's sections can
 * also be renamed and the added ones removed. Rows are moved by dragging their handle (the list
 * scrolls when the row is held near an edge) and saved when it is released; on TV, and for screen
 * readers, by moving them up or down one place.
 */
@Composable
fun HomeLayoutScreen(
    onBack: () -> Unit,
    onAddSection: (providerId: String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: HomeLayoutViewModel = koinViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    HomeLayoutContent(
        state = state,
        onBack = onBack,
        onAddSection = { state.source?.let { onAddSection(it.id) } },
        onSelectSource = viewModel::selectSource,
        onSetShown = viewModel::setShown,
        onRename = viewModel::rename,
        onRemove = viewModel::remove,
        onReorder = viewModel::reorder,
        onReset = viewModel::reset,
        modifier = modifier,
    )
}

@Composable
internal fun HomeLayoutContent(
    state: HomeLayoutUiState,
    onBack: () -> Unit,
    onAddSection: () -> Unit,
    onSelectSource: (String) -> Unit,
    onSetShown: (HomeLayoutRow, Boolean) -> Unit,
    onRename: (HomeLayoutRow.Section, String) -> Unit,
    onRemove: (HomeLayoutRow.Section) -> Unit,
    onReorder: (List<String>) -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var choosingSource by remember { mutableStateOf(false) }
    var confirmReset by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<HomeLayoutRow.Section?>(null) }
    val isTv = LocalIsTv.current

    PosterGridPage(
        title = stringResource(Res.string.home_customize),
        onBack = onBack,
        modifier = modifier,
        actions = {
            if (state.source != null) {
                IconButton(onClick = { confirmReset = true }) {
                    Icon(Icons.Filled.RestartAlt, contentDescription = stringResource(Res.string.settings_reset_defaults))
                }
            }
        },
    ) {
        if (state.source != null && state.sources.size > 1) {
            ProviderSwitcherInlineButton(
                label = state.source.displayName,
                onClick = { choosingSource = true },
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
            )
        }
        val rows = state.rows
        if (rows == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                if (state.source == null) Text(stringResource(Res.string.home_empty), modifier = Modifier.padding(24.dp)) else CircularProgressIndicator()
            }
            return@PosterGridPage
        }
        val listState = rememberLazyListState()
        val reorder = remember(listState) { RowReorder(listState) }
        remember(rows) { reorder.keys = rows.map { it.key } }
        val byKey = remember(rows) { rows.associateBy { it.key } }
        val edge by remember(reorder) { derivedStateOf { reorder.edge() } }
        LaunchedEffect(edge) {
            while (edge != 0 && reorder.scrollTowards(edge)) withFrameNanos { }
        }

        fun move(key: String, step: Int) {
            val from = reorder.keys.indexOf(key)
            val to = from + step
            if (from < 0 || to !in reorder.keys.indices) return
            reorder.keys = reorder.keys.moved(from, to)
            onReorder(reorder.keys)
        }

        LazyColumn(state = listState, contentPadding = PaddingValues(bottom = 24.dp), modifier = Modifier.fillMaxSize()) {
            itemsIndexed(reorder.keys, key = { _, key -> key }, contentType = { _, _ -> "row" }) { index, key ->
                val row = byKey[key] ?: return@itemsIndexed
                val held = reorder.dragged == key
                LayoutRow(
                    row = row,
                    held = held,
                    canMoveUp = index > 0,
                    canMoveDown = index < reorder.keys.lastIndex,
                    onMove = { step -> move(key, step) },
                    onSetShown = { onSetShown(row, it) },
                    onRename = (row as? HomeLayoutRow.Section)?.takeIf { it.def != null }?.let { section -> { renaming = section } },
                    onRemove = (row as? HomeLayoutRow.Section)?.takeIf { it.added }?.let { section -> { onRemove(section) } },
                    handle = Modifier.pointerInput(key) {
                        detectDragGestures(
                            onDragStart = { reorder.start(key) },
                            onDragEnd = { if (reorder.stop()) onReorder(reorder.keys) },
                            onDragCancel = { if (reorder.stop()) onReorder(reorder.keys) },
                        ) { change, amount ->
                            change.consume()
                            reorder.drag(amount.y)
                        }
                    },
                    modifier = if (held) {
                        Modifier.zIndex(1f).graphicsLayer { translationY = reorder.offset }
                    } else if (isTv) {
                        Modifier
                    } else {
                        Modifier.animateItem()
                    },
                )
            }
            item(key = "add", contentType = "add") {
                FilledTonalButton(onClick = onAddSection, modifier = Modifier.padding(16.dp)) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Text(stringResource(Res.string.home_customize_add), modifier = Modifier.padding(start = 8.dp))
                }
            }
        }
    }

    if (choosingSource) {
        ProviderSwitcherSheet(
            providers = state.sources,
            selectedProviderId = state.source?.id,
            onSelect = {
                onSelectSource(it)
                choosingSource = false
            },
            onDismiss = { choosingSource = false },
        )
    }
    if (confirmReset) {
        SettingsConfirmDialog(
            title = stringResource(Res.string.settings_reset_defaults),
            text = stringResource(Res.string.home_customize_reset_message, state.source?.displayName.orEmpty()),
            confirmLabel = stringResource(Res.string.settings_reset),
            onConfirm = onReset,
            onDismiss = { confirmReset = false },
        )
    }
    renaming?.let { row ->
        RenameDialog(
            row = row,
            onRename = {
                onRename(row, it)
                renaming = null
            },
            onDismiss = { renaming = null },
        )
    }
}

@Composable
private fun LayoutRow(
    row: HomeLayoutRow,
    held: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMove: (Int) -> Unit,
    onSetShown: (Boolean) -> Unit,
    onRename: (() -> Unit)?,
    onRemove: (() -> Unit)?,
    handle: Modifier,
    modifier: Modifier = Modifier,
) {
    val title = row.shownTitle()
    val moveUp = stringResource(Res.string.home_customize_move_up)
    val moveDown = stringResource(Res.string.home_customize_move_down)
    val currentMove by rememberUpdatedState(onMove)
    Surface(
        color = if (held) MaterialTheme.colorScheme.surfaceContainerHighest else MaterialTheme.colorScheme.background,
        shape = MaterialTheme.shapes.medium,
        shadowElevation = if (held) 6.dp else 0.dp,
        modifier = modifier.fillMaxWidth().padding(horizontal = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (LocalIsTv.current) {
                RowAction(Icons.Filled.KeyboardArrowUp, "$moveUp: $title", enabled = canMoveUp) { currentMove(-1) }
                RowAction(Icons.Filled.KeyboardArrowDown, "$moveDown: $title", enabled = canMoveDown) { currentMove(1) }
            } else {
                Icon(
                    imageVector = Icons.Filled.DragHandle,
                    contentDescription = stringResource(Res.string.home_customize_reorder),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = handle.padding(12.dp),
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .weight(1f)
                    .focusHighlightRow()
                    .toggleable(value = row.enabled, role = Role.Switch, onValueChange = onSetShown)
                    .semantics {
                        customActions = listOfNotNull(
                            CustomAccessibilityAction(moveUp) { currentMove(-1); true }.takeIf { canMoveUp },
                            CustomAccessibilityAction(moveDown) { currentMove(1); true }.takeIf { canMoveDown },
                        )
                    }
                    .heightIn(min = 64.dp)
                    .padding(horizontal = 8.dp, vertical = 8.dp),
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 16.dp)) {
                    Text(title, style = MaterialTheme.typography.bodyLarge)
                    row.note()?.let {
                        Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Switch(checked = row.enabled, onCheckedChange = null)
            }
            onRename?.let { RowAction(Icons.Filled.Edit, stringResource(Res.string.home_customize_rename) + ": " + title, onClick = it) }
            onRemove?.let { RowAction(Icons.Filled.DeleteOutline, stringResource(Res.string.common_remove) + ": " + title, onClick = it) }
        }
    }
}

@Composable
private fun RowAction(icon: ImageVector, description: String, enabled: Boolean = true, onClick: () -> Unit) {
    IconButton(onClick = onClick, enabled = enabled) { Icon(icon, contentDescription = description) }
}

@Composable
private fun HomeLayoutRow.shownTitle(): String = when (this) {
    is HomeLayoutRow.Section -> title
    is HomeLayoutRow.Own -> stringResource(
        when (row) {
            OwnRow.CONTINUE_WATCHING -> Res.string.home_continue_watching
            OwnRow.NEW_EPISODES -> Res.string.home_new_episodes
            OwnRow.AIRING_TODAY -> Res.string.home_airing_today
            OwnRow.PLAN_TO_WATCH -> Res.string.library_status_plan_to_watch
        },
    )
}

@Composable
private fun HomeLayoutRow.note(): String? = when (this) {
    is HomeLayoutRow.Own -> stringResource(Res.string.home_customize_own_row)
    is HomeLayoutRow.Section -> when {
        def == null -> stringResource(Res.string.home_customize_missing)
        added -> stringResource(Res.string.home_customize_added, category.joinToString(" › ") { it.label })
        customTitle != null -> name
        else -> null
    }
}

@Composable
private fun RenameDialog(row: HomeLayoutRow.Section, onRename: (String) -> Unit, onDismiss: () -> Unit) {
    val field = rememberTextFieldState(row.title)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.home_customize_rename)) },
        text = {
            OutlinedTextField(
                state = field,
                lineLimits = TextFieldLineLimits.SingleLine,
                placeholder = { Text(row.name) },
                supportingText = { Text(stringResource(Res.string.home_customize_rename_hint)) },
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = { TextButton(onClick = { onRename(field.text.toString()) }) { Text(stringResource(Res.string.common_save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.common_cancel)) } },
    )
}

private fun List<String>.moved(from: Int, to: Int): List<String> = toMutableList().apply { add(to, removeAt(from)) }

@Stable
private class RowReorder(private val list: LazyListState) {
    var keys by mutableStateOf(emptyList<String>())
    var dragged by mutableStateOf<String?>(null)
        private set
    var offset by mutableFloatStateOf(0f)
        private set
    private var changed = false

    fun start(key: String) {
        dragged = key
        offset = 0f
        changed = false
    }

    fun stop(): Boolean {
        dragged = null
        offset = 0f
        return changed
    }

    fun drag(amount: Float) {
        offset += amount
        val shown = list.layoutInfo.visibleItemsInfo.filter { it.key in keys }
        if (shown.map { it.index } != shown.map { keys.indexOf(it.key) }) return
        val held = shown.firstOrNull { it.key == dragged } ?: return
        val middle = (held.offset + offset + held.size / 2f)
            .coerceIn(shown.first().offset.toFloat(), shown.last().let { it.offset + it.size - 1f })
        val over = shown.firstOrNull { it.key != held.key && middle >= it.offset && middle < it.offset + it.size } ?: return
        val down = over.index > held.index
        if (if (down) middle < over.offset + over.size / 2f else middle > over.offset + over.size / 2f) return
        offset += held.offset - if (down) over.offset + over.size - held.size else over.offset
        list.requestScrollToItem(list.firstVisibleItemIndex, list.firstVisibleItemScrollOffset)
        keys = keys.moved(held.index, over.index)
        changed = true
    }

    fun edge(): Int {
        val layout = list.layoutInfo
        val held = layout.visibleItemsInfo.firstOrNull { it.key == dragged } ?: return 0
        val top = held.offset + offset
        return when {
            top < layout.viewportStartOffset -> -1
            top + held.size > layout.viewportEndOffset -> 1
            else -> 0
        }
    }

    suspend fun scrollTowards(edge: Int): Boolean {
        val scrolled = list.scrollBy(edge * EDGE_STEP)
        drag(scrolled)
        return scrolled != 0f
    }

    private companion object {
        const val EDGE_STEP = 14f
    }
}
