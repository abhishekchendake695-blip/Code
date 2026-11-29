package com.example.data.remote

import android.util.Log
import com.example.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit

data class ChatTurn(
    val role: String,
    val content: String
)

data class RouteTarget(
    val provider: AiProvider,
    val modelId: String,
    val personaLabel: String
)

sealed interface AiStreamEvent {
    data class RouteStatus(val message: String, val provider: AiProvider, val modelId: String) : AiStreamEvent
    data class Chunk(val accumulatedText: String) : AiStreamEvent
    data class Completed(
        val fullText: String,
        val resolvedProvider: AiProvider,
        val resolvedModelId: String,
        val failoverNote: String? = null,
        val isPlaceholderNotice: Boolean = false,
        val latencyMs: Long = 0L
    ) : AiStreamEvent

    data class Error(val message: String) : AiStreamEvent
}

data class RuntimeApiKeys(
    val groqApiKey: String = "",
    val claudeApiKey: String = "",
    val openAiApiKey: String = "",
    val geminiApiKey: String = "",
    val customApiKey: String = ""
)

interface AiRepository {
    fun isGroqConfigured(runtimeKeys: RuntimeApiKeys = RuntimeApiKeys()): Boolean
    fun isClaudeConfigured(runtimeKeys: RuntimeApiKeys = RuntimeApiKeys()): Boolean
    fun isOpenAiConfigured(runtimeKeys: RuntimeApiKeys = RuntimeApiKeys()): Boolean
    fun isGeminiConfigured(runtimeKeys: RuntimeApiKeys = RuntimeApiKeys()): Boolean
    fun isCustomApiConfigured(runtimeKeys: RuntimeApiKeys = RuntimeApiKeys()): Boolean
    fun streamChatWithFailover(
        requestedProvider: AiProvider,
        requestedModelId: String,
        history: List<ChatTurn>,
        projectContext: String,
        customBaseUrl: String,
        customModelId: String,
        autoFailoverEnabled: Boolean,
        routeAgentsViaGroq: Boolean,
        runtimeKeys: RuntimeApiKeys = RuntimeApiKeys()
    ): Flow<AiStreamEvent>

    suspend fun fetchGroqModels(runtimeKeys: RuntimeApiKeys = RuntimeApiKeys()): Result<List<AiModelInfo>>
    suspend fun checkCustomEndpointHealth(
        baseUrl: String,
        runtimeKeys: RuntimeApiKeys = RuntimeApiKeys()
    ): Result<String>
}

class UnifiedAiRepository : AiRepository {

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private fun resolveGroqKey(runtimeKeys: RuntimeApiKeys): String {
        val rt = runtimeKeys.groqApiKey.trim()
        if (rt.isNotEmpty()) return rt
        return BuildConfig.GROQ_API_KEY.takeIf { it.isNotBlank() && it != "MY_GROQ_API_KEY" }.orEmpty()
    }

    private fun resolveClaudeKey(runtimeKeys: RuntimeApiKeys): String {
        val rt = runtimeKeys.claudeApiKey.trim()
        if (rt.isNotEmpty()) return rt
        return BuildConfig.ANTHROPIC_API_KEY.takeIf { it.isNotBlank() && it != "MY_ANTHROPIC_API_KEY" }.orEmpty()
    }

    private fun resolveOpenAiKey(runtimeKeys: RuntimeApiKeys): String {
        val rt = runtimeKeys.openAiApiKey.trim()
        if (rt.isNotEmpty()) return rt
        return BuildConfig.OPENAI_API_KEY.takeIf { it.isNotBlank() && it != "MY_OPENAI_API_KEY" }.orEmpty()
    }

    private fun resolveGeminiKey(runtimeKeys: RuntimeApiKeys): String = runtimeKeys.geminiApiKey.trim()

