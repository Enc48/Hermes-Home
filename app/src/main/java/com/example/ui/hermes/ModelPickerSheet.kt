package com.example.ui.hermes

import com.example.ui.components.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Settings
import com.example.ui.settings.ProviderSymbol
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.hermes.HermesApiClient
import com.example.data.model.LlmProvider
import com.example.data.model.ServerConfig
import com.example.ui.i18n.tr

// The chat draft stays with the conversation. Only an explicit model choice changes its destination.
@Composable
internal fun ChatModelPicker(
    active: ServerConfig,
    initialQuery: String,
    onApply: (ServerConfig) -> Unit,
    onDismiss: () -> Unit,
    onConfigure: (LlmProvider) -> Unit,
    loadModels: suspend (ServerConfig) -> Result<List<String>>
) {
    var provider by remember(active) { mutableStateOf(LlmProvider.fromId(active.hermesProvider)) }
    val selected = remember(active, provider) { active.selectProvider(provider) }
    val switching = provider.id != active.hermesProvider
    // Keep the same dialog window and reset just its provider-specific contents.
    ModelPickerDialog(selected, onSelect = { model ->
        onApply(selected.copy(hermesModel = model).withCurrentProviderSaved())
    }, onDismiss = onDismiss, onOpenSettings = { onConfigure(provider) },
        initialQuery = if (switching) "" else initialQuery, switching = switching,
        providerControl = {
            var expanded by remember { mutableStateOf(false) }
            Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                Row(Modifier.fillMaxWidth().springPress().background(MaterialTheme.colorScheme.surfaceContainer, FieldShape)
                    .clickable { expanded = true }.testTag("chat_provider").padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    ProviderSymbol(provider.id)
                    Text(provider.displayName(), Modifier.weight(1f), fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Icon(Icons.Default.ExpandMore, tr("Ganti provider", "Switch provider"))
                }
                AppMenu(expanded, { expanded = false }) {
                    LlmProvider.entries.forEach { option ->
                        val candidate = active.selectProvider(option)
                        val ready = candidate.hermesBaseUrl.isNotBlank() && (!option.requiresKey || candidate.hermesApiKey.isNotBlank())
                        DropdownMenuItem(text = { Text(option.displayName()) }, leadingIcon = { ProviderSymbol(option.id) },
                            trailingIcon = {
                                if (!ready) Icon(Icons.Default.Settings, tr("Atur provider", "Set up provider"))
                                else if (option == provider) Icon(Icons.Default.CheckCircle, null, tint = MaterialTheme.colorScheme.primary)
                            }, modifier = Modifier.testTag("chat_provider_${option.id}"), onClick = {
                                expanded = false
                                if (ready) provider = option else onConfigure(option)
                            })
                    }
                }
            }
        }, loadModels = loadModels)
}

@Composable
private fun LlmProvider.displayName() = if (this == LlmProvider.CUSTOM) tr("Server kustom", "Custom server") else label

@Composable
fun ModelPickerSheet(
    client: HermesApiClient,
    config: ServerConfig,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
    onOpenSettings: () -> Unit,
    initialQuery: String = ""
) {
    ModelPickerDialog(config, onSelect, onDismiss, onOpenSettings, initialQuery,
        loadModels = client::fetchAvailableModels)
}

@Composable
internal fun ModelPickerDialog(
    config: ServerConfig,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
    onOpenSettings: () -> Unit,
    initialQuery: String = "",
    switching: Boolean = false,
    providerControl: (@Composable () -> Unit)? = null,
    loadModels: suspend (ServerConfig) -> Result<List<String>>
) {
    var query by rememberSaveable(config.hermesProvider, initialQuery) { mutableStateOf(initialQuery) }
    var loading by remember(config) { mutableStateOf(true) }
    var models by remember(config) { mutableStateOf(emptyList<String>()) }
    var error by remember(config) { mutableStateOf<String?>(null) }
    var refresh by remember { mutableIntStateOf(0) }
    LaunchedEffect(config, refresh) {
        loading = true
        error = null
        loadModels(config)
            .onSuccess { models = it.distinct().sorted() }
            .onFailure { error = it.localizedMessage ?: "Daftar model belum dapat dimuat." }
        loading = false
    }

    // A fixed window avoids the sheet anchor/content-height feedback seen at list limits.
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Box(
            Modifier.fillMaxSize().safeDrawingPadding().imePadding().padding(12.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth().fillMaxHeight().testTag("model_picker"),
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface
            ) {
                key(config.hermesProvider) {
                    ModelPickerContent(config, models, loading, error, query, { query = it },
                        onSelect, onDismiss, onOpenSettings, { refresh++ }, providerControl, switching)
                }
            }
        }
    }
}

