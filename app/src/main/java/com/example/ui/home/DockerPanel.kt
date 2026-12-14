package com.example.ui.home

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.example.data.ssh.DockerContainer
import com.example.data.ssh.SshTerminalSession
import com.example.ui.i18n.tr
import com.example.ui.theme.TerminalGreen
import com.example.ui.theme.TerminalYellow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

@Composable
internal fun DockerPanel(session: SshTerminalSession, refresh: Int) {
    val owner = LocalLifecycleOwner.current
    var containers by remember { mutableStateOf<List<DockerContainer>?>(null) }
    var failed by remember { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }
    // Independent of the Linux sample. Missing Docker or restricted permissions leave metrics intact.
    LaunchedEffect(session, owner, refresh, retry) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                failed = false
                try {
                    containers = session.containers()
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (_: Exception) {
                    containers = null
                    failed = true
                    break
                }
                delay(30_000)
            }
        }
    }
    DockerOverview(containers, failed) { retry++ }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DockerOverview(containers: List<DockerContainer>?, failed: Boolean, onRetry: () -> Unit) {
    var showAll by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    val total = containers?.size ?: 0
    val running = containers?.count { it.state == "running" } ?: 0
    val caption = when {
        failed -> tr("Gagal · Coba lagi", "Unavailable · Retry")
        containers == null -> tr("Memuat…", "Loading…")
        total == 0 -> tr("Belum ada container.", "No containers yet.")
        else -> tr("Container aktif", "Running containers")
    }
    MetricTile(Icons.Default.ViewInAr, "Docker", if (total > 0) "$running/$total" else if (containers != null) "0" else "—", caption,
        if (failed) "docker_retry" else "docker_all", when {
            failed -> onRetry
            total > 0 -> ({ showAll = true })
            else -> null
        }) {
        if (total in 1..9) {
            val track = colors.surfaceContainerHighest
            Canvas(Modifier.size(30.dp, 24.dp)) {
                repeat(total) { i ->
                    val x = size.width * (i % 3 + .5f) / 3
                    val y = center.y + (i / 3 - (total - 1) / 3 / 2f) * 8.dp.toPx()
                    drawCircle(if (i < running) colors.primary else track, 2.5.dp.toPx(), Offset(x, y))
                }
            }
        }
    }
    if (showAll) com.example.ui.components.FixedListDialog(onDismiss = { showAll = false }) {
        Column(Modifier.fillMaxWidth().testTag("docker_list")) {
            Row(Modifier.padding(start = 14.dp).testTag("docker_header"), verticalAlignment = Alignment.CenterVertically) {
                Text("Docker · $total", Modifier.weight(1f), fontSize = 20.sp, fontWeight = FontWeight.Bold)
                IconButton({ showAll = false }) { Icon(Icons.Default.Close, tr("Tutup", "Close")) }
            }
            LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false).testTag("docker_rows"),
                overscrollEffect = null, contentPadding = PaddingValues(bottom = 12.dp)) {
                if (failed) item { Text(tr("Docker tidak bisa dibaca. Cek layanan dan izin akun SSH.",
                    "Docker unavailable. Check the service and SSH account permissions."), Modifier.padding(16.dp)) }
                else if (containers != null && containers.isEmpty()) item { Text(caption, Modifier.padding(16.dp)) }
                else itemsIndexed(containers.orEmpty()) { index, container ->
                    if (index > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = colors.outlineVariant)
                    ContainerRow(container)
                }
            }
        }
    }
}

@Composable
private fun ContainerRow(item: DockerContainer) {
    val colors = MaterialTheme.colorScheme
    val running = item.state == "running"
    val caption = when (item.state) {
        "running" -> tr("Aktif", "Running")
        "exited" -> tr("Berhenti", "Stopped")
        "dead" -> tr("Mati", "Dead")
        "paused" -> tr("Dijeda", "Paused")
        "restarting" -> tr("Mulai ulang", "Restarting")
        "created" -> tr("Dibuat", "Created")
        "removing" -> tr("Dihapus", "Removing")
        else -> item.state.take(24)
    }
    val tint = when (item.state) {
        "running" -> TerminalGreen
        "restarting", "paused" -> TerminalYellow
        "dead" -> colors.error
        else -> colors.onSurfaceVariant
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(Icons.Default.ViewInAr, null, Modifier.size(21.dp), tint = colors.primary)
        Column(Modifier.weight(1f)) {
            Text(item.name, fontSize = 15.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold,
                softWrap = true)
            Text(item.image, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant,
                softWrap = true)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Icon(if (running) Icons.Default.PlayCircle else when (item.state) {
                "restarting" -> Icons.Default.Refresh
                "paused" -> Icons.Default.PauseCircle
                else -> Icons.Default.StopCircle
            }, null, Modifier.size(14.dp), tint = tint)
            Text(caption, color = tint, style = MaterialTheme.typography.labelMedium, modifier = Modifier.widthIn(max = 96.dp))
        }
    }
}
