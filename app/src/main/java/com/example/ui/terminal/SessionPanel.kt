package com.example.ui.terminal

import com.example.ui.components.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ssh.SshTerminalSession
import com.example.data.ssh.TerminalConnectionState
import com.example.ui.i18n.tr

@Composable
internal fun SessionPanel(sessions: List<SshTerminalSession>, current: SshTerminalSession,
                          onSelect: (Int) -> Unit, onRename: (SshTerminalSession) -> Unit,
                          onClose: (SshTerminalSession) -> Unit, onAdd: () -> Unit, onDisconnect: () -> Unit) {
    val activeState by current.connectionState.collectAsState()
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)
        .padding(bottom = 12.dp).testTag("session_panel"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth().padding(start = 4.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(tr("Sesi terminal", "Terminal sessions"), Modifier.weight(1f), fontSize = 21.sp, fontWeight = FontWeight.Bold, color = ShellInk)
            Text("${sessions.size} / 5", Modifier.background(ShellKey, RoundedCornerShape(10.dp)).padding(horizontal = 10.dp, vertical = 5.dp),
                color = ShellMuted, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
        }
        sessions.forEachIndexed { index, item ->
            key(item.id) {
                val title by item.title.collectAsState()
                val connection by item.connectionState.collectAsState()
                val active = item.id == current.id
                val detail = when (val state = connection) {
                    is TerminalConnectionState.Connected -> if (item.isLocal) tr("Terminal HP", "Device terminal") else "${state.user}@${state.host}"
                    TerminalConnectionState.Connecting -> tr("Menghubungkan…", "Connecting…")
                    is TerminalConnectionState.Error -> tr("Koneksi gagal", "Connection failed")
                    TerminalConnectionState.Disconnected -> if (item.isLocal) tr("Shell HP ditutup", "Device shell closed") else tr("Terputus", "Disconnected")
                }
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(15.dp)).background(if (active) ShellSelected else ShellCanvas)
                    .padding(end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.weight(1f).heightIn(min = 72.dp).clickable { onSelect(index) }.semantics { selected = active }
                        .testTag("pick_session_$index").padding(start = 14.dp, top = 12.dp, bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(if (active) Icons.Default.CheckCircle else Icons.Default.Terminal, if (active) tr("Sesi aktif", "Active session") else null,
                            tint = if (active) ShellAccent else ShellMuted, modifier = Modifier.size(21.dp))
                        Column(Modifier.weight(1f)) {
                            Text(title, color = ShellInk, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold,
                                maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(detail, color = if (active) ShellInk else ShellMuted, fontSize = 12.sp, lineHeight = 17.sp,
                                maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    IconButton(onClick = { onRename(item) }) {
                        Icon(Icons.Default.Edit, tr("Ubah nama $title", "Rename $title"), tint = ShellMuted, modifier = Modifier.size(19.dp))
                    }
                    IconButton(onClick = { onClose(item) }) {
                        Icon(Icons.Default.Close, tr("Tutup $title", "Close $title"), tint = ShellInk, modifier = Modifier.size(21.dp))
                    }
                }
            }
        }
        Spacer(Modifier.height(2.dp))
        Button(onClick = onAdd, enabled = sessions.size < 5, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = RoundedCornerShape(14.dp)) {
            if (sessions.size < 5) {
                Icon(Icons.Default.Add, null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(6.dp))
            }
            Text(if (sessions.size < 5) tr("Tambah sesi", "Add session") else tr("Maksimal lima sesi", "Maximum five sessions"), fontWeight = FontWeight.Bold)
        }
        if (activeState is TerminalConnectionState.Connected || activeState is TerminalConnectionState.Connecting) {
            TextButton(onClick = onDisconnect, modifier = Modifier.fillMaxWidth().testTag("disconnect_ssh_button")) {
                Text(tr("Putuskan sesi aktif", "Disconnect active session"), color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
internal fun TerminalMenuRow(icon: ImageVector, label: String, modifier: Modifier = Modifier, danger: Boolean = false, onSelect: () -> Unit) {
    val color = if (danger) MaterialTheme.colorScheme.error else ShellInk
    val accent = when {
        danger -> color
        icon == Icons.Default.ClearAll -> ShellTheme.tertiary
        else -> ShellAccent
    }
    Row(modifier.fillMaxWidth().springPress().clip(FieldShape)
        .background(if (danger) color.copy(alpha = .09f) else ShellKey)
        .clickable(onClick = onSelect).heightIn(min = 52.dp).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(34.dp).background(accent.copy(alpha = .11f), RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = accent, modifier = Modifier.size(19.dp))
        }
        Text(label, Modifier.weight(1f), color = color, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        if (icon == Icons.Default.Terminal || icon == Icons.Default.Edit || icon == Icons.Default.Tune)
            Icon(Icons.Default.ChevronRight, null, tint = ShellMuted, modifier = Modifier.size(18.dp))
    }
}
