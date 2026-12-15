package com.example.ui.hermes

import kotlinx.coroutines.Job
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.isActive
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.Image
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.delay
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import com.example.data.model.LlmProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import com.example.data.preferences.AppPreferences
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.hermes.ChatMessage
import com.example.data.hermes.HermesApiClient
import com.example.data.hermes.HermesChatSession
import com.example.data.model.ServerConfig
import com.example.data.security.EncryptedStorage
import com.example.ui.theme.BurntOrange
import com.example.ui.theme.BurntOrangeBadgeBg
import com.example.ui.theme.NavyDarkBorder
import com.example.ui.theme.NavyDarkSurface
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.example.ui.i18n.tr
import java.util.UUID

// Keep one unsent conversation in memory while the user reads older chats.
private data class UnsentChat(val id: String, val createdAt: Long, val text: String, val upload: ChatUpload?)

@Composable
fun HermesChatScreen(
    hermesClient: HermesApiClient,
    serverConfig: ServerConfig,
    sshTerminalManager: com.example.data.ssh.SshTerminalManager? = null,
    encryptedStorage: EncryptedStorage? = null,
    onConfigUpdated: ((ServerConfig) -> Unit)? = null,
    onExecuteInTerminal: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier,
    messages: SnapshotStateList<ChatMessage> = remember { mutableStateListOf() },
    preferences: AppPreferences = AppPreferences(),
    onOpenSettings: () -> Unit = {},
    onOpenConnectionSettings: () -> Unit = onOpenSettings,
    onConfigureProvider: (LlmProvider) -> Unit = { onOpenConnectionSettings() },
    onPreferencesUpdated: (AppPreferences) -> Unit = {},
    attachment: Pair<String, String>? = null,
    onRemoveAttachment: () -> Unit = {},
    isTabActive: Boolean = true
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pendingCommand by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    val listState = rememberLazyListState()

    var inputText by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    var followReply by remember { mutableStateOf(true) }
    var pendingReply by remember { mutableStateOf<Job?>(null) }
    val isSending = pendingReply != null
    var isRunningServerCommand by remember { mutableStateOf(false) }
    var sessionLoaded by remember { mutableStateOf(false) }
    var modelPicker by remember { mutableStateOf(false) }
    var modelQuery by remember { mutableStateOf("") }
    var confirmClear by remember { mutableStateOf(false) }
    var commandMenu by remember { mutableStateOf(false) }
    var suggestCommands by remember { mutableStateOf(false) }

    var currentSessionId by remember { mutableStateOf(UUID.randomUUID().toString()) }
    var currentSessionTitle by remember { mutableStateOf("Obrolan Baru") }
    var showHistorySheet by remember { mutableStateOf(false) }
    var savedSessions by remember { mutableStateOf<List<HermesChatSession>?>(null) }
    var historyRevision by remember { mutableStateOf(0) }
    var createdAt by remember { mutableStateOf(System.currentTimeMillis()) }
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    val colors = MaterialTheme.colorScheme
    var unsent by remember { mutableStateOf<UnsentChat?>(null) }
    var picked by remember(attachment) { mutableStateOf<ChatUpload?>(null) }
    var picking by remember { mutableStateOf(false) }
    val upload = remember(attachment, picked) { attachment?.let { ChatUpload.Document(it.first, it.second) } ?: picked }
    val pick = rememberUploadPicker({ picked = it }, { picking = it })
    var replying by remember(currentSessionId) { mutableStateOf<ChatMessage?>(null) }
    var failedPhoto by remember(currentSessionId, serverConfig.hermesBaseUrl, serverConfig.hermesProvider, serverConfig.hermesModel) {
        mutableStateOf<String?>(null)
    }
    var typingId by remember(currentSessionId) { mutableStateOf<String?>(null) }
    val visibleChars = remember { mutableIntStateOf(0) }
    val busy = isSending || isRunningServerCommand || !sessionLoaded || picking
    fun jumpTo(id: String) {
        val index = messages.indexOfFirst { it.id == id }
        if (index >= 0) {
            followReply = false
            scope.launch { listState.animateScrollToItem(index) }
        }
    }
    fun removeUpload() { picked = null; onRemoveAttachment() }
    val dragging by listState.interactionSource.collectIsDraggedAsState()
    LaunchedEffect(dragging) {
        if (dragging) followReply = false
    }
    LaunchedEffect(typingId, isTabActive) {
        val id = typingId ?: return@LaunchedEffect
        val reply = messages.lastOrNull()?.takeIf { it.id == id }
        if (!isTabActive || reply == null) { typingId = null; return@LaunchedEffect }
        // The complete reply is already saved. Only animate this newly received answer.
        val size = reply.content.length
        val duration = (size.coerceAtMost(220) * 13L).coerceIn(200L, 2400L)
        val start = withFrameNanos { it }
        var shown = 0
        while (shown < size) {
            delay(30)
            val elapsed = (withFrameNanos { it } - start) / 1_000_000
            shown = (elapsed.coerceAtMost(duration) * size / duration).toInt().coerceAtLeast(1)
            if (shown < size && reply.content[shown - 1].isHighSurrogate()) shown++
            visibleChars.intValue = shown
            // Include the end spacer in the same layout pass as the growing text.
            if (followReply && !listState.isScrollInProgress) listState.requestScrollToItem(messages.size)
        }
        typingId = null
    }
    LaunchedEffect(showHistorySheet, historyRevision) {
        savedSessions = if (showHistorySheet) withContext(Dispatchers.IO) {
            encryptedStorage?.loadChatSessions().orEmpty()
        } else null
    }
    LaunchedEffect(showHistorySheet, modelPicker, isTabActive, attachment) {
        if (showHistorySheet || modelPicker || !isTabActive || attachment != null) {
            commandMenu = false
            suggestCommands = false
            if (isTabActive) focus.clearFocus()
        }
    }

    val canStartNew = !busy && messages.any { it.isSubmittedPrompt }

    fun autoSaveCurrentSession() {
        val firstPrompt = messages.firstOrNull { it.isSubmittedPrompt } ?: return
        val firstUserMsg = firstPrompt.content.trim().takeIf { it.isNotEmpty() }
        val derivedTitle = when {
            firstUserMsg != null -> {
                val clean = firstUserMsg.substringBefore('\n')
                if (clean.length > 28) clean.take(28) + "..." else clean
            }
            currentSessionTitle.isNotBlank() && currentSessionTitle != "Obrolan Baru" -> currentSessionTitle
            else -> "Obrolan Baru"
        }
        currentSessionTitle = derivedTitle
        val session = HermesChatSession(
            id = currentSessionId,
            title = derivedTitle,
            createdAt = createdAt,
            updatedAt = System.currentTimeMillis(),
            messages = messages.toList()
        )
        encryptedStorage?.saveChatSession(session)
    }

    fun handleRunOnServer(command: String) {
        if (isRunningServerCommand) return
        isRunningServerCommand = true
        scope.launch {
            Toast.makeText(context, "Mengeksekusi perintah di server via SSH...", Toast.LENGTH_SHORT).show()
            val result = sshTerminalManager?.executeCommand(serverConfig, command)
                ?: Result.failure(Exception("SSH Manager belum tersedia"))

            followReply = !listState.canScrollForward
            isRunningServerCommand = false
            result.onSuccess { output ->
                messages.add(
                    ChatMessage(
                        role = "assistant",
                        content = "**Hasil dari server**\n\nPerintah: `$command`\n\n```text\n$output\n```",
                        isServerOutput = true
                    )
                )
                autoSaveCurrentSession()
                Toast.makeText(context, "Selesai dieksekusi di server", Toast.LENGTH_SHORT).show()
            }.onFailure { err ->
                messages.add(
                    ChatMessage(
                        role = "assistant",
                        content = "Gagal mengeksekusi di server:\n${err.localizedMessage ?: "Unknown error"}",
                        isError = true,
                        isServerOutput = true
                    )
                )
                autoSaveCurrentSession()
            }
        }
    }

    fun selectSession(session: HermesChatSession) {
        showHistorySheet = false
        if (session.id == currentSessionId) return
        val openingDraft = session.messages.isEmpty()
        if (!openingDraft && messages.none { it.isSubmittedPrompt } && currentSessionTitle == "Obrolan Baru") {
            unsent = UnsentChat(currentSessionId, createdAt, inputText, upload)
        }
        val draft = if (openingDraft) unsent else null
        if (openingDraft) unsent = null
        currentSessionId = draft?.id ?: session.id
        createdAt = draft?.createdAt ?: session.createdAt
        currentSessionTitle = session.title
        encryptedStorage?.setActiveChatSessionId(if (openingDraft) "" else session.id)
        inputText = draft?.text.orEmpty()
        commandMenu = false
        suggestCommands = false
        onRemoveAttachment()
        picked = draft?.upload
        messages.clear()
        messages.addAll(session.conversation())
    }

    fun startNewChatSession() {
        if (!canStartNew || messages.none { it.isSubmittedPrompt }) return
        selectSession(HermesChatSession())
    }

    LaunchedEffect(encryptedStorage) {
        if (encryptedStorage != null) {
            val session = withContext(Dispatchers.IO) { encryptedStorage.getActiveOrLatestChatSession() }
            currentSessionId = session.id
            currentSessionTitle = session.title
            createdAt = session.createdAt
            val existing = messages.mapTo(mutableSetOf()) { it.id }
            val restored = session.conversation().filterNot { it.id in existing }
            if (session.messages.lastOrNull()?.id in existing) messages.addAll(restored)
            else messages.addAll(0, restored)
        }
        sessionLoaded = true
    }

    LaunchedEffect(currentSessionId, sessionLoaded) {
        if (sessionLoaded && messages.isNotEmpty()) listState.scrollToItem(messages.lastIndex)
    }
    LaunchedEffect(messages.lastOrNull()?.id, isSending, isRunningServerCommand) {
        if (messages.isNotEmpty() && (messages.last().role == "user" || followReply)) {
            listState.scrollToItem(if (isSending || isRunningServerCommand) messages.size else messages.lastIndex)
        }
    }

    fun copyToClipboard(text: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = ClipData.newPlainText("Hermes Response", text)
        clipboard.setPrimaryClip(clip)
        Toast.makeText(context, "Disalin ke clipboard", Toast.LENGTH_SHORT).show()
    }

    fun applyModel(updated: ServerConfig) {
        encryptedStorage?.saveConfig(updated)
        onConfigUpdated?.invoke(updated)
        modelPicker = false
        Toast.makeText(context, "${LlmProvider.fromId(updated.hermesProvider).label} · ${updated.hermesModel}", Toast.LENGTH_SHORT).show()
    }

    fun handleInteractiveAction(actionType: String?, actionValue: String) {
        when (actionType) {
            "select_profile" -> {
                val profiles = encryptedStorage?.loadProfiles() ?: emptyList()
                val target = profiles.find { it.name == actionValue }
                if (target != null) {
                    encryptedStorage?.setActiveProfileId(target.id)
                    onConfigUpdated?.invoke(target.config)
                    messages.add(ChatMessage(
                        role = "assistant",
                        content = "✅ Berhasil beralih ke profil: *${target.name}*\n• Host SSH: `${target.config.sshHost}`\n• Hermes URL: `${target.config.hermesBaseUrl}`\n• Model AI: *${target.config.hermesModel}*"
                    ))
                    autoSaveCurrentSession()
                }
            }
        }
    }

    val photoHint = tr("Pastikan model mendukung foto. Pilih ulang foto jika berganti model.",
        "Check that the model accepts photos. Select the photo again after switching models.")
    val cancelledReply = tr("Menunggu jawaban dibatalkan. Provider mungkin masih memproses pesan.",
        "Stopped waiting. The provider may still process this message.")
    fun requestReply(userMsg: ChatMessage, photo: String? = null) {
        if (pendingReply != null) return
        failedPhoto = null
        val history = messages.dropLast(1)
        val replyJob = scope.launch(start = kotlinx.coroutines.CoroutineStart.LAZY) {
            val result = try {
                hermesClient.sendMessage(
                    userMessage = userMsg.content, history = history, config = serverConfig,
                    focused = preferences.chatFocused,
                    responseInstructions = preferences.responseInstructions(),
                    reasoningEffort = preferences.chatEffort.ifBlank { null },
                    replyToId = userMsg.replyToId, photoJpeg = photo
                )
            } catch (e: CancellationException) {
                if (!scope.isActive) throw e
                Result.failure(Exception(cancelledReply))
            } catch (e: Exception) {
                Result.failure<String>(e)
            } finally {
                pendingReply = null
            }
            val answer = result.fold(
                onSuccess = { ChatMessage(role = "assistant", content = it) },
                onFailure = {
                    failedPhoto = photo
                    val error = it.localizedMessage ?: "Hermes unavailable"
                    ChatMessage(role = "assistant", content = if (photo == null) error else
                        "$error\n$photoHint", isError = true)
                }
            )
            messages.add(answer)
            if (!answer.isError) {
                visibleChars.intValue = 0
                typingId = answer.id
            }
            autoSaveCurrentSession()
        }
        pendingReply = replyJob
        replyJob.start()
    }

    fun doSendMessage(prompt: String, photo: String? = null) {
        if (prompt.isBlank() || pendingReply != null || isRunningServerCommand || !sessionLoaded) return
        val rawPrompt = prompt.trim()
        commandMenu = false
        suggestCommands = false
        followReply = true
        typingId = null
        val command = if (photo == null && replying == null) rawPrompt.substringBefore(' ').lowercase() else ""
        when (command) {
            "/model", "/models" -> {
                modelQuery = rawPrompt.substringAfter(' ', "").trim()
                inputText = ""
                modelPicker = true
                return
            }
            "/history", "/sesi" -> { inputText = ""; showHistorySheet = true; return }
            "/clear", "/reset" -> { inputText = ""; confirmClear = true; return }
        }
        val userMsg = ChatMessage(role = "user", content = rawPrompt, replyToId = replying?.id, hasPhoto = photo != null)
        replying = null
        messages.add(userMsg)
        autoSaveCurrentSession()
        inputText = ""

        // Process Telegram-like Slash Commands
        if (command.startsWith("/")) {
            val parts = rawPrompt.split("\\s+".toRegex())
            val cmd = parts.getOrNull(0)?.lowercase() ?: ""

            when (cmd) {
                "/status" -> {
                    val activeProfileName = encryptedStorage?.loadProfiles()?.find { it.id == encryptedStorage.getActiveProfileId() }?.name ?: "Default"
                    val isConfigured = serverConfig.isHermesConfigured
                    messages.add(ChatMessage(
                        role = "assistant",
                        content = """
                            *Konfigurasi saat /status dijalankan*
                            • Provider: ${LlmProvider.fromId(serverConfig.hermesProvider).label}
                            • Profil Aktif: *$activeProfileName*
                            • SSH Host: `${serverConfig.sshHost}:${serverConfig.sshPort}`
                            • Base URL: `${serverConfig.hermesBaseUrl}`
                            • Model AI: *${serverConfig.hermesModel.ifBlank { "Belum diset" }}*
                            • Effort: *${preferences.chatEffort.ifBlank { "Default" }}*
                            • Konfigurasi: ${if (isConfigured) "Endpoint dan model tersimpan" else "Belum lengkap"}
                            • API Key: ${if (serverConfig.hermesApiKey.isNotBlank()) "Tersimpan" else "Belum diisi"}
                        """.trimIndent()
                    ))
                    autoSaveCurrentSession()
                    return
                }

                "/effort" -> {
                    val requested = parts.getOrNull(1)?.lowercase().orEmpty()
                    val normalized = when (requested) {
                        "default", "auto", "off", "reset" -> ""
                        "low", "medium", "high" -> requested
                        else -> null
                    }
                    if (normalized == null) {
                        messages.add(ChatMessage(role = "assistant", content = "Effort saat ini: **${preferences.chatEffort.ifBlank { "Default" }}**. Gunakan `/effort low`, `/effort medium`, `/effort high`, atau `/effort default`."))
                    } else {
                        onPreferencesUpdated(preferences.copy(chatEffort = normalized))
                        messages.add(ChatMessage(role = "assistant", content = "Effort chat diatur ke **${normalized.ifBlank { "Default" }}**."))
                    }
                    autoSaveCurrentSession()
                    return
                }

                "/profile", "/profiles" -> {
                    val profiles = encryptedStorage?.loadProfiles() ?: emptyList()
                    val activeId = encryptedStorage?.getActiveProfileId()
                    val activeName = profiles.find { it.id == activeId }?.name ?: "Default"
                    messages.add(ChatMessage(
                        role = "assistant",
                        content = "🌐 *Profil Koneksi:* Saat ini aktif di *$activeName*.\n\nKetuk profil di bawah untuk beralih jaringan:",
                        interactiveActions = profiles.map { it.name },
                        actionType = "select_profile"
                    ))
                    autoSaveCurrentSession()
                    return
                }

                "/help", "/start" -> {
                    messages.add(ChatMessage(
                        role = "assistant",
                        content = """
                            📋 *Perintah Telegram Hermes:*
                            • `/model` - Deteksi otomatis & pilih model di 9router/server
                            • `/model [nama]` - Cari dan pilih model dari server
                            • `/history` - Buka riwayat & sesi percakapan
                            • `/status` - Cek koneksi, profil, & model aktif
                            • `/effort low|medium|high` - Atur reasoning effort, `/effort default` untuk mengikuti model
                            • `/profile` - Ganti profil (Rumah / Tailscale)
                            • `/clear` - Bersihkan obrolan saat ini
                            • `/help` - Tampilkan bantuan ini
                        """.trimIndent()
                    ))
                    autoSaveCurrentSession()
                    return
                }
            }
        }

        requestReply(userMsg, photo)
    }

    val fileQuestion = tr("Jelaskan fungsi berkas ini dan beri saran jika perlu.", "Explain this file and suggest improvements if needed.")
    val photoQuestion = tr("Jelaskan foto ini.", "Describe this photo.")
    val send: () -> Unit = {
        if (!busy) {
            when (upload) {
                null -> doSendMessage(inputText)
                is ChatUpload.Photo -> doSendMessage(inputText.ifBlank { photoQuestion }, upload.jpeg)
                is ChatUpload.Document -> doSendMessage(upload.prompt(inputText.ifBlank { fileQuestion }))
            }
            if (upload != null) removeUpload()
        }
    }

    pendingCommand?.let { (command, interactive) ->
        val activeTerminal = sshTerminalManager?.activeSession?.value
        val targetConfig = if (interactive) activeTerminal?.lastConfig ?: serverConfig else serverConfig
        val phone = interactive && activeTerminal?.isLocal == true
        val available = if (phone) activeTerminal?.connectionState?.value is com.example.data.ssh.TerminalConnectionState.Connected
            else targetConfig.isSshConfigured
        AlertDialog(
            onDismissRequest = { pendingCommand = null },
            title = { Text(if (phone) tr("Tinjau di Terminal HP?", "Review in device terminal?") else if (interactive) tr("Jalankan perintah di terminal?", "Run this command in the terminal?") else tr("Jalankan perintah di server?", "Run this command on the server?")) },
            text = { Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(if (!available) tr("Buka Terminal HP atau hubungkan sesi SSH terlebih dahulu.", "Open a device terminal or connect SSH first.")
                    else if (phone) tr("Tujuan: HP ini. Perintah dibuka di editor, bukan langsung dijalankan.", "Destination: this phone. Review in the editor before running.")
                    else tr("Tujuan:", "Destination:") + " ${targetConfig.sshUser}@${targetConfig.sshHost}:${targetConfig.sshPort}")
                Text(command, fontFamily = FontFamily.Monospace, modifier = Modifier.padding(top = 12.dp))
            } },
            confirmButton = { TextButton(enabled = available, onClick = {
                pendingCommand = null
                if (interactive) onExecuteInTerminal?.invoke(command) else handleRunOnServer(command)
            }) { Text(if (phone) tr("Tinjau", "Review") else tr("Jalankan", "Run")) } },
            dismissButton = { TextButton(onClick = { pendingCommand = null }) { Text(tr("Batal", "Cancel")) } }
        )
    }
    val menuVisible = upload == null && replying == null && (commandMenu || suggestCommands)
    androidx.activity.compose.BackHandler(enabled = isTabActive && menuVisible) { commandMenu = false; suggestCommands = false }
    CompositionLocalProvider(LocalContentColor provides colors.onBackground) {
        Column(modifier.fillMaxSize().background(colors.background), horizontalAlignment = Alignment.CenterHorizontally) {
            Column(Modifier.widthIn(max = 740.dp).fillMaxSize()) {
                HermesChatHeader(currentSessionId, currentSessionTitle, serverConfig.hermesModel, LlmProvider.fromId(serverConfig.hermesProvider),
                    !busy, preferences.chatFocused, canStartNew,
                    onMode = { onPreferencesUpdated(preferences.copy(chatFocused = it)) },
                    onModel = { modelQuery = ""; modelPicker = true }, onNew = ::startNewChatSession,
                    onHistory = { showHistorySheet = true }, onClear = { confirmClear = true },
                    onSettings = onOpenSettings, onProvider = onOpenConnectionSettings)
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    if (messages.isEmpty()) {
                        if (sessionLoaded && upload == null && inputText.isBlank() && !picking) {
                            ChatWelcome(serverConfig.isHermesConfigured, preferences.chatFocused, onOpenConnectionSettings) { inputText = it }
                        } else if (!sessionLoaded) CircularProgressIndicator(Modifier.align(Alignment.Center))
                    } else {
                        LazyColumn(state = listState, modifier = Modifier.fillMaxSize().testTag("chat_messages"),
                            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(18.dp)) {
                            items(messages, key = { it.id }, contentType = { it.role }) { msg ->
                                val typing = msg.id == typingId
                                val display = if (typing) msg.copy(content = msg.content.take(visibleChars.intValue)) else msg
                                val quote = msg.replyToId?.let { id -> messages.firstOrNull { it.id == id } }
                                val respond: (ChatMessage) -> Unit = { original ->
                                    replying = original
                                    commandMenu = false
                                    suggestCommands = false
                                }
                                ChatMessageItem(message = display, currentModel = serverConfig.hermesModel,
                                    typing = typing, quote = quote, jump = ::jumpTo, onReply = respond,
                                    fontSize = preferences.chatFontSize, showTime = preferences.chatTimestamps,
                                    onActionClick = { type, value ->
                                        if (!busy) {
                                            if (type == "select_model") { modelQuery = value; modelPicker = true }
                                            else handleInteractiveAction(type, value)
                                        }
                                    },
                                    onRunOnServer = if (!typing && !busy && serverConfig.isSshConfigured) ({ cmd -> pendingCommand = cmd to false }) else null,
                                    onExecuteInTerminal = if (!typing && !busy && onExecuteInTerminal != null) ({ cmd -> pendingCommand = cmd to true }) else null)
                                if (msg.role == "assistant" && !typing) Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton({ copyToClipboard(msg.content) }, Modifier.size(36.dp).testTag("copy_reply_${msg.id}")) {
                                        Icon(Icons.Default.ContentCopy, tr("Salin jawaban", "Copy reply"), Modifier.size(15.dp), tint = colors.onSurfaceVariant)
                                    }
                                    if (!msg.isError) ReplyAction(msg, respond)
                                    if (msg.isError && !msg.isExecutionResult && messages.lastOrNull() == msg &&
                                        messages.getOrNull(messages.lastIndex - 1)?.role == "user" &&
                                        (!messages[messages.lastIndex - 1].hasPhoto || failedPhoto != null)) {
                                        TextButton({
                                            if (messages.lastOrNull() == msg && pendingReply == null) {
                                                messages.removeAt(messages.lastIndex)
                                                requestReply(messages.last(), failedPhoto)
                                            }
                                        }, Modifier.testTag("retry_reply"), enabled = !busy) { Text(tr("Coba lagi", "Retry")) }
                                        TextButton(onOpenConnectionSettings, enabled = !busy) { Text(tr("Atur koneksi", "Connection settings")) }
                                    }
                                }
                            }
                            if (isSending || isRunningServerCommand) item(key = "thinking") { HermesThinkingIndicator(isRunningServerCommand) { pendingReply?.cancel() } }
                            item(key = "end") { Spacer(Modifier.height(1.dp)) }
                        }
                        val showLatest by remember { derivedStateOf { listState.canScrollForward } }
                        if (showLatest) FilledTonalIconButton({ followReply = true; scope.launch {
                            listState.animateScrollToItem(listState.layoutInfo.totalItemsCount.coerceAtLeast(1) - 1, 0)
                        } }, Modifier.align(Alignment.BottomCenter).testTag("chat_latest")) {
                            Icon(Icons.Default.ArrowDownward, tr("Pesan terbaru", "Latest messages"))
                        }
                    }
                }
                if (menuVisible) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val commands = listOf(
                        "/model" to tr("Ganti model", "Change model"),
                        "/history" to tr("Riwayat", "History"),
                        "/status" to tr("Status koneksi", "Connection status"),
                        "/effort" to tr("Atur effort", "Change effort"),
                        "/profile" to tr("Pilih profil", "Select profile"),
                        "/help" to tr("Bantuan", "Help"),
                        "/clear" to tr("Bersihkan obrolan", "Clear chat")
                    )
                    commands.filter { (cmd, _) -> commandMenu || cmd.startsWith(inputText, ignoreCase = true) }.forEach { (cmd, desc) ->
                        TextButton({
                            commandMenu = false
                            suggestCommands = false
                            if (cmd == "/model") {
                                if (inputText == "/") inputText = ""
                                modelQuery = ""
                                modelPicker = true
                            } else inputText = cmd
                        }, enabled = !busy,
                            modifier = Modifier.testTag("chat_command_$cmd")) {
                            Text(cmd, fontWeight = FontWeight.Bold)
                            Text("  $desc", color = colors.onSurfaceVariant, fontSize = 12.sp)
                        }
                    }
                }
                ChatComposer(inputText, { inputText = it; commandMenu = false; suggestCommands = it == "/" }, preferences, busy, menuVisible,
                    { replying = null; commandMenu = !menuVisible; suggestCommands = false }, send, upload,
                    if (upload != null && serverConfig.hermesProvider == "custom") {
                        android.net.Uri.parse(serverConfig.hermesBaseUrl).host ?: tr("server pilihan", "selected server")
                    } else LlmProvider.fromId(serverConfig.hermesProvider).label, ::removeUpload,
                    onPick = pick, loading = picking, reply = replying, cancelReply = { replying = null }, jump = ::jumpTo,
                    onEffort = { onPreferencesUpdated(preferences.copy(chatEffort = it)) },
                    onModel = { modelQuery = ""; modelPicker = true })
            }
        }
    }

    if (modelPicker && isTabActive) ChatModelPicker(serverConfig, modelQuery, onApply = ::applyModel,
        onDismiss = { modelPicker = false }, onConfigure = { modelPicker = false; onConfigureProvider(it) },
        loadModels = hermesClient::fetchAvailableModels)
    if (confirmClear) AlertDialog(onDismissRequest = { confirmClear = false }, title = { Text(tr("Bersihkan obrolan ini?", "Clear this chat?")) },
        text = { Text(tr("Pesan pada percakapan ini akan dihapus. Percakapan lain tetap tersimpan.", "Messages in this conversation will be removed. Other conversations are kept.")) },
        confirmButton = { TextButton(onClick = {
            encryptedStorage?.deleteChatSession(currentSessionId)
            if (unsent != null) selectSession(HermesChatSession())
            else {
                messages.clear()
                currentSessionId = UUID.randomUUID().toString()
                createdAt = System.currentTimeMillis()
                currentSessionTitle = "Obrolan Baru"
                encryptedStorage?.setActiveChatSessionId("")
            }
            confirmClear = false
        }) { Text(tr("Bersihkan", "Clear")) } },
        dismissButton = { TextButton(onClick = { confirmClear = false }) { Text(tr("Batal", "Cancel")) } })

    if (showHistorySheet) ChatHistory(savedSessions, currentSessionId, canStartNew, { showHistorySheet = false },
        ::startNewChatSession, ::selectSession) { removed ->
        encryptedStorage?.deleteChatSession(removed.id)
        if (removed.id == currentSessionId) {
            val next = savedSessions.orEmpty().firstOrNull { it.id != removed.id }
                ?: HermesChatSession()
            selectSession(next)
        } else historyRevision++
    }
}

