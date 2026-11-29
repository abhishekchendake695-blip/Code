package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import com.example.R
import com.example.data.local.SearchMatchItem
import com.example.data.local.ServerEnvironmentEntity
import com.example.data.local.WorkspaceFileItem
import com.example.data.remote.SftpFileItem
import com.example.data.remote.TerminalLine
import com.example.security.BiometricHelper
import com.example.ui.components.InAppCodeEditorView
import com.example.ui.components.SftpBrowserView
import com.example.ui.components.SshAuthDialog
import com.example.ui.components.WorkspaceFileExplorerView
import com.example.ui.components.WorkspaceSearchReplaceView
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalCodePocketColors
import com.example.util.ApkExporter
import com.example.viewmodel.TerminalTransport

private val QuickTerminalCommands = listOf(
    "help",
    "sysinfo",
    "ls -la",
    "uname -a",
    "probe 1.1.1.1 443",
    "ai Explain git rebase",
    "download-apk",
    "clear"
)

@Composable
fun TerminalScreen(
    lines: List<TerminalLine>,
    environments: List<ServerEnvironmentEntity>,
    selectedTargetEnvId: Long?,
    transport: TerminalTransport,
    isLiveConnected: Boolean,
    sshAuthPromptEnvId: Long?,
    isRunning: Boolean,
    apkSizeFormatted: String,
    currentExplorerPath: String,
    workspaceFiles: List<WorkspaceFileItem>,
    openEditorFilePath: String?,
    openEditorContent: String,
    isEditorDirty: Boolean,
    searchResults: List<SearchMatchItem>,
    isSearchingWorkspace: Boolean,
    sftpCurrentPath: String,
    sftpFiles: List<SftpFileItem>,
    isLoadingSftp: Boolean,
    isBiometricAvailable: Boolean,
    isBiometricLockEnabled: Boolean,
    hasSshCredentialsFor: (Long) -> Boolean,
    hasVaultSshEntryFor: (Long) -> Boolean,
    onSelectTarget: (Long?) -> Unit,
    onSelectTransport: (TerminalTransport) -> Unit,
    onRequestSshAuth: (Long) -> Unit,
    onDismissSshAuth: () -> Unit,
    onSaveSshCredsAndConnect: (envId: Long, password: String, keyPem: String, passphrase: String, liveShell: Boolean, saveToVault: Boolean) -> Unit,
    onUnlockSshFromVault: (envId: Long) -> Unit,
    onConnectWebSocket: (ServerEnvironmentEntity?, customWsUrl: String) -> Unit,
    onDisconnectLive: () -> Unit,
    onRunCommand: (command: String, onNeedSafPicker: () -> Unit) -> Unit,
    onClearTerminal: () -> Unit,
    onDownloadApk: (onNeedSafPicker: () -> Unit) -> Unit,
    onExportApkToUri: (Uri) -> Unit,
    onNavigateExplorerUp: () -> Unit,
    onOpenFolder: (String) -> Unit,
    onOpenFile: (String) -> Unit,
    onCreateFile: (String) -> Unit,
    onCreateFolder: (String) -> Unit,
    onDeleteEntry: (String) -> Unit,
    onEditorContentChange: (String) -> Unit,
    onSaveEditorFile: () -> Unit,
    onCloseEditor: () -> Unit,
    onAskAiFixFile: (filePath: String, content: String) -> Unit,
    onSearchWorkspace: (query: String, isRegex: Boolean, ignoreCase: Boolean) -> Unit,
    onReplaceWorkspace: (query: String, replacement: String, isRegex: Boolean, ignoreCase: Boolean) -> Unit,
    onLoadSftpDir: (ServerEnvironmentEntity, String) -> Unit,
    onDownloadSftpFileToEditor: (ServerEnvironmentEntity, SftpFileItem) -> Unit,
    onUploadWorkspaceFileToSftp: (ServerEnvironmentEntity, String, String) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val extras = LocalCodePocketColors.current
    val activity = LocalContext.current as? FragmentActivity
    var subMode by rememberSaveable { mutableIntStateOf(0) } // 0 = Console, 1 = Files, 2 = Search, 3 = SFTP
    var commandInput by rememberSaveable { mutableStateOf("") }
    var targetMenuExpanded by remember { mutableStateOf(false) }
    var showWsConnectDialog by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    val safCreateDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/vnd.android.package-archive")
    ) { uri ->
        if (uri != null) {
            onExportApkToUri(uri)
        }
    }

    val launchSafPicker: () -> Unit = {
        safCreateDocLauncher.launch(ApkExporter.EXPORT_FILE_NAME)
    }

    LaunchedEffect(lines.size) {
        if (lines.isNotEmpty() && subMode == 0) {
            listState.animateScrollToItem(lines.lastIndex)
        }
    }

    LaunchedEffect(openEditorFilePath) {
        if (openEditorFilePath != null) {
            subMode = 1
        }
    }

    val activeEnv = environments.firstOrNull { it.id == selectedTargetEnvId }
    val targetLabel = if (activeEnv == null) {
        "Local Sandbox"
    } else {
        "${activeEnv.name} (${activeEnv.host}:${activeEnv.sshPort})"
    }

    val submitCommand: () -> Unit = {
        val trimmed = commandInput.trim()
        if (trimmed.isNotEmpty() && !isRunning) {
            onRunCommand(trimmed, launchSafPicker)
            commandInput = ""
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Header Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = if (subMode == 0) Icons.Filled.Terminal else Icons.Filled.FolderOpen,
                contentDescription = null,
                tint = extras.accentCyan
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Terminal & Code Editor",
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${transport.label} • APK $apkSizeFormatted",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            IconButton(
                onClick = { onDownloadApk(launchSafPicker) },
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("terminal_download_apk_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Download,
                    contentDescription = stringResource(R.string.cd_download_apk),
                    tint = extras.success
                )
            }

            if (subMode == 0) {
                IconButton(
                    onClick = onClearTerminal,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("terminal_clear_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.CleaningServices,
                        contentDescription = "Clear terminal output"
                    )
                }
            }
        }

        // Mode Tabs: Console, Files & Editor, Global Search, SFTP
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = subMode == 0,
                onClick = { subMode = 0 },
                leadingIcon = { Icon(Icons.Filled.Terminal, contentDescription = null, modifier = Modifier.size(16.dp)) },
                label = { Text("Console") },
                modifier = Modifier.testTag("terminal_tab_console")
            )
            FilterChip(
                selected = subMode == 1,
                onClick = { subMode = 1 },
                leadingIcon = { Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp)) },
                label = { Text("Files (${workspaceFiles.size})") },
                modifier = Modifier.testTag("terminal_tab_files")
            )
            FilterChip(
                selected = subMode == 2,
                onClick = { subMode = 2 },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(16.dp)) },
                label = { Text("Search") },
                modifier = Modifier.testTag("terminal_tab_search")
            )
            FilterChip(
                selected = subMode == 3,
                onClick = { subMode = 3 },
                leadingIcon = { Icon(Icons.Filled.Cloud, contentDescription = null, modifier = Modifier.size(16.dp)) },
                label = { Text("SFTP") },
                modifier = Modifier.testTag("terminal_tab_sftp")
            )
        }

        if (subMode == 1) {
            if (openEditorFilePath != null) {
                InAppCodeEditorView(
                    filePath = openEditorFilePath,
                    content = openEditorContent,
                    isDirty = isEditorDirty,
                    onContentChange = onEditorContentChange,
                    onSave = onSaveEditorFile,
                    onAskAiReview = onAskAiFixFile,
                    onClose = onCloseEditor,
                    modifier = Modifier.weight(1f)
                )
            } else {
                WorkspaceFileExplorerView(
                    currentPath = currentExplorerPath,
                    files = workspaceFiles,
                    onNavigateUp = onNavigateExplorerUp,
                    onOpenFolder = onOpenFolder,
                    onOpenFile = onOpenFile,
                    onCreateFile = onCreateFile,
                    onCreateFolder = onCreateFolder,
                    onDeleteEntry = onDeleteEntry,
                    modifier = Modifier.weight(1f)
                )
            }
        } else if (subMode == 2) {
            WorkspaceSearchReplaceView(
                results = searchResults,
                isSearching = isSearchingWorkspace,
                onSearch = onSearchWorkspace,
                onReplaceAll = onReplaceWorkspace,
                onOpenMatchFile = { relPath ->
                    onOpenFile(relPath)
                    subMode = 1
                },
                modifier = Modifier.weight(1f)
            )
        } else if (subMode == 3) {
            SftpBrowserView(
                environments = environments,
                selectedEnv = activeEnv,
                currentRemotePath = sftpCurrentPath,
                sftpFiles = sftpFiles,
                isLoading = isLoadingSftp,
                hasVaultOrSessionCreds = activeEnv != null && (hasSshCredentialsFor(activeEnv.id) || hasVaultSshEntryFor(activeEnv.id)),
                workspaceFiles = workspaceFiles,
                onSelectTarget = onSelectTarget,
                onRequestSshAuth = onRequestSshAuth,
                onListDirectory = onLoadSftpDir,
                onDownloadFileToEditor = { env, item ->
                    onDownloadSftpFileToEditor(env, item)
                },
                onUploadWorkspaceFile = onUploadWorkspaceFileToSftp,
                modifier = Modifier.weight(1f)
            )
        } else {
            // Target Selector + Transport Switcher
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    OutlinedButton(
                        onClick = { targetMenuExpanded = true },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("terminal_target_selector")
                    ) {
                        Text(
                            text = targetLabel,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Icon(Icons.Filled.ArrowDropDown, contentDescription = "Switch shell target")
                    }

                    DropdownMenu(
                        expanded = targetMenuExpanded,
                        onDismissRequest = { targetMenuExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Local Sandbox Shell (POSIX)") },
                            onClick = {
                                targetMenuExpanded = false
                                onSelectTarget(null)
                            }
                        )
                        environments.forEach { env ->
                            DropdownMenuItem(
                                text = { Text("${env.name} • ${env.username}@${env.host}:${env.sshPort}") },
                                onClick = {
                                    targetMenuExpanded = false
                                    onSelectTarget(env.id)
                                }
                            )
                        }
                    }
                }

                if (isLiveConnected) {
                    OutlinedButton(
                        onClick = onDisconnectLive,
                        modifier = Modifier.testTag("disconnect_live_button")
                    ) {
                        Icon(Icons.Filled.LinkOff, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.error)
                        Spacer(Modifier.width(4.dp))
                        Text("Disconnect")
                    }
                } else {
                    OutlinedButton(
                        onClick = {
                            if (activeEnv != null) {
                                if (transport == TerminalTransport.WEBSOCKET_LIVE) {
                                    if (activeEnv.agentApiUrl.isNotBlank()) {
                                        onConnectWebSocket(activeEnv, activeEnv.agentApiUrl)
                                    } else {
                                        showWsConnectDialog = true
                                    }
                                } else {
                                    onRequestSshAuth(activeEnv.id)
                                }
                            } else {
                                showWsConnectDialog = true
                            }
                        },
                        modifier = Modifier.testTag("connect_live_button")
                    ) {
                        Icon(Icons.Filled.Link, contentDescription = null, modifier = Modifier.size(16.dp), tint = extras.accentCyan)
                        Spacer(Modifier.width(4.dp))
                        Text(if (activeEnv != null) "SSH2" else "WS")
                    }
                }
            }

            // Transport chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TerminalTransport.entries.forEach { mode ->
                    FilterChip(
                        selected = transport == mode,
                        onClick = { onSelectTransport(mode) },
                        label = { Text(mode.label, style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.testTag("transport_${mode.name}")
                    )
                }
            }

            // Quick-Command Strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                QuickTerminalCommands.forEach { quickCmd ->
                    AssistChip(
                        onClick = {
                            if (quickCmd == "ai Explain git rebase") {
                                commandInput = quickCmd
                            } else if (!isRunning) {
                                onRunCommand(quickCmd, launchSafPicker)
                            }
                        },
                        label = {
                            Text(
                                text = quickCmd,
                                fontFamily = JetBrainsMonoFontFamily,
                                style = MaterialTheme.typography.labelMedium
                            )
                        },
                        modifier = Modifier.testTag("quick_cmd_${quickCmd.substringBefore(' ')}")
                    )
                }
            }

            // Console Output Area
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                color = extras.codeBackground,
                border = BorderStroke(1.dp, extras.borderSubtle)
            ) {
                SelectionContainer {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .background(extras.codeBackground),
                        contentPadding = PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(lines, key = { it.id }) { line ->
                            val lineColor = when {
                                line.isCommand -> extras.accentCyan
                                line.isError -> MaterialTheme.colorScheme.error
                                line.isSuccess -> extras.success
                                else -> extras.codeOnBackground
                            }
                            Text(
                                text = line.text,
                                color = lineColor,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = if (line.isCommand) FontWeight.SemiBold else FontWeight.Normal,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }

                        if (isRunning) {
                            item(key = "running_indicator") {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.padding(top = 4.dp)
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(14.dp),
                                        strokeWidth = 2.dp,
                                        color = extras.accentCyan
                                    )
                                    Text(
                                        text = "Executing...",
                                        fontFamily = JetBrainsMonoFontFamily,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = extras.accentCyan
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Bottom Command Input Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = commandInput,
                    onValueChange = { commandInput = it },
                    placeholder = {
                        Text(
                            text = if (isLiveConnected) {
                                "Send to live ${transport.label}..."
                            } else if (activeEnv == null) {
                                "Enter command (help, sysinfo, ls, ai, download-apk)..."
                            } else {
                                "Execute on ${activeEnv.name}..."
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    prefix = {
                        Text(
                            text = "$ ",
                            fontFamily = JetBrainsMonoFontFamily,
                            color = extras.accentCyan
                        )
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { submitCommand() }),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("terminal_command_input")
                )

                FilledIconButton(
                    onClick = submitCommand,
                    enabled = commandInput.isNotBlank() && !isRunning,
                    modifier = Modifier
                        .size(52.dp)
                        .testTag("terminal_run_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = "Run terminal command"
                    )
                }
            }
        }
    }

    sshAuthPromptEnvId?.let { envId ->
        val env = environments.firstOrNull { it.id == envId }
        if (env != null) {
            SshAuthDialog(
                env = env,
                hasSavedVaultEntry = hasVaultSshEntryFor(env.id),
                onUnlockVaultAndConnect = {
                    if (isBiometricLockEnabled && isBiometricAvailable && activity != null) {
                        BiometricHelper.authenticate(
                            activity = activity,
                            title = "Unlock SSH Key",
                            subtitle = "Decrypt credentials for ${env.username}@${env.host}",
                            onSuccess = { onUnlockSshFromVault(env.id) },
                            onError = onShowMessage
                        )
                    } else {
                        onUnlockSshFromVault(env.id)
                    }
                },
                onDismiss = onDismissSshAuth,
                onConnect = { pass, keyPem, passphrase, liveShell, saveToVault ->
                    onSaveSshCredsAndConnect(env.id, pass, keyPem, passphrase, liveShell, saveToVault)
                }
            )
        }
    }

    if (showWsConnectDialog) {
        WebSocketUrlDialog(
            initialUrl = activeEnv?.agentApiUrl.orEmpty(),
            onDismiss = { showWsConnectDialog = false },
            onConnect = { wsUrl ->
                showWsConnectDialog = false
                onConnectWebSocket(activeEnv, wsUrl)
            }
        )
    }
}

@Composable
private fun WebSocketUrlDialog(
    initialUrl: String,
    onDismiss: () -> Unit,
    onConnect: (String) -> Unit
) {
    var wsUrl by remember { mutableStateOf(initialUrl.ifBlank { "wss://" }) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Live WebSocket Terminal") },
        text = {
            OutlinedTextField(
                value = wsUrl,
                onValueChange = { wsUrl = it },
                label = { Text("WebSocket URL (wss:// or ws://)") },
                placeholder = { Text("wss://dev-box.example.com/ws/terminal") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("ws_url_input")
            )
        },
        confirmButton = {
            Button(
                onClick = { if (wsUrl.isNotBlank()) onConnect(wsUrl) },
                modifier = Modifier.testTag("ws_connect_confirm")
            ) {
                Text("Connect")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
