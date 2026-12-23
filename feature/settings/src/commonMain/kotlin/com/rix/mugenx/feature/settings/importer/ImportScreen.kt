package com.rix.mugenx.feature.settings.importer

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rix.mugenx.core.data.LibraryStatus
import com.rix.mugenx.core.data.importer.ExternalBackup
import com.rix.mugenx.core.data.importer.ExternalBackupFormat
import com.rix.mugenx.core.data.importer.ExternalTitle
import com.rix.mugenx.core.data.importer.ImportCandidate
import com.rix.mugenx.core.data.importer.ImportMatch
import com.rix.mugenx.core.data.importer.ImportProgress
import com.rix.mugenx.core.data.importer.ImportSummary
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.model.MediaType
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.ui.component.AdaptiveSheet
import com.rix.mugenx.core.ui.component.MediaCover
import com.rix.mugenx.core.ui.component.SettingsListItem
import com.rix.mugenx.core.ui.component.SettingsSwitchItem
import com.rix.mugenx.core.ui.component.SettingsSectionHeader
import com.rix.mugenx.core.ui.component.SheetPresentation
import com.rix.mugenx.core.ui.platform.BackPriority
import com.rix.mugenx.core.ui.platform.PlatformBackHandler
import com.rix.mugenx.core.ui.platform.rememberOpenFileLauncher
import com.rix.mugenx.core.ui.text.asString
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/**
 * Full-window wizard importing a backup of another app (compressed protobuf or JSON): choose the file, check the
 * titles matched to the providers, import. Closing it while importing keeps the import going
 * (the ViewModel lives with the settings screen) and shows the result when reopened.
 */
@Composable
fun ImportRoute(onDismiss: () -> Unit, viewModel: ImportViewModel = koinViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val launcher = rememberOpenFileLauncher(
        mimeTypes = listOf("application/octet-stream", "application/gzip", "application/x-gzip", "text/plain", "application/json"),
        extensions = listOf("gz", "txt", "json"),
    ) { file -> if (file != null) viewModel.open(file.name, file.readBytes) }
    val close = {
        if (state is ImportUiState.Done || state is ImportUiState.Error) viewModel.reset()
        onDismiss()
    }

    PlatformBackHandler(priority = BackPriority.DIALOG, onBack = close)
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        ImportScreen(
            state = state,
            onBack = close,
            onPickFile = launcher,
            onChoose = viewModel::choose,
            onSearchAgain = viewModel::searchAgain,
            onUpdateTrackers = viewModel::setUpdateTrackers,
            onImport = viewModel::import,
            onRestart = { viewModel.reset(); launcher() },
        )
    }
}

@Composable
fun ImportScreen(
    state: ImportUiState,
    onBack: () -> Unit,
    onPickFile: () -> Unit,
    onChoose: (key: String, ImportCandidate?) -> Unit,
    onSearchAgain: (key: String, query: String) -> Unit,
    onUpdateTrackers: (Boolean) -> Unit,
    onImport: () -> Unit,
    onRestart: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(modifier = Modifier.fillMaxSize().safeDrawingPadding()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(8.dp),
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(Res.string.common_back))
                }
                Column(modifier = Modifier.padding(start = 8.dp)) {
                    Text(stringResource(Res.string.import_title), style = MaterialTheme.typography.titleLarge)
                    (state as? ImportUiState.Review)?.backup?.let { backup ->
                        Text(
                            pluralStringResource(Res.plurals.import_backup_titles, backup.titles.size, backup.format.label, backup.titles.size),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when (state) {
                    ImportUiState.Idle -> Message(stringResource(Res.string.import_intro), stringResource(Res.string.import_pick_file), onPickFile)
                    ImportUiState.Reading -> Loading(stringResource(Res.string.import_reading))
                    is ImportUiState.Error -> Message(state.message.asString(), stringResource(Res.string.import_pick_file), onPickFile)
                    ImportUiState.NoProviders -> Message(stringResource(Res.string.import_no_providers), null, null)
                    is ImportUiState.Review -> Review(state, onChoose, onSearchAgain, onUpdateTrackers, onImport)
                    is ImportUiState.Applying -> Applying(state.progress)
                    is ImportUiState.Done -> Done(state.summary, onBack, onRestart)
                }
            }
        }
    }
}

