package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FindReplace
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.SearchMatchItem
import com.example.data.local.ServerEnvironmentEntity
import com.example.data.local.WorkspaceFileItem
import com.example.data.remote.SftpFileItem
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalCodePocketColors
import com.example.util.ApkExporter

@Composable
fun WorkspaceSearchReplaceView(
    results: List<SearchMatchItem>,
    isSearching: Boolean,
    onSearch: (query: String, isRegex: Boolean, ignoreCase: Boolean) -> Unit,
    onReplaceAll: (query: String, replacement: String, isRegex: Boolean, ignoreCase: Boolean) -> Unit,
    onOpenMatchFile: (relativePath: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val extras = LocalCodePocketColors.current
    var query by rememberSaveable { mutableStateOf("") }
    var replacement by rememberSaveable { mutableStateOf("") }
    var isRegex by rememberSaveable { mutableStateOf(false) }
    var ignoreCase by rememberSaveable { mutableStateOf(true) }
    var showReplaceConfirm by remember { mutableStateOf(false) }

    Column(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceVariant,
            border = BorderStroke(1.dp, extras.borderSubtle)
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("Search across workspace") },
                    placeholder = { Text("e.g. FastAPI or @app\\.get") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("workspace_search_input")
                )

                OutlinedTextField(
                    value = replacement,
                    onValueChange = { replacement = it },
                    label = { Text("Replace with (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("workspace_replace_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = isRegex,
                        onClick = { isRegex = !isRegex },
                        label = { Text("Regex") },
                        modifier = Modifier.testTag("search_regex_chip")
                    )
                    FilterChip(
                        selected = ignoreCase,
                        onClick = { ignoreCase = !ignoreCase },
                        label = { Text("Ignore Case") },
                        modifier = Modifier.testTag("search_case_chip")
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { onSearch(query, isRegex, ignoreCase) },
                        enabled = query.isNotBlank() && !isSearching,
                        modifier = Modifier.weight(1f).testTag("workspace_search_button")
                    ) {
                        Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Search")
                    }
                    OutlinedButton(
                        onClick = { showReplaceConfirm = true },
                        enabled = query.isNotBlank() && !isSearching,
                        modifier = Modifier.weight(1f).testTag("workspace_replace_button")
                    ) {
                        Icon(Icons.Filled.FindReplace, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Replace All")
                    }
                }
            }
        }

        if (isSearching) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(horizontal = 4.dp)
            ) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                Text("Searching workspace files...", style = MaterialTheme.typography.bodySmall)
            }
        }

        Text(
            text = if (results.isEmpty()) "No matches yet. Tap Search to scan workspace." else "${results.size} match(es) — tap a line to edit",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(results, key = { "${it.relativePath}:${it.lineNumber}:${it.linePreview.hashCode()}" }) { match ->
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenMatchFile(match.relativePath) }
                        .testTag("search_match_${match.relativePath}_${match.lineNumber}"),
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, extras.borderSubtle)
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = match.relativePath,
                                fontFamily = JetBrainsMonoFontFamily,
                                style = MaterialTheme.typography.labelMedium,
                                color = extras.accentCyan,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "L${match.lineNumber}",
                                fontFamily = JetBrainsMonoFontFamily,
                                style = MaterialTheme.typography.labelSmall,
                                color = extras.warning
                            )
                        }
                        Text(
                            text = match.linePreview,
                            fontFamily = JetBrainsMonoFontFamily,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }

    if (showReplaceConfirm) {
        AlertDialog(
            onDismissRequest = { showReplaceConfirm = false },
            title = { Text("Replace across workspace?") },
            text = { Text("Replace all occurrences of '$query' with '$replacement' across workspace files?") },
            confirmButton = {
                Button(
                    onClick = {
                        showReplaceConfirm = false
                        onReplaceAll(query, replacement, isRegex, ignoreCase)
                    },
                    modifier = Modifier.testTag("confirm_replace_all_button")
                ) {
                    Text("Replace All")
                }
            },
            dismissButton = {
                TextButton(onClick = { showReplaceConfirm = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
fun SftpBrowserView(
    environments: List<ServerEnvironmentEntity>,
    selectedEnv: ServerEnvironmentEntity?,
    currentRemotePath: String,
    sftpFiles: List<SftpFileItem>,
    isLoading: Boolean,
    hasVaultOrSessionCreds: Boolean,
    workspaceFiles: List<WorkspaceFileItem>,
    onSelectTarget: (Long?) -> Unit,
    onRequestSshAuth: (Long) -> Unit,
    onListDirectory: (ServerEnvironmentEntity, String) -> Unit,
    onDownloadFileToEditor: (ServerEnvironmentEntity, SftpFileItem) -> Unit,
    onUploadWorkspaceFile: (ServerEnvironmentEntity, localRelativePath: String, remoteDir: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val extras = LocalCodePocketColors.current
    var envMenuExpanded by remember { mutableStateOf(false) }
    var pathInput by remember(currentRemotePath, selectedEnv?.id) {
        mutableStateOf(currentRemotePath.ifBlank { selectedEnv?.remoteWorkspacePath ?: "/" })
    }
    var showUploadDialog by remember { mutableStateOf(false) }

    LaunchedEffect(selectedEnv?.id, hasVaultOrSessionCreds) {
        if (selectedEnv != null && hasVaultOrSessionCreds && sftpFiles.isEmpty()) {
            onListDirectory(selectedEnv, pathInput)
        }
    }

    Column(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Server picker
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(modifier = Modifier.weight(1f)) {
                OutlinedButton(
                    onClick = { envMenuExpanded = true },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().testTag("sftp_server_selector")
                ) {
                    Text(
                        text = if (selectedEnv == null) "Select Server for SFTP" else "${selectedEnv.name} (${selectedEnv.host})",
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Icon(Icons.Filled.ArrowDropDown, contentDescription = "Pick server")
                }
                DropdownMenu(
                    expanded = envMenuExpanded,
                    onDismissRequest = { envMenuExpanded = false }
                ) {
                    environments.forEach { env ->
                        DropdownMenuItem(
                            text = { Text("${env.name} • ${env.username}@${env.host}:${env.sshPort}") },
                            onClick = {
                                envMenuExpanded = false
                                onSelectTarget(env.id)
                            }
                        )
                    }
                }
            }

            if (selectedEnv != null) {
                OutlinedButton(
                    onClick = { showUploadDialog = true },
                    enabled = workspaceFiles.any { !it.isDirectory },
                    modifier = Modifier.testTag("sftp_upload_button")
                ) {
                    Icon(Icons.Filled.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Upload")
                }
            }
        }

        if (selectedEnv == null) {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, extras.borderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Choose a remote server above or add one in the Servers tab to browse, download, and upload files via SFTP.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp)
                )
            }
            return
        }

        if (!hasVaultOrSessionCreds) {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, extras.borderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "SSH credentials needed for ${selectedEnv.username}@${selectedEnv.host}",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Button(
                        onClick = { onRequestSshAuth(selectedEnv.id) },
                        modifier = Modifier.testTag("sftp_unlock_auth_button")
                    ) {
                        Icon(Icons.Filled.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Authenticate SSH2 / Vault")
                    }
                }
            }
            return
        }

        // Remote Path Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            IconButton(
                onClick = {
                    val parent = pathInput.trimEnd('/').substringBeforeLast('/', "").ifBlank { "/" }
                    pathInput = parent
                    onListDirectory(selectedEnv, parent)
                },
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Parent remote folder")
            }
            OutlinedTextField(
                value = pathInput,
                onValueChange = { pathInput = it },
                singleLine = true,
                label = { Text("Remote Path") },
                modifier = Modifier.weight(1f).testTag("sftp_path_input")
            )
            IconButton(
                onClick = { onListDirectory(selectedEnv, pathInput) },
                enabled = !isLoading,
                modifier = Modifier.minimumInteractiveComponentSize().testTag("sftp_refresh_button")
            ) {
                Icon(Icons.Filled.Refresh, contentDescription = "Load remote directory", tint = extras.accentCyan)
            }
        }

        if (isLoading) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                Text("Fetching remote directory over SFTP...", style = MaterialTheme.typography.bodySmall)
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(sftpFiles, key = { it.fullPath }) { item ->
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            if (item.isDirectory) {
                                pathInput = item.fullPath
                                onListDirectory(selectedEnv, item.fullPath)
                            } else {
                                onDownloadFileToEditor(selectedEnv, item)
                            }
                        }
                        .testTag("sftp_item_${item.name}"),
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, extras.borderSubtle)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = if (item.isDirectory) Icons.Filled.Folder else Icons.Filled.Description,
                            contentDescription = null,
                            tint = if (item.isDirectory) extras.warning else extras.accentCyan
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.name,
                                fontFamily = JetBrainsMonoFontFamily,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (item.isDirectory) {
                                    "Directory • ${item.permissions}"
                                } else {
                                    "${ApkExporter.formatBytes(item.sizeBytes)} • Tap to download & edit"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }

    if (showUploadDialog && selectedEnv != null) {
        val localFiles = workspaceFiles.filter { !it.isDirectory }
        AlertDialog(
            onDismissRequest = { showUploadDialog = false },
            title = { Text("Upload to ${pathInput.ifBlank { "/" }}") },
            text = {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(localFiles, key = { it.relativePath }) { localFile ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    showUploadDialog = false
                                    onUploadWorkspaceFile(selectedEnv, localFile.relativePath, pathInput)
                                },
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                text = localFile.relativePath,
                                fontFamily = JetBrainsMonoFontFamily,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showUploadDialog = false }) { Text("Close") }
            }
        )
    }
}
