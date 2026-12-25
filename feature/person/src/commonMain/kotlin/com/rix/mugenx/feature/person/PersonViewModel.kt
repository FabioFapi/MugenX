package com.rix.mugenx.feature.person

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rix.mugenx.core.data.people.PeopleRepository
import com.rix.mugenx.core.data.people.SourceTitleFinder
import com.rix.mugenx.core.model.Person
import com.rix.mugenx.core.model.PersonCredit
import com.rix.mugenx.core.model.PersonRole
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.resources.UiText
import com.rix.mugenx.core.ui.state.LoadState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Loads the titles of a person, opens on what they are known for and looks for the chosen title
 * in the user's sources.
 */
class PersonViewModel(
    person: Person,
    private val people: PeopleRepository,
    private val finder: SourceTitleFinder,
) : ViewModel() {

    private val state = MutableStateFlow(PersonUiState(person))
    val uiState: StateFlow<PersonUiState> = state.asStateFlow()

    private var findJob: Job? = null

    init {
        load()
    }

    fun load() {
        state.update { it.copy(credits = LoadState.Loading) }
        viewModelScope.launch {
            val person = state.value.person
            runCatching { people.credits(person) }
                .onSuccess { credits ->
                    state.update {
                        if (credits.isEmpty()) {
                            it.copy(credits = LoadState.Error(UiText.Res(Res.string.person_empty)))
                        } else {
                            it.copy(credits = LoadState.Success(credits), role = mainRole(person, credits))
                        }
                    }
                }
                .onFailure { error ->
                    if (error is CancellationException) throw error
                    state.update { it.copy(credits = LoadState.Error(UiText.from(error, Res.string.error_network))) }
                }
        }
    }

    fun selectRole(role: PersonRole?) = state.update { it.copy(role = role) }

    fun findTitle(credit: PersonCredit) {
        findJob?.cancel()
        findJob = viewModelScope.launch {
            finder.find(credit).collect { search -> state.update { it.copy(titleSearch = search) } }
        }
    }

    fun closeTitleSearch() {
        findJob?.cancel()
        state.update { it.copy(titleSearch = null) }
    }
}
