package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AddComment
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.local.AppSettings
import com.example.data.local.ChatMessageEntity
import com.example.data.local.ChatSessionEntity
import com.example.data.local.CodingProjectEntity
import com.example.data.local.PromptSnippetEntity
import com.example.data.remote.AiModelInfo
import com.example.data.remote.AiProvider
import com.example.ui.components.CodeMessageBubble
import com.example.ui.components.ModelSelectorBottomSheet
import com.example.ui.components.SnippetsManagerBottomSheet
import com.example.ui.theme.LocalCodePocketColors

@Composable
fun ChatScreen(
    settings: AppSettings,
    projects: List<CodingProjectEntity>,
    sessions: List<ChatSessionEntity>,
    activeSessionId: Long?,
    messages: List<ChatMessageEntity>,
    promptSnippets: List<PromptSnippetEntity>,
    streamingText: String?,
    activeRouteStatus: String?,
    isGenerating: Boolean,
    liveGroqModels: List<AiModelInfo>,
    isRefreshingGroq: Boolean,
    isGroqConfigured: Boolean,
    isClaudeConfigured: Boolean,
    isOpenAiConfigured: Boolean,
    isGeminiConfigured: Boolean = false,
    onSelectSession: (Long) -> Unit,
    onCreateSession: (Long, String) -> Unit,
    onClearSession: () -> Unit,
    onSelectModel: (AiProvider, String) -> Unit,
    onRefreshGroqModels: () -> Unit,
    onSendPrompt: (String) -> Unit,
    onCancelGeneration: () -> Unit,
    onAddSnippet: (String, String, String, String) -> Unit,
    onDeleteSnippet: (Long) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val extras = LocalCodePocketColors.current
    var promptText by remember { mutableStateOf("") }
    var isInputFocused by remember { mutableStateOf(false) }
    var showModelSheet by remember { mutableStateOf(false) }
    var showSnippetsSheet by remember { mutableStateOf(false) }
    var showSessionsMenu by remember { mutableStateOf(false) }
    var isListening by remember { mutableStateOf(false) }

    val listState = rememberLazyListState()
    LaunchedEffect(messages.size, streamingText) {
        if (messages.isNotEmpty() || streamingText != null) {
            listState.animateScrollToItem((messages.size + if (streamingText != null) 1 else 0).coerceAtLeast(0))
        }
    }

    val speechRecognizer = remember(context) {
        if (SpeechRecognizer.isRecognitionAvailable(context)) {
            SpeechRecognizer.createSpeechRecognizer(context)
        } else null
    }

    DisposableEffect(speechRecognizer) {
        val listener = object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) { isListening = true }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() { isListening = false }
            override fun onError(error: Int) {
                isListening = false
                onShowMessage("Voice input stopped (code $error).")
            }
            override fun onResults(results: Bundle?) {
                isListening = false
                val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (!spoken.isNullOrBlank()) {
                    promptText = if (promptText.isBlank()) spoken else "$promptText $spoken"
                    if (settings.autoSendVoice) {
                        onSendPrompt(promptText)
                        promptText = ""
                    }
                }
            }
            override fun onPartialResults(partialResults: Bundle?) {
                val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (!partial.isNullOrBlank()) {
                    promptText = partial
                }
            }
            override fun onEvent(eventType: Int, params: Bundle?) {}
        }
        speechRecognizer?.setRecognitionListener(listener)
        onDispose {
            speechRecognizer?.destroy()
        }
    }

    val startSpeechCapture: () -> Unit = {
        if (speechRecognizer == null) {
            onShowMessage("Speech recognition service unavailable on this device.")
        } else {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            }
            speechRecognizer.startListening(intent)
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startSpeechCapture() else onShowMessage("Microphone permission denied.")
    }

    val activeSession = sessions.firstOrNull { it.id == activeSessionId }
    val activeProject = projects.firstOrNull { it.id == activeSession?.projectId } ?: projects.firstOrNull()

    Column(
        modifier = modifier.fillMaxSize()
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = activeProject?.name ?: "CodePocket CLI",
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.Forum,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = activeSession?.title ?: "Main Session",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            IconButton(
                                onClick = { showSessionsMenu = true },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(Icons.Filled.ExpandMore, contentDescription = "Switch session", modifier = Modifier.size(18.dp))
                            }
                            DropdownMenu(
                                expanded = showSessionsMenu,
                                onDismissRequest = { showSessionsMenu = false }
                            ) {
                                sessions.forEach { session ->
                                    DropdownMenuItem(
                                        text = { Text(session.title) },
                                        onClick = {
                                            onSelectSession(session.id)
                                            showSessionsMenu = false
                                        }
                                    )
                                }
                            }
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { showModelSheet = true },
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("model_selector_chip")
                        ) {
                            Icon(Icons.Filled.Tune, contentDescription = stringResource(R.string.cd_select_model))
                        }
                        IconButton(
                            onClick = { showSnippetsSheet = true },
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("manage_snippets_button")
                        ) {
                            Icon(Icons.Filled.Bookmarks, contentDescription = "Manage slash commands and snippets")
                        }
                        IconButton(
                            onClick = {
                                val pid = activeProject?.id ?: 1L
                                onCreateSession(pid, "Session ${sessions.size + 1}")
                            },
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("new_session_button")
                        ) {
                            Icon(Icons.Filled.AddComment, contentDescription = stringResource(R.string.cd_new_session))
                        }
                        IconButton(
                            onClick = onClearSession,
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("clear_chat_button")
                        ) {
                            Icon(Icons.Filled.DeleteOutline, contentDescription = "Clear session")
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            promptSnippets.forEach { snippet ->
                AssistChip(
                    onClick = { promptText = snippet.promptTemplate },
                    label = { Text(snippet.slashCommand, style = MaterialTheme.typography.labelMedium) },
                    modifier = Modifier.testTag("cmd_chip_${snippet.slashCommand.removePrefix("/")}")
                )
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (messages.isEmpty() && streamingText == null) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.img_empty_terminal),
                                contentDescription = stringResource(R.string.cd_empty_terminal),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(140.dp)
                                    .clip(MaterialTheme.shapes.medium),
                                contentScale = ContentScale.Crop
                            )
                            Text(
                                text = "Ready to Code Anywhere",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "Tap a quick command above, dictate with voice, or type your coding request below.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            items(messages, key = { it.id }) { msg ->
                CodeMessageBubble(message = msg)
            }

            if (streamingText != null) {
                item(key = "streaming_bubble") {
                    CodeMessageBubble(
                        message = ChatMessageEntity(
                            sessionId = activeSessionId ?: 0L,
                            role = "assistant",
                            content = if (streamingText.isEmpty()) "Thinking..." else streamingText,
                            providerId = settings.selectedProvider,
                            modelId = settings.selectedModelId
                        )
                    )
                }
            }
        }

        val matchingSlash = remember(promptText, promptSnippets) {
            if (promptText.startsWith("/") && !promptText.contains(" ")) {
                promptSnippets.filter { it.slashCommand.startsWith(promptText.lowercase()) }.take(4)
            } else emptyList()
        }

        if (matchingSlash.isNotEmpty()) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                tonalElevation = 6.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                    matchingSlash.forEach { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { promptText = item.promptTemplate }
                                .padding(vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = item.slashCommand,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // Elevated sleek Chat Composer Box
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
                tonalElevation = 4.dp,
                shadowElevation = 2.dp,
                border = BorderStroke(
                    width = if (isInputFocused || isListening) 1.5.dp else 1.dp,
                    color = when {
                        isListening -> MaterialTheme.colorScheme.error
                        isInputFocused -> extras.accentCyan
                        else -> extras.borderSubtle
                    }
                )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 10.dp, end = 8.dp, top = 4.dp, bottom = 6.dp)
                ) {
                    TextField(
                        value = promptText,
                        onValueChange = { promptText = it },
                        placeholder = {
                            Text(
                                text = if (isListening) "Listening to your voice..." else "Message CodePocket AI or type /...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                            )
                        },
                        minLines = 1,
                        maxLines = 5,
                        textStyle = MaterialTheme.typography.bodyLarge,
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            disabledContainerColor = Color.Transparent,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                            disabledIndicatorColor = Color.Transparent,
                            cursorColor = extras.accentCyan
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .onFocusChanged { isInputFocused = it.isFocused }
                            .testTag("chat_prompt_input")
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                onClick = {
                                    if (isListening) {
                                        speechRecognizer?.stopListening()
                                        isListening = false
                                    } else {
                                        val hasPerm = ContextCompat.checkSelfPermission(
                                            context,
                                            Manifest.permission.RECORD_AUDIO
                                        ) == PackageManager.PERMISSION_GRANTED
                                        if (hasPerm) startSpeechCapture() else micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    }
                                },
                                shape = CircleShape,
                                color = if (isListening) {
                                    MaterialTheme.colorScheme.errorContainer
                                } else {
                                    MaterialTheme.colorScheme.surface.copy(alpha = 0.7f)
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("voice_input_button")
                            ) {
                                Box(
                                    modifier = Modifier.padding(10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (isListening) Icons.Filled.Stop else Icons.Filled.Mic,
                                        contentDescription = stringResource(R.string.cd_voice_input),
                                        tint = if (isListening) MaterialTheme.colorScheme.error else extras.accentCyan,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }

                            Surface(
                                onClick = { showSnippetsSheet = true },
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f),
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Box(
                                    modifier = Modifier.padding(10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Code,
                                        contentDescription = "Slash commands",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }

                        FilledIconButton(
                            onClick = {
                                if (isGenerating) {
                                    onCancelGeneration()
                                } else if (promptText.isNotBlank()) {
                                    onSendPrompt(promptText)
                                    promptText = ""
                                }
                            },
                            enabled = isGenerating || promptText.isNotBlank(),
                            shape = CircleShape,
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = when {
                                    isGenerating -> MaterialTheme.colorScheme.error
                                    promptText.isNotBlank() -> MaterialTheme.colorScheme.primary
                                    else -> MaterialTheme.colorScheme.surface
                                },
                                contentColor = when {
                                    isGenerating -> MaterialTheme.colorScheme.onError
                                    promptText.isNotBlank() -> MaterialTheme.colorScheme.onPrimary
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            ),
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("send_prompt_button")
                        ) {
                            Icon(
                                imageVector = if (isGenerating) Icons.Filled.Stop else Icons.AutoMirrored.Filled.Send,
                                contentDescription = stringResource(R.string.cd_send_message),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    if (showModelSheet) {
        ModelSelectorBottomSheet(
            selectedProviderId = settings.selectedProvider,
            selectedModelId = settings.selectedModelId,
            customModelId = settings.customModelId,
            liveGroqModels = liveGroqModels,
            isRefreshingGroq = isRefreshingGroq,
            isGroqConfigured = isGroqConfigured,
            isClaudeConfigured = isClaudeConfigured,
            isOpenAiConfigured = isOpenAiConfigured,
            isGeminiConfigured = isGeminiConfigured,
            onRefreshGroqModels = onRefreshGroqModels,
            onSelectModel = onSelectModel,
            onDismiss = { showModelSheet = false }
        )
    }

    if (showSnippetsSheet) {
        SnippetsManagerBottomSheet(
            snippets = promptSnippets,
            onInsertSnippet = { snippet -> promptText = snippet.promptTemplate },
            onAddSnippet = onAddSnippet,
            onDeleteSnippet = onDeleteSnippet,
            onDismiss = { showSnippetsSheet = false }
        )
    }
}
