package com.example.data.ssh

import com.example.data.model.ServerConfig
import com.jcraft.jsch.ChannelExec
import com.jcraft.jsch.JSch
import com.jcraft.jsch.Session
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext

@OptIn(ExperimentalCoroutinesApi::class)
class SshTerminalManager(
    externalScope: CoroutineScope? = null,
    private val onConnectionRequested: () -> Unit = {}
) {
    private val coroutineScope = externalScope ?: CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.IO)

    private val _sessions = MutableStateFlow<List<SshTerminalSession>>(emptyList())
    val sessions: StateFlow<List<SshTerminalSession>> = _sessions.asStateFlow()

    private val _activeSessionIndex = MutableStateFlow(0)
    val activeSessionIndex: StateFlow<Int> = _activeSessionIndex.asStateFlow()

    private val _activeSession = MutableStateFlow<SshTerminalSession>(
        SshTerminalSession(initialTitle = "bash 1", coroutineScope = coroutineScope, onConnectionRequested = onConnectionRequested)
    )
    val activeSession: StateFlow<SshTerminalSession> = _activeSession.asStateFlow()

    init {
        val firstSession = _activeSession.value
        _sessions.value = listOf(firstSession)
        _activeSession.value = firstSession
    }

    // Delegated state flows to active session for transparent backward-compatibility
    val connectionState: StateFlow<TerminalConnectionState> = _activeSession
        .flatMapLatest { it.connectionState }
        .stateIn(coroutineScope, SharingStarted.Eagerly, TerminalConnectionState.Disconnected)

    val isInteractiveMode: StateFlow<Boolean> = _activeSession
        .flatMapLatest { it.isInteractiveMode }
        .stateIn(coroutineScope, SharingStarted.Eagerly, false)

    fun createSession(config: ServerConfig? = null, title: String? = null): SshTerminalSession {
        val currentList = _sessions.value
        if (currentList.size >= 5) {
            return _activeSession.value
        }
        if (currentList.isEmpty()) _activeSession.value.destroy()
        val sessionNum = currentList.size + 1
        val newTitle = title ?: "bash $sessionNum"
        val newSession = SshTerminalSession(initialTitle = newTitle, coroutineScope = coroutineScope, onConnectionRequested = onConnectionRequested)
        
        val updated = currentList + newSession
        _sessions.value = updated
        val newIndex = updated.lastIndex
        _activeSessionIndex.value = newIndex
        _activeSession.value = newSession

        if (config != null && config.isSshConfigured) {
            newSession.connect(config)
        }
        return newSession
    }

    fun selectSession(index: Int) {
        val list = _sessions.value
        if (index in list.indices) {
            _activeSessionIndex.value = index
            _activeSession.value = list[index]
        }
    }

    fun closeSession(index: Int) {
        val list = _sessions.value
        if (index in list.indices) {
            val closingSession = list[index]
            closingSession.destroy()

            if (list.size == 1) {
                val fresh = SshTerminalSession(initialTitle = "Terminal", coroutineScope = coroutineScope)
                _sessions.value = emptyList()
                _activeSessionIndex.value = 0
                _activeSession.value = fresh
                return
            }

            val updated = list.toMutableList()
            updated.removeAt(index)
            _sessions.value = updated

            val retained = updated.indexOfFirst { it.id == _activeSession.value.id }
            val newIndex = if (retained >= 0) retained else (index - 1).coerceIn(0, updated.lastIndex)
            _activeSessionIndex.value = newIndex
            _activeSession.value = updated[newIndex]
        }
    }

    // Forwarding functions to active session
    fun ensureActiveSession(): SshTerminalSession =
        if (_sessions.value.isEmpty()) createSession() else _activeSession.value

    fun connect(config: ServerConfig) {
        ensureActiveSession().connect(config)
    }

    fun disconnect() {
        _activeSession.value.disconnect()
    }

    fun disconnectAll() {
        _sessions.value.forEach { tab ->
            val state = tab.connectionState.value
            if (state is TerminalConnectionState.Connected || state is TerminalConnectionState.Connecting) tab.disconnect()
        }
    }

    fun onHostConnectionRequested() { onConnectionRequested() }

    fun destroy() {
        _sessions.value.forEach { it.destroy() }
        if (_sessions.value.isEmpty()) _activeSession.value.destroy()
    }

    internal var localFactory: (java.io.File, Int, Int) -> LocalPty = ::PhonePty

    internal fun startLocal(home: java.io.File) {
        ensureActiveSession().startLocal(home, localFactory)
    }

    fun sendCommand(command: String) {
        ensureActiveSession().sendCommand(command)
    }

    fun sendRawBytes(bytes: ByteArray) {
        _activeSession.value.sendRawBytes(bytes)
    }

    fun sendKeyUp() = _activeSession.value.sendKeyUp()
    fun sendKeyDown() = _activeSession.value.sendKeyDown()
    fun sendKeyRight() = _activeSession.value.sendKeyRight()
    fun sendKeyLeft() = _activeSession.value.sendKeyLeft()
    fun sendKeyEsc() = _activeSession.value.sendKeyEsc()
    fun sendKeyTab() = _activeSession.value.sendKeyTab()
    fun sendKeyEnter() = _activeSession.value.sendKeyEnter()
    fun sendKeyCtrlC() = _activeSession.value.sendKeyCtrlC()
    fun sendKeyCtrlO() = _activeSession.value.sendKeyCtrlO()
    fun sendKeyCtrlX() = _activeSession.value.sendKeyCtrlX()
    fun sendKeyAlt() = _activeSession.value.sendKeyAlt()
    fun sendKeyCtrl(char: Char) = _activeSession.value.sendKeyCtrl(char)

    fun clearBuffer() {
        _activeSession.value.clearBuffer()
    }

    /**
     * Executes a single command on the remote server via SSH ChannelExec
     * and captures full stdout/stderr text output.
     * Also writes into active session buffer for transparency.
     */
    suspend fun executeCommand(config: ServerConfig, command: String): Result<String> = withContext(Dispatchers.IO) {
        val trimmedCmd = command.trim()
        if (trimmedCmd.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Perintah bash kosong"))
        }

        if (!config.isSshConfigured) {
            return@withContext Result.failure(IllegalStateException("Atur koneksi SSH terlebih dahulu."))
        }

        var execSession: Session? = null
        var execChannel: ChannelExec? = null

        try {
            val jsch = JSch()
            val trust = com.example.data.security.SshTrust.configure(jsch)
            execSession = jsch.getSession(config.sshUser, config.sshHost, config.sshPort).apply {
                setPassword(config.sshPassword)
                userInfo = trust
                setConfig("StrictHostKeyChecking", "ask")
                setConfig("PreferredAuthentications", "password,keyboard-interactive")
                connect(10000)
            }

            execChannel = (execSession.openChannel("exec") as ChannelExec).apply {
                setCommand(trimmedCmd)
                inputStream = null
                setErrStream(null)
            }

            val stdoutStream = execChannel.inputStream
            val stderrStream = execChannel.errStream

            execChannel.connect(10000)

            val output = StringBuilder()
            val buffer = ByteArray(2048)
            val startTime = System.currentTimeMillis()

            while (!execChannel.isClosed && System.currentTimeMillis() - startTime < 30000) {
                while (stdoutStream.available() > 0) {
                    val len = stdoutStream.read(buffer)
                    if (len > 0) output.append(String(buffer, 0, len, Charsets.UTF_8))
                }
                while (stderrStream.available() > 0) {
                    val len = stderrStream.read(buffer)
                    if (len > 0) output.append(String(buffer, 0, len, Charsets.UTF_8))
                }
                if (execChannel.isClosed) break
                Thread.sleep(80)
            }

            // Flush remaining data
            while (stdoutStream.available() > 0) {
                val len = stdoutStream.read(buffer)
                if (len > 0) output.append(String(buffer, 0, len, Charsets.UTF_8))
            }
            while (stderrStream.available() > 0) {
                val len = stderrStream.read(buffer)
                if (len > 0) output.append(String(buffer, 0, len, Charsets.UTF_8))
            }

            val resultStr = output.toString().trim()
            val exitCode = execChannel.exitStatus
            val finalOutput = if (resultStr.isNotBlank()) {
                resultStr
            } else if (exitCode == 0) {
                "OK (Perintah selesai dengan exit code 0 tanpa output teks)"
            } else {
                "Exit code $exitCode"
            }

            Result.success(finalOutput)
        } catch (e: Exception) {
            Result.failure(Exception("Gagal eksekusi SSH di ${config.sshHost}: ${e.localizedMessage}"))
        } finally {
            try { execChannel?.disconnect() } catch (_: Exception) {}
            try { execSession?.disconnect() } catch (_: Exception) {}
        }
    }
}
