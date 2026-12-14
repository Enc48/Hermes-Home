package com.example.ui.terminal

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.unit.sp
import com.example.data.model.CustomSnippet
import com.example.data.ssh.SshTerminalSession
import com.example.data.ssh.TerminalEngine
import com.example.ui.i18n.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// Match only known, complete commands already echoed at a prompt. Never collect raw input,
// arbitrary arguments, hidden password prompts or output from a full-screen editor.
private val commonCommands = listOf("ls", "ls -l", "ls -la", "ls -a", "pwd", "cd ..", "whoami", "date",
    "uptime", "uname -a", "free -h", "df -h", "top", "htop", "docker ps", "docker ps -a", "docker stats",
    "docker compose ps", "docker images", "systemctl status", "tailscale status", "git status")
    .map { CustomSnippet(id = "builtin:$it", name = it, command = it) }
private val prompt = Regex("""^(?:[\w.-]+@[\w.-]+(?::[^\r\n]*)?)?[$#%] (.+)$""")

internal fun recentCommands(engine: TerminalEngine, saved: List<CustomSnippet>, ids: List<String>): List<CustomSnippet> {
    val known = (commonCommands + saved).associateBy { it.command }
    val inserted = ids.mapNotNull { id -> saved.find { it.id == id } }
    val echoed = synchronized(engine.lock) {
        val terminal = engine.emulator
        val screen = terminal.screen
        val found = linkedSetOf<CustomSnippet>()
        if (!terminal.isAlternateBufferActive) {
            val oldest = -screen.activeTranscriptRows
            for (row in terminal.cursorRow - 1 downTo maxOf(oldest, terminal.cursorRow - 180)) {
                if (screen.getLineWrap(row) || (row > oldest && screen.getLineWrap(row - 1))) continue
                val line = screen.getSelectedText(0, row, terminal.mColumns - 1, row)
                val text = prompt.matchEntire(line)?.groupValues?.get(1) ?: continue
                known[text]?.let { found.add(it) }
                if (found.size == 12) break
            }
        }
        found
    }
    return (inserted + echoed).distinctBy { it.command }.take(12)
}

@Composable
internal fun TerminalHistory(session: SshTerminalSession, saved: List<CustomSnippet>, review: (CustomSnippet) -> Unit,
                             onPrevious: () -> Unit, onNext: () -> Unit, onBrowse: () -> Unit) {
    val ids by session.recentSnippetIds.collectAsState()
    var recent by remember(session) { mutableStateOf<List<CustomSnippet>?>(null) }
    LaunchedEffect(session, saved, ids) {
        recent = withContext(Dispatchers.Default) { recentCommands(session.engine, saved, ids) }
    }
    LazyColumn(Modifier.fillMaxSize().testTag("terminal_recents"), contentPadding = PaddingValues(14.dp, 10.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(tr("Terakhir dipakai", "Recent commands"), Modifier.weight(1f), color = ShellInk, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                TextButton(onClick = onBrowse) { Text(tr("Pintasan", "Snippets")) }
            }
            Text(tr("Perintah umum dan pintasan sesi ini. Ketuk untuk meninjau.",
                "Common commands and shortcuts from this session. Tap to review."), color = ShellMuted, fontSize = 13.sp, lineHeight = 18.sp)
            Spacer(Modifier.height(10.dp))
        }
        if (recent?.isEmpty() == true) item {
            Text(tr("Belum ada perintah. Coba ketik ls lalu tekan Enter.", "No commands yet. Try typing ls and pressing Enter."),
                color = ShellMuted, fontSize = 14.sp, modifier = Modifier.padding(vertical = 16.dp).testTag("recent_empty"))
        }
        items(recent.orEmpty(), key = { it.id }) { snippet ->
            Row(Modifier.fillMaxWidth().clickable { review(snippet) }.heightIn(min = 50.dp).padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.History, null, Modifier.size(19.dp), tint = ShellAccent)
                Column(Modifier.weight(1f)) {
                    Text(snippet.name, color = ShellInk, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
                    if (snippet.name != snippet.command) Text(snippet.command, color = ShellMuted, fontSize = 12.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Icon(Icons.Default.ChevronRight, null, Modifier.size(18.dp), tint = ShellMuted)
            }
        }
        if (session.lastConfig != null || session.isLocal) item {
            HorizontalDivider(color = ShellKey)
            Text(tr("Riwayat shell", "Shell history"), color = ShellInk, modifier = Modifier.padding(top = 12.dp), fontWeight = FontWeight.SemiBold)
            Row(Modifier.fillMaxWidth()) {
                TextButton(onPrevious, Modifier.weight(1f)) { Text(tr("↑ Sebelumnya", "↑ Previous")) }
                TextButton(onNext, Modifier.weight(1f)) { Text(tr("↓ Berikutnya", "↓ Next")) }
            }
        }
    }
}