@Composable
private fun Message(text: String, action: String?, onAction: (() -> Unit)?) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().width(560.dp))
        if (action != null && onAction != null) Button(onClick = onAction) { Text(action) }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Loading(text: String) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        LoadingIndicator()
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun Applying(progress: ImportProgress) {
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(stringResource(Res.string.import_applying, progress.done, progress.total), style = MaterialTheme.typography.bodyLarge)
        LinearProgressIndicator(
            progress = { if (progress.total == 0) 1f else progress.done.toFloat() / progress.total },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun Done(summary: ImportSummary, onClose: () -> Unit, onRestart: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(stringResource(Res.string.import_done_title), style = MaterialTheme.typography.headlineSmall)
        Text(
            stringResource(Res.string.import_done_text, summary.imported, summary.withProgress, summary.trackersUpdated),
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
        )
        if (summary.failed.isNotEmpty()) {
            Text(
                stringResource(Res.string.import_done_failed, summary.failed.joinToString(", ")),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = onRestart) { Text(stringResource(Res.string.import_another)) }
            Button(onClick = onClose) { Text(stringResource(Res.string.common_close)) }
        }
    }
}

private enum class Section { REVIEW, MATCHED, NOT_FOUND }

@Composable
private fun Review(
    state: ImportUiState.Review,
    onChoose: (String, ImportCandidate?) -> Unit,
    onSearchAgain: (String, String) -> Unit,
    onUpdateTrackers: (Boolean) -> Unit,
    onImport: () -> Unit,
) {
    var picking by remember { mutableStateOf<String?>(null) }
    val sections = state.matches.groupBy { m ->
        when {
            m.chosen != null -> Section.MATCHED
            m.candidates.isNotEmpty() && m.title.key !in state.skipped -> Section.REVIEW
            else -> Section.NOT_FOUND
        }
    }
    Column(modifier = Modifier.fillMaxSize()) {
        if (state.searching) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(Res.string.import_searching, state.searched, state.total), style = MaterialTheme.typography.bodyMedium)
                LinearProgressIndicator(progress = { state.searched.toFloat() / state.total }, modifier = Modifier.fillMaxWidth())
            }
        }
        LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (state.trackersAvailable) {
                item(key = "trackers") {
                    SettingsSwitchItem(
                        title = stringResource(Res.string.import_update_trackers),
                        subtitle = stringResource(Res.string.import_update_trackers_summary),
                        checked = state.updateTrackers,
                        onCheckedChange = onUpdateTrackers,
                    )
                }
            }
            listOf(
                Section.REVIEW to Res.string.import_section_review,
                Section.MATCHED to Res.string.import_section_matched,
                Section.NOT_FOUND to Res.string.import_section_not_found,
            ).forEach { (section, label) ->
                val matches = sections[section].orEmpty()
                if (matches.isEmpty()) return@forEach
                item(key = "header-$section") { SettingsSectionHeader(stringResource(label, matches.size)) }
                items(matches, key = { it.title.key }) { match ->
                    MatchRow(match, skipped = match.title.key in state.skipped, onClick = { picking = match.title.key })
                }
            }
        }
        HorizontalDivider()
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.End,
        ) {
            Button(onClick = onImport, enabled = !state.searching && (state.toImport > 0 || state.updateTrackers)) {
                Text(pluralStringResource(Res.plurals.import_button, state.toImport, state.toImport))
            }
        }
    }

    val match = picking?.let { key -> state.matches.firstOrNull { it.title.key == key } }
    if (match != null) {
        CandidatePicker(
            match = match,
            searching = state.researching == match.title.key,
            onPick = { onChoose(match.title.key, it); picking = null },
            onSearchAgain = { onSearchAgain(match.title.key, it) },
            onDismiss = { picking = null },
        )
    }
}

@Composable
private fun MatchRow(match: ImportMatch, skipped: Boolean, onClick: () -> Unit) {
    val chosen = match.chosen
    val detail = when {
        chosen != null -> "→ ${chosen.item.title}${chosen.item.year?.let { " ($it)" }.orEmpty()} · ${chosen.providerName}"
        skipped -> stringResource(Res.string.import_skipped)
        match.candidates.isEmpty() -> stringResource(Res.string.import_not_found)
        else -> stringResource(Res.string.import_choose_match)
    }
    TitleRow(
        title = match.title.title,
        posterUrl = match.title.posterUrl,
        lines = listOf(origin(match.title), detail),
        onClick = onClick,
    )
}

@Composable
private fun origin(title: ExternalTitle): String = buildList {
    add(stringResource(title.status.labelRes()))
    title.lastWatchedEpisode?.let { add(stringResource(Res.string.calendar_episode, it)) }
    title.sourceName?.let(::add)
}.joinToString(" · ")

