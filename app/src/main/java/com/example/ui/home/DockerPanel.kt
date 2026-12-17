package com.example.ui.home

import androidx.compose.foundation.background
import com.example.ui.components.*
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

@Composable
internal fun DockerPanel(session: SshTerminalSession, refresh: Int, active: Boolean) {
    val owner = LocalLifecycleOwner.current
    var containers by remember { mutableStateOf<List<DockerContainer>?>(null) }
    var failed by remember { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }
    var sampledAt by remember { mutableStateOf(0L) }
    var handled by remember { mutableStateOf(refresh to retry) }
    // Independent of the Linux sample. Missing Docker or restricted permissions leave metrics intact.
    LaunchedEffect(session, owner, refresh, retry, active) {
        if (!active) return@LaunchedEffect
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            if (handled == (refresh to retry)) {
                val age = System.currentTimeMillis() - sampledAt
                delay(if (containers != null && age in 0L..30_000L) 30_000L - age else 250L)
            }
            handled = refresh to retry
            while (true) {
                failed = false
                try {
                    containers = session.containers()
                    sampledAt = System.currentTimeMillis()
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
    if (showAll) FixedListDialog(onDismiss = { showAll = false }) {
        Column(Modifier.fillMaxWidth().testTag("docker_list")) {
            Row(Modifier.padding(start = 14.dp).testTag("docker_header"), verticalAlignment = Alignment.CenterVertically) {
                CompanionArt(Pal.Server, Modifier.size(56.dp))
                Column(Modifier.weight(1f).padding(horizontal = 10.dp, vertical = 12.dp)) {
                    Text("Docker · $total", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    if (containers != null) Text(tr("$running aktif · ${total - running} tidak aktif",
                        "$running running · ${total - running} not running"), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                }
                IconButton({ showAll = false }) { Icon(Icons.Default.Close, tr("Tutup", "Close"), tint = com.example.ui.components.Coral) }
            }
            LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false).testTag("docker_rows"),
                overscrollEffect = null, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (failed) item { Text(tr("Docker tidak bisa dibaca. Cek layanan dan izin akun SSH.",
                    "Docker unavailable. Check the service and SSH account permissions."), Modifier.padding(16.dp)) }
                else if (containers != null && containers.isEmpty()) item { Text(caption, Modifier.padding(16.dp)) }
                else itemsIndexed(containers.orEmpty()) { _, container -> ContainerRow(container) }
            }
        }
    }
}

@Composable
private fun ContainerRow(item: DockerContainer) {
    val colors = MaterialTheme.colorScheme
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
        "running" -> Mint
        "restarting", "paused" -> Gold
        "dead" -> colors.error
        else -> colors.onSurfaceVariant
    }
    Column(Modifier.fillMaxWidth().background(colors.background, FieldShape).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Default.ViewInAr, null, Modifier.size(18.dp), tint = colors.primary)
            Text(item.name, Modifier.weight(1f), fontSize = 15.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold)
            Row(Modifier.background(tint.copy(alpha = .10f), FieldShape).padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(when (item.state) {
                    "running" -> Icons.Default.PlayCircle
                    "restarting" -> Icons.Default.Refresh
                    "paused" -> Icons.Default.PauseCircle
                    else -> Icons.Default.StopCircle
                }, null, Modifier.size(14.dp), tint = tint)
                Text(caption, color = colors.onSurface, style = MaterialTheme.typography.labelMedium, modifier = Modifier.widthIn(max = 90.dp))
            }
        }
        Text(item.image, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, softWrap = true)
    }
}