@Composable
internal fun ModelPickerContent(
    config: ServerConfig,
    models: List<String>,
    loading: Boolean,
    error: String?,
    query: String,
    onQuery: (String) -> Unit,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
    onOpenSettings: () -> Unit,
    onRefresh: () -> Unit,
    providerControl: (@Composable () -> Unit)? = null,
    switching: Boolean = false
) {
    val listState = rememberLazyListState()
    val filtered = remember(models, query, config.hermesModel) {
        val terms = query.trim().split(Regex("\\s+")).filter(String::isNotBlank)
        models.filter { model -> terms.all { model.contains(it, ignoreCase = true) } }
            .sortedBy { it != config.hermesModel }
    }
    LaunchedEffect(query) { listState.scrollToItem(0) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // Keep a portion of the model list reachable with the keyboard open or large text.
        val headerLimit = maxHeight * .72f
        Column(Modifier.fillMaxSize()) {
            Column(Modifier.heightIn(max = headerLimit).verticalScroll(rememberScrollState())) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 8.dp).testTag("model_picker_header"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CompanionArt(Pal.Chat, Modifier.padding(end = 8.dp).size(46.dp), loading)
                    Text(tr("Pilih model", "Choose model"), style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    IconButton(enabled = !loading, onClick = onRefresh, modifier = Modifier.testTag("reload_models")) {
                        Icon(Icons.Default.Refresh, tr("Muat ulang model", "Reload models"))
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.testTag("close_model_picker")) {
                        Icon(Icons.Default.Close, tr("Tutup", "Close"))
                    }
                }
                if (providerControl != null) providerControl()
                else Text(LlmProvider.fromId(config.hermesProvider).label,
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp))
                OutlinedTextField(
                    value = query, onValueChange = onQuery, shape = RoundedCornerShape(18.dp),
                    label = { Text(tr("Cari nama model", "Search models")) }, singleLine = true,
                    leadingIcon = { Icon(Icons.Default.Search, null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) IconButton(onClick = { onQuery("") }, modifier = Modifier.testTag("clear_model_search")) {
                            Icon(Icons.Default.Close, tr("Hapus pencarian", "Clear search"))
                        }
                    },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp).testTag("model_search")
                )
                if (switching) Text(tr("Pesan berikutnya menyertakan riwayat chat ke provider ini.",
                    "Your next message will include chat history for this provider."),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp).padding(bottom = 8.dp))
                if (config.hermesModel.isNotBlank()) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).background(
                        MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(18.dp))
                        .then(if (switching) Modifier.clickable { onSelect(config.hermesModel) }.testTag("use_saved_model") else Modifier)
                        .padding(12.dp)) {
                        Text(if (switching) tr("Gunakan model tersimpan", "Use saved model") else tr("Model aktif", "Current model"), style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(config.hermesModel.removePrefix("models/"), style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
                Text(
                    when {
                        loading -> tr("Memuat daftar model…", "Loading models…")
                        error != null -> tr("Periksa koneksi provider", "Check provider connection")
                        else -> tr("${filtered.size} model${if (query.isNotBlank()) " cocok" else " tersedia"}",
                            "${filtered.size} models ${if (query.isNotBlank()) "matching" else "available"}")
                    }, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
                )
            }
            HorizontalDivider()
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when {
                    loading -> Column(Modifier.align(Alignment.Center).verticalScroll(rememberScrollState()).padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 2.dp)
                        Text(tr("Mengambil model dari server…", "Loading models from provider…"))
                    }
                    error != null -> Column(Modifier.align(Alignment.Center).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(tr("Daftar model gagal dimuat", "Unable to load models"), color = MaterialTheme.colorScheme.error,
                            fontWeight = FontWeight.SemiBold)
                        Text(error, style = MaterialTheme.typography.bodyMedium)
                        TextButton(onClick = onRefresh) { Text(tr("Coba lagi", "Try again")) }
                        TextButton(onClick = onOpenSettings) { Text(tr("Atur koneksi", "Connection settings")) }
                    }
                    models.isEmpty() -> Column(Modifier.align(Alignment.Center).verticalScroll(rememberScrollState()).padding(16.dp)) {
                        Text(tr("Server belum menyediakan model.", "The provider has no models available."))
                        TextButton(onClick = onOpenSettings) { Text(tr("Periksa koneksi di Settings", "Check connection settings")) }
                    }
                    filtered.isEmpty() -> Column(Modifier.align(Alignment.Center).verticalScroll(rememberScrollState()).padding(16.dp)) {
                        Text(tr("Tidak ada nama model yang cocok. Coba kata lain.", "No matching models. Try a different name."))
                        TextButton(onClick = { onQuery("") }) { Text(tr("Hapus pencarian", "Clear search")) }
                    }
                    else -> LazyColumn(
                        modifier = Modifier.fillMaxSize().selectableGroup().testTag("model_list"),
                        state = listState, overscrollEffect = null,
                        contentPadding = PaddingValues(vertical = 8.dp)
                    ) {
                        items(filtered, key = { it }, contentType = { "model" }) { model ->
                            val selected = model == config.hermesModel
                            Row(
                                Modifier.fillMaxWidth().background(if (selected) MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.surface)
                                    .selectable(selected, role = Role.RadioButton, onClick = { onSelect(model) })
                                    .heightIn(min = 64.dp).testTag("model_option_$model").padding(horizontal = 20.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(model.removePrefix("models/"),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    modifier = Modifier.weight(1f).padding(end = 12.dp))
                                RadioButton(selected = selected, onClick = null)
                            }
                        }
                    }
                }
            }
        }
    }
}