    private fun resolveCustomKey(runtimeKeys: RuntimeApiKeys): String {
        val rt = runtimeKeys.customApiKey.trim()
        if (rt.isNotEmpty()) return rt
        return BuildConfig.CUSTOM_API_KEY.takeIf { it.isNotBlank() && it != "MY_CUSTOM_API_KEY" }.orEmpty()
    }

    override fun isGroqConfigured(runtimeKeys: RuntimeApiKeys): Boolean = resolveGroqKey(runtimeKeys).isNotBlank()

    override fun isClaudeConfigured(runtimeKeys: RuntimeApiKeys): Boolean = resolveClaudeKey(runtimeKeys).isNotBlank()

    override fun isOpenAiConfigured(runtimeKeys: RuntimeApiKeys): Boolean = resolveOpenAiKey(runtimeKeys).isNotBlank()

    override fun isGeminiConfigured(runtimeKeys: RuntimeApiKeys): Boolean = resolveGeminiKey(runtimeKeys).isNotBlank()

    override fun isCustomApiConfigured(runtimeKeys: RuntimeApiKeys): Boolean = resolveCustomKey(runtimeKeys).isNotBlank()

    override fun streamChatWithFailover(
        requestedProvider: AiProvider,
        requestedModelId: String,
        history: List<ChatTurn>,
        projectContext: String,
        customBaseUrl: String,
        customModelId: String,
        autoFailoverEnabled: Boolean,
        routeAgentsViaGroq: Boolean,
        runtimeKeys: RuntimeApiKeys
    ): Flow<AiStreamEvent> = flow {
        val personaPrefix = when (requestedProvider) {
            AiProvider.CLAUDE -> "Act with the precision of Claude Code CLI ($requestedModelId): provide exact multi-file diffs, npm/python3/docker commands, and verification steps."
            AiProvider.OPENAI_CODEX -> "Act with the precision of OpenAI Codex CLI ($requestedModelId): output concise terminal edits, test commands, and safe shell workflows."
            else -> "You are CodePocket, an expert mobile coding agent helping engineers across npm/Node.js, Python 3, Go, Rust, Flutter, Kotlin, Docker, Claude Code, and Codex CLI workflows."
        }

        val candidates = buildRouteChain(
            requestedProvider = requestedProvider,
            requestedModelId = requestedModelId,
            customBaseUrl = customBaseUrl,
            customModelId = customModelId,
            autoFailoverEnabled = autoFailoverEnabled,
            routeAgentsViaGroq = routeAgentsViaGroq,
            runtimeKeys = runtimeKeys
        )

        val failureReasons = mutableListOf<String>()

        for ((index, target) in candidates.withIndex()) {
            val isFallback = index > 0 || target.provider != requestedProvider || target.modelId != requestedModelId
            val statusMsg = if (isFallback) {
                "Routing ${requestedProvider.label} -> ${target.provider.label} (${target.modelId})"
            } else {
                "Running ${target.provider.label} (${target.modelId})"
            }
            emit(AiStreamEvent.RouteStatus(statusMsg, target.provider, target.modelId))

            var succeeded = false
            var latestError: String? = null

            val singleStream = executeSingleTarget(
                target = target,
                personaPrefix = personaPrefix,
                history = history,
                projectContext = projectContext,
                customBaseUrl = customBaseUrl,
                runtimeKeys = runtimeKeys
            )

            singleStream.collect { event ->
                when (event) {
                    is AiStreamEvent.Chunk -> emit(event)
                    is AiStreamEvent.Completed -> {
                        val note = if (isFallback && failureReasons.isNotEmpty()) {
                            "Auto-failover: ${failureReasons.last()} -> switched to ${target.provider.label} (${target.modelId})"
                        } else if (target.provider != requestedProvider) {
                            "${requestedProvider.label} workflow executed via ${target.provider.label} (${target.modelId})"
                        } else null
                        emit(event.copy(failoverNote = note))
                        succeeded = true
                    }
                    is AiStreamEvent.Error -> {
                        latestError = event.message
                    }
                    is AiStreamEvent.RouteStatus -> Unit
                }
            }

            if (succeeded) {
                return@flow
            }

            val errDesc = "${target.provider.label}/${target.modelId}: ${latestError ?: "failed"}"
            failureReasons.add(errDesc)
            Log.w(TAG, "Route candidate failed -> $errDesc")

            if (!autoFailoverEnabled) {
                emit(AiStreamEvent.Error(latestError ?: "Inference failed."))
                return@flow
            }
        }

        emit(
            AiStreamEvent.Error(
                "All configured providers failed: ${failureReasons.joinToString(" | ")}"
            )
        )
    }

