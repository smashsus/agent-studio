package com.smashsus.agentstudio.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.smashsus.agentstudio.data.AgentStore
import com.smashsus.agentstudio.data.ModelPalette
import com.smashsus.agentstudio.data.Provider
import java.util.UUID

private data class ProviderDraft(
    val id: String? = null,
    val name: String = "",
    val baseUrl: String = "",
    val model: String = "",
    val apiKey: String = "",
    val createdAt: Long = 0L,
    val hasStoredKey: Boolean = false,
    val embedBaseUrl: String = "",
    val embedModel: String = "",
    val embedApiKey: String = "",
    val hasStoredEmbedKey: Boolean = false
)

@Composable
fun ModelsTab(
    providers: List<Provider>,
    activeId: String?,
    onEditorOpenChange: (Boolean) -> Unit,
    onActivate: (String) -> Unit,
    onDelete: (String) -> Unit,
    onSave: (Provider) -> Unit
) {
    val context = LocalContext.current
    val store = remember { AgentStore(context) }
    var draft by remember { mutableStateOf<ProviderDraft?>(null) }

    fun openEditor(next: ProviderDraft) {
        draft = next
        onEditorOpenChange(true)
    }

    fun closeEditor() {
        draft = null
        onEditorOpenChange(false)
    }

    BackHandler(enabled = draft != null) { closeEditor() }

    val current = draft
    if (current == null) {
        ProvidersList(
            providers = providers,
            activeId = activeId,
            onAdd = { openEditor(ProviderDraft()) },
            onActivate = onActivate,
            onEdit = { provider ->
                openEditor(
                    ProviderDraft(
                        id = provider.id,
                        name = provider.name,
                        baseUrl = provider.baseUrl,
                        model = provider.model,
                        apiKey = "",
                        createdAt = provider.createdAt,
                        hasStoredKey = provider.apiKey.isNotBlank(),
                        embedBaseUrl = provider.embedBaseUrl,
                        embedModel = provider.embedModel,
                        hasStoredEmbedKey = provider.embedApiKey.isNotBlank()
                    )
                )
            },
            onDelete = onDelete
        )
    } else {
        ProviderEditor(
            draft = current,
            onChange = { draft = it },
            onBack = { closeEditor() },
            validate = { d ->
                store.validationError(
                    baseUrl = d.baseUrl,
                    model = d.model,
                    apiKeyInput = d.apiKey,
                    hasExistingKey = d.hasStoredKey,
                    embedBaseUrl = d.embedBaseUrl,
                    embedModel = d.embedModel,
                    embedApiKeyInput = d.embedApiKey,
                    hasExistingEmbedKey = d.hasStoredEmbedKey
                )
            },
            onSave = { d ->
                val cleanUrl = d.baseUrl.trim().trimEnd('/')
                val cleanModel = d.model.trim()
                onSave(
                    Provider(
                        id = d.id ?: UUID.randomUUID().toString(),
                        name = d.name.trim(),
                        baseUrl = cleanUrl,
                        model = cleanModel,
                        apiKey = d.apiKey.trim(),
                        createdAt = if (d.createdAt > 0L) d.createdAt else System.currentTimeMillis(),
                        embedBaseUrl = d.embedBaseUrl.trim().trimEnd('/'),
                        embedModel = d.embedModel.trim(),
                        embedApiKey = d.embedApiKey.trim()
                    )
                )
                closeEditor()
            }
        )
    }
}

