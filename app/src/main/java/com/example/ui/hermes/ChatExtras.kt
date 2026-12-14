package com.example.ui.hermes

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.hermes.ChatMessage
import com.example.ui.components.AppMenu
import com.example.ui.components.FixedListDialog
import com.example.ui.i18n.tr

@Composable
internal fun AddToChat(enabled: Boolean, menuOpen: Boolean, onCommands: () -> Unit, onPick: (Boolean) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    Box {
        IconButton({ if (menuOpen) onCommands() else open = true }, Modifier.testTag("chat_commands"), enabled = enabled) {
            Icon(if (menuOpen || open) Icons.Default.Close else Icons.Default.Add, tr("Lampiran dan perintah", "Attachments and commands"),
                tint = if (menuOpen || open) colors.primary else colors.onSurfaceVariant)
        }
        AppMenu(open && enabled, { open = false }) {
            DropdownMenuItem(text = { Text(tr("Foto", "Photo")) }, leadingIcon = { Icon(Icons.Default.Image, null, tint = colors.primary) },
                modifier = Modifier.testTag("chat_add_photo"), onClick = { open = false; onPick(true) })
            DropdownMenuItem(text = { Text(tr("File teks", "Text file")) }, leadingIcon = { Icon(Icons.Default.Description, null, tint = colors.primary) },
                modifier = Modifier.testTag("chat_add_document"), onClick = { open = false; onPick(false) })
            HorizontalDivider(Modifier.padding(horizontal = 12.dp))
            DropdownMenuItem(text = { Text(tr("Perintah chat", "Chat commands")) }, leadingIcon = { Icon(Icons.Default.Terminal, null) },
                modifier = Modifier.testTag("chat_show_commands"), onClick = { open = false; onCommands() })
        }
    }
}

@Composable
internal fun UploadCard(upload: ChatUpload, provider: String, remove: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    var preview by remember(upload) { mutableStateOf(false) }
    val photo = upload is ChatUpload.Photo
    Row(Modifier.padding(4.dp).background(colors.background, RoundedCornerShape(18.dp)).testTag("chat_attachment"),
        verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).clickable { preview = true }.testTag("preview_attachment").padding(10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (upload is ChatUpload.Photo) Image(upload.preview.asImageBitmap(), tr("Foto", "Photo"),
                Modifier.size(46.dp).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Crop)
            else Icon(Icons.Default.Description, null, tint = colors.primary)
            Column(Modifier.weight(1f)) {
                Text(upload.name, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(if (photo) tr("Foto akan dikirim ke $provider", "Photo will be sent to $provider")
                    else tr("Isi pratinjau akan dikirim ke $provider", "Preview content will be sent to $provider"),
                    style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
        }
        IconButton(remove, Modifier.testTag("remove_attachment")) { Icon(Icons.Default.Close, tr("Lepas berkas", "Remove file"), Modifier.size(18.dp)) }
    }
    if (preview) FixedListDialog({ preview = false }) {
        Row(Modifier.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(upload.name, Modifier.weight(1f), fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            IconButton({ preview = false }) { Icon(Icons.Default.Close, tr("Tutup", "Close")) }
        }
        val body = Modifier.weight(1f, fill = false).fillMaxWidth().padding(12.dp).testTag("attachment_content")
        when (upload) {
            is ChatUpload.Photo -> Image(upload.preview.asImageBitmap(), upload.name, body, contentScale = ContentScale.Fit)
            is ChatUpload.Document -> Box(body) {
                SelectionContainer {
                    Text(upload.text, Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), fontSize = 14.sp, lineHeight = 21.sp)
                }
            }
        }
    }
}

@Composable
internal fun ReplyAction(message: ChatMessage, onReply: (ChatMessage) -> Unit) {
    IconButton({ onReply(message) }, Modifier.size(36.dp).testTag("reply_${message.id}")) {
        Icon(Icons.AutoMirrored.Filled.Reply, tr("Balas pesan", "Reply to message"), Modifier.size(17.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun QuotedMessage(message: ChatMessage, onJump: () -> Unit, onRemove: (() -> Unit)? = null) {
    val colors = MaterialTheme.colorScheme
    val author = if (message.role == "user") tr("Kamu", "You") else "Hermes"
    Row(Modifier.padding(horizontal = 4.dp, vertical = 5.dp).clip(RoundedCornerShape(14.dp))
        .background(colors.surface.copy(alpha = .78f)), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f, fill = onRemove != null).clickable(onClick = onJump)
            .testTag(if (onRemove == null) "quote_${message.id}" else "draft_quote").padding(horizontal = 12.dp, vertical = 8.dp)) {
            Text(if (onRemove != null) tr("Membalas $author", "Replying to $author") else author,
                color = colors.primary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Text(message.content.take(180).dropLastWhile { it.isHighSurrogate() }.replace('\n', ' '), fontSize = 13.sp, color = colors.onSurfaceVariant,
                maxLines = if (onRemove == null) 2 else 1, overflow = TextOverflow.Ellipsis)
        }
        if (onRemove != null) IconButton(onRemove, Modifier.testTag("cancel_reply")) {
            Icon(Icons.Default.Close, tr("Batalkan balasan", "Cancel reply"), Modifier.size(18.dp))
        }
    }
}