    private fun buildRouteChain(
        requestedProvider: AiProvider,
        requestedModelId: String,
        customBaseUrl: String,
        customModelId: String,
        autoFailoverEnabled: Boolean,
        routeAgentsViaGroq: Boolean,
        runtimeKeys: RuntimeApiKeys
    ): List<RouteTarget> {
        val list = mutableListOf<RouteTarget>()
        val hasCustomUrl = customBaseUrl.trim().startsWith("http://") || customBaseUrl.trim().startsWith("https://")

        fun addUnique(provider: AiProvider, modelId: String, label: String) {
            if (list.none { it.provider == provider && it.modelId == modelId }) {
                list.add(RouteTarget(provider, modelId, label))
            }
        }

        when (requestedProvider) {
            AiProvider.CLAUDE -> {
                if (isClaudeConfigured(runtimeKeys)) {
                    addUnique(AiProvider.CLAUDE, requestedModelId, "Claude Native")
                } else if (routeAgentsViaGroq && isGroqConfigured(runtimeKeys)) {
                    addUnique(AiProvider.GROQ, "llama-3.3-70b-versatile", "Claude via Groq")
                } else if (!autoFailoverEnabled) {
                    addUnique(AiProvider.CLAUDE, requestedModelId, "Claude Native")
                }
            }
            AiProvider.OPENAI_CODEX -> {
                if (isOpenAiConfigured(runtimeKeys)) {
                    addUnique(AiProvider.OPENAI_CODEX, requestedModelId, "Codex Native")
                } else if (routeAgentsViaGroq && isGroqConfigured(runtimeKeys)) {
                    addUnique(AiProvider.GROQ, "qwen/qwen3-32b", "Codex via Groq")
                } else if (!autoFailoverEnabled) {
                    addUnique(AiProvider.OPENAI_CODEX, requestedModelId, "Codex Native")
                }
            }
            AiProvider.GROQ -> addUnique(AiProvider.GROQ, requestedModelId, "Groq Primary")
            AiProvider.GEMINI -> addUnique(AiProvider.GEMINI, requestedModelId, "Gemini")
            AiProvider.CUSTOM_API -> addUnique(AiProvider.CUSTOM_API, requestedModelId, "Custom API")
        }

        if (!autoFailoverEnabled) return list

        if (isGroqConfigured(runtimeKeys)) {
            addUnique(AiProvider.GROQ, "llama-3.3-70b-versatile", "Groq Llama 3.3 70B")
            addUnique(AiProvider.GROQ, "qwen/qwen3-32b", "Groq Qwen 3 32B")
            addUnique(AiProvider.GROQ, "llama-3.1-8b-instant", "Groq Llama 3.1 8B")
        }

        if (isClaudeConfigured(runtimeKeys)) {
            addUnique(AiProvider.CLAUDE, "claude-sonnet-4-20250514", "Claude Failover")
        }
        if (isOpenAiConfigured(runtimeKeys)) {
            addUnique(AiProvider.OPENAI_CODEX, "codex-mini-latest", "Codex Failover")
        }
        if (isGeminiConfigured(runtimeKeys)) {
            addUnique(AiProvider.GEMINI, "gemini-2.5-flash", "Gemini Failover")
        }
        if (hasCustomUrl && (isCustomApiConfigured(runtimeKeys) || requestedProvider == AiProvider.CUSTOM_API)) {
            addUnique(AiProvider.CUSTOM_API, customModelId.ifBlank { "gpt-4o-mini" }, "Custom API Failover")
        }

        // Final placeholder fallback if all live APIs fail or are unconfigured
        if (list.none { it.provider == AiProvider.GEMINI } || !isGeminiConfigured(runtimeKeys)) {
            addUnique(AiProvider.GEMINI, "gemini-3.8-flash", "Gemini Sample Fallback")
        }

        return list
    }

