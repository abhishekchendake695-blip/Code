package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.ChatMessageEntity
import com.example.data.remote.AiModelInfo
import com.example.data.remote.AiProvider
import com.example.data.remote.ModelCatalog
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalCodePocketColors

private sealed interface MessageSegment {
    data class Plain(val text: String) : MessageSegment
    data class Code(val language: String, val code: String) : MessageSegment
}

private fun parseMessageSegments(raw: String): List<MessageSegment> {
    val segments = mutableListOf<MessageSegment>()
    val regex = Regex("```([a-zA-Z0-9_+-]*)\\n([\\s\\S]*?)```")
    var lastIndex = 0
    for (match in regex.findAll(raw)) {
        if (match.range.first > lastIndex) {
            val plain = raw.substring(lastIndex, match.range.first).trim()
            if (plain.isNotEmpty()) segments.add(MessageSegment.Plain(plain))
        }
        val lang = match.groupValues[1].ifBlank { "code" }
        val code = match.groupValues[2].trimEnd()
        segments.add(MessageSegment.Code(lang, code))
        lastIndex = match.range.last + 1
    }
    if (lastIndex < raw.length) {
        val tail = raw.substring(lastIndex).trim()
        if (tail.isNotEmpty()) segments.add(MessageSegment.Plain(tail))
    }
    if (segments.isEmpty()) segments.add(MessageSegment.Plain(raw))
    return segments
}

