package com.rix.mugenx.feature.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rix.mugenx.core.resources.*
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

enum class LibrarySection(internal val labelRes: StringResource) {
    SAVED(Res.string.library_tab_saved),
    UPDATES(Res.string.library_tab_updates),
    DOWNLOADS(Res.string.library_tab_downloads),
}

internal class LibrarySearch(
    val query: String,
    val open: Boolean,
    val onQueryChange: (String) -> Unit,
    val onOpenChange: (Boolean) -> Unit,
    val onRandom: (() -> Unit)?,
)

/**
 * Top of the library on phones: the page title with search and random title, and the buttons of
 * the three sections. It is the first item of each section's list, so it scrolls away with the
 * titles. The search field takes the place of the title while it is open.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun LibraryHeader(
    section: LibrarySection,
    onSectionChange: (LibrarySection) -> Unit,
    updatesCount: Int,
    modifier: Modifier = Modifier,
    search: LibrarySearch? = null,
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(start = 20.dp, end = 8.dp, top = 8.dp),
        ) {
            if (search?.open == true) {
                SearchField(search, Modifier.weight(1f))
            } else {
                Text(
                    text = stringResource(Res.string.nav_library),
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f).semantics { heading() },
                )
                if (search != null) SearchActions(search)
            }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        ) {
            LibrarySection.entries.forEachIndexed { index, option ->
                val label = stringResource(option.labelRes)
                ToggleButton(
                    checked = option == section,
                    onCheckedChange = { onSectionChange(option) },
                    shapes = when (index) {
                        0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                        LibrarySection.entries.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                        else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                    },
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).semantics { role = Role.RadioButton },
                ) {
                    Text(
                        text = if (option == LibrarySection.UPDATES && updatesCount > 0) {
                            stringResource(Res.string.library_title_count, label, updatesCount)
                        } else {
                            label
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
internal fun SearchActions(search: LibrarySearch) {
    IconButton(onClick = { search.onOpenChange(true) }) {
        Icon(Icons.Rounded.Search, contentDescription = stringResource(Res.string.library_search_hint))
    }
    IconButton(onClick = { search.onRandom?.invoke() }, enabled = search.onRandom != null) {
        Icon(Icons.Rounded.Shuffle, contentDescription = stringResource(Res.string.library_random))
    }
}

@Composable
private fun SearchField(search: LibrarySearch, modifier: Modifier) {
    val focusManager = LocalFocusManager.current
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (search.query.isEmpty()) focus.requestFocus() }
    OutlinedTextField(
        value = search.query,
        onValueChange = search.onQueryChange,
        placeholder = { Text(stringResource(Res.string.library_search_hint), maxLines = 1) },
        leadingIcon = {
            IconButton(onClick = { search.onOpenChange(false) }) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(Res.string.common_back))
            }
        },
        trailingIcon = if (search.query.isNotEmpty()) {
            {
                IconButton(onClick = { search.onQueryChange("") }) {
                    Icon(Icons.Rounded.Clear, contentDescription = stringResource(Res.string.library_search_clear))
                }
            }
        } else null,
        singleLine = true,
        shape = CircleShape,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
        modifier = modifier.padding(end = 8.dp).focusRequester(focus),
    )
}