    private fun executeSingleTarget(
        target: RouteTarget,
        personaPrefix: String,
        history: List<ChatTurn>,
        projectContext: String,
        customBaseUrl: String,
        runtimeKeys: RuntimeApiKeys
    ): Flow<AiStreamEvent> = when (target.provider) {
        AiProvider.GEMINI -> {
            val geminiKey = resolveGeminiKey(runtimeKeys)
            if (geminiKey.isNotBlank()) {
                streamGeminiRest(
                    apiKey = geminiKey,
                    requestedModelId = target.modelId,
                    systemPrompt = personaPrefix,
                    history = history,
                    projectContext = projectContext
                )
            } else {
                streamGeminiPlaceholder(target.modelId, history, projectContext)
            }
        }
        AiProvider.GROQ -> streamOpenAiCompatible(
            provider = AiProvider.GROQ,
            endpointUrl = "https://api.groq.com/openai/v1/chat/completions",
            apiKey = resolveGroqKey(runtimeKeys),
            missingKeyMessage = "Groq API key is not set. Add it in Settings -> All API Keys.",
            requireApiKey = true,
            modelId = target.modelId,
            systemPrompt = personaPrefix,
            history = history,
            projectContext = projectContext
        )
        AiProvider.CLAUDE -> streamAnthropicMessages(
            apiKey = resolveClaudeKey(runtimeKeys),
            modelId = target.modelId,
            systemPrompt = personaPrefix,
            history = history,
            projectContext = projectContext
        )
        AiProvider.OPENAI_CODEX -> streamOpenAiCompatible(
            provider = AiProvider.OPENAI_CODEX,
            endpointUrl = "https://api.openai.com/v1/chat/completions",
            apiKey = resolveOpenAiKey(runtimeKeys),
            missingKeyMessage = "OpenAI API key is not set. Add it in Settings -> All API Keys.",
            requireApiKey = true,
            modelId = target.modelId,
            systemPrompt = personaPrefix,
            history = history,
            projectContext = projectContext
        )
        AiProvider.CUSTOM_API -> {
            val normalized = normalizeChatCompletionsUrl(customBaseUrl)
            if (normalized == null) {
                flow { emit(AiStreamEvent.Error("Invalid custom API base URL.")) }
            } else {
                streamOpenAiCompatible(
                    provider = AiProvider.CUSTOM_API,
                    endpointUrl = normalized,
                    apiKey = resolveCustomKey(runtimeKeys),
                    missingKeyMessage = "",
                    requireApiKey = false,
                    modelId = target.modelId,
                    systemPrompt = personaPrefix,
                    history = history,
                    projectContext = projectContext
                )
            }
        }
    }

    private fun streamAnthropicMessages(
        apiKey: String,
        modelId: String,
        systemPrompt: String,
        history: List<ChatTurn>,
        projectContext: String
    ): Flow<AiStreamEvent> = flow {
        if (apiKey.isBlank() || apiKey == "MY_ANTHROPIC_API_KEY") {
            emit(AiStreamEvent.Error("Anthropic Claude API key is not set. Add it in Settings -> All API Keys."))
            return@flow
        }

        val start = System.currentTimeMillis()
        val messagesArray = JSONArray().apply {
            history.takeLast(14).forEach { turn ->
                put(
                    JSONObject().apply {
                        put("role", if (turn.role == "assistant") "assistant" else "user")
                        put("content", turn.content)
                    }
                )
            }
        }

        val payload = JSONObject().apply {
            put("model", modelId)
            put("max_tokens", 2048)
            put("stream", true)
            put("system", "$systemPrompt Active context: $projectContext")
            put("messages", messagesArray)
        }

        val request = Request.Builder()
            .url("https://api.anthropic.com/v1/messages")
            .header("x-api-key", apiKey)
            .header("anthropic-version", "2023-06-01")
            .header("Accept", "text/event-stream")
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
            .build()

        try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    val errBody = response.body?.string().orEmpty()
                    val parsedMsg = runCatching {
                        JSONObject(errBody).optJSONObject("error")?.optString("message")
                    }.getOrNull().takeUnless { it.isNullOrBlank() }
                        ?: "Anthropic HTTP ${response.code}: ${response.message}"
                    emit(AiStreamEvent.Error(parsedMsg))
                    return@flow
                }