@Composable
private fun ProvidersList(
    providers: List<Provider>,
    activeId: String?,
    onAdd: () -> Unit,
    onActivate: (String) -> Unit,
    onEdit: (Provider) -> Unit,
    onDelete: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .navigationBarsPadding()
    ) {
        Spacer(Modifier.height(14.dp))
        PageHeader(overline = "MODELS", title = "Providers") {
            StatusCapsule(
                text = "${providers.size} SAVED",
                color = if (providers.isEmpty()) Muted else InkText
            )
        }
        Spacer(Modifier.height(12.dp))
        Text(
            text = "Keep several OpenAI-compatible endpoints on this device and switch the active one whenever you want. Keys are encrypted with Android Keystore.",
            color = SoftText,
            fontFamily = SpaceGrotesk,
            fontSize = 14.sp,
            lineHeight = 21.sp
        )
        Spacer(Modifier.height(22.dp))

        if (providers.isEmpty()) {
            GlassDivider()
            Spacer(Modifier.height(20.dp))
            Text(
                text = "No providers yet",
                color = InkText,
                fontFamily = SpaceGrotesk,
                fontWeight = FontWeight.SemiBold,
                fontSize = 18.sp
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Add an endpoint URL, a model ID and an API key. Plain http:// only works for localhost or your home LAN.",
                color = Muted,
                fontFamily = SpaceGrotesk,
                fontSize = 13.sp,
                lineHeight = 19.sp
            )
            Spacer(Modifier.height(18.dp))
            GlassButton(
                text = "Add provider",
                onClick = onAdd,
                modifier = Modifier.fillMaxWidth(),
                prominent = true
            )
        } else {
            GlassDivider()
            providers.forEach { provider ->
                ProviderRow(
                    provider = provider,
                    active = provider.id == activeId,
                    onActivate = { onActivate(provider.id) },
                    onEdit = { onEdit(provider) },
                    onDelete = { onDelete(provider.id) }
                )
                GlassDivider()
            }
            Spacer(Modifier.height(20.dp))
            GlassButton(
                text = "Add another provider",
                onClick = onAdd,
                modifier = Modifier.fillMaxWidth()
            )
        }
        Spacer(Modifier.height(118.dp))
    }
}

@Composable
private fun ProviderRow(
    provider: Provider,
    active: Boolean,
    onActivate: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    var confirming by remember(provider.id) { mutableStateOf(false) }
    val palette = remember(provider.model, provider.baseUrl) {
        ModelPalette.forModel(provider.model, provider.baseUrl)
    }
    Column(Modifier.fillMaxWidth().padding(vertical = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = provider.displayName,
                    color = InkText,
                    fontFamily = SpaceGrotesk,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 17.sp,
                    maxLines = 1
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = provider.model.ifBlank { "No model" },
                    color = SoftText,
                    fontFamily = JetBrainsMono,
                    fontSize = 12.sp,
                    maxLines = 1
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "${palette.label} / ${provider.host ?: provider.baseUrl.ifBlank { "No endpoint" }}",
                    color = Muted,
                    fontFamily = JetBrainsMono,
                    fontSize = 11.sp,
                    maxLines = 1
                )
                if (provider.hasEmbedding) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "Embeddings ${provider.embedModel}",
                        color = Muted,
                        fontFamily = JetBrainsMono,
                        fontSize = 11.sp,
                        maxLines = 1
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            if (active) {
                StatusCapsule(text = "ACTIVE", color = InkText)
            } else {
                TagButton(text = "USE", onClick = onActivate, filled = true)
            }
        }

        if (!provider.isComplete) {
            Spacer(Modifier.height(10.dp))
            Text(
                text = "Incomplete: add the missing endpoint, model or API key.",
                color = Warn,
                fontFamily = SpaceGrotesk,
                fontSize = 12.sp,
                lineHeight = 17.sp
            )
        }

        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (confirming) {
                Text(
                    text = "Remove this provider?",
                    color = InkText,
                    fontFamily = SpaceGrotesk,
                    fontSize = 13.sp,
                    modifier = Modifier.weight(1f)
                )
                TagButton(text = "CANCEL", onClick = { confirming = false })
                Spacer(Modifier.width(6.dp))
                TagButton(
                    text = "REMOVE",
                    onClick = {
                        confirming = false
                        onDelete()
                    },
                    danger = true
                )
            } else {
                Spacer(Modifier.weight(1f))
                TagButton(text = "DELETE", onClick = { confirming = true })
                Spacer(Modifier.width(8.dp))
                TagButton(text = "EDIT", onClick = onEdit)
            }
        }
    }
}

