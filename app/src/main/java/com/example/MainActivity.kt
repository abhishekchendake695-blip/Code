package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.FolderCopy
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.FolderCopy
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.security.BiometricHelper
import com.example.ui.screens.ActivityScreen
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.EnvironmentsScreen
import com.example.ui.screens.ProjectsScreen
import com.example.ui.screens.TerminalScreen
import com.example.ui.theme.CodePocketTheme
import com.example.ui.theme.LocalCodePocketColors
import com.example.viewmodel.CodePocketViewModel
import kotlinx.coroutines.launch

const val ROUTE_CHAT = "chat"
const val ROUTE_TERMINAL = "terminal"
const val ROUTE_ENVIRONMENTS = "environments"
const val ROUTE_PROJECTS = "projects"
const val ROUTE_ACTIVITY = "activity"

private data class NavTab(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

class MainActivity : FragmentActivity() {

    private var widgetRouteRequest by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        widgetRouteRequest = extractRouteFromIntent(intent)

        setContent {
            val viewModel: CodePocketViewModel = viewModel()
            val settings by viewModel.settings.collectAsStateWithLifecycle()

            CodePocketTheme(darkTheme = settings.darkTheme) {
                CodePocketRoot(
                    viewModel = viewModel,
                    deepLinkRoute = widgetRouteRequest,
                    onConsumeDeepLink = { widgetRouteRequest = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractRouteFromIntent(intent)?.let { widgetRouteRequest = it }
    }

    private fun extractRouteFromIntent(intent: Intent?): String? {
        return when (intent?.getStringExtra("launch_route")) {
            ROUTE_TERMINAL -> ROUTE_TERMINAL
            ROUTE_CHAT -> ROUTE_CHAT
            else -> null
        }
    }
}

@Composable
fun CodePocketRoot(
    viewModel: CodePocketViewModel,
    deepLinkRoute: String? = null,
    onConsumeDeepLink: () -> Unit = {}
) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val projects by viewModel.projects.collectAsStateWithLifecycle()
    val sessions by viewModel.sessions.collectAsStateWithLifecycle()
    val activeSessionId by viewModel.activeSessionId.collectAsStateWithLifecycle()
    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val streamingText by viewModel.streamingContent.collectAsStateWithLifecycle()
    val activeRouteStatus by viewModel.activeRouteStatus.collectAsStateWithLifecycle()
    val isGenerating by viewModel.isGenerating.collectAsStateWithLifecycle()
    val liveGroqModels by viewModel.liveGroqModels.collectAsStateWithLifecycle()
    val isRefreshingModels by viewModel.isRefreshingModels.collectAsStateWithLifecycle()
    val environments by viewModel.environments.collectAsStateWithLifecycle()
    val milestones by viewModel.milestones.collectAsStateWithLifecycle()
    val pipelineRuns by viewModel.pipelineRuns.collectAsStateWithLifecycle()
    val promptSnippets by viewModel.promptSnippets.collectAsStateWithLifecycle()
    val probingEnvId by viewModel.probingEnvId.collectAsStateWithLifecycle()
    val syncingProjectId by viewModel.syncingProjectId.collectAsStateWithLifecycle()
    val terminalLines by viewModel.terminalLines.collectAsStateWithLifecycle()
    val terminalTargetEnvId by viewModel.terminalTargetEnvId.collectAsStateWithLifecycle()
    val terminalTransport by viewModel.terminalTransport.collectAsStateWithLifecycle()
    val isLiveTransportConnected by viewModel.isLiveTransportConnected.collectAsStateWithLifecycle()
    val sshAuthPromptEnvId by viewModel.sshAuthPromptEnvId.collectAsStateWithLifecycle()
    val isRunningTerminalCmd by viewModel.isRunningTerminalCmd.collectAsStateWithLifecycle()
    val lastExportedApkLocation by viewModel.lastExportedApkLocation.collectAsStateWithLifecycle()
    val currentExplorerPath by viewModel.currentExplorerPath.collectAsStateWithLifecycle()
    val workspaceFiles by viewModel.workspaceFiles.collectAsStateWithLifecycle()
    val openEditorFilePath by viewModel.openEditorFilePath.collectAsStateWithLifecycle()
    val openEditorContent by viewModel.openEditorContent.collectAsStateWithLifecycle()
    val isEditorDirty by viewModel.isEditorDirty.collectAsStateWithLifecycle()
    val localDiffs by viewModel.localDiffs.collectAsStateWithLifecycle()
    val gitHubDetails by viewModel.gitHubDetails.collectAsStateWithLifecycle()
    val isLoadingGitDetails by viewModel.isLoadingGitDetails.collectAsStateWithLifecycle()
    val vaultMetadata by viewModel.vaultMetadata.collectAsStateWithLifecycle()
    val isVaultUnlocked by viewModel.isVaultUnlocked.collectAsStateWithLifecycle()
    val isAppLocked by viewModel.isAppLocked.collectAsStateWithLifecycle()
    val sftpCurrentPath by viewModel.sftpCurrentPath.collectAsStateWithLifecycle()
    val sftpFiles by viewModel.sftpFiles.collectAsStateWithLifecycle()
    val isLoadingSftp by viewModel.isLoadingSftp.collectAsStateWithLifecycle()
    val searchResults by viewModel.searchResults.collectAsStateWithLifecycle()
    val isSearchingWorkspace by viewModel.isSearchingWorkspace.collectAsStateWithLifecycle()
    val apiTestResponse by viewModel.apiTestResponse.collectAsStateWithLifecycle()
    val isRunningApiTest by viewModel.isRunningApiTest.collectAsStateWithLifecycle()
    val configuredProviders by viewModel.configuredProviders.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()

    LaunchedEffect(statusBanner) {
        statusBanner?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearBanner()
        }
    }

    val tabs = listOf(
        NavTab(ROUTE_CHAT, R.string.nav_chat, Icons.Filled.ChatBubble, Icons.Outlined.ChatBubbleOutline),
        NavTab(ROUTE_TERMINAL, R.string.nav_terminal, Icons.Filled.Terminal, Icons.Outlined.Terminal),
        NavTab(ROUTE_ENVIRONMENTS, R.string.nav_environments, Icons.Filled.Dns, Icons.Outlined.Dns),
        NavTab(ROUTE_PROJECTS, R.string.nav_projects, Icons.Filled.FolderCopy, Icons.Outlined.FolderCopy),
        NavTab(ROUTE_ACTIVITY, R.string.nav_activity, Icons.Filled.Tune, Icons.Outlined.Tune)
    )

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: ROUTE_CHAT

    val navigateToTab: (String) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    LaunchedEffect(deepLinkRoute) {
        if (deepLinkRoute != null) {
            navigateToTab(deepLinkRoute)
            onConsumeDeepLink()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 600.dp

            Scaffold(
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                bottomBar = {
                    if (!useRail) {
                        NavigationBar {
                            tabs.forEach { tab ->
                                val selected = currentRoute == tab.route
                                val label = stringResource(tab.labelRes)
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateToTab(tab.route) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = label
                                        )
                                    },
                                    label = { Text(label) },
                                    modifier = Modifier.testTag("nav_${tab.route}")
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useRail) {
                        NavigationRail {
                            tabs.forEach { tab ->
                                val selected = currentRoute == tab.route
                                val label = stringResource(tab.labelRes)
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { navigateToTab(tab.route) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = label
                                        )
                                    },
                                    label = { Text(label) },
                                    modifier = Modifier.testTag("rail_${tab.route}")
                                )
                            }
                        }
                    }

                    NavHost(
                        navController = navController,
                        startDestination = ROUTE_CHAT,
                        modifier = Modifier.weight(1f)
                    ) {
                        composable(ROUTE_CHAT) {
                            ChatScreen(
                                settings = settings,
                                projects = projects,
                                sessions = sessions,
                                activeSessionId = activeSessionId,
                                messages = messages,
                                promptSnippets = promptSnippets,
                                streamingText = streamingText,
                                activeRouteStatus = activeRouteStatus,
                                isGenerating = isGenerating,
                                liveGroqModels = liveGroqModels,
                                isRefreshingGroq = isRefreshingModels,
                                isGroqConfigured = configuredProviders.groq,
                                isClaudeConfigured = configuredProviders.claude,
                                isOpenAiConfigured = configuredProviders.openAi,
                                isGeminiConfigured = configuredProviders.gemini,
                                onSelectSession = viewModel::selectSession,
                                onCreateSession = viewModel::createNewSession,
                                onClearSession = viewModel::clearActiveSession,
                                onSelectModel = viewModel::selectModel,
                                onRefreshGroqModels = viewModel::refreshGroqModels,
                                onSendPrompt = viewModel::sendMessage,
                                onCancelGeneration = viewModel::cancelGeneration,
                                onAddSnippet = viewModel::addPromptSnippet,
                                onDeleteSnippet = viewModel::deletePromptSnippet,
                                onShowMessage = { msg ->
                                    coroutineScope.launch { snackbarHostState.showSnackbar(msg) }
                                }
                            )
                        }

                        composable(ROUTE_TERMINAL) {
                            TerminalScreen(
                                lines = terminalLines,
                                environments = environments,
                                selectedTargetEnvId = terminalTargetEnvId,
                                transport = terminalTransport,
                                isLiveConnected = isLiveTransportConnected,
                                sshAuthPromptEnvId = sshAuthPromptEnvId,
                                isRunning = isRunningTerminalCmd,
                                apkSizeFormatted = viewModel.installedApkSizeFormatted,
                                currentExplorerPath = currentExplorerPath,
                                workspaceFiles = workspaceFiles,
                                openEditorFilePath = openEditorFilePath,
                                openEditorContent = openEditorContent,
                                isEditorDirty = isEditorDirty,
                                searchResults = searchResults,
                                isSearchingWorkspace = isSearchingWorkspace,
                                sftpCurrentPath = sftpCurrentPath,
                                sftpFiles = sftpFiles,
                                isLoadingSftp = isLoadingSftp,
                                isBiometricAvailable = viewModel.isBiometricAvailable,
                                isBiometricLockEnabled = vaultMetadata.biometricLockEnabled,
                                hasSshCredentialsFor = viewModel::hasSshCredentialsFor,
                                hasVaultSshEntryFor = viewModel::hasVaultSshEntryFor,
                                onSelectTarget = viewModel::selectTerminalTarget,
                                onSelectTransport = viewModel::setTerminalTransport,
                                onRequestSshAuth = viewModel::requestSshAuthForEnv,
                                onDismissSshAuth = viewModel::dismissSshAuthPrompt,
                                onSaveSshCredsAndConnect = viewModel::saveSshCredentialsAndConnect,
                                onUnlockSshFromVault = { envId ->
                                    viewModel.unlockSshFromVaultAndConnect(envId, openLiveShell = false)
                                },
                                onConnectWebSocket = viewModel::connectWebSocketForEnv,
                                onDisconnectLive = viewModel::disconnectLiveTerminal,
                                onRunCommand = { cmd, onNeedSafPicker ->
                                    viewModel.runTerminalCommand(cmd, onNeedSafPicker)
                                },
                                onClearTerminal = viewModel::clearTerminal,
                                onDownloadApk = { onNeedSafPicker ->
                                    viewModel.exportApkToDownloads(onNeedSafPicker, logToTerminal = true)
                                },
                                onExportApkToUri = viewModel::exportApkToUri,
                                onNavigateExplorerUp = viewModel::navigateExplorerUp,
                                onOpenFolder = viewModel::openWorkspaceFolder,
                                onOpenFile = viewModel::openFileInEditor,
                                onCreateFile = viewModel::createWorkspaceFile,
                                onCreateFolder = viewModel::createWorkspaceFolder,
                                onDeleteEntry = viewModel::deleteWorkspaceEntry,
                                onEditorContentChange = viewModel::updateEditorContent,
                                onSaveEditorFile = viewModel::saveEditorFile,
                                onCloseEditor = viewModel::closeEditor,
                                onAskAiFixFile = { filePath, content ->
                                    viewModel.sendMessage("Review and improve `$filePath`:\n```\n${content.take(4000)}\n```")
                                    navigateToTab(ROUTE_CHAT)
                                },
                                onSearchWorkspace = viewModel::searchWorkspace,
                                onReplaceWorkspace = viewModel::replaceInWorkspace,
                                onLoadSftpDir = viewModel::loadSftpDirectory,
                                onDownloadSftpFileToEditor = { env, item ->
                                    viewModel.downloadSftpFileToEditor(env, item.fullPath, item.name)
                                },
                                onUploadWorkspaceFileToSftp = viewModel::uploadWorkspaceFileToSftp,
                                onShowMessage = viewModel::showBanner
                            )
                        }

                        composable(ROUTE_ENVIRONMENTS) {
                            EnvironmentsScreen(
                                environments = environments,
                                probingEnvId = probingEnvId,
                                onAddEnvironment = viewModel::addEnvironment,
                                onProbeEnvironment = viewModel::probeEnvironment,
                                onToggleContainer = viewModel::toggleContainerStatus,
                                onExecuteCommand = viewModel::executeRemoteCommand,
                                onDeleteEnvironment = viewModel::deleteEnvironment,
                                onAskAiForCommand = { prompt ->
                                    viewModel.sendMessage(prompt)
                                    navigateToTab(ROUTE_CHAT)
                                },
                                onShowMessage = viewModel::showBanner
                            )
                        }

                        composable(ROUTE_PROJECTS) {
                            ProjectsScreen(
                                projects = projects,
                                milestones = milestones,
                                syncingProjectId = syncingProjectId,
                                localDiffs = localDiffs,
                                gitHubDetails = gitHubDetails,
                                isLoadingGitDetails = isLoadingGitDetails,
                                onCreateFromTemplate = viewModel::createProjectFromTemplate,
                                onSyncGitHub = viewModel::syncProjectWithGitHub,
                                onToggleMilestone = viewModel::toggleMilestone,
                                onGenerateDocs = { project ->
                                    viewModel.generateProjectDocs(project)
                                    navigateToTab(ROUTE_CHAT)
                                },
                                onLoadGitAndDiffs = viewModel::loadProjectGitAndDiffs,
                                onCommitLocalWithAi = viewModel::commitLocalChangesWithAi,
                                onTriggerWorkflow = viewModel::triggerGitHubWorkflow,
                                onAskAiReviewDiff = { prompt ->
                                    viewModel.sendMessage(prompt)
                                    navigateToTab(ROUTE_CHAT)
                                }
                            )
                        }

                        composable(ROUTE_ACTIVITY) {
                            ActivityScreen(
                                settings = settings,
                                projects = projects,
                                liveGroqModels = liveGroqModels,
                                configuredProviders = configuredProviders,
                                pipelineRuns = pipelineRuns,
                                apkSizeFormatted = viewModel.installedApkSizeFormatted,
                                lastExportedApkLocation = lastExportedApkLocation,
                                vaultMetadata = vaultMetadata,
                                isVaultUnlocked = isVaultUnlocked,
                                isBiometricAvailable = viewModel.isBiometricAvailable,
                                apiTestResponse = apiTestResponse,
                                isRunningApiTest = isRunningApiTest,
                                onUnlockVaultSuccess = viewModel::onBiometricUnlockSuccess,
                                onLockVault = viewModel::lockVault,
                                onToggleBiometricEnabled = viewModel::setBiometricLockEnabled,
                                onToggleLockAppOnLaunch = viewModel::setLockAppOnLaunch,
                                onSaveApiKey = viewModel::saveApiKey,
                                onClearApiKey = viewModel::clearApiKey,
                                onSaveGitHubPat = viewModel::saveGitHubPatToVault,
                                onClearVault = viewModel::clearVaultSecrets,
                                onRunApiTest = viewModel::runApiTest,
                                onAskAiDebugApiResponse = { prompt ->
                                    viewModel.sendMessage(prompt)
                                    navigateToTab(ROUTE_CHAT)
                                },
                                onDownloadApk = { onNeedSafPicker ->
                                    viewModel.exportApkToDownloads(onNeedSafPicker, logToTerminal = false)
                                },
                                onExportApkToUri = viewModel::exportApkToUri,
                                onEnqueueBackgroundTask = viewModel::enqueueBackgroundTask,
                                onRefreshGroqModels = viewModel::refreshGroqModels,
                                onSaveCustomEndpoint = viewModel::updateCustomEndpoint,
                                onTestCustomEndpoint = viewModel::testCustomEndpoint,
                                onToggleDarkTheme = viewModel::setDarkTheme,
                                onToggleAutoSendVoice = viewModel::setAutoSendVoice,
                                onToggleNotifications = viewModel::setNotificationsEnabled,
                                onToggleAutoFailover = viewModel::setAutoFailoverEnabled,
                                onToggleRouteViaGroq = viewModel::setRouteAgentsViaGroq,
                                onShowMessage = { msg ->
                                    coroutineScope.launch { snackbarHostState.showSnackbar(msg) }
                                }
                            )
                        }
                    }
                }
            }
        }

        if (isAppLocked) {
            AppBiometricLockGate(
                isBiometricAvailable = viewModel.isBiometricAvailable,
                onUnlocked = viewModel::onBiometricUnlockSuccess,
                onError = viewModel::showBanner
            )
        }
    }
}

