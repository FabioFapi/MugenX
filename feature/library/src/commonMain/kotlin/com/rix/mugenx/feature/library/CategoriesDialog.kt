package com.rix.mugenx.feature.library

import com.rix.mugenx.core.ui.modifier.tvTextInput
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.unit.dp
import com.rix.mugenx.core.data.LibraryCategory
import com.rix.mugenx.core.resources.*

/**
 * Creates, renames and deletes the library categories. Deleting a category leaves its titles in
 * the library.
 */
@Composable
internal fun ManageCategoriesDialog(
    categories: List<LibraryCategory>,
    onCreate: (String) -> Unit,
    onRename: (Long, String) -> Unit,
    onDelete: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    var newName by rememberSaveable { mutableStateOf("") }
    var editingId by rememberSaveable { mutableStateOf<Long?>(null) }
    var editingName by rememberSaveable { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.library_categories)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                if (categories.isEmpty()) {
                    Text(
                        stringResource(Res.string.library_categories_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                categories.forEach { category ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        if (editingId == category.id) {
                            OutlinedTextField(
                                value = editingName,
                                onValueChange = { editingName = it },
                                singleLine = true,
                                modifier = Modifier.weight(1f).tvTextInput(),
                            )
                            TextButton(onClick = {
                                onRename(category.id, editingName)
                                editingId = null
                            }) { Text(stringResource(Res.string.common_save)) }
                        } else {
                            Text(category.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                            IconButton(onClick = {
                                editingId = category.id
                                editingName = category.name
                            }) { Icon(Icons.Rounded.Edit, contentDescription = stringResource(Res.string.library_category_rename)) }
                            IconButton(onClick = { onDelete(category.id) }) {
                                Icon(Icons.Rounded.Delete, contentDescription = stringResource(Res.string.library_category_delete))
                            }
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 12.dp)) {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        label = { Text(stringResource(Res.string.library_category_new)) },
                        singleLine = true,
                        modifier = Modifier.weight(1f).tvTextInput(),
                    )
                    IconButton(
                        onClick = {
                            onCreate(newName)
                            newName = ""
                        },
                        enabled = newName.isNotBlank(),
                    ) { Icon(Icons.Rounded.Add, contentDescription = stringResource(Res.string.library_category_new)) }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.common_ok)) } },
    )
}
