package com.example.ui.settings

import androidx.compose.runtime.Composable
import com.example.data.model.LlmProvider
import com.example.ui.i18n.tr

@Composable
fun LlmProviderPicker(selected: String, onSelect: (LlmProvider) -> Unit) {
    val custom = tr("Server kustom", "Custom server")
    ChoiceRow(tr("Provider AI", "AI provider"), selected,
        LlmProvider.entries.map { it.id to if (it == LlmProvider.CUSTOM) custom else it.label },
        "llm_provider", hint = tr("Untuk 9Router, pilih Server kustom. Tiap provider punya URL, API key, dan model sendiri.",
            "For 9Router, select Custom server. Each provider has its own URL, API key and model.")) {
        onSelect(LlmProvider.fromId(it))
    }
}
