package com.example.data.ssh

import com.jcraft.jsch.ChannelExec
import com.jcraft.jsch.Session
import java.io.ByteArrayOutputStream
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

internal data class Capacity(val usedKiB: Long, val totalKiB: Long) {
    val fraction get() = usedKiB.toFloat() / totalKiB
}

internal data class ServerMetrics(
    val cpu: Float?, val memory: Capacity?, val root: Capacity?, val uptimeSeconds: Long?
)

// Static Linux probe. No user input, shell history, PTY output or elevated privileges.
internal const val METRICS_COMMAND = """export LC_ALL=C
head -n 1 /proc/stat
awk '/^MemTotal:|^MemAvailable:/ {print ${'$'}1, ${'$'}2}' /proc/meminfo
awk '{print "uptime", ${'$'}1}' /proc/uptime
df -Pk / | awk 'END {print "disk", ${'$'}2, ${'$'}3}'
sleep 1
head -n 1 /proc/stat"""

internal fun parseMetrics(output: String): ServerMetrics {
    val rows = output.lineSequence().map { it.trim().split(Regex("\\s+")) }.toList()
    fun number(name: String, index: Int = 1) = rows.firstOrNull { it.first() == name }?.getOrNull(index)
    fun capacity(total: Long?, used: Long?) = if (total != null && total > 0 && used != null && used in 0..total)
        Capacity(used, total) else null
    val total = number("MemTotal:")?.toLongOrNull()
    val available = number("MemAvailable:")?.toLongOrNull()
    val cpuTicks = rows.filter { it.first() == "cpu" }.mapNotNull { row ->
        // The guest counters are already included in user/nice. Idle includes iowait.
        val ticks = row.drop(1).take(8).map { it.toLongOrNull()?.takeIf { n -> n >= 0 } ?: return@mapNotNull null }
        if (ticks.size < 4) null else ticks.sum() to (ticks[3] + ticks.getOrElse(4) { 0L })
    }
    val cpu = if (cpuTicks.size == 2) {
        val elapsed = cpuTicks.last().first - cpuTicks.first().first
        val idle = cpuTicks.last().second - cpuTicks.first().second
        if (elapsed > 0 && idle in 0..elapsed) 1f - idle.toFloat() / elapsed else null
    } else null
    val memory = capacity(total, if (total != null && available != null) total - available else null)
    val disk = capacity(number("disk")?.toLongOrNull(), number("disk", 2)?.toLongOrNull())
    val uptime = number("uptime")?.substringBefore('.')?.toLongOrNull()?.takeIf { it >= 0 }
    if (cpu == null && memory == null && disk == null && uptime == null) throw IOException("No Linux metrics")
    return ServerMetrics(cpu, memory, disk, uptime)
}

internal data class DockerContainer(val name: String, val image: String, val state: String)

internal const val DOCKER_COMMAND = "docker ps --all --format '{{.Names}}|{{.Image}}|{{.State}}'"

internal fun parseContainers(output: String): List<DockerContainer> = output.lineSequence()
    .filter { it.isNotBlank() }
    .map { line ->
        val fields = line.split('|')
        if (fields.size != 3 || fields.any { it.isBlank() || it.any(Char::isISOControl) }) {
            throw IOException("Invalid container listing")
        }
        DockerContainer(fields[0], fields[1], fields[2])
    }.sortedBy { it.name.lowercase() }.toList()

internal suspend fun readServerMetrics(session: Session): ServerMetrics =
    parseMetrics(readProbe(session, METRICS_COMMAND, 8192))

internal suspend fun readContainers(session: Session): List<DockerContainer> = withContext(Dispatchers.IO) {
    parseContainers(readProbe(session, DOCKER_COMMAND, 128 * 1024))
}

internal const val TMUX_VERSION_COMMAND = "tmux -V"

internal suspend fun supportsTmux(session: Session): Boolean =
    readProbe(session, TMUX_VERSION_COMMAND, 1024).lineSequence().any { it.startsWith("tmux ") }

internal suspend fun readTmuxHistory(session: Session, target: TmuxTarget): List<String> = withContext(Dispatchers.IO) {
    // Exact session, current window and active pane. No shell input, mouse setting or paste buffer.
    val command = "tmux capture-pane -p -S -1000 -t '=${target.name}:'"
    readProbe(session, command, 512 * 1024, requireSuccess = true).trimEnd('\n', '\r')
        .lineSequence().take(2048).map { it.take(4096) }.toList().asReversed()
}

private suspend fun readProbe(session: Session, command: String, limit: Int, requireSuccess: Boolean = false): String = withContext(Dispatchers.IO) {
    val channel = session.openChannel("exec") as ChannelExec
    try {
        channel.setCommand(command)
        val input = channel.inputStream
        channel.connect(5_000)
        val bytes = ByteArrayOutputStream()
        val buffer = ByteArray(1024)
        withTimeoutOrNull(8_000) {
            while (true) {
                if (input.available() > 0) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    if (bytes.size() + n > limit) throw IOException("Probe response too large")
                    bytes.write(buffer, 0, n)
                } else if (channel.isClosed) break else delay(50)
            }
            // An empty successful list is different from a missing CLI or denied socket.
            if (requireSuccess && channel.exitStatus != 0) throw IOException("History unavailable")
            if (command == DOCKER_COMMAND && channel.exitStatus != 0) throw IOException("Docker unavailable")
            if (command == TMUX_VERSION_COMMAND) {
                if (channel.exitStatus < 0) throw IOException("SSH closed before tmux returned a status")
                if (channel.exitStatus != 0) return@withTimeoutOrNull ""
            }
            bytes.toString("UTF-8")
        } ?: throw IOException("Probe timed out")
    } finally {
        channel.disconnect()
    }
}
