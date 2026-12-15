package com.example.ui.hermes

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.hermes.HermesChatSession
import com.example.ui.components.FixedListDialog
import com.example.ui.i18n.tr
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun ChatHistory(sessions: List<HermesChatSession>?, currentId: String, canStartNew: Boolean, onDismiss: () -> Unit,
    onNew: () -> Unit, onSelect: (HermesChatSession) -> Unit, onDelete: (HermesChatSession) -> Unit) {
    val colors = MaterialTheme.colorScheme
    var query by remember { mutableStateOf("") }
    var deleting by remember { mutableStateOf<HermesChatSession?>(null) }
    val results = remember(sessions, query) { sessions?.filter { it.title.contains(query.trim(), ignoreCase = true) } }
    val date = remember { SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault()) }
    FixedListDialog(onDismiss) {
        Row(Modifier.fillMaxWidth().padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(tr("Riwayat chat", "Chat history"), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            IconButton(onNew, Modifier.testTag("start_new_chat_button"), enabled = canStartNew) {
                Icon(Icons.Default.Add, tr("Obrolan baru", "New chat"), tint = if (canStartNew) colors.primary else colors.onSurface.copy(alpha = .38f))
            }
            IconButton(onDismiss) { Icon(Icons.Default.Close, tr("Tutup", "Close")) }
        }
        OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth().padding(8.dp).testTag("chat_history_search"),
            placeholder = { Text(tr("Cari judul obrolan", "Search chat titles")) }, singleLine = true,
            leadingIcon = { Icon(Icons.Default.Search, null) }, shape = RoundedCornerShape(18.dp))
        LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false).testTag("chat_history_list")) {
            if (results == null) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            else if (results.isEmpty()) item {
                Text(if (query.isBlank()) tr("Belum ada riwayat", "No chats yet") else tr("Obrolan tidak ditemukan", "No matching chats"),
                    Modifier.padding(16.dp), color = colors.onSurfaceVariant)
            } else items(results, key = { it.id }) { session ->
                val active = session.id == currentId
                val title = if (session.title == "Obrolan Baru") tr("Obrolan baru", "New chat") else session.title
                Row(Modifier.fillMaxWidth().background(if (active) colors.primaryContainer else colors.surface, RoundedCornerShape(16.dp))
                    .clickable { onSelect(session) }.testTag("chat_session_${session.id}").padding(start = 16.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(vertical = 12.dp)) {
                        Text(title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(date.format(Date(session.updatedAt)) + if (active) tr("  ·  Aktif", "  ·  Active") else "",
                            style = MaterialTheme.typography.bodySmall, color = if (active) colors.primary else colors.onSurfaceVariant)
                    }
                    IconButton({ deleting = session }, Modifier.testTag("delete_chat_${session.id}")) {
                        Icon(Icons.Default.DeleteOutline, tr("Hapus $title", "Delete $title"), tint = colors.onSurfaceVariant)
                    }
                }
            }
        }
    }
    deleting?.let { session ->
        AlertDialog(onDismissRequest = { deleting = null }, title = { Text(tr("Hapus obrolan?", "Delete chat?")) },
            text = { Text(session.title) }, confirmButton = {
                TextButton({ deleting = null; onDelete(session) }, Modifier.testTag("confirm_delete_chat")) {
                    Text(tr("Hapus", "Delete"), color = colors.error)
                }
            }, dismissButton = { TextButton({ deleting = null }) { Text(tr("Batal", "Cancel")) } })
    }
}
