package com.example.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ProjectTemplate
import com.example.data.WorkspaceRepository
import com.example.data.local.AppDatabase
import com.example.data.local.AppSettings
import com.example.data.local.ChatMessageEntity
import com.example.data.local.ChatSessionEntity
import com.example.data.local.CodingProjectEntity
import com.example.data.local.FileDiffItem
import com.example.data.local.MilestoneEntity
import com.example.data.local.PipelineRunEntity
import com.example.data.local.PreferencesManager
import com.example.data.local.PromptSnippetEntity
import com.example.data.local.ServerEnvironmentEntity
import com.example.data.local.WorkspaceFileItem
import com.example.data.remote.AiModelInfo
import com.example.data.remote.AiProvider
import com.example.data.remote.AiRepository
import com.example.data.remote.AiStreamEvent
import com.example.data.remote.ChatTurn
import com.example.data.remote.GitHubDetailsBundle
import com.example.data.remote.ModelCatalog
import com.example.data.remote.RemoteOpsClient
import com.example.data.remote.SshAndWebSocketManager
import com.example.data.remote.SshCredentials
import com.example.data.remote.TerminalEngine
import com.example.data.remote.TerminalLine
import com.example.data.remote.UnifiedAiRepository
import androidx.glance.appwidget.updateAll
import com.example.data.local.SearchMatchItem
import com.example.data.remote.ApiTestResponse
import com.example.data.remote.ApiTesterClient
import com.example.data.remote.RuntimeApiKeys
import com.example.data.remote.SftpFileItem
import com.example.security.BiometricHelper
import com.example.security.EncryptedVaultManager
import com.example.security.VaultApiKeyType
import com.example.security.VaultMetadata
import com.example.security.VaultSshEntry
import com.example.util.ApkExporter
import com.example.widget.CodePocketWidget
import com.example.worker.BackgroundTaskWorker
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class TerminalTransport(val label: String) {
    LOCAL_SANDBOX("Local Sandbox"),
    SSH2_EXEC("SSH2 Exec"),
    SSH2_LIVE_SHELL("SSH2 Live Shell"),
    WEBSOCKET_LIVE("WebSocket Stream"),
    CONTAINER_HTTP("Container HTTP /exec")
}

data class ConfiguredProvidersState(
    val groq: Boolean = false,
    val claude: Boolean = false,
    val openAi: Boolean = false,
    val gemini: Boolean = false,
    val customApi: Boolean = false,
    val gitHub: Boolean = false
)

@OptIn(ExperimentalCoroutinesApi::class)
class CodePocketViewModel(application: Application) : AndroidViewModel(application) {

    private val db = AppDatabase.getInstance(application)
    private val workspaceRepo = WorkspaceRepository(db)
    private val aiRepo: AiRepository = UnifiedAiRepository()
    private val prefs = PreferencesManager(application)
    private val terminalEngine = TerminalEngine(application)
    private val fileManager = com.example.data.local.WorkspaceFileManager(application)
    private val sshWsManager = SshAndWebSocketManager(viewModelScope)
    private val remoteOpsClient = RemoteOpsClient()
    private val vaultManager = EncryptedVaultManager(application)
    private val apiTesterClient = ApiTesterClient()
    private val terminalLineId = AtomicLong(10L)