                val body = response.body ?: run {
                    emit(AiStreamEvent.Error("Empty response body from Anthropic."))
                    return@flow
                }

                val accumulated = StringBuilder()
                BufferedReader(InputStreamReader(body.byteStream())).use { reader ->
                    var line: String?
                    while (reader.readLine().also { line = it } != null) {
                        val trimmed = line?.trim().orEmpty()
                        if (!trimmed.startsWith("data:")) continue
                        val data = trimmed.removePrefix("data:").trim()
                        if (data.isBlank() || data == "[DONE]") continue
                        runCatching {
                            val json = JSONObject(data)
                            if (json.optString("type") == "content_block_delta") {
                                val deltaText = json.optJSONObject("delta")?.optString("text").orEmpty()
                                if (deltaText.isNotEmpty()) {
                                    accumulated.append(deltaText)
                                    emit(AiStreamEvent.Chunk(accumulated.toString()))
                                }
                            }
                        }
                    }
                }

                val finalText = accumulated.toString()
                if (finalText.isBlank()) {
                    emit(AiStreamEvent.Error("Claude stream ended without text output."))
                } else {
                    emit(
                        AiStreamEvent.Completed(
                            fullText = finalText,
                            resolvedProvider = AiProvider.CLAUDE,
                            resolvedModelId = modelId,
                            isPlaceholderNotice = false,
                            latencyMs = System.currentTimeMillis() - start
                        )
                    )
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Anthropic inference failed", e)
            emit(AiStreamEvent.Error(e.localizedMessage ?: "Network error during Claude request."))
        }
    }.flowOn(Dispatchers.IO)

    private fun mapGeminiApiModelId(catalogId: String): String = when (catalogId) {
        "gemini-4-argon" -> "gemini-2.5-pro"
        "gemini-3.5-flash-lite" -> "gemini-2.5-flash-lite"
        "gemini-3.8-flash",
        "gemini-nano-banana-2.1",
        "gemini-3-pro-image",
        "gemini-3.1-flash-lite-image",
        "gemini-3.1-flash-tts-preview" -> "gemini-2.5-flash"
        else -> catalogId
    }

    private fun streamGeminiRest(
        apiKey: String,
        requestedModelId: String,
        systemPrompt: String,
        history: List<ChatTurn>,
        projectContext: String
    ): Flow<AiStreamEvent> = flow {
        val start = System.currentTimeMillis()
        val apiModel = mapGeminiApiModelId(requestedModelId)
        val contentsArray = JSONArray().apply {
            history.takeLast(14).forEach { turn ->
                put(
                    JSONObject().apply {
                        put("role", if (turn.role == "assistant") "model" else "user")
                        put(
                            "parts",
                            JSONArray().put(JSONObject().put("text", turn.content))
                        )
                    }
                )
            }
        }

        val payload = JSONObject().apply {
            put(
                "systemInstruction",
                JSONObject().put(
                    "parts",
                    JSONArray().put(JSONObject().put("text", "$systemPrompt Active context: $projectContext"))
                )
            )
            put("contents", contentsArray)
        }

        val request = Request.Builder()
            .url("https://generativelanguage.googleapis.com/v1beta/models/$apiModel:streamGenerateContent?alt=sse")
            .header("x-goog-api-key", apiKey)
            .header("Accept", "text/event-stream")
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
            .build()

        try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    val errBody = response.body?.string().orEmpty()
                    val parsedMsg = runCatching {
                        JSONObject(errBody).optJSONObject("error")?.optString("message")
                    }.getOrNull().takeUnless { it.isNullOrBlank() }
                        ?: "Gemini HTTP ${response.code}: ${response.message}"
                    emit(AiStreamEvent.Error(parsedMsg))
                    return@flow
                }

                val body = response.body ?: run {
                    emit(AiStreamEvent.Error("Empty response body from Gemini."))
                    return@flow
                }

                val accumulated = StringBuilder()
                BufferedReader(InputStreamReader(body.byteStream())).use { reader ->
                    var line: String?
                    while (reader.readLine().also { line = it } != null) {
                        val trimmed = line?.trim().orEmpty()
                        if (!trimmed.startsWith("data:")) continue
                        val data = trimmed.removePrefix("data:").trim()
                        if (data.isBlank() || data == "[DONE]") continue
                        runCatching {
                            val json = JSONObject(data)
                            val parts = json.optJSONArray("candidates")
                                ?.optJSONObject(0)
                                ?.optJSONObject("content")
                                ?.optJSONArray("parts")
                            if (parts != null) {
                                for (i in 0 until parts.length()) {
                                    val chunkText = parts.optJSONObject(i)?.optString("text").orEmpty()
                                    if (chunkText.isNotEmpty()) {
                                        accumulated.append(chunkText)
                                        emit(AiStreamEvent.Chunk(accumulated.toString()))
                                    }
                                }
                            }
                        }
                    }
                }

                val finalText = accumulated.toString()
                if (finalText.isBlank()) {
                    emit(AiStreamEvent.Error("Gemini stream ended without text output."))
                } else {
                    emit(
                        AiStreamEvent.Completed(
                            fullText = finalText,
                            resolvedProvider = AiProvider.GEMINI,
                            resolvedModelId = apiModel,
                            isPlaceholderNotice = false,
                            latencyMs = System.currentTimeMillis() - start
                        )
                    )
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Gemini REST inference failed", e)
            emit(AiStreamEvent.Error(e.localizedMessage ?: "Network error during Gemini request."))
        }
    }.flowOn(Dispatchers.IO)

    private fun streamGeminiPlaceholder(
        modelId: String,
        history: List<ChatTurn>,
        projectContext: String
    ): Flow<AiStreamEvent> = flow {
        val start = System.currentTimeMillis()
        val prompt = history.lastOrNull { it.role == "user" }?.content.orEmpty()
        val sampleResponse = buildString {
            appendLine("[Offline Sample Response]")
            appendLine("Live inference is unavailable right now, showing a sample workspace workflow.")
            appendLine()
            appendLine("Prompt received: \"${prompt.take(140)}\"")
            if (projectContext.isNotBlank()) {
                appendLine("Workspace context: $projectContext")
            }
            appendLine()
            appendLine("```bash")
            appendLine("# Suggested workspace shell workflow")
            appendLine("git status --short")
            append("```")
        }

        val words = sampleResponse.split(" ")
        val sb = StringBuilder()
        for (i in words.indices) {
            if (i > 0) sb.append(' ')
            sb.append(words[i])
            if (i % 4 == 0) {
                emit(AiStreamEvent.Chunk(sb.toString()))
                delay(28)
            }
        }
        emit(
            AiStreamEvent.Completed(
                fullText = sb.toString(),
                resolvedProvider = AiProvider.GEMINI,
                resolvedModelId = modelId,
                isPlaceholderNotice = true,
                latencyMs = System.currentTimeMillis() - start
            )
        )
    }.flowOn(Dispatchers.Default)

    private fun streamOpenAiCompatible(
        provider: AiProvider,
        endpointUrl: String,
        apiKey: String,
        missingKeyMessage: String,
        requireApiKey: Boolean,
        modelId: String,
        systemPrompt: String,
        history: List<ChatTurn>,
        projectContext: String
    ): Flow<AiStreamEvent> = flow {
        if (requireApiKey && (apiKey.isBlank() || apiKey == "MY_GROQ_API_KEY" || apiKey == "MY_OPENAI_API_KEY")) {
            emit(AiStreamEvent.Error(missingKeyMessage))
            return@flow
        }

        val start = System.currentTimeMillis()
        val messagesArray = JSONArray().apply {
            put(
                JSONObject().apply {
                    put("role", "system")
                    put("content", "$systemPrompt Active context: $projectContext")
                }
            )
            history.takeLast(14).forEach { turn ->
                put(
                    JSONObject().apply {
                        put("role", if (turn.role == "assistant") "assistant" else "user")
                        put("content", turn.content)
                    }
                )
            }
        }

        val payload = JSONObject().apply {
            put("model", modelId)
            put("messages", messagesArray)
            put("stream", true)
            if (!modelId.startsWith("o3") && !modelId.startsWith("o4") && !modelId.startsWith("codex")) {
                put("temperature", 0.3)
            }
        }

        val requestBuilder = Request.Builder()
            .url(endpointUrl)
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
            .header("Accept", "text/event-stream")

        if (apiKey.isNotBlank()) {
            requestBuilder.header("Authorization", "Bearer $apiKey")
        }

        try {
            client.newCall(requestBuilder.build()).execute().use { response ->
                if (!response.isSuccessful) {
                    val errBody = response.body?.string().orEmpty()
                    val parsedMsg = runCatching {
                        JSONObject(errBody).optJSONObject("error")?.optString("message")
                    }.getOrNull().takeUnless { it.isNullOrBlank() }
                        ?: "HTTP ${response.code}: ${response.message}"
                    emit(AiStreamEvent.Error(parsedMsg))
                    return@flow
                }

                val body = response.body ?: run {
                    emit(AiStreamEvent.Error("Empty response body from API."))
                    return@flow
                }

                val contentType = response.header("Content-Type").orEmpty()
                if (!contentType.contains("text/event-stream", ignoreCase = true)) {
                    val raw = body.string()
                    val json = JSONObject(raw)
                    val content = json.optJSONArray("choices")
                        ?.optJSONObject(0)
                        ?.optJSONObject("message")
                        ?.optString("content")
                        .orEmpty()
                    if (content.isBlank()) {
                        emit(AiStreamEvent.Error("Model returned an empty response."))
                    } else {
                        emit(
                            AiStreamEvent.Completed(
                                fullText = content,
                                resolvedProvider = provider,
                                resolvedModelId = modelId,
                                isPlaceholderNotice = false,
                                latencyMs = System.currentTimeMillis() - start
                            )
                        )
                    }
                    return@flow
                }

                val accumulated = StringBuilder()
                BufferedReader(InputStreamReader(body.byteStream())).use { reader ->
                    var line: String?
                    while (reader.readLine().also { line = it } != null) {
                        val trimmed = line?.trim().orEmpty()
                        if (!trimmed.startsWith("data:")) continue
                        val data = trimmed.removePrefix("data:").trim()
                        if (data == "[DONE]") break
                        if (data.isBlank()) continue
                        runCatching {
                            val json = JSONObject(data)
                            val delta = json.optJSONArray("choices")
                                ?.optJSONObject(0)
                                ?.optJSONObject("delta")
                                ?.optString("content")
                                .orEmpty()
                            if (delta.isNotEmpty()) {
                                accumulated.append(delta)
                                emit(AiStreamEvent.Chunk(accumulated.toString()))
                            }
                        }
                    }
                }

                val finalText = accumulated.toString()
                if (finalText.isBlank()) {
                    emit(AiStreamEvent.Error("Model stream ended without text output."))
                } else {
                    emit(
                        AiStreamEvent.Completed(
                            fullText = finalText,
                            resolvedProvider = provider,
                            resolvedModelId = modelId,
                            isPlaceholderNotice = false,
                            latencyMs = System.currentTimeMillis() - start
                        )
                    )
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "API inference failed", e)
            emit(AiStreamEvent.Error(e.localizedMessage ?: "Network error during AI inference."))
        }
    }.flowOn(Dispatchers.IO)

    override suspend fun fetchGroqModels(runtimeKeys: RuntimeApiKeys): Result<List<AiModelInfo>> = withContext(Dispatchers.IO) {
        val groqKey = resolveGroqKey(runtimeKeys)
        if (groqKey.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Groq API key not set. Add it in Settings."))
        }
        try {
            val request = Request.Builder()
                .url("https://api.groq.com/openai/v1/models")
                .header("Authorization", "Bearer $groqKey")
                .get()
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException("Groq API HTTP ${response.code}"))
                }
                val raw = response.body?.string().orEmpty()
                val data = JSONObject(raw).optJSONArray("data") ?: JSONArray()
                val liveList = buildList {
                    for (i in 0 until data.length()) {
                        val item = data.optJSONObject(i) ?: continue
                        val id = item.optString("id")
                        if (id.isBlank()) continue
                        val ctx = item.optInt("context_window", 0)
                        val ownedBy = item.optString("owned_by", "Groq")
                        val existing = ModelCatalog.defaultGroqModels.firstOrNull { it.id == id }
                        add(
                            existing?.copy(isFromLiveDiscovery = true) ?: AiModelInfo(
                                id = id,
                                displayName = id.substringAfterLast("/").replace("-", " ")
                                    .replaceFirstChar { it.uppercase() },
                                provider = AiProvider.GROQ,
                                badge = ownedBy.take(10),
                                contextWindow = if (ctx > 0) "${ctx / 1024}K ctx" else "Live",
                                description = "Discovered live from Groq account ($ownedBy).",
                                isFromLiveDiscovery = true
                            )
                        )
                    }
                }.sortedBy { it.displayName }
                Result.success(liveList)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Failed to fetch Groq models", e)
            Result.failure(e)
        }
    }

    override suspend fun checkCustomEndpointHealth(
        baseUrl: String,
        runtimeKeys: RuntimeApiKeys
    ): Result<String> = withContext(Dispatchers.IO) {
        val modelsUrl = normalizeModelsUrl(baseUrl)
            ?: return@withContext Result.failure(IllegalArgumentException("Enter a valid http:// or https:// base URL"))
        try {
            val reqBuilder = Request.Builder().url(modelsUrl).get()
            val customKey = resolveCustomKey(runtimeKeys)
            if (customKey.isNotBlank()) {
                reqBuilder.header("Authorization", "Bearer $customKey")
            }
            client.newCall(reqBuilder.build()).execute().use { response ->
                if (response.isSuccessful) {
                    Result.success("Endpoint reachable (HTTP ${response.code})")
                } else {
                    Result.failure(IllegalStateException("Endpoint responded HTTP ${response.code}"))
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun normalizeChatCompletionsUrl(baseUrl: String): String? {
        val clean = baseUrl.trim().trimEnd('/')
        if (!clean.startsWith("https://") && !clean.startsWith("http://")) return null
        return when {
            clean.endsWith("/chat/completions") -> clean
            clean.endsWith("/v1") -> "$clean/chat/completions"
            else -> "$clean/v1/chat/completions"
        }
    }

    private fun normalizeModelsUrl(baseUrl: String): String? {
        val clean = baseUrl.trim().trimEnd('/')
        if (!clean.startsWith("https://") && !clean.startsWith("http://")) return null
        return when {
            clean.endsWith("/v1") -> "$clean/models"
            else -> "$clean/v1/models"
        }
    }

    private companion object {
        const val TAG = "UnifiedAiRepo"
    }
}