// Old versions stored the welcome copy as a fake assistant reply.
internal fun HermesChatSession.conversation(): List<ChatMessage> {
    val restored = conversationMessages()
    // A prompt is persisted before the network call. Never replay it on unlock or process restart.
    val pending = restored.lastOrNull() ?: return restored
    if (pending.role != "user" || pending.isLocalCommand) return restored
    val hint = if (pending.hasPhoto) " Pilih ulang foto untuk mengirim kembali." else ""
    return restored + ChatMessage(id = "interrupted-${pending.id}", role = "assistant", isError = true,
        content = "Jawaban terputus. Provider mungkin sudah memproses pesan.$hint")
}

@Composable
private fun HermesThinkingIndicator(running: Boolean, onCancel: () -> Unit) {
    var slow by remember(running) { mutableStateOf(false) }
    LaunchedEffect(running) { if (!running) { delay(15000); slow = true } }
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = BurntOrange)
        Text(when {
            running -> tr("Menjalankan perintah…", "Running command…")
            slow -> tr("Masih menunggu jawaban provider…", "Still waiting for the provider…")
            else -> tr("Hermes sedang menjawab…", "Waiting for Hermes…")
        }, modifier = Modifier.weight(1f), color = TextSecondary, fontSize = 12.sp)
        if (!running) TextButton(onCancel, Modifier.testTag("cancel_generation")) { Text(tr("Batal", "Cancel")) }
    }
}

