package com.hinterlay.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderOff
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hinterlay.app.data.FolderState
import com.hinterlay.app.data.LibFolder
import com.hinterlay.app.ui.components.AlertDialog
import com.hinterlay.app.ui.components.Chip
import com.hinterlay.app.ui.components.PrimaryButton
import com.hinterlay.app.ui.components.SubtleButton
import com.hinterlay.app.ui.components.chipIcon

/** The search box under the Library title. Opens with the keyboard up; the cross clears it and closes it. */
@Composable
fun LibrarySearchField(query: String, onChange: (String) -> Unit, onClose: () -> Unit, modifier: Modifier = Modifier) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    OutlinedTextField(
        value = query, onValueChange = { onChange(it.take(60)) },
        placeholder = { Text("Search words, dates, photo or video") },
        leadingIcon = { Icon(Icons.Outlined.Search, null) },
        trailingIcon = { IconButton(onClick = onClose) { Icon(Icons.Outlined.Close, "Close search") } },
        singleLine = true, shape = MaterialTheme.shapes.extraLarge,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(),
        modifier = modifier.fillMaxWidth().focusRequester(focus),
    )
}

/**
 * Folder chips: All, each folder (with how many are in it), and New folder. With a folder open, a line below
 * offers Rename and Delete folder.
 */
/** The "Designs" chip's key in the folder bar: Studio designs, not a real folder. */
const val DESIGNS_FOLDER = "__designs"

@Composable
fun LibraryFolderBar(
    state: FolderState, current: String?, total: Int,
    onSelect: (String?) -> Unit, onNew: () -> Unit, onRename: (LibFolder) -> Unit, onDelete: (LibFolder) -> Unit,
    designs: Int = 0,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip(current == null, { onSelect(null) }, { Text("All · $total") }, leadingIcon = chipIcon(Icons.Outlined.GridView))
            if (designs > 0) Chip(current == DESIGNS_FOLDER, { onSelect(DESIGNS_FOLDER) }, { Text("Designs · $designs") },
                leadingIcon = chipIcon(Icons.Outlined.Category))
            state.folders.forEach { f ->
                Chip(current == f.id, { onSelect(f.id) }, { Text("${f.name} · ${state.count(f.id)}", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    leadingIcon = chipIcon(Icons.Outlined.Folder))
            }
            Chip(false, onNew, { Text("New folder") }, leadingIcon = chipIcon(Icons.Outlined.CreateNewFolder))
        }
        state.folders.firstOrNull { it.id == current }?.let { f ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(if (state.count(f.id) == 0) "Empty folder" else "${state.count(f.id)} in this folder",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                SubtleButton("Rename", onClick = { onRename(f) })
                SubtleButton("Delete folder", onClick = { onDelete(f) })
            }
        }
    }
}

/** Name a new folder, or rename one. */
@Composable
fun FolderNameDialog(title: String, initial: String, confirm: String, onDone: (String) -> Unit, onDismiss: () -> Unit) {
    // The old name starts selected, so typing replaces it.
    var field by remember { mutableStateOf(androidx.compose.ui.text.input.TextFieldValue(initial, androidx.compose.ui.text.TextRange(0, initial.length))) }
    val name = field.text
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.CreateNewFolder, null) },
        title = { Text(title) },
        text = {
            OutlinedTextField(field, { field = if (it.text.length <= 30) it else it.copy(text = it.text.take(30)) }, singleLine = true, placeholder = { Text("Trip, Birthday, Work…") },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (name.isNotBlank()) onDone(name) }),
                modifier = Modifier.fillMaxWidth().focusRequester(focus))
        },
        confirmButton = { PrimaryButton(confirm, onClick = { onDone(name) }, enabled = name.isNotBlank()) },
        dismissButton = { SubtleButton("Cancel", onClick = onDismiss) },
    )
}

/** Pick where a creation goes: a folder, out of its folder, or a new folder. */
@Composable
fun MoveToFolderDialog(state: FolderState, currentFolder: String?, onMove: (String?) -> Unit, onNew: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.Folder, null) },
        title = { Text("Move to folder") },
        text = {
            Column(Modifier.fillMaxWidth()) {
                state.folders.forEach { f -> FolderRow(f.name, Icons.Outlined.Folder, currentFolder == f.id) { onMove(f.id) } }
                if (currentFolder != null) FolderRow("Take out of folder", Icons.Outlined.FolderOff, false) { onMove(null) }
                FolderRow("New folder…", Icons.Outlined.Add, false, onNew)
            }
        },
        confirmButton = {},
        dismissButton = { SubtleButton("Cancel", onClick = onDismiss) },
    )
}

@Composable
private fun FolderRow(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 12.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.onSurface)
        Text(label, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (selected) Icon(Icons.Outlined.Check, "In this folder", Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurface)
    }
}

/** Deleting a folder keeps everything that was in it. */
@Composable
fun DeleteFolderDialog(name: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.FolderOff, null) },
        title = { Text("Delete \"$name\"?") },
        text = { Text("Only the folder goes. The photos and videos in it stay in your Library.") },
        confirmButton = { PrimaryButton("Delete folder", onClick = onConfirm) },
        dismissButton = { SubtleButton("Cancel", onClick = onDismiss) },
    )
}
