package com.example.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.LlmProvider
import com.example.ui.i18n.tr
import com.example.ui.theme.TerminalGreen

@Composable
internal fun ProfileOptions(state: SettingsUiState, onSelect: (String) -> Unit, onAdd: () -> Unit) {
    SettingsGroup(tr("Pilih profil", "Choose profile")) {
        state.profiles.forEachIndexed { index, profile ->
            if (index > 0) SettingsDivider()
            val active = profile.id == state.activeProfileId
            val config = profile.config
            Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).selectable(active, role = Role.RadioButton, onClick = { onSelect(profile.id) })
                .padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Default.Dns, null, tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(21.dp))
                Column(Modifier.weight(1f)) {
                    Text(if (active) state.profileName.ifBlank { profile.name } else profile.name, fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp, lineHeight = 21.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(if (config.isSshConfigured) "${config.sshUser}@${config.sshHost}" else tr("SSH belum diatur", "SSH not set up"),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (active) Icon(Icons.Default.CheckCircle, tr("Profil aktif", "Active profile"), tint = MaterialTheme.colorScheme.primary)
            }
        }
        SettingsDivider()
        SettingsRow(Icons.Default.Add, tr("Tambah host", "Add host"), "add_host", onClick = onAdd)
    }
}

@Composable
internal fun FormField(value: String, change: (String) -> Unit, label: String, modifier: Modifier = Modifier,
                       type: KeyboardType = KeyboardType.Text, readOnly: Boolean = false, hidden: Boolean = false,
                       error: Boolean = false, trailing: (@Composable () -> Unit)? = null) {
    val fill = MaterialTheme.colorScheme.surfaceContainer
    TextField(value = value, onValueChange = change, label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        modifier = modifier.fillMaxWidth(), readOnly = readOnly, singleLine = true, isError = error,
        keyboardOptions = KeyboardOptions(keyboardType = type), trailingIcon = trailing,
        visualTransformation = if (hidden) PasswordVisualTransformation() else VisualTransformation.None,
        colors = TextFieldDefaults.colors(unfocusedContainerColor = fill, focusedContainerColor = fill,
            unfocusedIndicatorColor = Color.Transparent, focusedIndicatorColor = MaterialTheme.colorScheme.primary),
        shape = RoundedCornerShape(12.dp))
}

@Composable
internal fun SecretField(value: String, change: (String) -> Unit, label: String, visible: Boolean, toggle: () -> Unit,
                         tag: String, description: String) {
    FormField(value, change, label, Modifier.testTag(tag), type = KeyboardType.Password, hidden = !visible) {
        IconButton(onClick = toggle) {
            Icon(if (visible) Icons.Default.Visibility else Icons.Default.VisibilityOff, description)
        }
    }
}

@Composable
internal fun FormGroup(title: String, content: @Composable ColumnScope.() -> Unit) {
    SettingsGroup(title) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
    }
}

@Composable
internal fun AddressFields(host: String, port: String, user: String, onHost: (String) -> Unit, onPort: (String) -> Unit, onUser: (String) -> Unit) {
    FormField(host, onHost, tr("Host atau alamat IP", "Host or IP address"), Modifier.testTag("settings_host_input"), KeyboardType.Uri)
    val invalidPort = port.toIntOrNull()?.let { it !in 1..65535 } ?: true
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        FormField(user, onUser, tr("Username SSH", "SSH username"), Modifier.weight(1f).testTag("settings_user_input"))
        FormField(port, { onPort(it.filter(Char::isDigit).take(5)) }, "Port", Modifier.width(90.dp).testTag("settings_port_input"),
            KeyboardType.Number, error = invalidPort)
    }
    if (invalidPort) Text(tr("Gunakan port 1–65535.", "Use a port from 1 to 65535."), color = MaterialTheme.colorScheme.error)
}

@Composable
internal fun TestConnection(ai: Boolean, busy: Boolean, result: Pair<Boolean, String>?, onTest: () -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FilledTonalButton(onClick = onTest, enabled = !busy, shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag(if (ai) "settings_test_ai" else "settings_test_ssh")) {
            if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            else Icon(Icons.Default.NetworkCheck, null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(when {
                busy -> tr("Memeriksa…", "Testing…")
                ai -> tr("Cek koneksi AI", "Test AI connection")
                else -> tr("Cek koneksi SSH", "Test SSH connection")
            }, fontWeight = FontWeight.SemiBold)
        }
        if (ai) Text(tr("Tes mengirim satu pesan dan memakai kuota API.", "Testing sends one message and uses API quota."),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 4.dp))
        if (!busy && result != null) {
            val (success, message) = result
            Text(if (success) tr("Berhasil", "Success") else tr("Gagal", "Failed"), fontWeight = FontWeight.Bold,
                color = if (success) TerminalGreen else MaterialTheme.colorScheme.error)
            Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
internal fun ProviderFields(state: SettingsUiState, viewModel: SettingsViewModel, chooseModel: () -> Unit) {
    SettingsGroup {
        LlmProviderPicker(state.hermesProvider, viewModel::selectProvider)
        SettingsDivider(false)
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            FormField(state.hermesUrl, viewModel::updateHermesUrl, "Base URL API", Modifier.testTag("settings_hermes_url_input"),
                type = KeyboardType.Uri, readOnly = state.hermesProvider != "custom")
            SecretField(state.hermesKey, viewModel::updateHermesKey, if (LlmProvider.fromId(state.hermesProvider).requiresKey) "API key"
                else tr("API key (opsional)", "API key (optional)"), state.hermesKeyVisible, viewModel::toggleHermesKeyVisibility,
                "settings_hermes_key_input", if (state.hermesKeyVisible) tr("Sembunyikan API key", "Hide API key") else tr("Tampilkan API key", "Show API key"))
        }
    }
    FormGroup(tr("Model chat", "Chat model")) {
        FormField(state.hermesModel, viewModel::updateHermesModel, "ID model", Modifier.testTag("settings_hermes_model_input"))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(tr("Isi ID atau pilih dari daftar.", "Enter an ID or use the list."), Modifier.weight(1f),
                color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            TextButton(onClick = chooseModel, enabled = !state.isDetectingModels, modifier = Modifier.testTag("settings_choose_model")) {
                Text(tr("Pilih model", "Choose model"), fontWeight = FontWeight.Bold)
                Icon(Icons.Default.ChevronRight, null, modifier = Modifier.size(18.dp))
            }
        }
        if (state.detectedModels.isNotEmpty()) ChoiceRow(tr("Model terdeteksi", "Detected models"), state.hermesModel,
            state.detectedModels.map { it to it }, "detected_model", onSelect = viewModel::updateHermesModel)
    }
}
