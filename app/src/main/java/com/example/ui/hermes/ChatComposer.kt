package com.example.ui.hermes

import com.example.ui.components.*
import androidx.compose.runtime.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.*
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.hermes.ChatMessage
import com.example.data.preferences.AppPreferences
import com.example.ui.i18n.tr

@Composable
internal fun ChatWelcome(configured: Boolean, focused: Boolean, onSetup: () -> Unit, onSuggestion: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(22.dp).testTag("chat_welcome"),
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        CompanionArt(Pal.Hermes, Modifier.widthIn(max = 222.dp).fillMaxWidth().aspectRatio(1.25f), focused)
        Spacer(Modifier.height(14.dp))
        Text(if (focused) "Server & Web" else tr("Mau bahas apa?", "Where should we start?"), fontWeight = FontWeight.Bold,
            fontSize = 25.sp, lineHeight = 34.sp, letterSpacing = (-.6).sp)
        Spacer(Modifier.height(20.dp))
        if (!configured) {
            Text(tr("Hubungkan provider AI untuk mulai chat.", "Connect an AI provider to start chatting."),
                style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            Spacer(Modifier.height(12.dp))
            Button(onSetup, Modifier.testTag("chat_setup")) { Text(tr("Atur provider", "Set up provider")) }
        } else {
            val prompts = if (!focused) listOf(
                Triple(Icons.Default.Lightbulb, tr("Cari ide", "Brainstorm"), tr("Bantu cari ide untuk ", "Help me brainstorm ideas for ")),
                Triple(Icons.Default.Description, tr("Ringkas tulisan", "Summarize text"), tr("Ringkas teks ini: ", "Summarize this text: ")),
                Triple(Icons.Default.Forum, tr("Pelajari hal baru", "Learn something"), tr("Jelaskan dengan contoh sederhana: ", "Explain with a simple example: "))
            ) else listOf(
                Triple(Icons.Default.Memory, tr("Cek performa server", "Check server performance"),
                    tr("Bagaimana cara mencari penyebab server lambat?", "How do I find out why my server is slow?")),
                Triple(Icons.Default.ViewInAr, tr("Cari masalah Docker", "Troubleshoot Docker"),
                    tr("Bantu cek kenapa container Docker sering restart.", "Help me check why a Docker container keeps restarting.")),
                Triple(Icons.Default.Code, tr("Buat website", "Build a website"),
                    tr("Bantu rancang dan buat website untuk ", "Help me design and build a website for "))
            )
            prompts.forEachIndexed { index, (icon, label, prompt) ->
                Row(Modifier.widthIn(max = 350.dp).fillMaxWidth().padding(vertical = 4.dp)
                    .springPress().clip(RoundedCornerShape(18.dp)).background(colors.surface)
                    .clickable { onSuggestion(prompt) }.testTag("chat_suggestion_$index")
                    .heightIn(min = 54.dp).padding(horizontal = 16.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(icon, null, Modifier.size(21.dp), tint = when (index) { 0 -> Mint; 1 -> colors.primary; else -> Lilac })
                    Text(label, Modifier.weight(1f), fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    Icon(Icons.Default.NorthWest, null, Modifier.size(17.dp), tint = colors.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
internal fun ChatComposer(text: String, onChange: (String) -> Unit, preferences: AppPreferences,
    busy: Boolean, menuOpen: Boolean, onCommands: () -> Unit, onSend: () -> Unit,
    upload: ChatUpload?, provider: String, onRemove: () -> Unit, onModel: () -> Unit,
    onEffort: (String) -> Unit, onPick: (Boolean) -> Unit, loading: Boolean, reply: ChatMessage?, cancelReply: () -> Unit, jump: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val enabled = !busy && (text.isNotBlank() || upload != null)
    val hint = tr("Pesan untuk Hermes", "Message Hermes")
    val shape = RoundedCornerShape(26.dp)
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 7.dp)
        .background(colors.surface, shape).border(1.dp, colors.outlineVariant, shape).padding(4.dp)) {
        if (reply != null) QuotedMessage(reply, { jump(reply.id) }, cancelReply)
        if (upload != null) UploadCard(upload, provider, onRemove)
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 6.dp))
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            BasicTextField(value = text, onValueChange = onChange,
                modifier = Modifier.weight(1f).testTag("hermes_chat_input").semantics { contentDescription = hint }
                    .onPreviewKeyEvent { event ->
                        if (preferences.chatEnterSends && event.key == Key.Enter && event.type == KeyEventType.KeyDown && !event.isShiftPressed) {
                            if (enabled) onSend()
                            true
                        } else false
                    },
                keyboardOptions = KeyboardOptions(imeAction = if (preferences.chatEnterSends) ImeAction.Send else ImeAction.Default),
                keyboardActions = KeyboardActions(onSend = { if (enabled) onSend() }),
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.onSurface,
                    fontSize = preferences.chatFontSize.sp, lineHeight = (preferences.chatFontSize + 6).sp),
                cursorBrush = SolidColor(colors.primary), maxLines = 4,
                decorationBox = { field ->
                    Box(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(vertical = 10.dp), contentAlignment = Alignment.CenterStart) {
                        if (text.isEmpty()) Text(when {
                            upload is ChatUpload.Photo -> tr("Tanya tentang foto…", "Ask about this photo…")
                            upload != null -> tr("Tanya tentang file…", "Ask about this file…")
                            reply != null -> tr("Tulis balasan…", "Write a reply…")
                            preferences.chatFocused -> tr("Tanya server atau web…", "Ask about servers or web…")
                            else -> tr("Tanya Hermes…", "Ask Hermes…")
                        },
                            fontSize = 14.sp, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        field()
                    }
                })
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            AddToChat(upload == null && !busy, menuOpen, onCommands, onPick)
            BoxWithConstraints(Modifier.weight(1f)) {
                val compact = maxWidth < 166.dp * androidx.compose.ui.platform.LocalDensity.current.fontScale
                var expanded by remember { mutableStateOf(false) }
                val levels = listOf("" to "Default", "low" to "Low", "medium" to "Medium", "high" to "High")
                val current = levels.firstOrNull { it.first == preferences.chatEffort }?.second ?: "Default"
                FilledTonalButton({ expanded = true }, enabled = !busy,
                    modifier = Modifier.springPress().testTag("composer_effort"),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(containerColor = colors.primaryContainer, contentColor = colors.onPrimaryContainer)) {
                    if (!compact) {
                        Icon(Icons.Default.Speed, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(if (compact) current else "Effort: $current", Modifier.weight(1f, fill = false), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Icon(Icons.Default.ExpandMore, if (compact) "Effort" else null, Modifier.size(18.dp))
                }
                AppMenu(expanded, { expanded = false }) {
                    levels.forEach { (id, label) ->
                        DropdownMenuItem(text = { Text(label) }, modifier = Modifier.testTag("composer_effort_$label"),
                            leadingIcon = { Icon(Icons.Default.Speed, null, tint = Lilac) },
                            trailingIcon = { if (id == preferences.chatEffort) Icon(Icons.Default.CheckCircle, null, tint = colors.primary) },
                            onClick = { expanded = false; onEffort(id) })
                    }
                }
            }
            if (text.isEmpty() && upload == null) IconButton(onModel, Modifier.testTag("chat_model_button"), enabled = !busy) {
                Icon(Icons.Default.Tune, tr("Pilih model", "Choose model"), Modifier.size(21.dp), tint = colors.onSurfaceVariant)
            }
            IconButton(onSend, Modifier.springPress().testTag("hermes_send_button"), enabled = enabled) {
                Box(Modifier.size(40.dp).background(if (enabled) colors.primary else colors.surfaceContainerHighest, CircleShape),
                    contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.ArrowUpward, tr("Kirim", "Send"), Modifier.size(23.dp),
                        tint = if (enabled) colors.onPrimary else colors.onSurfaceVariant)
                }
            }
        }
    }
}