@Composable
fun ChatMessageItem(
    message: ChatMessage,
    currentModel: String = "",
    onActionClick: (String?, String) -> Unit = { _, _ -> },
    onRunOnServer: ((String) -> Unit)? = null,
    onExecuteInTerminal: ((String) -> Unit)? = null,
    fontSize: Int = 15,
    showTime: Boolean = false,
    typing: Boolean = false,
    quote: ChatMessage? = null,
    jump: (String) -> Unit = {},
    onReply: ((ChatMessage) -> Unit)? = null
) {
    val isUser = message.role == "user"
    val bubbleShape = RoundedCornerShape(
        topStart = 22.dp,
        topEnd = 22.dp,
        bottomStart = if (isUser) 22.dp else 7.dp,
        bottomEnd = if (isUser) 7.dp else 22.dp
    )

    Column(
        modifier = Modifier.fillMaxWidth().testTag("chat_message_${message.id}"),
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
        ) {
            if (isUser && onReply != null) ReplyAction(message, onReply)
            Box(
                modifier = Modifier
                    .then(if (isUser) Modifier.widthIn(max = 480.dp).clip(bubbleShape).background(MaterialTheme.colorScheme.primaryContainer) else Modifier.fillMaxWidth())
                    .padding(horizontal = if (isUser) 16.dp else 0.dp, vertical = if (isUser) 11.dp else 0.dp)
            ) {
                Column {
                    if (message.isError || showTime) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = (if (message.isError) tr("Perlu diperiksa", "Needs attention") else if (isUser) tr("Kamu", "You") else "Hermes") +
                                    if (showTime) "  ${SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(message.timestamp))}" else "",
                                color = if (message.isError) MaterialTheme.colorScheme.error else TextSecondary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.sp
                            )
                        }
                        Spacer(Modifier.height(if (isUser) 12.dp else 8.dp))
                    }
                    if (quote != null) QuotedMessage(quote, { jump(quote.id) })
                    if (message.hasPhoto) Row(verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.padding(bottom = 6.dp)) {
                        Icon(Icons.Default.Image, null, Modifier.size(16.dp))
                        Text(tr("Foto", "Photo"), fontSize = 12.sp)
                    }
                    // Keep large SFTP previews out of Markdown layout until explicitly opened.
                    if (isUser && message.content.length > 1500) {
                        var expanded by remember(message.id) { mutableStateOf(false) }
                        SelectionContainer {
                            Text(if (expanded) message.content else message.content.take(220) + "…",
                                color = MaterialTheme.colorScheme.onPrimaryContainer, fontSize = fontSize.sp,
                                lineHeight = (fontSize * 1.5f).sp)
                        }
                        TextButton({ expanded = !expanded }, Modifier.testTag("expand_prompt")) {
                            Text(if (expanded) tr("Ringkas", "Show less") else tr("Lihat selengkapnya", "Show more"))
                        }
                    } else SelectionContainer {
                        HermesMessageBody(message.content, fontSize,
                            textColor = if (message.isError) MaterialTheme.colorScheme.error else if (isUser) MaterialTheme.colorScheme.onPrimaryContainer else TextPrimary,
                            onRun = if (message.canOfferCommandActions) onRunOnServer else null,
                            onTerminal = if (message.canOfferCommandActions) onExecuteInTerminal else null,
                            fillWidth = !isUser, typing = typing)
                    }

                    // Interactive Action Buttons (e.g. detected models or profiles)
                    if (message.interactiveActions.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = if (message.actionType == "select_model") tr("Pilih model untuk mengaktifkan:", "Select a model to activate:") else tr("Pilih profil jaringan:", "Select a network profile:"),
                            color = TextSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            message.interactiveActions.forEach { actionLabel ->
                                val isSelected = actionLabel == currentModel
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (isSelected) BurntOrangeBadgeBg else NavyDarkSurface)
                                        .border(
                                            width = 1.dp,
                                            color = if (isSelected) BurntOrange else NavyDarkBorder,
                                            shape = RoundedCornerShape(10.dp)
                                        )
                                        .clickable { onActionClick(message.actionType, actionLabel) }
                                        .heightIn(min = 48.dp).padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = if (message.actionType == "select_model") Icons.Default.SmartToy else Icons.Default.Dns,
                                        contentDescription = null,
                                        tint = if (isSelected) BurntOrange else TextSecondary,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = actionLabel,
                                        color = if (isSelected) BurntOrange else TextPrimary,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        fontSize = 12.sp,
                                        fontFamily = FontFamily.Monospace,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (isSelected) {
                                        Text(
                                            text = tr("AKTIF", "ACTIVE"),
                                            color = BurntOrange,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }

                }
            }
        }
    }
}