@Composable
private fun AppBiometricLockGate(
    isBiometricAvailable: Boolean,
    onUnlocked: () -> Unit,
    onError: (String) -> Unit
) {
    val extras = LocalCodePocketColors.current
    val activity = LocalContext.current as? FragmentActivity

    val promptUnlock: () -> Unit = {
        if (activity != null && isBiometricAvailable) {
            BiometricHelper.authenticate(
                activity = activity,
                title = "Unlock CodePocket",
                subtitle = "Verify fingerprint or device PIN to access your coding workspace",
                onSuccess = onUnlocked,
                onError = onError
            )
        } else {
            onUnlocked()
        }
    }

    LaunchedEffect(Unit) {
        if (activity != null && isBiometricAvailable) {
            promptUnlock()
        }
    }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .testTag("app_lock_gate"),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Filled.Lock,
                contentDescription = "Locked",
                tint = extras.accentCyan,
                modifier = Modifier.size(56.dp)
            )
            Text(
                text = "CodePocket Locked",
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.padding(top = 16.dp, bottom = 8.dp)
            )
            Text(
                text = "Authenticate with biometrics or device credential to unlock encrypted SSH keys, GitHub PAT, and workspace files.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(bottom = 24.dp)
            )
            Button(
                onClick = promptUnlock,
                modifier = Modifier.testTag("app_unlock_button")
            ) {
                Icon(Icons.Filled.Fingerprint, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Unlock with Biometrics / PIN")
            }
            if (!isBiometricAvailable) {
                TextButton(
                    onClick = onUnlocked,
                    modifier = Modifier.padding(top = 8.dp)
                ) {
                    Text("Continue (Biometrics unavailable)")
                }
            }
        }
    }
}