@Composable
private fun TitleRow(title: String, posterUrl: String?, lines: List<String>, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MediaCover(title = title, posterUrl = posterUrl, modifier = Modifier.width(48.dp))
        Column(modifier = Modifier.padding(start = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            lines.forEach {
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun CandidatePicker(
    match: ImportMatch,
    searching: Boolean,
    onPick: (ImportCandidate?) -> Unit,
    onSearchAgain: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val query = rememberTextFieldState(match.title.title)
    AdaptiveSheet(
        title = stringResource(Res.string.import_choose_match),
        subtitle = match.title.title,
        onDismissRequest = onDismiss,
        presentation = SheetPresentation.Screen,
        skipPartiallyExpanded = true,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                state = query,
                label = { Text(stringResource(Res.string.import_search_again)) },
                lineLimits = androidx.compose.foundation.text.input.TextFieldLineLimits.SingleLine,
                onKeyboardAction = { onSearchAgain(query.text.toString()) },
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { onSearchAgain(query.text.toString()) }, enabled = !searching) {
                Icon(Icons.Filled.Search, contentDescription = stringResource(Res.string.import_search_again))
            }
        }
        if (searching) {
            Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { LoadingIndicator() }
        }
        LazyColumn {
            items(match.candidates, key = { "${it.item.sourceProviderId}:${it.item.id}" }) { candidate ->
                TitleRow(
                    title = candidate.item.title,
                    posterUrl = candidate.item.posterUrl,
                    lines = listOfNotNull(
                        listOfNotNull(candidate.item.year?.toString(), stringResource(candidate.item.type.labelRes())).joinToString(" · "),
                        candidate.providerName,
                    ),
                    onClick = { onPick(candidate) },
                )
            }
            item(key = "skip") {
                SettingsListItem(title = stringResource(Res.string.import_skip), onClick = { onPick(null) })
            }
        }
    }
}

private fun LibraryStatus.labelRes(): StringResource = when (this) {
    LibraryStatus.PLAN_TO_WATCH -> Res.string.library_status_plan_to_watch
    LibraryStatus.WATCHING -> Res.string.library_status_watching
    LibraryStatus.ON_HOLD -> Res.string.library_status_on_hold
    LibraryStatus.COMPLETED -> Res.string.library_status_completed
    LibraryStatus.DROPPED -> Res.string.library_status_dropped
}

private fun MediaType.labelRes(): StringResource = when (this) {
    MediaType.MOVIE -> Res.string.media_type_movie
    MediaType.TV_SHOW -> Res.string.media_type_tv_show
    MediaType.EPISODE -> Res.string.media_type_episode
    MediaType.ANIME -> Res.string.media_type_anime
}

private fun previewTitle(n: Int, status: LibraryStatus) = ExternalTitle(
    key = "k$n", title = "Title $n", posterUrl = null, year = 2023, type = MediaType.ANIME,
    status = status, watchedEpisodes = (1..n).toSet(), sourceName = "ExampleSource",
)

private fun previewCandidate(n: Int) = ImportCandidate(
    MediaItem(id = "$n", sourceProviderId = "p", type = MediaType.ANIME, title = "Title $n", posterUrl = null, backdropUrl = null, year = 2023),
    providerName = "Provider",
    score = 1.0,
)

@Preview
@Composable
private fun ImportReviewPreview() {
    val titles = listOf(previewTitle(1, LibraryStatus.WATCHING), previewTitle(2, LibraryStatus.COMPLETED), previewTitle(3, LibraryStatus.PLAN_TO_WATCH))
    MaterialTheme {
        ImportScreen(
            state = ImportUiState.Review(
                backup = ExternalBackup(ExternalBackupFormat.PROTOBUF, titles, emptyList()),
                matches = listOf(
                    ImportMatch(titles[0], listOf(previewCandidate(1)), previewCandidate(1)),
                    ImportMatch(titles[1], listOf(previewCandidate(2), previewCandidate(5)), null),
                    ImportMatch(titles[2], emptyList(), null),
                ),
                searched = 3,
                updateTrackers = true,
                trackersAvailable = true,
            ),
            onBack = {}, onPickFile = {}, onChoose = { _, _ -> }, onSearchAgain = { _, _ -> },
            onUpdateTrackers = {}, onImport = {}, onRestart = {},
        )
    }
}

@Preview
@Composable
private fun ImportIdlePreview() {
    MaterialTheme {
        ImportScreen(
            state = ImportUiState.Idle,
            onBack = {}, onPickFile = {}, onChoose = { _, _ -> }, onSearchAgain = { _, _ -> },
            onUpdateTrackers = {}, onImport = {}, onRestart = {},
        )
    }
}
