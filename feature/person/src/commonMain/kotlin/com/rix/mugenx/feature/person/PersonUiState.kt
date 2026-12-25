package com.rix.mugenx.feature.person

import androidx.compose.runtime.Immutable
import com.rix.mugenx.core.model.Person
import com.rix.mugenx.core.model.PersonCredit
import com.rix.mugenx.core.model.PersonRole
import com.rix.mugenx.core.model.TitleSearch
import com.rix.mugenx.core.ui.state.LoadState
import com.rix.mugenx.core.ui.state.dataOrNull

/**
 * Page of a person: their titles, the role they are filtered by (null shows all) and the title
 * being looked for in the sources.
 */
@Immutable
data class PersonUiState(
    val person: Person,
    val credits: LoadState<List<PersonCredit>> = LoadState.Loading,
    val role: PersonRole? = null,
    val titleSearch: TitleSearch? = null,
) {
    val roles: List<PersonRole> by lazy {
        val present = credits.dataOrNull.orEmpty().flatMap { it.roles }.toSet()
        PersonRole.entries.filter { it in present }
    }

    val shownCredits: List<PersonCredit> by lazy {
        credits.dataOrNull.orEmpty().filter { role == null || role in it.roles }
    }
}

fun mainRole(person: Person, credits: List<PersonCredit>): PersonRole? {
    val counts = credits.flatMap { it.roles }.groupingBy { it }.eachCount()
    return person.role?.takeIf { it in counts }
        ?: counts.filterKeys { it != PersonRole.OTHER }.maxByOrNull { it.value }?.key
}
