package com.example.ui.hermes

import com.example.ui.components.*
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.i18n.tr
import com.example.data.model.LlmProvider

@Composable
internal fun HermesChatHeader(sessionId: String, title: String, model: String, provider: LlmProvider, enabled: Boolean, focused: Boolean, canStartNew: Boolean, onMode: (Boolean) -> Unit,
    onModel: () -> Unit, onNew: () -> Unit, onHistory: () -> Unit, onClear: () -> Unit,
    onSettings: () -> Unit, onProvider: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val providerName = when (provider) {
        LlmProvider.CUSTOM -> tr("Kustom", "Custom")
        LlmProvider.GOOGLE -> "Gemini"
        LlmProvider.CLAUDE -> "Claude"
        else -> provider.label
    }
    var menu by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically) {
        CompanionArt(Pal.Chat, Modifier.size(52.dp), sessionId to enabled)
        Column(Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onModel)
            .testTag("hermes_model_picker").padding(horizontal = 6.dp), verticalArrangement = Arrangement.Center) {
            Text(title.takeUnless { it.isBlank() || it == "Obrolan Baru" } ?: "Hermes",
                fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically) {
                val modelName = model.removePrefix("models/").ifBlank { tr("Pilih model", "Choose model") }
                Text("$providerName · $modelName",
                    Modifier.weight(1f, fill = false), color = colors.primary, fontSize = 12.sp,
                    lineHeight = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Icon(Icons.Default.ExpandMore, null, Modifier.size(16.dp), tint = colors.primary)
            }
        }
        IconButton(onHistory, Modifier.springPress().testTag("chat_history_button"), enabled = enabled) {
            Icon(Icons.Default.History, tr("Riwayat obrolan", "Chat history"))
        }
        IconButton(onNew, Modifier.testTag("new_chat_button"), enabled = canStartNew) {
            Icon(Icons.Default.EditNote, tr("Obrolan baru", "New chat"), tint = if (canStartNew) colors.primary else colors.onSurface.copy(alpha = .38f))
        }
        Box {
            IconButton({ menu = true }, Modifier.testTag("chat_more"), enabled = enabled) {
                Icon(Icons.Default.MoreVert, tr("Opsi obrolan", "Chat options"))
            }
            com.example.ui.components.AppMenu(expanded = menu, onDismissRequest = { menu = false }) {
                Text(tr("Mode chat", "Chat mode"), Modifier.padding(start = 14.dp, top = 6.dp),
                    style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                Row(Modifier.width(280.dp).padding(10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (focusMode in listOf(true, false)) {
                        ArtChoice(if (focusMode) Pal.Server else Pal.Chat, if (focusMode) "Server & Web" else tr("Bebas", "General"),
                            Modifier.testTag(if (focusMode) "mode_focused" else "mode_general").semantics { selected = focusMode == focused },
                            selected = focusMode == focused) { menu = false; onMode(focusMode) }
                    }
                }
                HorizontalDivider()
                DropdownMenuItem(text = { Text(tr("Setelan chat", "Chat settings")) },
                    leadingIcon = { Icon(Icons.Default.Tune, null) }, onClick = { menu = false; onSettings() })
                DropdownMenuItem(text = { Text("Provider & model") },
                    leadingIcon = { Icon(Icons.Default.Dns, null) }, onClick = { menu = false; onProvider() })
                HorizontalDivider()
                DropdownMenuItem(text = { Text(tr("Bersihkan obrolan", "Clear chat"), color = colors.error) },
                    leadingIcon = { Icon(Icons.Default.DeleteSweep, null, tint = colors.error) },
                    modifier = Modifier.testTag("clear_chat_button"), onClick = { menu = false; onClear() })
            }
        }
    }
}