@Composable
fun FirebaseNoticeBanner(
    modifier: Modifier = Modifier
) {
    val extras = LocalCodePocketColors.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = extras.warningContainer.copy(alpha = 0.7f),
        border = BorderStroke(1.dp, extras.warning.copy(alpha = 0.5f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Info,
                contentDescription = null,
                tint = extras.warning,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = stringResource(R.string.gemini_firebase_notice),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
fun CodeMessageBubble(
    message: ChatMessageEntity,
    modifier: Modifier = Modifier
) {
    val isUser = message.role == "user"
    val isSystem = message.role == "system"
    val extras = LocalCodePocketColors.current
    val clipboard = LocalClipboardManager.current
    val segments = remember(message.content) { parseMessageSegments(message.content) }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(if (isUser) 0.86f else 0.96f),
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = if (isUser) 18.dp else 4.dp,
                bottomEnd = if (isUser) 4.dp else 18.dp
            ),
            color = when {
                isUser -> MaterialTheme.colorScheme.primaryContainer
                isSystem -> MaterialTheme.colorScheme.errorContainer
                else -> MaterialTheme.colorScheme.surfaceVariant
            },
            border = BorderStroke(
                width = 1.dp,
                color = when {
                    isUser -> MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                    isSystem -> MaterialTheme.colorScheme.error.copy(alpha = 0.4f)
                    else -> extras.borderSubtle
                }
            )
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = when {
                            isUser -> "You"
                            isSystem -> "System"
                            else -> "CodePocket AI"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isUser) MaterialTheme.colorScheme.primary else extras.success,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (message.executionTimeMs > 0L && !isUser) {
                        Text(
                            text = "${message.executionTimeMs}ms",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                segments.forEach { seg ->
                    when (seg) {
                        is MessageSegment.Plain -> {
                            Text(
                                text = seg.text,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        is MessageSegment.Code -> {
                            var copied by remember { mutableStateOf(false) }
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = MaterialTheme.shapes.small,
                                color = extras.codeBackground,
                                border = BorderStroke(1.dp, extras.borderSubtle)
                            ) {
                                Column {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.5f))
                                            .padding(horizontal = 10.dp, vertical = 4.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = seg.language,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = extras.accentCyan
                                        )
                                        IconButton(
                                            onClick = {
                                                clipboard.setText(AnnotatedString(seg.code))
                                                copied = true
                                            },
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .testTag("copy_code_button")
                                        ) {
                                            Icon(
                                                imageVector = if (copied) Icons.Filled.Check else Icons.Filled.ContentCopy,
                                                contentDescription = stringResource(R.string.cd_copy_code),
                                                tint = if (copied) extras.success else MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState())
                                            .padding(12.dp)
                                    ) {
                                        Text(
                                            text = seg.code,
                                            fontFamily = JetBrainsMonoFontFamily,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = extras.codeOnBackground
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModelSelectorBottomSheet(
    selectedProviderId: String,
    selectedModelId: String,
    customModelId: String,
    liveGroqModels: List<AiModelInfo>,
    isRefreshingGroq: Boolean,
    isGroqConfigured: Boolean,
    isClaudeConfigured: Boolean,
    isOpenAiConfigured: Boolean,
    isGeminiConfigured: Boolean = false,
    onRefreshGroqModels: () -> Unit,
    onSelectModel: (AiProvider, String) -> Unit,
    onDismiss: () -> Unit
) {
    var activeTab by remember {
        mutableStateOf(
            AiProvider.entries.firstOrNull { it.id == selectedProviderId } ?: AiProvider.GROQ
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Select AI Model",
                        style = MaterialTheme.typography.headlineSmall
                    )
                    Text(
                        text = "Groq, Claude Code, Codex, Gemini & Custom APIs",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (activeTab == AiProvider.GROQ) {
                    TextButton(
                        onClick = onRefreshGroqModels,
                        enabled = !isRefreshingGroq && isGroqConfigured,
                        modifier = Modifier.testTag("refresh_groq_models_button")
                    ) {
                        if (isRefreshingGroq) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Sync Groq")
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AiProvider.entries.forEach { provider ->
                    val icon = when (provider) {
                        AiProvider.GROQ -> Icons.Filled.Bolt
                        AiProvider.CLAUDE -> Icons.Filled.Terminal
                        AiProvider.OPENAI_CODEX -> Icons.Filled.Terminal
                        AiProvider.GEMINI -> Icons.Filled.AutoAwesome
                        AiProvider.CUSTOM_API -> Icons.Filled.Hub
                    }
                    FilterChip(
                        selected = activeTab == provider,
                        onClick = { activeTab = provider },
                        label = { Text(provider.label) },
                        leadingIcon = {
                            Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        modifier = Modifier.testTag("provider_tab_${provider.id.lowercase()}")
                    )
                }
            }

            when {
                activeTab == AiProvider.GEMINI && !isGeminiConfigured -> FirebaseNoticeBanner()
                activeTab == AiProvider.GROQ && !isGroqConfigured -> {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            text = stringResource(R.string.groq_key_missing_notice),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
                activeTab == AiProvider.CLAUDE && !isClaudeConfigured -> {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            text = "Enter your Anthropic Claude API key in Settings -> All API Keys to enable live Claude 4 & 3.7 inference.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
                activeTab == AiProvider.OPENAI_CODEX && !isOpenAiConfigured -> {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            text = "Enter your OpenAI Codex API key in Settings -> All API Keys to enable live Codex, o3, o4-mini & GPT-4.1 inference.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }

            val modelsToShow: List<AiModelInfo> = when (activeTab) {
                AiProvider.GROQ -> {
                    if (liveGroqModels.isNotEmpty()) {
                        val liveIds = liveGroqModels.map { it.id }.toSet()
                        liveGroqModels + ModelCatalog.defaultGroqModels.filterNot { it.id in liveIds }
                    } else {
                        ModelCatalog.defaultGroqModels
                    }
                }
                AiProvider.CLAUDE -> ModelCatalog.claudeModels
                AiProvider.OPENAI_CODEX -> ModelCatalog.codexModels
                AiProvider.GEMINI -> ModelCatalog.geminiModels
                AiProvider.CUSTOM_API -> listOf(
                    AiModelInfo(
                        id = customModelId.ifBlank { "gpt-4o-mini" },
                        displayName = "Custom Endpoint (${customModelId.ifBlank { "gpt-4o-mini" }})",
                        provider = AiProvider.CUSTOM_API,
                        badge = "OpenAI API",
                        contextWindow = "Custom",
                        description = "Routes to the Custom API base URL configured in Pipeline."
                    )
                )
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(340.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 12.dp)
            ) {
                items(modelsToShow, key = { "${it.provider.id}_${it.id}" }) { model ->
                    val isSelected = selectedProviderId == model.provider.id && selectedModelId == model.id
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.medium)
                            .clickable {
                                onSelectModel(model.provider, model.id)
                                onDismiss()
                            }
                            .testTag("model_item_${model.id}"),
                        colors = CardDefaults.cardColors(
                            containerColor = if (isSelected) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            }
                        ),
                        border = if (isSelected) {
                            BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                        } else {
                            null
                        }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = model.displayName,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = MaterialTheme.colorScheme.surface
                                    ) {
                                        Text(
                                            text = if (model.isFromLiveDiscovery) "Live • ${model.badge}" else model.badge,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = model.id,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = model.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
