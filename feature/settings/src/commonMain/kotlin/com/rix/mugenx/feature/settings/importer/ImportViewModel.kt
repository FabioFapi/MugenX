package com.rix.mugenx.feature.settings.importer

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rix.mugenx.core.data.ProviderRegistry
import com.rix.mugenx.core.data.anilist.AniListRepository
import com.rix.mugenx.core.data.importer.ExternalBackup
import com.rix.mugenx.core.data.importer.ExternalBackups
import com.rix.mugenx.core.data.importer.ExternalImportRepository
import com.rix.mugenx.core.data.importer.ImportCandidate
import com.rix.mugenx.core.data.importer.ImportMatch
import com.rix.mugenx.core.data.importer.ImportOptions
import com.rix.mugenx.core.data.importer.ImportProgress
import com.rix.mugenx.core.data.importer.ImportSummary
import com.rix.mugenx.core.data.kitsu.KitsuRepository
import com.rix.mugenx.core.data.simkl.SimklRepository
import com.rix.mugenx.core.data.myanimelist.MyAnimeListRepository
import com.rix.mugenx.core.resources.UiText
import com.rix.mugenx.core.resources.Res
import com.rix.mugenx.core.resources.import_error_corrupt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Steps of the import of another app's backup. */
sealed interface ImportUiState {
    data object Idle : ImportUiState
    data object Reading : ImportUiState
    data class Error(val message: UiText) : ImportUiState
    data object NoProviders : ImportUiState

    data class Review(
        val backup: ExternalBackup,
        val matches: List<ImportMatch>,
        val searched: Int,
        val updateTrackers: Boolean,
        val trackersAvailable: Boolean,
        val researching: String? = null,
        val skipped: Set<String> = emptySet(),
    ) : ImportUiState {
        val total: Int get() = backup.titles.size
        val searching: Boolean get() = searched < total
        val toImport: Int get() = matches.count { it.chosen != null }
    }

    data class Applying(val progress: ImportProgress) : ImportUiState
    data class Done(val summary: ImportSummary) : ImportUiState
}

class ImportViewModel(
    private val importer: ExternalImportRepository,
    private val providers: ProviderRegistry,
    private val aniList: AniListRepository,
    private val myAnimeList: MyAnimeListRepository,
    private val kitsu: KitsuRepository,
    private val simkl: SimklRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow<ImportUiState>(ImportUiState.Idle)
    val uiState: StateFlow<ImportUiState> = _uiState.asStateFlow()

    private var job: Job? = null

    fun open(fileName: String, readBytes: suspend () -> ByteArray) {
        job?.cancel()
        _uiState.value = ImportUiState.Reading
        job = viewModelScope.launch {
            val backup = runCatching { ExternalBackups.parse(fileName, readBytes()) }.getOrElse {
                if (it is CancellationException) throw it
                _uiState.value = ImportUiState.Error(UiText.from(it, Res.string.import_error_corrupt))
                return@launch
            }
            if (providers.enabledProvidersFlow().first().isEmpty()) {
                _uiState.value = ImportUiState.NoProviders
                return@launch
            }
            val trackers = backup.titles.any { it.aniListId != null } && aniList.user.value != null ||
                backup.titles.any { it.malId != null } && myAnimeList.user.value != null ||
                backup.titles.any { it.malId != null || it.aniListId != null } &&
                (kitsu.user.value != null || simkl.enabled && simkl.user.value != null)
            _uiState.value = ImportUiState.Review(backup, emptyList(), 0, updateTrackers = false, trackersAvailable = trackers)
            importer.match(backup.titles).collect { match ->
                updateReview { it.copy(matches = it.matches + match, searched = it.searched + 1) }
            }
        }
    }

    fun choose(key: String, candidate: ImportCandidate?) = updateReview { review ->
        review.copy(
            matches = review.matches.map { if (it.title.key == key) it.copy(chosen = candidate) else it },
            skipped = if (candidate == null) review.skipped + key else review.skipped - key,
        )
    }

    fun searchAgain(key: String, query: String) {
        val review = _uiState.value as? ImportUiState.Review ?: return
        val match = review.matches.firstOrNull { it.title.key == key } ?: return
        updateReview { it.copy(researching = key) }
        viewModelScope.launch {
            val found = runCatching { importer.search(match.title, query) }.getOrNull()
            updateReview { r ->
                r.copy(
                    researching = null,
                    matches = r.matches.map { m ->
                        if (m.title.key != key || found == null) m
                        else m.copy(candidates = found.candidates, failed = found.failed)
                    },
                )
            }
        }
    }

    fun setUpdateTrackers(enabled: Boolean) = updateReview { it.copy(updateTrackers = enabled) }

    fun import() {
        val review = _uiState.value as? ImportUiState.Review ?: return
        if (review.searching) return
        job?.cancel()
        _uiState.value = ImportUiState.Applying(ImportProgress(0, review.toImport))
        job = viewModelScope.launch {
            val summary = importer.apply(review.matches, ImportOptions(updateTrackers = review.updateTrackers)) { progress ->
                _uiState.value = ImportUiState.Applying(progress)
            }
            _uiState.value = ImportUiState.Done(summary)
        }
    }

    fun reset() {
        if (_uiState.value is ImportUiState.Applying) return
        job?.cancel()
        _uiState.value = ImportUiState.Idle
    }

    private fun updateReview(transform: (ImportUiState.Review) -> ImportUiState.Review) =
        _uiState.update { state -> if (state is ImportUiState.Review) transform(state) else state }
}