    val settings: StateFlow<AppSettings> = prefs.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), AppSettings())

    val projects: StateFlow<List<CodingProjectEntity>> = workspaceRepo.projects
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val sessions: StateFlow<List<ChatSessionEntity>> = workspaceRepo.sessions
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val environments: StateFlow<List<ServerEnvironmentEntity>> = workspaceRepo.environments
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val milestones: StateFlow<List<MilestoneEntity>> = workspaceRepo.allMilestones
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val pipelineRuns: StateFlow<List<PipelineRunEntity>> = workspaceRepo.pipelineRuns
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val promptSnippets: StateFlow<List<PromptSnippetEntity>> = workspaceRepo.promptSnippets
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _activeSessionId = MutableStateFlow<Long?>(null)
    val activeSessionId: StateFlow<Long?> = _activeSessionId.asStateFlow()

    val messages: StateFlow<List<ChatMessageEntity>> = _activeSessionId
        .flatMapLatest { sid ->
            if (sid == null) flowOf(emptyList()) else workspaceRepo.observeMessages(sid)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _streamingContent = MutableStateFlow<String?>(null)
    val streamingContent: StateFlow<String?> = _streamingContent.asStateFlow()

    private val _activeRouteStatus = MutableStateFlow<String?>(null)
    val activeRouteStatus: StateFlow<String?> = _activeRouteStatus.asStateFlow()

    private val _isGenerating = MutableStateFlow(false)
    val isGenerating: StateFlow<Boolean> = _isGenerating.asStateFlow()

    private val _liveGroqModels = MutableStateFlow<List<AiModelInfo>>(emptyList())
    val liveGroqModels: StateFlow<List<AiModelInfo>> = _liveGroqModels.asStateFlow()

    private val _isRefreshingModels = MutableStateFlow(false)
    val isRefreshingModels: StateFlow<Boolean> = _isRefreshingModels.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _probingEnvId = MutableStateFlow<Long?>(null)
    val probingEnvId: StateFlow<Long?> = _probingEnvId.asStateFlow()

    private val _syncingProjectId = MutableStateFlow<Long?>(null)
    val syncingProjectId: StateFlow<Long?> = _syncingProjectId.asStateFlow()

    private val _terminalLines = MutableStateFlow(
        listOf(
            TerminalLine(
                id = 1L,
                text = "CodePocket Sandbox Shell • WorkDir: ${terminalEngine.getWorkspacePath()}",
                isSuccess = true
            ),
            TerminalLine(
                id = 2L,
                text = "Type 'help' for built-in commands, 'ai <prompt>', or 'download-apk'."
            )
        )
    )
    val terminalLines: StateFlow<List<TerminalLine>> = _terminalLines.asStateFlow()

    private val _terminalTargetEnvId = MutableStateFlow<Long?>(null)
    val terminalTargetEnvId: StateFlow<Long?> = _terminalTargetEnvId.asStateFlow()

    private val _isRunningTerminalCmd = MutableStateFlow(false)
    val isRunningTerminalCmd: StateFlow<Boolean> = _isRunningTerminalCmd.asStateFlow()

    private val _lastExportedApkLocation = MutableStateFlow<String?>(null)
    val lastExportedApkLocation: StateFlow<String?> = _lastExportedApkLocation.asStateFlow()

    // File Explorer & Code Editor state
    private val _currentExplorerPath = MutableStateFlow("")
    val currentExplorerPath: StateFlow<String> = _currentExplorerPath.asStateFlow()

    private val _workspaceFiles = MutableStateFlow<List<WorkspaceFileItem>>(emptyList())
    val workspaceFiles: StateFlow<List<WorkspaceFileItem>> = _workspaceFiles.asStateFlow()

    private val _openEditorFilePath = MutableStateFlow<String?>(null)
    val openEditorFilePath: StateFlow<String?> = _openEditorFilePath.asStateFlow()

    private val _openEditorContent = MutableStateFlow("")
    val openEditorContent: StateFlow<String> = _openEditorContent.asStateFlow()

    private var savedEditorContentSnapshot: String = ""
    private val _isEditorDirty = MutableStateFlow(false)
    val isEditorDirty: StateFlow<Boolean> = _isEditorDirty.asStateFlow()

    // SSH2 & WebSocket Terminal Transport state
    private val _terminalTransport = MutableStateFlow(TerminalTransport.LOCAL_SANDBOX)
    val terminalTransport: StateFlow<TerminalTransport> = _terminalTransport.asStateFlow()

    private val _isLiveTransportConnected = MutableStateFlow(false)
    val isLiveTransportConnected: StateFlow<Boolean> = _isLiveTransportConnected.asStateFlow()

    private val _sshAuthPromptEnvId = MutableStateFlow<Long?>(null)
    val sshAuthPromptEnvId: StateFlow<Long?> = _sshAuthPromptEnvId.asStateFlow()

    // Git Diff & GitHub Actions/PR state
    private val _localDiffs = MutableStateFlow<List<FileDiffItem>>(emptyList())
    val localDiffs: StateFlow<List<FileDiffItem>> = _localDiffs.asStateFlow()

    private val _gitHubDetails = MutableStateFlow<GitHubDetailsBundle?>(null)
    val gitHubDetails: StateFlow<GitHubDetailsBundle?> = _gitHubDetails.asStateFlow()

    private val _isLoadingGitDetails = MutableStateFlow(false)
    val isLoadingGitDetails: StateFlow<Boolean> = _isLoadingGitDetails.asStateFlow()

    // Biometric Lock & Encrypted Vault state
    private val _vaultMetadata = MutableStateFlow(vaultManager.getMetadata())
    val vaultMetadata: StateFlow<VaultMetadata> = _vaultMetadata.asStateFlow()

    private val _isVaultUnlocked = MutableStateFlow(!vaultManager.getMetadata().biometricLockEnabled)
    val isVaultUnlocked: StateFlow<Boolean> = _isVaultUnlocked.asStateFlow()

    private val _isAppLocked = MutableStateFlow(
        vaultManager.getMetadata().let { it.biometricLockEnabled && it.lockAppOnLaunch }
    )
    val isAppLocked: StateFlow<Boolean> = _isAppLocked.asStateFlow()

    val isBiometricAvailable: Boolean
        get() = BiometricHelper.isDeviceAuthAvailable(getApplication())

    // SFTP Browser state
    private val _sftpCurrentPath = MutableStateFlow("/")
    val sftpCurrentPath: StateFlow<String> = _sftpCurrentPath.asStateFlow()

    private val _sftpFiles = MutableStateFlow<List<SftpFileItem>>(emptyList())
    val sftpFiles: StateFlow<List<SftpFileItem>> = _sftpFiles.asStateFlow()

    private val _isLoadingSftp = MutableStateFlow(false)
    val isLoadingSftp: StateFlow<Boolean> = _isLoadingSftp.asStateFlow()

    // Global Search & Replace state
    private val _searchResults = MutableStateFlow<List<SearchMatchItem>>(emptyList())
    val searchResults: StateFlow<List<SearchMatchItem>> = _searchResults.asStateFlow()

    private val _isSearchingWorkspace = MutableStateFlow(false)
    val isSearchingWorkspace: StateFlow<Boolean> = _isSearchingWorkspace.asStateFlow()

    // In-App API & Webhook Tester state
    private val _apiTestResponse = MutableStateFlow<ApiTestResponse?>(null)
    val apiTestResponse: StateFlow<ApiTestResponse?> = _apiTestResponse.asStateFlow()

    private val _isRunningApiTest = MutableStateFlow(false)
    val isRunningApiTest: StateFlow<Boolean> = _isRunningApiTest.asStateFlow()

    val installedApkSizeFormatted: String
        get() = ApkExporter.formatBytes(ApkExporter.getInstalledApkSizeBytes(getApplication()))

    private var activeGenerationJob: Job? = null

    private val _configuredProviders = MutableStateFlow(ConfiguredProvidersState())
    val configuredProviders: StateFlow<ConfiguredProvidersState> = _configuredProviders.asStateFlow()

    val isGroqConfigured: Boolean
        get() = _configuredProviders.value.groq

    val isClaudeConfigured: Boolean
        get() = _configuredProviders.value.claude

    val isOpenAiConfigured: Boolean
        get() = _configuredProviders.value.openAi

    val isGeminiConfigured: Boolean
        get() = _configuredProviders.value.gemini

    val isCustomApiConfigured: Boolean
        get() = _configuredProviders.value.customApi

    private fun currentRuntimeApiKeys(): RuntimeApiKeys {
        val meta = _vaultMetadata.value
        if (meta.biometricLockEnabled && !_isVaultUnlocked.value) {
            return RuntimeApiKeys()
        }
        return RuntimeApiKeys(
            groqApiKey = vaultManager.readApiKey(VaultApiKeyType.GROQ).getOrDefault(""),
            claudeApiKey = vaultManager.readApiKey(VaultApiKeyType.CLAUDE).getOrDefault(""),
            openAiApiKey = vaultManager.readApiKey(VaultApiKeyType.OPENAI).getOrDefault(""),
            geminiApiKey = vaultManager.readApiKey(VaultApiKeyType.GEMINI).getOrDefault(""),
            customApiKey = vaultManager.readApiKey(VaultApiKeyType.CUSTOM).getOrDefault("")
        )
    }

    private fun refreshConfiguredProvidersState() {
        val runtime = currentRuntimeApiKeys()
        val ghToken = getUnlockedGitHubPat()
        _configuredProviders.value = ConfiguredProvidersState(
            groq = aiRepo.isGroqConfigured(runtime),
            claude = aiRepo.isClaudeConfigured(runtime),
            openAi = aiRepo.isOpenAiConfigured(runtime),
            gemini = aiRepo.isGeminiConfigured(runtime),
            customApi = aiRepo.isCustomApiConfigured(runtime),
            gitHub = workspaceRepo.isGitHubTokenConfigured(ghToken)
        )
    }

    fun showBanner(message: String) {
        _statusBanner.value = message
    }

    init {
        refreshConfiguredProvidersState()
        viewModelScope.launch {
            workspaceRepo.ensureSeededWorkspace()
            refreshWorkspaceFiles("")
            sessions.collect { list ->
                if (_activeSessionId.value == null && list.isNotEmpty()) {
                    _activeSessionId.value = list.first().id
                }
            }
        }
        if (isGroqConfigured) {
            refreshGroqModels()
        }
    }

    override fun onCleared() {
        sshWsManager.disconnectAll()
        super.onCleared()
    }

    fun clearBanner() {
        _statusBanner.value = null
    }

    fun selectSession(sessionId: Long) {
        _activeSessionId.value = sessionId
    }

    fun createNewSession(projectId: Long, title: String) {
        viewModelScope.launch {
            val current = settings.value
            val id = workspaceRepo.createSession(
                projectId = projectId,
                title = title.ifBlank { "Coding Session" },
                providerId = current.selectedProvider,
                modelId = current.selectedModelId
            )
            _activeSessionId.value = id
        }
    }

    fun selectModel(provider: AiProvider, modelId: String) {
        viewModelScope.launch {
            prefs.setSelectedModel(provider.id, modelId)
            _activeSessionId.value?.let { sid ->
                workspaceRepo.updateSessionModel(sid, provider.id, modelId)
            }
        }
    }

    fun refreshGroqModels() {
        viewModelScope.launch {
            _isRefreshingModels.value = true
            aiRepo.fetchGroqModels(currentRuntimeApiKeys())
                .onSuccess { list ->
                    _liveGroqModels.value = list
                    _statusBanner.value = "Loaded ${list.size} live models from Groq."
                }
                .onFailure { err ->
                    _statusBanner.value = err.message ?: "Unable to fetch Groq models."
                }
            _isRefreshingModels.value = false
        }
    }

    fun sendMessage(rawPrompt: String) {
        val prompt = rawPrompt.trim()
        if (prompt.isBlank() || _isGenerating.value) return

        activeGenerationJob = viewModelScope.launch {
            val currentSettings = settings.value
            val sessionId = _activeSessionId.value ?: run {
                val defaultProjId = projects.value.firstOrNull()?.id ?: 1L
                val created = workspaceRepo.createSession(
                    projectId = defaultProjId,
                    title = prompt.take(28),
                    providerId = currentSettings.selectedProvider,
                    modelId = currentSettings.selectedModelId
                )
                _activeSessionId.value = created
                created
            }

            val activeSession = sessions.value.firstOrNull { it.id == sessionId }
            val activeProject = projects.value.firstOrNull { it.id == activeSession?.projectId }
                ?: projects.value.firstOrNull()
            val provider = AiProvider.entries.firstOrNull { it.id == currentSettings.selectedProvider }
                ?: AiProvider.GROQ
            val modelId = if (provider == AiProvider.CUSTOM_API) {
                currentSettings.customModelId.ifBlank { currentSettings.selectedModelId }
            } else {
                currentSettings.selectedModelId
            }

            workspaceRepo.addMessage(
                ChatMessageEntity(
                    sessionId = sessionId,
                    role = "user",
                    content = prompt,
                    providerId = provider.id,
                    modelId = modelId
                )
            )

            val historyTurns = messages.value.map { ChatTurn(it.role, it.content) } + ChatTurn("user", prompt)
            val contextSummary = buildString {
                if (activeProject != null) {
                    append("Project=${activeProject.name}, Repo=${activeProject.repoFullName}, Branch=${activeProject.branch}")
                }
                val env = environments.value.firstOrNull { it.id == activeProject?.activeEnvironmentId }
                if (env != null) {
                    append(", Container=${env.dockerContainerName} (${env.containerStatus})")
                }
            }

            _isGenerating.value = true
            _streamingContent.value = ""
            _activeRouteStatus.value = null

            aiRepo.streamChatWithFailover(
                requestedProvider = provider,
                requestedModelId = modelId,
                history = historyTurns,
                projectContext = contextSummary,
                customBaseUrl = currentSettings.customApiBaseUrl,
                customModelId = currentSettings.customModelId,
                autoFailoverEnabled = currentSettings.autoFailoverEnabled,
                routeAgentsViaGroq = currentSettings.routeAgentsViaGroq,
                runtimeKeys = currentRuntimeApiKeys()
            ).collect { event ->
                when (event) {
                    is AiStreamEvent.RouteStatus -> {
                        _activeRouteStatus.value = null
                    }
                    is AiStreamEvent.Chunk -> {
                        _streamingContent.value = event.accumulatedText
                    }
                    is AiStreamEvent.Completed -> {
                        _streamingContent.value = null
                        _activeRouteStatus.value = null
                        _isGenerating.value = false
                        workspaceRepo.addMessage(
                            ChatMessageEntity(
                                sessionId = sessionId,
                                role = "assistant",
                                content = event.fullText,
                                providerId = event.resolvedProvider.id,
                                modelId = event.resolvedModelId,
                                isPlaceholderNotice = event.isPlaceholderNotice,
                                executionTimeMs = event.latencyMs
                            )
                        )
                        activeProject?.let { proj ->
                            workspaceRepo.logPipelineRun(
                                projectId = proj.id,
                                taskName = "AI Prompt",
                                status = "PASSED",
                                durationMs = event.latencyMs,
                                summary = prompt.take(72)
                            )
                        }
                    }
                    is AiStreamEvent.Error -> {
                        _streamingContent.value = null
                        _activeRouteStatus.value = null
                        _isGenerating.value = false
                        _statusBanner.value = event.message
                        workspaceRepo.addMessage(
                            ChatMessageEntity(
                                sessionId = sessionId,
                                role = "system",
                                content = "Request error: ${event.message}",
                                providerId = provider.id,
                                modelId = modelId
                            )
                        )
                    }
                }
            }
        }
    }

    fun cancelGeneration() {
        activeGenerationJob?.cancel()
        _streamingContent.value = null
        _isGenerating.value = false
    }

    fun clearActiveSession() {
        val sid = _activeSessionId.value ?: return
        viewModelScope.launch {
            workspaceRepo.clearSessionMessages(sid)
        }
    }

    fun updateCustomEndpoint(baseUrl: String, modelId: String) {
        viewModelScope.launch {
            prefs.setCustomEndpoint(baseUrl, modelId)
            _statusBanner.value = "Saved custom API endpoint."
        }
    }

    fun testCustomEndpoint(baseUrl: String) {
        viewModelScope.launch {
            aiRepo.checkCustomEndpointHealth(baseUrl, currentRuntimeApiKeys())
                .onSuccess { msg -> _statusBanner.value = msg }
                .onFailure { err -> _statusBanner.value = "Probe failed: ${err.message}" }
        }
    }

    fun setDarkTheme(enabled: Boolean) {
        viewModelScope.launch { prefs.setDarkTheme(enabled) }
    }

    fun setAutoSendVoice(enabled: Boolean) {
        viewModelScope.launch { prefs.setAutoSendVoice(enabled) }
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch { prefs.setNotificationsEnabled(enabled) }
    }

    fun setAutoFailoverEnabled(enabled: Boolean) {
        viewModelScope.launch { prefs.setAutoFailoverEnabled(enabled) }
    }

    fun setRouteAgentsViaGroq(enabled: Boolean) {
        viewModelScope.launch { prefs.setRouteAgentsViaGroq(enabled) }
    }

    fun addEnvironment(
        name: String,
        host: String,
        port: Int,
        username: String,
        dockerContainer: String,
        dockerImage: String,
        agentApiUrl: String
    ) {
        viewModelScope.launch {
            workspaceRepo.addEnvironment(
                ServerEnvironmentEntity(
                    name = name.trim(),
                    host = host.trim(),
                    sshPort = port.coerceIn(1, 65535),
                    username = username.trim().ifBlank { "coder" },
                    authMethod = "SSH Key Fingerprint",
                    keyFingerprint = "SHA256:Ed25519-KeyProfile",
                    remoteWorkspacePath = "/workspace/${name.lowercase().replace(" ", "-")}",
                    dockerContainerName = dockerContainer.trim().ifBlank { "claude-code-env" },
                    dockerImage = dockerImage.trim().ifBlank { "ghcr.io/codepocket/claude-code:latest" },
                    containerStatus = "RUNNING",
                    agentApiUrl = agentApiUrl.trim(),
                    cpuPercent = 12,
                    memoryMb = 512,
                    logsPreview = "[init] Profile saved locally"
                )
            )
            _statusBanner.value = "Added server environment '$name'."
            refreshHomeWidget()
        }
    }

    fun probeEnvironment(env: ServerEnvironmentEntity) {
        viewModelScope.launch {
            _probingEnvId.value = env.id
            val result = workspaceRepo.probeEnvironment(env)
            _statusBanner.value = result.diagnosticMessage
            _probingEnvId.value = null
        }
    }

    fun toggleContainerStatus(env: ServerEnvironmentEntity) {
        viewModelScope.launch {
            val nextStatus = if (env.containerStatus == "RUNNING") "STOPPED" else "RUNNING"
            val updatedLogs = (env.logsPreview.lines().takeLast(5) + "[docker] State -> $nextStatus").joinToString("\n")
            workspaceRepo.updateEnvironment(
                env.copy(
                    containerStatus = nextStatus,
                    cpuPercent = if (nextStatus == "RUNNING") 16 else 0,
                    memoryMb = if (nextStatus == "RUNNING") 512 else 0,
                    logsPreview = updatedLogs
                )
            )
        }
    }

    fun executeRemoteCommand(env: ServerEnvironmentEntity, command: String) {
        viewModelScope.launch {
            workspaceRepo.executeRemoteCommand(env, command)
                .onSuccess { out -> _statusBanner.value = "Command output: ${out.take(120)}" }
                .onFailure { err -> _statusBanner.value = err.message ?: "Remote execution failed." }
        }
    }

    fun deleteEnvironment(id: Long) {
        viewModelScope.launch {
            workspaceRepo.deleteEnvironment(id)
            vaultManager.deleteSshEntry(id)
            _vaultMetadata.value = vaultManager.getMetadata()
            refreshHomeWidget()
        }
    }

    fun createProjectFromTemplate(name: String, repoFullName: String, repoProvider: String, template: ProjectTemplate) {
        viewModelScope.launch {
            val envId = environments.value.firstOrNull()?.id
            workspaceRepo.createProjectFromTemplate(name, repoFullName, repoProvider, template, envId)
            _statusBanner.value = "Bootstrapped '$name' from ${template.name}."
            refreshHomeWidget()
        }
    }

    fun syncProjectWithGitHub(project: CodingProjectEntity) {
        viewModelScope.launch {
            _syncingProjectId.value = project.id
            workspaceRepo.syncProjectWithGitHub(project, getUnlockedGitHubPat())
                .onSuccess { updated ->
                    _statusBanner.value = "Synced ${updated.repoFullName} @ ${updated.lastCommitSha}"
                    refreshHomeWidget()
                }
                .onFailure { err ->
                    _statusBanner.value = "GitHub sync error: ${err.message}"
                }
            _syncingProjectId.value = null
        }
    }

    fun toggleMilestone(milestone: MilestoneEntity) {
        viewModelScope.launch {
            val project = projects.value.firstOrNull { it.id == milestone.projectId }
            val projectMilestones = milestones.value.filter { it.projectId == milestone.projectId }
            workspaceRepo.toggleMilestone(milestone, project, projectMilestones)
            refreshHomeWidget()
        }
    }

    fun generateProjectDocs(project: CodingProjectEntity) {
        val prompt = "Generate concise Markdown technical documentation and release checklist for project '${project.name}' (${project.templateName}, repo ${project.repoFullName}, branch ${project.branch})."
        sendMessage(prompt)
    }

    fun selectTerminalTarget(envId: Long?) {
        _terminalTargetEnvId.value = envId
        if (envId == null) {
            sshWsManager.disconnectAll()
            _isLiveTransportConnected.value = false
            _terminalTransport.value = TerminalTransport.LOCAL_SANDBOX
            appendTerminalLine("Switched target -> Local Sandbox Shell", isSuccess = true)
        } else {
            val env = environments.value.firstOrNull { it.id == envId }
            if (env != null) {
                _terminalTransport.value = if (env.agentApiUrl.startsWith("ws://") || env.agentApiUrl.startsWith("wss://")) {
                    TerminalTransport.WEBSOCKET_LIVE
                } else {
                    TerminalTransport.SSH2_EXEC
                }
            }
            appendTerminalLine("Switched target -> ${env?.name ?: "#$envId"} (${_terminalTransport.value.label})", isSuccess = true)
        }
    }

    fun setTerminalTransport(transport: TerminalTransport) {
        if (_terminalTransport.value != transport) {
            sshWsManager.disconnectAll()
            _isLiveTransportConnected.value = false
        }
        _terminalTransport.value = transport
        if (transport == TerminalTransport.LOCAL_SANDBOX) {
            _terminalTargetEnvId.value = null
        }
        appendTerminalLine("Transport set -> ${transport.label}", isSuccess = true)
    }

    fun dismissSshAuthPrompt() {
        _sshAuthPromptEnvId.value = null
    }

    fun hasSshCredentialsFor(envId: Long): Boolean = sshWsManager.hasCredentials(envId)

    fun hasVaultSshEntryFor(envId: Long): Boolean = _vaultMetadata.value.savedSshEnvIds.contains(envId)

    fun requestSshAuthForEnv(envId: Long) {
        _sshAuthPromptEnvId.value = envId
    }

    fun saveSshCredentialsAndConnect(
        envId: Long,
        password: String,
        privateKeyPem: String,
        passphrase: String,
        openLiveShell: Boolean,
        saveToVault: Boolean = false
    ) {
        sshWsManager.saveRuntimeCredentials(
            envId,
            SshCredentials(
                password = password,
                privateKeyPem = privateKeyPem,
                passphrase = passphrase
            )
        )
        if (saveToVault) {
            vaultManager.saveSshEntry(
                VaultSshEntry(
                    envId = envId,
                    password = password,
                    privateKeyPem = privateKeyPem,
                    passphrase = passphrase
                )
            ).onSuccess {
                _vaultMetadata.value = vaultManager.getMetadata()
                _isVaultUnlocked.value = true
                _statusBanner.value = "SSH credentials encrypted & saved to vault."
            }.onFailure { err ->
                _statusBanner.value = err.message ?: "Could not save SSH entry to vault."
            }
        }
        _sshAuthPromptEnvId.value = null
        _terminalTargetEnvId.value = envId

        val env = environments.value.firstOrNull { it.id == envId } ?: return
        if (openLiveShell) {
            _terminalTransport.value = TerminalTransport.SSH2_LIVE_SHELL
            sshWsManager.startInteractiveSshShell(
                envId = env.id,
                host = env.host,
                port = env.sshPort,
                username = env.username,
                onLine = { line, err, ok -> appendTerminalLine(line, isError = err, isSuccess = ok) },
                onStateChanged = { connected -> _isLiveTransportConnected.value = connected }
            )
        } else {
            _terminalTransport.value = TerminalTransport.SSH2_EXEC
            appendTerminalLine("SSH2 session credentials ready for ${env.username}@${env.host}:${env.sshPort}", isSuccess = true)
        }
    }

    fun unlockSshFromVaultAndConnect(envId: Long, openLiveShell: Boolean = false) {
        vaultManager.readSshEntry(envId)
            .onSuccess { entry ->
                if (entry == null) {
                    _statusBanner.value = "No saved vault key for this server."
                } else {
                    _isVaultUnlocked.value = true
                    saveSshCredentialsAndConnect(
                        envId = envId,
                        password = entry.password,
                        privateKeyPem = entry.privateKeyPem,
                        passphrase = entry.passphrase,
                        openLiveShell = openLiveShell,
                        saveToVault = false
                    )
                }
            }
            .onFailure { err ->
                _statusBanner.value = err.message ?: "Unable to decrypt SSH vault credentials."
            }
    }

    fun connectWebSocketForEnv(env: ServerEnvironmentEntity?, customWsUrl: String = "") {
        val url = customWsUrl.ifBlank { env?.agentApiUrl.orEmpty() }
        _terminalTransport.value = TerminalTransport.WEBSOCKET_LIVE
        sshWsManager.connectWebSocketTerminal(
            rawUrl = url,
            onLine = { line, err, ok -> appendTerminalLine(line, isError = err, isSuccess = ok) },
            onStateChanged = { connected -> _isLiveTransportConnected.value = connected }
        )
    }

    fun disconnectLiveTerminal() {
        sshWsManager.disconnectAll()
        _isLiveTransportConnected.value = false
        appendTerminalLine("Live session disconnected.", isSuccess = false)
    }

    fun clearTerminal() {
        _terminalLines.value = listOf(
            TerminalLine(
                id = terminalLineId.incrementAndGet(),
                text = "Terminal cleared. Type 'help' to see available commands.",
                isSuccess = true
            )
        )
    }

    private fun appendTerminalLine(
        text: String,
        isCommand: Boolean = false,
        isError: Boolean = false,
        isSuccess: Boolean = false
    ) {
        if (text.isBlank()) return
        val newLine = TerminalLine(
            id = terminalLineId.incrementAndGet(),
            text = text,
            isCommand = isCommand,
            isError = isError,
            isSuccess = isSuccess
        )
        _terminalLines.value = (_terminalLines.value + newLine).takeLast(300)
    }

    fun runTerminalCommand(
        rawCommand: String,
        onNeedSafPicker: () -> Unit
    ) {
        val cmd = rawCommand.trim()
        if (cmd.isEmpty() || _isRunningTerminalCmd.value) return

        val targetEnv = _terminalTargetEnvId.value?.let { id ->
            environments.value.firstOrNull { it.id == id }
        }
        val promptPrefix = if (targetEnv != null) "${targetEnv.username}@${targetEnv.dockerContainerName}" else "local"
        appendTerminalLine("$promptPrefix $ $cmd", isCommand = true)

        when {
            cmd == "clear" -> {
                clearTerminal()
                return
            }

            cmd == "download-apk" -> {
                exportApkToDownloads(
                    onNeedSafPicker = onNeedSafPicker,
                    logToTerminal = true
                )
                return
            }

            cmd == "models" -> {
                appendTerminalLine("AI assistant routing is configured automatically.", isSuccess = true)
                return
            }
        }

        viewModelScope.launch {
            _isRunningTerminalCmd.value = true
            try {
                when {
                    cmd.startsWith("probe ") -> {
                        val parts = cmd.removePrefix("probe ").trim().split(Regex("\\s+"))
                        val host = parts.getOrNull(0).orEmpty()
                        val port = parts.getOrNull(1)?.toIntOrNull() ?: 22
                        val result = remoteOpsClient.probeServer(host, port, "")
                        appendTerminalLine(
                            text = "${if (result.reachable) "OK" else "UNREACHABLE"} (${result.latencyMs}ms): ${result.diagnosticMessage}",
                            isSuccess = result.reachable,
                            isError = !result.reachable
                        )
                    }

                    cmd.startsWith("ai ") || cmd.startsWith("claude ") || cmd.startsWith("codex ") -> {
                        val (provider, modelId, prompt) = when {
                            cmd.startsWith("claude ") -> Triple(
                                AiProvider.CLAUDE,
                                ModelCatalog.claudeModels.first().id,
                                cmd.removePrefix("claude ").trim()
                            )
                            cmd.startsWith("codex ") -> Triple(
                                AiProvider.OPENAI_CODEX,
                                ModelCatalog.codexModels.first().id,
                                cmd.removePrefix("codex ").trim()
                            )
                            else -> {
                                val s = settings.value
                                val p = AiProvider.entries.firstOrNull { it.id == s.selectedProvider } ?: AiProvider.GROQ
                                Triple(p, s.selectedModelId, cmd.removePrefix("ai ").trim())
                            }
                        }
                        if (prompt.isBlank()) {
                            appendTerminalLine("Provide a prompt after the command.", isError = true)
                        } else {
                            val currentSettings = settings.value
                            aiRepo.streamChatWithFailover(
                                requestedProvider = provider,
                                requestedModelId = modelId,
                                history = listOf(ChatTurn("user", prompt)),
                                projectContext = "Executed from CodePocket Terminal",
                                customBaseUrl = currentSettings.customApiBaseUrl,
                                customModelId = currentSettings.customModelId,
                                autoFailoverEnabled = currentSettings.autoFailoverEnabled,
                                routeAgentsViaGroq = currentSettings.routeAgentsViaGroq
                            ).collect { event ->
                                when (event) {
                                    is AiStreamEvent.RouteStatus -> Unit
                                    is AiStreamEvent.Chunk -> Unit
                                    is AiStreamEvent.Completed -> {
                                        appendTerminalLine(
                                            event.fullText,
                                            isSuccess = !event.isPlaceholderNotice
                                        )
                                    }
                                    is AiStreamEvent.Error -> {
                                        appendTerminalLine("Error: ${event.message}", isError = true)
                                    }
                                }
                            }
                        }
                    }

                    _terminalTransport.value == TerminalTransport.WEBSOCKET_LIVE && _isLiveTransportConnected.value -> {
                        if (!sshWsManager.sendToWebSocket(cmd)) {
                            appendTerminalLine("WebSocket disconnected.", isError = true)
                        }
                    }

                    _terminalTransport.value == TerminalTransport.SSH2_LIVE_SHELL && _isLiveTransportConnected.value -> {
                        if (!sshWsManager.sendToInteractiveSshShell(cmd)) {
                            appendTerminalLine("SSH2 live shell disconnected.", isError = true)
                        }
                    }

                    targetEnv != null && (_terminalTransport.value == TerminalTransport.SSH2_EXEC || _terminalTransport.value == TerminalTransport.SSH2_LIVE_SHELL) -> {
                        if (!sshWsManager.hasCredentials(targetEnv.id)) {
                            appendTerminalLine("SSH authentication required for ${targetEnv.username}@${targetEnv.host}. Opening prompt...", isError = false)
                            _sshAuthPromptEnvId.value = targetEnv.id
                        } else {
                            sshWsManager.runSshCommand(
                                envId = targetEnv.id,
                                host = targetEnv.host,
                                port = targetEnv.sshPort,
                                username = targetEnv.username,
                                command = cmd
                            ).onSuccess { out ->
                                appendTerminalLine(out, isSuccess = true)
                            }.onFailure { err ->
                                if (err.message == "SSH_AUTH_REQUIRED") {
                                    _sshAuthPromptEnvId.value = targetEnv.id
                                } else {
                                    appendTerminalLine(err.message ?: "SSH2 execution failed.", isError = true)
                                }
                            }
                        }
                    }

                    targetEnv != null -> {
                        workspaceRepo.executeRemoteCommand(targetEnv, cmd)
                            .onSuccess { out -> appendTerminalLine(out, isSuccess = true) }
                            .onFailure { err -> appendTerminalLine(err.message ?: "Remote execution failed.", isError = true) }
                    }

                    else -> {
                        val (ok, output) = terminalEngine.runLocalCommand(cmd)
                        appendTerminalLine(output, isSuccess = ok, isError = !ok)
                    }
                }
            } finally {
                _isRunningTerminalCmd.value = false
            }
        }
    }

    fun exportApkToDownloads(
        onNeedSafPicker: () -> Unit,
        logToTerminal: Boolean = false
    ) {
        viewModelScope.launch {
            ApkExporter.saveApkToDownloads(getApplication())
                .onSuccess { res ->
                    _lastExportedApkLocation.value = res.savedLocation
                    val msg = "Saved ${res.fileName} (${ApkExporter.formatBytes(res.sizeBytes)}) to ${res.savedLocation}"
                    _statusBanner.value = msg
                    if (logToTerminal) appendTerminalLine(msg, isSuccess = true)
                }
                .onFailure { err ->
                    if (err.message == "USE_SAF_PICKER") {
                        if (logToTerminal) {
                            appendTerminalLine("Choose save location for ${ApkExporter.EXPORT_FILE_NAME}...", isSuccess = true)
                        }
                        onNeedSafPicker()
                    } else {
                        val msg = err.message ?: "Unable to export APK."
                        _statusBanner.value = msg
                        if (logToTerminal) appendTerminalLine(msg, isError = true)
                    }
                }
        }
    }

    fun exportApkToUri(uri: Uri) {
        viewModelScope.launch {
            ApkExporter.copyApkToUri(getApplication(), uri)
                .onSuccess { res ->
                    _lastExportedApkLocation.value = res.savedLocation
                    val msg = "Saved ${res.fileName} (${ApkExporter.formatBytes(res.sizeBytes)})"
                    _statusBanner.value = msg
                    appendTerminalLine(msg, isSuccess = true)
                }
                .onFailure { err ->
                    val msg = err.message ?: "Unable to save APK to selected location."
                    _statusBanner.value = msg
                    appendTerminalLine(msg, isError = true)
                }
        }
    }

    // --- File Explorer & Code Editor ---
    fun refreshWorkspaceFiles(relativeDir: String = _currentExplorerPath.value) {
        viewModelScope.launch {
            fileManager.listFiles(relativeDir)
                .onSuccess { items ->
                    _currentExplorerPath.value = relativeDir
                    _workspaceFiles.value = items
                }
                .onFailure { err ->
                    _statusBanner.value = err.message ?: "Unable to list workspace directory."
                }
        }
    }

    fun openWorkspaceFolder(relativePath: String) {
        refreshWorkspaceFiles(relativePath)
    }

    fun navigateExplorerUp() {
        val current = _currentExplorerPath.value.trim('/')
        if (current.isEmpty()) return
        val parent = current.substringBeforeLast('/', "")
        refreshWorkspaceFiles(parent)
    }

    fun openFileInEditor(relativePath: String) {
        viewModelScope.launch {
            fileManager.readFile(relativePath)
                .onSuccess { text ->
                    _openEditorFilePath.value = relativePath
                    _openEditorContent.value = text
                    savedEditorContentSnapshot = text
                    _isEditorDirty.value = false
                }
                .onFailure { err ->
                    _statusBanner.value = err.message ?: "Unable to open file."
                }
        }
    }

    fun updateEditorContent(newContent: String) {
        _openEditorContent.value = newContent
        _isEditorDirty.value = (newContent != savedEditorContentSnapshot)
    }

    fun saveEditorFile() {
        val path = _openEditorFilePath.value ?: return
        val text = _openEditorContent.value
        viewModelScope.launch {
            fileManager.writeFile(path, text)
                .onSuccess {
                    savedEditorContentSnapshot = text
                    _isEditorDirty.value = false
                    refreshWorkspaceFiles()
                    refreshLocalDiffs()
                    _statusBanner.value = "Saved $path"
                }
                .onFailure { err ->
                    _statusBanner.value = err.message ?: "Save failed."
                }
        }
    }

    fun closeEditor() {
        _openEditorFilePath.value = null
        _openEditorContent.value = ""
        savedEditorContentSnapshot = ""
        _isEditorDirty.value = false
    }

    fun createWorkspaceFile(fileName: String) {
        val clean = fileName.trim()
        if (clean.isEmpty()) return
        val rel = if (_currentExplorerPath.value.isBlank()) clean else "${_currentExplorerPath.value}/$clean"
        viewModelScope.launch {
            fileManager.writeFile(rel, "// Created in CodePocket\n")
                .onSuccess {
                    refreshWorkspaceFiles()
                    openFileInEditor(rel)
                    refreshLocalDiffs()
                }
                .onFailure { err -> _statusBanner.value = err.message ?: "Failed to create file." }
        }
    }

    fun createWorkspaceFolder(folderName: String) {
        val clean = folderName.trim()
        if (clean.isEmpty()) return
        val rel = if (_currentExplorerPath.value.isBlank()) clean else "${_currentExplorerPath.value}/$clean"
        viewModelScope.launch {
            fileManager.createFolder(rel)
                .onSuccess { refreshWorkspaceFiles() }
                .onFailure { err -> _statusBanner.value = err.message ?: "Failed to create folder." }
        }
    }

    fun deleteWorkspaceEntry(relativePath: String) {
        viewModelScope.launch {
            fileManager.deleteEntry(relativePath)
                .onSuccess {
                    if (_openEditorFilePath.value == relativePath) closeEditor()
                    refreshWorkspaceFiles()
                    refreshLocalDiffs()
                }
                .onFailure { err -> _statusBanner.value = err.message ?: "Delete failed." }
        }
    }

    // --- Git Diff, Auto-Commit & GitHub Actions ---
    fun refreshLocalDiffs() {
        viewModelScope.launch {
            _localDiffs.value = fileManager.computeLocalDiffs()
        }
    }

    private fun getUnlockedGitHubPat(): String {
        val meta = _vaultMetadata.value
        if (!meta.hasGitHubPat) return ""
        if (meta.biometricLockEnabled && !_isVaultUnlocked.value) return ""
        return vaultManager.readGitHubPat().getOrDefault("")
    }

    fun loadProjectGitAndDiffs(project: CodingProjectEntity, runtimeToken: String = "") {
        viewModelScope.launch {
            _isLoadingGitDetails.value = true
            _localDiffs.value = fileManager.computeLocalDiffs()
            val effectiveToken = runtimeToken.ifBlank { getUnlockedGitHubPat() }
            workspaceRepo.fetchGitHubDetails(project.repoFullName, project.branch, effectiveToken)
                .onSuccess { bundle -> _gitHubDetails.value = bundle }
                .onFailure { _gitHubDetails.value = null }
            _isLoadingGitDetails.value = false
        }
    }

    fun triggerGitHubWorkflow(project: CodingProjectEntity, workflowId: Long, runtimeToken: String = "") {
        viewModelScope.launch {
            val effectiveToken = runtimeToken.ifBlank { getUnlockedGitHubPat() }
            workspaceRepo.triggerGitHubWorkflow(project.repoFullName, workflowId, project.branch, effectiveToken)
                .onSuccess { msg ->
                    _statusBanner.value = msg
                    loadProjectGitAndDiffs(project, effectiveToken)
                }
                .onFailure { err ->
                    _statusBanner.value = err.message ?: "Failed to dispatch workflow."
                }
        }
    }

    fun commitLocalChangesWithAi(project: CodingProjectEntity?, customMessage: String = "") {
        viewModelScope.launch {
            val diffs = fileManager.computeLocalDiffs()
            if (diffs.isEmpty()) {
                _statusBanner.value = "Working tree clean — edit a file in Terminal > Files first."
                return@launch
            }

            val finalMsg = if (customMessage.isNotBlank()) {
                customMessage.trim()
            } else {
                val changedSummary = diffs.joinToString(", ") { "${it.status.lowercase()} ${it.relativePath} (+${it.additions}/-${it.deletions})" }
                var generated = ""
                val s = settings.value
                val p = AiProvider.entries.firstOrNull { it.id == s.selectedProvider } ?: AiProvider.GROQ
                aiRepo.streamChatWithFailover(
                    requestedProvider = p,
                    requestedModelId = s.selectedModelId,
                    history = listOf(
                        ChatTurn("user", "Write a single-line Conventional Commit message (max 65 chars, no quotes or markdown) for these changes: $changedSummary")
                    ),
                    projectContext = "Git auto-commit generator",
                    customBaseUrl = s.customApiBaseUrl,
                    customModelId = s.customModelId,
                    autoFailoverEnabled = s.autoFailoverEnabled,
                    routeAgentsViaGroq = s.routeAgentsViaGroq,
                    runtimeKeys = currentRuntimeApiKeys()
                ).collect { ev ->
                    if (ev is AiStreamEvent.Completed && !ev.isPlaceholderNotice) {
                        generated = ev.fullText.lines().firstOrNull()?.trim()?.take(72).orEmpty()
                    }
                }
                generated.ifBlank { "chore: update ${diffs.first().relativePath}" }
            }

            fileManager.commitLocalSnapshot(finalMsg)
                .onSuccess { (sha, count) ->
                    workspaceRepo.recordLocalCommit(project, sha, finalMsg, count)
                    _localDiffs.value = emptyList()
                    refreshWorkspaceFiles()
                    refreshHomeWidget()
                    _statusBanner.value = "Committed $sha: $finalMsg"
                }
                .onFailure { err ->
                    _statusBanner.value = err.message ?: "Commit failed."
                }
        }
    }

    // --- Background Build Runner & Notifications ---
    fun enqueueBackgroundTask(taskType: String, project: CodingProjectEntity?) {
        val target = project ?: projects.value.firstOrNull()
        BackgroundTaskWorker.enqueue(
            context = getApplication(),
            taskType = taskType,
            projectId = target?.id ?: 1L,
            projectName = target?.name ?: "CodePocket Workspace",
            repoFullName = target?.repoFullName ?: "",
            notify = settings.value.notificationsEnabled
        )
        _statusBanner.value = "Queued background job: $taskType"
    }

    // --- Custom Prompt Slash Commands & Snippets ---
    fun addPromptSnippet(slashCommand: String, title: String, promptTemplate: String, category: String) {
        if (slashCommand.isBlank() || title.isBlank() || promptTemplate.isBlank()) return
        viewModelScope.launch {
            workspaceRepo.addSnippet(slashCommand, title, promptTemplate, category)
            _statusBanner.value = "Saved slash command $slashCommand"
        }
    }

    fun deletePromptSnippet(id: Long) {
        viewModelScope.launch {
            workspaceRepo.deleteSnippet(id)
        }
    }

    // --- Biometric Lock & Encrypted Vault ---
    fun onBiometricUnlockSuccess() {
        _isVaultUnlocked.value = true
        _isAppLocked.value = false
        refreshConfiguredProvidersState()
        _statusBanner.value = "Encrypted vault unlocked."
        if (isGroqConfigured && _liveGroqModels.value.isEmpty()) {
            refreshGroqModels()
        }
    }

    fun lockVault() {
        _isVaultUnlocked.value = false
        sshWsManager.disconnectAll()
        _isLiveTransportConnected.value = false
        refreshConfiguredProvidersState()
        _statusBanner.value = "Vault locked."
    }

    fun setBiometricLockEnabled(enabled: Boolean) {
        vaultManager.setBiometricLockEnabled(enabled)
        if (!enabled) {
            vaultManager.setLockAppOnLaunch(false)
            _isVaultUnlocked.value = true
            _isAppLocked.value = false
        }
        _vaultMetadata.value = vaultManager.getMetadata()
        refreshConfiguredProvidersState()
    }

    fun setLockAppOnLaunch(enabled: Boolean) {
        vaultManager.setLockAppOnLaunch(enabled)
        _vaultMetadata.value = vaultManager.getMetadata()
    }

    fun saveApiKey(type: VaultApiKeyType, value: String) {
        val clean = value.trim()
        vaultManager.saveApiKey(type, clean)
            .onSuccess {
                _vaultMetadata.value = vaultManager.getMetadata()
                refreshConfiguredProvidersState()
                _statusBanner.value = if (clean.isEmpty()) {
                    "${type.label} removed."
                } else {
                    "${type.label} encrypted & saved in Settings."
                }
                if (type == VaultApiKeyType.GROQ && clean.isNotEmpty()) {
                    refreshGroqModels()
                }
            }
            .onFailure { err ->
                _statusBanner.value = err.message ?: "Failed to encrypt ${type.label}."
            }
    }

    fun clearApiKey(type: VaultApiKeyType) {
        saveApiKey(type, "")
    }

    fun saveGitHubPatToVault(token: String) {
        saveApiKey(VaultApiKeyType.GITHUB, token)
    }

    fun clearVaultSecrets() {
        vaultManager.clearAllVaultSecrets()
        _vaultMetadata.value = vaultManager.getMetadata()
        refreshConfiguredProvidersState()
        _statusBanner.value = "All vault secrets wiped."
    }

    // --- SFTP Remote File Browser & Sync ---
    fun loadSftpDirectory(env: ServerEnvironmentEntity, path: String) {
        viewModelScope.launch {
            _isLoadingSftp.value = true
            val targetPath = path.trim().ifBlank { env.remoteWorkspacePath.ifBlank { "/" } }
            sshWsManager.listSftpDirectory(env.id, env.host, env.sshPort, env.username, targetPath)
                .onSuccess { list ->
                    _sftpCurrentPath.value = targetPath
                    _sftpFiles.value = list
                }
                .onFailure { err ->
                    if (err.message == "SSH_AUTH_REQUIRED") {
                        _sshAuthPromptEnvId.value = env.id
                    } else {
                        _statusBanner.value = err.message ?: "SFTP listing failed."
                    }
                }
            _isLoadingSftp.value = false
        }
    }

    fun downloadSftpFileToEditor(env: ServerEnvironmentEntity, remoteFilePath: String, fileName: String) {
        viewModelScope.launch {
            _isLoadingSftp.value = true
            sshWsManager.readSftpFile(env.id, env.host, env.sshPort, env.username, remoteFilePath)
                .onSuccess { text ->
                    val safeName = fileName.replace("/", "_")
                    val localRel = "sftp_downloads/$safeName"
                    fileManager.writeFile(localRel, text)
                        .onSuccess {
                            refreshWorkspaceFiles()
                            refreshLocalDiffs()
                            openFileInEditor(localRel)
                            _statusBanner.value = "Downloaded $fileName -> $localRel"
                        }
                        .onFailure { err ->
                            _statusBanner.value = err.message ?: "Unable to write downloaded file."
                        }
                }
                .onFailure { err ->
                    if (err.message == "SSH_AUTH_REQUIRED") {
                        _sshAuthPromptEnvId.value = env.id
                    } else {
                        _statusBanner.value = err.message ?: "SFTP download failed."
                    }
                }
            _isLoadingSftp.value = false
        }
    }

    fun uploadWorkspaceFileToSftp(env: ServerEnvironmentEntity, localRelativePath: String, remoteDir: String) {
        viewModelScope.launch {
            _isLoadingSftp.value = true
            fileManager.readFile(localRelativePath)
                .onSuccess { content ->
                    val baseDir = remoteDir.trimEnd('/').ifBlank { "/" }
                    val fileName = localRelativePath.substringAfterLast('/')
                    val remoteTarget = if (baseDir == "/") "/$fileName" else "$baseDir/$fileName"
                    sshWsManager.writeSftpFile(env.id, env.host, env.sshPort, env.username, remoteTarget, content)
                        .onSuccess {
                            _statusBanner.value = "Uploaded $fileName -> $remoteTarget"
                            loadSftpDirectory(env, remoteDir)
                        }
                        .onFailure { err ->
                            if (err.message == "SSH_AUTH_REQUIRED") {
                                _sshAuthPromptEnvId.value = env.id
                            } else {
                                _statusBanner.value = err.message ?: "SFTP upload failed."
                            }
                        }
                }
                .onFailure { err ->
                    _statusBanner.value = err.message ?: "Unable to read local workspace file."
                }
            _isLoadingSftp.value = false
        }
    }

    // --- Global Workspace Search & Replace ---
    fun searchWorkspace(query: String, isRegex: Boolean, ignoreCase: Boolean) {
        viewModelScope.launch {
            _isSearchingWorkspace.value = true
            fileManager.searchWorkspace(query, isRegex, ignoreCase)
                .onSuccess { matches ->
                    _searchResults.value = matches
                    _statusBanner.value = "Found ${matches.size} match(es)."
                }
                .onFailure { err ->
                    _statusBanner.value = err.message ?: "Search failed."
                }
            _isSearchingWorkspace.value = false
        }
    }

    fun replaceInWorkspace(query: String, replacement: String, isRegex: Boolean, ignoreCase: Boolean) {
        viewModelScope.launch {
            _isSearchingWorkspace.value = true
            fileManager.replaceInWorkspace(query, replacement, isRegex, ignoreCase)
                .onSuccess { (filesCount, totalCount) ->
                    _statusBanner.value = "Replaced $totalCount occurrence(s) in $filesCount file(s)."
                    refreshWorkspaceFiles()
                    refreshLocalDiffs()
                    _openEditorFilePath.value?.let { openFileInEditor(it) }
                    searchWorkspace(query, isRegex, ignoreCase)
                }
                .onFailure { err ->
                    _statusBanner.value = err.message ?: "Replace failed."
                }
            _isSearchingWorkspace.value = false
        }
    }

    // --- In-App API & Webhook Tester ---
    fun runApiTest(method: String, url: String, headers: String, body: String) {
        viewModelScope.launch {
            _isRunningApiTest.value = true
            apiTesterClient.executeRequest(method, url, headers, body)
                .onSuccess { resp ->
                    _apiTestResponse.value = resp
                }
                .onFailure { err ->
                    _statusBanner.value = err.message ?: "API request failed."
                }
            _isRunningApiTest.value = false
        }
    }

    private fun refreshHomeWidget() {
        viewModelScope.launch {
            runCatching { CodePocketWidget().updateAll(getApplication()) }
        }
    }
}