@Composable
private fun ProviderEditor(
    draft: ProviderDraft,
    onChange: (ProviderDraft) -> Unit,
    onBack: () -> Unit,
    validate: (ProviderDraft) -> String?,
    onSave: (ProviderDraft) -> Unit
) {
    var error by remember(draft.id) { mutableStateOf<String?>(null) }
    val submit: () -> Unit = {
        val problem = validate(draft)
        if (problem != null) {
            error = problem
        } else {
            error = null
            onSave(draft)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .navigationBarsPadding()
    ) {
        Spacer(Modifier.height(12.dp))
        SubPageHeader(
            title = if (draft.id == null) "Add provider" else "Edit provider",
            onBack = onBack
        )
        Spacer(Modifier.height(18.dp))
        PalettePreview(model = draft.model, baseUrl = draft.baseUrl)
        Spacer(Modifier.height(18.dp))
        GlassDivider()
        Spacer(Modifier.height(20.dp))

        GlassField(
            label = "NAME (OPTIONAL)",
            value = draft.name,
            onValueChange = { onChange(draft.copy(name = it)); error = null },
            placeholder = "e.g. OpenAI, Local Ollama, OpenRouter",
            mono = false,
            imeAction = ImeAction.Next
        )
        Spacer(Modifier.height(16.dp))
        GlassField(
            label = "API ENDPOINT",
            value = draft.baseUrl,
            onValueChange = { onChange(draft.copy(baseUrl = it)); error = null },
            placeholder = "https://api.openai.com/v1",
            keyboardType = KeyboardType.Uri,
            imeAction = ImeAction.Next
        )
        Spacer(Modifier.height(16.dp))
        GlassField(
            label = "MODEL ID",
            value = draft.model,
            onValueChange = { onChange(draft.copy(model = it)); error = null },
            placeholder = "e.g. gpt-4.1-mini",
            imeAction = ImeAction.Next
        )
        Spacer(Modifier.height(16.dp))
        GlassField(
            label = "API KEY",
            value = draft.apiKey,
            onValueChange = { onChange(draft.copy(apiKey = it)); error = null },
            placeholder = if (draft.hasStoredKey) "Saved. Leave blank to keep it." else "sk-…",
            secret = true,
            keyboardType = KeyboardType.Password,
            imeAction = ImeAction.Done,
            onDone = submit
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = "The key is encrypted on this device and sent only to this endpoint. Leave it blank while editing to keep the saved key.",
            color = Muted,
            fontFamily = SpaceGrotesk,
            fontSize = 12.sp,
            lineHeight = 17.sp
        )

        Spacer(Modifier.height(26.dp))
        GlassDivider()
        Spacer(Modifier.height(20.dp))
        SectionLabel("EMBEDDING MODEL", "OPTIONAL")
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Powers loop detection and routine recall. It never plans actions. Leave the model blank to keep both off. For Ollama on your LAN, enter nomic-embed-text and leave the endpoint and key empty to reuse the chat ones.",
            color = Muted,
            fontFamily = SpaceGrotesk,
            fontSize = 12.sp,
            lineHeight = 18.sp
        )
        Spacer(Modifier.height(16.dp))
        GlassField(
            label = "EMBEDDING MODEL",
            value = draft.embedModel,
            onValueChange = { onChange(draft.copy(embedModel = it)); error = null },
            placeholder = "nomic-embed-text",
            imeAction = ImeAction.Next
        )
        Spacer(Modifier.height(16.dp))
        GlassField(
            label = "EMBEDDING ENDPOINT (OPTIONAL)",
            value = draft.embedBaseUrl,
            onValueChange = { onChange(draft.copy(embedBaseUrl = it)); error = null },
            placeholder = "Same as the chat endpoint",
            keyboardType = KeyboardType.Uri,
            imeAction = ImeAction.Next
        )
        Spacer(Modifier.height(16.dp))
        GlassField(
            label = "EMBEDDING API KEY (OPTIONAL)",
            value = draft.embedApiKey,
            onValueChange = { onChange(draft.copy(embedApiKey = it)); error = null },
            placeholder = if (draft.hasStoredEmbedKey) "Saved. Leave blank to keep it." else "Same as the chat key",
            secret = true,
            keyboardType = KeyboardType.Password,
            imeAction = ImeAction.Done,
            onDone = submit
        )

        error?.let { message ->
            Spacer(Modifier.height(12.dp))
            NoticeStrip(message)
        }

        Spacer(Modifier.height(20.dp))
        GlassButton(
            text = if (draft.id == null) "Save provider" else "Save changes",
            onClick = submit,
            modifier = Modifier.fillMaxWidth(),
            prominent = true
        )
        Spacer(Modifier.height(10.dp))
        GlassButton(
            text = "Cancel",
            onClick = onBack,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(40.dp))
    }
}

/** Shows which model palette the endpoint resolves to, updating as the model ID is typed. */
@Composable
private fun PalettePreview(model: String, baseUrl: String) {
    val palette = remember(model, baseUrl) { ModelPalette.forModel(model, baseUrl) }
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = palette.label,
                    color = InkText,
                    fontFamily = SpaceGrotesk,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 16.sp,
                    maxLines = 1
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "Palette the floating console uses for this model. The app itself stays black and white.",
                    color = Muted,
                    fontFamily = SpaceGrotesk,
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            palette.surfaceColors.forEach { argb ->
                Box(
                    Modifier
                        .weight(1f)
                        .height(6.dp)
                        .clip(PillShape)
                        .background(Color(argb))
                )
            }
        }
    }
}
