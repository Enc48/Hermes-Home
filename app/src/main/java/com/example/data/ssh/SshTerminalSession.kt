package com.example.data.ssh

import com.example.data.model.ServerConfig
import com.jcraft.jsch.ChannelShell
import com.jcraft.jsch.JSch
import com.jcraft.jsch.Session
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay

class SshTerminalSession(
    val id: String = UUID.randomUUID().toString(),
    initialTitle: String = "bash",
    private val coroutineScope: CoroutineScope,
    private val onConnectionRequested: () -> Unit = {}
) {
    private val _title = MutableStateFlow(initialTitle)
    val title: StateFlow<String> = _title.asStateFlow()
    var lastConfig: ServerConfig? = null
        private set

    internal suspend fun containers(): List<DockerContainer> {
        val current = checkNotNull(session)
        val snapshot = readContainers(current)
        check(current === session && current.isConnected)
        return snapshot
    }

    internal suspend fun metrics(): ServerMetrics {
        val current = checkNotNull(session) // Local and disconnected sessions have no SSH transport.
        val snapshot = readServerMetrics(current)
        check(current === session && current.isConnected)
        return snapshot
    }

    private val recentIds = MutableStateFlow(emptyList<String>())
    internal val recentSnippetIds = recentIds.asStateFlow()
    internal fun rememberSnippet(id: String) {
        recentIds.value = (listOf(id) + recentIds.value.filterNot { it == id }).take(8)
    }

    fun setTitle(newTitle: String) {
        _title.value = newTitle
    }

    @Volatile private var session: Session? = null
    @Volatile private var channel: ChannelShell? = null
    @Volatile private var outputStream: OutputStream? = null
    private var readJob: Job? = null

    private val _connectionState = MutableStateFlow<TerminalConnectionState>(TerminalConnectionState.Disconnected)
    val connectionState: StateFlow<TerminalConnectionState> = _connectionState.asStateFlow()

    val engine by lazy { TerminalEngine(::sendRawBytes) }
    private val _revision = MutableStateFlow(0L)
    val revision = _revision.asStateFlow()
    private var resizeJob: Job? = null
    private var connectJob: Job? = null
    private var reconnectJob: Job? = null
    @Volatile private var keepConnected = false
    private val _reconnectAttempt = MutableStateFlow(0)
    val reconnectAttempt = _reconnectAttempt.asStateFlow()
    private val generation = java.util.concurrent.atomic.AtomicLong()
    @Volatile private var columns = 80
    @Volatile private var rows = 24
    private data class Input(val generation: Long, val bytes: ByteArray)
    private val pendingInput = Channel<Input>(Channel.UNLIMITED)
    private val inputJob = coroutineScope.launch(Dispatchers.IO) {
        for (input in pendingInput) {
            if (input.generation != generation.get()) continue
            try {
                val device = localPty
                val remote = outputStream
                if (input.generation != generation.get()) continue
                if (device != null) device.write(input.bytes)
                else remote?.let { out -> out.write(input.bytes); out.flush() }
            } catch (e: Exception) {
                synchronized(this@SshTerminalSession) {
                    if (input.generation != generation.get()) return@synchronized
                    _connectionState.value = TerminalConnectionState.Error("Gagal mengirim input: ${e.message}")
                    disconnectInternal()
                    lastConfig?.let { if (SshConnectionPolicy.canRetry(e)) scheduleReconnect(it, 1) }
                }
            }
        }
    }
    // Preserve the final bytes on EOF, but discard an old shell's queued output after reopening.
    private data class Output(val bytes: ByteArray, val localRun: Long)
    @Volatile private var localRun = 0L
    private val pendingOutput = Channel<Output>(64)
    private fun render(output: Output) = synchronized(engine.lock) {
        if (output.localRun == localRun) engine.append(output.bytes)
    }
    private val outputJob by lazy { coroutineScope.launch(Dispatchers.Default) {
        for (first in pendingOutput) {
            delay(8)
            render(first)
            // Bound each batch so a continuous producer cannot starve drawing or resizing.
            for (index in 1..63) {
                val next = pendingOutput.tryReceive().getOrNull() ?: break
                render(next)
            }
            _isInteractiveMode.value = synchronized(engine.lock) { engine.emulator.isAlternateBufferActive }
            _revision.value++
        }
    } }

    fun resize(columns: Int, rows: Int) {
        val cols = columns.coerceIn(20, 240)
        val lines = rows.coerceIn(4, 120)
        resizeJob?.cancel()
        if (cols == this.columns && lines == this.rows) return
        resizeJob = coroutineScope.launch(Dispatchers.IO) {
            delay(100)
            this@SshTerminalSession.columns = cols
            this@SshTerminalSession.rows = lines
            engine.resize(cols, lines)
            _revision.value++
            localPty?.resize(cols, lines)
            try { channel?.setPtySize(cols, lines, 0, 0) } catch (_: Exception) { }
        }
    }

    private val _isInteractiveMode = MutableStateFlow(false)
    val isInteractiveMode: StateFlow<Boolean> = _isInteractiveMode.asStateFlow()

    @Volatile internal var isLocal = false
        private set
    @Volatile private var localPty: LocalPty? = null
    internal val isNewSession get() = lastConfig == null && !isLocal

    init {
        outputJob.start()
    }

    fun connect(config: ServerConfig) {
        if (isLocal) return // A phone tab never changes into an SSH destination.
        if (_connectionState.value is TerminalConnectionState.Connected ||
            (_connectionState.value is TerminalConnectionState.Connecting && _reconnectAttempt.value == 0)) return
        reconnectJob?.cancel()
        keepConnected = true
        openConnection(config, 0)
    }

    private fun openConnection(config: ServerConfig, attempt: Int) {
        if (!config.isSshConfigured) {
            _connectionState.value = TerminalConnectionState.Error(
                "Konfigurasi SSH belum lengkap. Buka tab Settings untuk mengisi Host, User, dan Password."
            )
            appendOutput("\u001B[31m[ERROR] SSH credentials missing in Settings.\u001B[0m\n")
            return
        }

        if (lastConfig != config) recentIds.value = emptyList()
        lastConfig = config
        _reconnectAttempt.value = attempt
        _connectionState.value = TerminalConnectionState.Connecting
        onConnectionRequested()
        appendOutput("\u001B[33mConnecting to ${config.sshUser}@${config.sshHost}:${config.sshPort}...\u001B[0m\n")

        disconnectInternal()
        val token = generation.get()
        connectJob = coroutineScope.launch(Dispatchers.IO) {
            var newSession: Session? = null
            try {
                val jsch = JSch()
                val trust = com.example.data.security.SshTrust.configure(jsch)
                newSession = jsch.getSession(config.sshUser, config.sshHost, config.sshPort)
                newSession.setPassword(config.sshPassword)
                newSession.userInfo = trust
                newSession.setConfig("StrictHostKeyChecking", "ask")
                newSession.setConfig("PreferredAuthentications", "password,keyboard-interactive")
                SshConnectionPolicy.configure(newSession)
                newSession.connect(15000)

                val newChannel = newSession.openChannel("shell") as ChannelShell
                newChannel.setPtyType("xterm-256color", columns, rows, 0, 0)
                // JSch's channel streams must be created before connect so its packet reader
                // is attached before the shell request starts sending the greeting.
                val newInput: InputStream = newChannel.inputStream
                val newOutput: OutputStream = newChannel.outputStream
                newChannel.connect(10000)
                synchronized(this@SshTerminalSession) {
                    if (generation.get() != token) {
                        newSession.disconnect()
                        return@launch
                    }
                    session = newSession
                    channel = newChannel
                    outputStream = newOutput
                }

                withContext(Dispatchers.Main) {
                    if (generation.get() == token) {
                        _reconnectAttempt.value = 0
                        _connectionState.value = TerminalConnectionState.Connected(config.sshHost, config.sshUser)
                    }
                }

                val outputReader = coroutineScope.launch(Dispatchers.IO) {
                    val bytes = ByteArray(8192)
                    try {
                        while (isActive && generation.get() == token) {
                            val count = newInput.read(bytes)
                            if (count < 0) break
                            pendingOutput.send(Output(bytes.copyOf(count), 0L))
                        }
                    } catch (_: Exception) { }
                }
                readJob = coroutineScope.launch(Dispatchers.IO) {
                    outputReader.join()
                    delay(100)
                    synchronized(this@SshTerminalSession) {
                        if (generation.get() == token) {
                            _connectionState.value = TerminalConnectionState.Disconnected
                            appendOutput("\n[DISCONNECTED] Server menutup sesi (exit ${newChannel.exitStatus}).\n")
                            disconnectInternal()
                            if (newChannel.exitStatus < 0) scheduleReconnect(config, 1)
                        }
                    }
                }
            } catch (e: Exception) {
                newSession?.disconnect()
                if (generation.get() != token || e is kotlinx.coroutines.CancellationException) return@launch
                withContext(Dispatchers.Main) {
                    val errMsg = e.localizedMessage ?: "Unknown SSH connection error"
                    _connectionState.value = TerminalConnectionState.Error(errMsg)
                    appendOutput("\u001B[31m[CONNECTION FAILED] $errMsg\u001B[0m\n")
                    appendOutput("\u001B[90mPeriksa jaringan dan alamat host.\u001B[0m\n")
                }
                disconnectInternal()
                if (SshConnectionPolicy.canRetry(e)) scheduleReconnect(config, attempt + 1)
            }
        }
    }

    @Synchronized internal fun startLocal(home: java.io.File, factory: (java.io.File, Int, Int) -> LocalPty) {
        if (lastConfig != null || _connectionState.value is TerminalConnectionState.Connected ||
            _connectionState.value is TerminalConnectionState.Connecting) return
        disconnectInternal()
        val token = generation.get()
        keepConnected = false
        reconnectJob?.cancel()
        isLocal = true
        localRun = token
        recentIds.value = emptyList()
        _connectionState.value = TerminalConnectionState.Connecting
        onConnectionRequested()
        clearBuffer()
        appendOutput("\u001b[94mHermes Home\u001b[0m  /  Android sh\n\n")
        readJob = coroutineScope.launch(Dispatchers.IO) {
            var failure: Throwable? = null
            try {
                factory(home, columns, rows).use { device ->
                    synchronized(this@SshTerminalSession) {
                        if (generation.get() != token) return@launch
                        localPty = device
                        device.resize(columns, rows)
                        _connectionState.value = TerminalConnectionState.Connected("android", "phone")
                    }
                    val buffer = ByteArray(8192)
                    while (isActive && generation.get() == token) {
                        val count = device.read(buffer)
                        if (count < 0) break
                        if (count > 0 && generation.get() == token) pendingOutput.send(Output(buffer.copyOf(count), token))
                    }
                }
            } catch (cancel: kotlinx.coroutines.CancellationException) {
                throw cancel
            } catch (error: Exception) {
                failure = error
            } catch (error: LinkageError) {
                failure = error
            } finally {
                synchronized(this@SshTerminalSession) {
                    if (generation.compareAndSet(token, token + 1)) {
                        localPty = null
                        readJob = null
                        if (failure == null) {
                            _connectionState.value = TerminalConnectionState.Disconnected
                            appendOutput("\n[Android shell closed]\n")
                        } else {
                            val message = "Terminal HP: ${failure.message ?: "PTY unavailable"}"
                            _connectionState.value = TerminalConnectionState.Error(message)
                            appendOutput("\n$message\n")
                        }
                    }
                }
            }
        }
    }

    fun sendCommand(command: String) {
        if (!isLocal) {
            val firstWord = command.trim().substringBefore(' ')
            if (firstWord.length in 2..12) _title.value = firstWord
        }
        if (localPty != null || channel?.isConnected == true) sendRawBytes((command + "\r").toByteArray())
        else appendOutput("\n[Terminal disconnected]\n")
    }

    fun sendRawBytes(bytes: ByteArray) {
        val token = generation.get()
        if (localPty != null || (outputStream != null && channel?.isConnected == true)) {
            pendingInput.trySend(Input(token, bytes))
        }
    }

    fun sendKeyUp() = sendRawBytes(byteArrayOf(0x1B, '['.code.toByte(), 'A'.code.toByte()))
    fun sendKeyDown() = sendRawBytes(byteArrayOf(0x1B, '['.code.toByte(), 'B'.code.toByte()))
    fun sendKeyRight() = sendRawBytes(byteArrayOf(0x1B, '['.code.toByte(), 'C'.code.toByte()))
    fun sendKeyLeft() = sendRawBytes(byteArrayOf(0x1B, '['.code.toByte(), 'D'.code.toByte()))
    fun sendKeyEsc() = sendRawBytes(byteArrayOf(0x1B))
    fun sendKeyTab() = sendRawBytes(byteArrayOf(0x09))
    fun sendKeyEnter() = sendRawBytes(byteArrayOf(0x0D)) // Enter (\r, Carriage Return)
    fun sendKeyCtrlC() = sendRawBytes(byteArrayOf(0x03)) // Ctrl+C (Interrupt)
    fun sendKeyCtrlO() = sendRawBytes(byteArrayOf(0x0F)) // Ctrl+O (Nano Write Out / Save)
    fun sendKeyCtrlX() = sendRawBytes(byteArrayOf(0x18)) // Ctrl+X (Nano Exit)
    fun sendKeyAlt() = sendRawBytes(byteArrayOf(0x1B, 0x1B))

    fun sendKeyCtrl(char: Char) {
        val upper = char.uppercaseChar()
        if (upper in 'A'..'Z') {
            val byteVal = (upper.code - 64).toByte()
            sendRawBytes(byteArrayOf(byteVal))
        }
    }

    fun clearBuffer() {
        engine.clear()
        _revision.value++
        _isInteractiveMode.value = false
    }

    private fun appendOutput(newText: String) {
        pendingOutput.trySend(Output(newText.replace("\n", "\r\n").toByteArray(Charsets.UTF_8), localRun))
    }

    fun disconnect() {
        keepConnected = false
        reconnectJob?.cancel()
        _reconnectAttempt.value = 0
        disconnectInternal()
        _connectionState.value = TerminalConnectionState.Disconnected
        if (isLocal) appendOutput("\n[Android shell closed]\n")
        else appendOutput("\n\u001B[33m[DISCONNECTED] Sesi SSH dihentikan oleh pengguna.\u001B[0m\n")
    }

    private fun scheduleReconnect(config: ServerConfig, attempt: Int) {
        if (!keepConnected) return
        val wait = SshConnectionPolicy.retryDelay(attempt) ?: return
        _reconnectAttempt.value = attempt
        _connectionState.value = TerminalConnectionState.Connecting
        appendOutput("\n[SSH] Menghubungkan ulang ($attempt/6)…\n")
        reconnectJob = coroutineScope.launch {
            delay(wait)
            if (keepConnected) openConnection(config, attempt)
        }
    }

    @Synchronized private fun disconnectInternal() {
        generation.incrementAndGet()
        connectJob?.cancel()
        connectJob = null
        localPty = null // The reader releases the PTY in use{} after its bounded read returns.
        readJob?.cancel()
        readJob = null
        try {
            channel?.disconnect()
        } catch (_: Exception) {}
        channel = null
        outputStream = null

        try {
            session?.disconnect()
        } catch (_: Exception) {}
        session = null
    }

    fun destroy() {
        keepConnected = false
        reconnectJob?.cancel()
        resizeJob?.cancel()
        disconnectInternal()
        pendingOutput.close()
        outputJob.cancel()
        pendingInput.close()
        inputJob.cancel()
    }
}
