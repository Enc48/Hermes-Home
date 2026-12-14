package com.example.ui.files

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.NoteAdd
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.i18n.tr

@Composable
internal fun FileBrowserBar(host: String?, path: String, query: String, sort: String, hidden: Boolean,
    onHistory: () -> Unit, onFolder: () -> Unit, onFile: () -> Unit, onReload: () -> Unit,
    onNavigate: (String) -> Unit, onQuery: (String) -> Unit, onSort: (String) -> Unit, onHidden: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    var actions by remember { mutableStateOf(false) }
    var sorting by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 5.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(tr("Berkas", "Files"), fontSize = 22.sp, fontWeight = FontWeight.Bold, color = colors.onBackground)
            if (host != null) Text("SFTP  ·  $host", color = colors.onSurfaceVariant, fontSize = 12.sp,
                lineHeight = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        IconButton(onHistory, Modifier.testTag("transfer_history_button")) {
            Icon(Icons.Default.History, stringResource(R.string.transfer_history), tint = colors.onSurface)
        }
        if (host != null) Box {
            IconButton({ actions = true }, Modifier.testTag("files_actions")) {
                Box(Modifier.size(36.dp).background(colors.primaryContainer, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.Add, stringResource(R.string.files_actions), tint = colors.primary)
                }
            }
            com.example.ui.components.AppMenu(actions, { actions = false }) {
                DropdownMenuItem(text = { Text(stringResource(R.string.new_folder)) }, enabled = path.isNotBlank(),
                    leadingIcon = { Icon(Icons.Default.CreateNewFolder, null) },
                    onClick = { actions = false; onFolder() }, modifier = Modifier.testTag("new_folder_button"))
                DropdownMenuItem(text = { Text(stringResource(R.string.new_file)) }, enabled = path.isNotBlank(),
                    leadingIcon = { Icon(Icons.AutoMirrored.Filled.NoteAdd, null) },
                    onClick = { actions = false; onFile() }, modifier = Modifier.testTag("new_file_button"))
                DropdownMenuItem(text = { Text(tr("Muat ulang", "Refresh")) }, leadingIcon = { Icon(Icons.Default.Refresh, null) },
                    onClick = { actions = false; onReload() })
            }
        }
    }
    if (host == null) return
    Row(Modifier.fillMaxWidth().padding(start = 14.dp, top = 6.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        val hint = tr("Cari di folder dan subfolder", "Search folder and subfolders")
        BasicTextField(query, onQuery, Modifier.weight(1f).testTag("files_search").semantics { contentDescription = hint },
            singleLine = true, textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.onSurface),
            cursorBrush = SolidColor(colors.primary), decorationBox = { field ->
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).background(colors.surface, RoundedCornerShape(18.dp))
                    .padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Search, null, Modifier.size(21.dp), tint = colors.onSurfaceVariant)
                    Box(Modifier.weight(1f).padding(horizontal = 9.dp)) {
                        if (query.isEmpty()) Text(hint, color = colors.onSurfaceVariant, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        field()
                    }
                    if (query.isNotEmpty()) IconButton({ onQuery("") }) {
                        Icon(Icons.Default.Close, tr("Hapus pencarian", "Clear search"), tint = colors.onSurfaceVariant)
                    }
                }
            })
        Box {
            IconButton({ sorting = true }, Modifier.testTag("files_sort")) {
                Icon(Icons.AutoMirrored.Filled.Sort, stringResource(R.string.files_sort), tint = colors.primary)
            }
            com.example.ui.components.AppMenu(sorting, { sorting = false }) {
                listOf("name" to R.string.sort_name, "modified" to R.string.sort_modified, "size" to R.string.sort_size).forEach { (value, label) ->
                    DropdownMenuItem(text = { Text(stringResource(label)) }, onClick = { onSort(value); sorting = false },
                        trailingIcon = { if (sort == value) Icon(Icons.Default.Check, null, tint = colors.primary) })
                }
                HorizontalDivider()
                DropdownMenuItem(text = { Text(stringResource(R.string.hidden_files)) }, onClick = { onHidden(); sorting = false },
                    trailingIcon = { Checkbox(hidden, null) })
            }
        }
    }
    FolderBreadcrumbs(path, onNavigate)
}
