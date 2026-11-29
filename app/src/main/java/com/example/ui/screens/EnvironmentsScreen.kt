package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.ServerEnvironmentEntity
import com.example.data.remote.CliAndRuntimeCatalog
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalCodePocketColors

@Composable
fun EnvironmentsScreen(
    environments: List<ServerEnvironmentEntity>,
    probingEnvId: Long?,
    onAddEnvironment: (String, String, Int, String, String, String, String) -> Unit,
    onProbeEnvironment: (ServerEnvironmentEntity) -> Unit,
    onToggleContainer: (ServerEnvironmentEntity) -> Unit,
    onExecuteCommand: (ServerEnvironmentEntity, String) -> Unit,
    onDeleteEnvironment: (Long) -> Unit,
    onAskAiForCommand: (String) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedSection by remember { mutableIntStateOf(0) } // 0 = Servers, 1 = AI CLIs, 2 = Runtimes
    var showAddDialog by remember { mutableStateOf(false) }
    var execTargetEnv by remember { mutableStateOf<ServerEnvironmentEntity?>(null) }
    val extras = LocalCodePocketColors.current
    val clipboard = LocalClipboardManager.current

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column {
                        Image(
                            painter = painterResource(id = R.drawable.img_hero_workspace),
                            contentDescription = stringResource(R.string.cd_hero_workspace),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(124.dp)
                                .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)),
                            contentScale = ContentScale.Crop
                        )
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Containers, CLIs & Runtimes",
                                style = MaterialTheme.typography.titleLarge
                            )
                            Text(
                                text = "SSH & Docker hosts, Claude Code & Codex CLIs, plus npm, Python 3, Go, Rust, Flutter & Gradle toolchains.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterChip(
                                    selected = selectedSection == 0,
                                    onClick = { selectedSection = 0 },
                                    label = { Text("Servers") },
                                    leadingIcon = { Icon(Icons.Filled.Dns, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                    modifier = Modifier.testTag("env_tab_servers")
                                )
                                FilterChip(
                                    selected = selectedSection == 1,
                                    onClick = { selectedSection = 1 },
                                    label = { Text("AI CLIs") },
                                    leadingIcon = { Icon(Icons.Filled.SmartToy, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                    modifier = Modifier.testTag("env_tab_clis")
                                )
                                FilterChip(
                                    selected = selectedSection == 2,
                                    onClick = { selectedSection = 2 },
                                    label = { Text("Runtimes") },
                                    leadingIcon = { Icon(Icons.Filled.Build, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                    modifier = Modifier.testTag("env_tab_runtimes")
                                )
                            }
                        }
                    }
                }
            }

            if (selectedSection == 0) {
                items(environments, key = { it.id }) { env ->
                    val isRunning = env.containerStatus == "RUNNING"
                    val isProbing = probingEnvId == env.id

                    Card(
                        modifier = Modifier.fillMaxWidth().testTag("env_card_${env.id}"),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, extras.borderSubtle)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Dns,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Column {
                                        Text(
                                            text = env.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = "${env.username}@${env.host}:${env.sshPort}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (isRunning) extras.successContainer else MaterialTheme.colorScheme.surfaceVariant
                                ) {
                                    Text(
                                        text = env.containerStatus,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isRunning) extras.success else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = extras.codeBackground,
                                border = BorderStroke(1.dp, extras.borderSubtle)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = "container: ${env.dockerContainerName} (${env.dockerImage})",
                                        fontFamily = JetBrainsMonoFontFamily,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = extras.accentCyan
                                    )
                                    Text(
                                        text = "cpu: ${env.cpuPercent}%  ram: ${env.memoryMb} MB  reach: ${if (env.isReachable) "ONLINE" else "UNVERIFIED"}",
                                        fontFamily = JetBrainsMonoFontFamily,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = extras.codeOnBackground
                                    )
                                    if (env.logsPreview.isNotBlank()) {
                                        Text(
                                            text = env.logsPreview,
                                            fontFamily = JetBrainsMonoFontFamily,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedButton(
                                    onClick = { onProbeEnvironment(env) },
                                    enabled = !isProbing,
                                    modifier = Modifier.weight(1f).testTag("probe_env_${env.id}")
                                ) {
                                    if (isProbing) {
                                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                    } else {
                                        Icon(Icons.Filled.NetworkCheck, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Probe")
                                    }
                                }

                                OutlinedButton(
                                    onClick = { onToggleContainer(env) },
                                    modifier = Modifier.weight(1f).testTag("toggle_env_${env.id}")
                                ) {
                                    Icon(
                                        imageVector = if (isRunning) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (isRunning) "Stop" else "Start")
                                }

                                IconButton(
                                    onClick = { execTargetEnv = env },
                                    modifier = Modifier.minimumInteractiveComponentSize().testTag("exec_env_${env.id}")
                                ) {
                                    Icon(Icons.Filled.Terminal, contentDescription = "Run remote command")
                                }

                                IconButton(
                                    onClick = { onDeleteEnvironment(env.id) },
                                    modifier = Modifier.minimumInteractiveComponentSize().testTag("delete_env_${env.id}")
                                ) {
                                    Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete environment")
                                }
                            }
                        }
                    }
                }
            } else if (selectedSection == 1) {
                items(CliAndRuntimeCatalog.codingCliAgents, key = { it.id }) { cli ->
                    Card(
                        modifier = Modifier.fillMaxWidth().testTag("cli_card_${cli.id}"),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, extras.borderSubtle)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = cli.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer
                                ) {
                                    Text(
                                        text = cli.runtime,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                            Text(
                                text = cli.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = extras.codeBackground,
                                border = BorderStroke(1.dp, extras.borderSubtle)
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = "$ ${cli.installCommand}",
                                        fontFamily = JetBrainsMonoFontFamily,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = extras.accentCyan
                                    )
                                    Text(
                                        text = "$ ${cli.runCommand}",
                                        fontFamily = JetBrainsMonoFontFamily,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = extras.success
                                    )
                                    Text(
                                        text = "env: ${cli.envVar}",
                                        fontFamily = JetBrainsMonoFontFamily,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        clipboard.setText(AnnotatedString("${cli.installCommand}\n${cli.runCommand}"))
                                        onShowMessage("Copied ${cli.name} commands.")
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Copy")
                                }
                                Button(
                                    onClick = {
                                        onAskAiForCommand("Show me how to set up and automate ${cli.name} (${cli.installCommand}) in a Docker workspace with ${cli.envVar}.")
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Ask AI")
                                }
                            }
                        }
                    }
                }
            } else {
                items(CliAndRuntimeCatalog.runtimes, key = { it.id }) { rt ->
                    Card(
                        modifier = Modifier.fillMaxWidth().testTag("runtime_card_${rt.id}"),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, extras.borderSubtle)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = rt.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = extras.successContainer
                                ) {
                                    Text(
                                        text = rt.packageManager,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = extras.success,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                            Text(
                                text = rt.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = extras.codeBackground,
                                border = BorderStroke(1.dp, extras.borderSubtle)
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = "image: ${rt.dockerImage}",
                                        fontFamily = JetBrainsMonoFontFamily,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "$ ${rt.checkCommand}",
                                        fontFamily = JetBrainsMonoFontFamily,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = extras.accentCyan
                                    )
                                    Text(
                                        text = "$ ${rt.initCommand}",
                                        fontFamily = JetBrainsMonoFontFamily,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = extras.codeOnBackground
                                    )
                                    Text(
                                        text = "$ ${rt.testCommand}",
                                        fontFamily = JetBrainsMonoFontFamily,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = extras.success
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        clipboard.setText(AnnotatedString("${rt.checkCommand}\n${rt.initCommand}\n${rt.testCommand}"))
                                        onShowMessage("Copied ${rt.name} commands.")
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Copy")
                                }
                                Button(
                                    onClick = {
                                        onAskAiForCommand("Create a starter Dockerfile and CI test workflow for ${rt.name} (${rt.dockerImage}) using ${rt.testCommand}.")
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Ask AI")
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(72.dp)) }
        }

        if (selectedSection == 0) {
            FloatingActionButton(
                onClick = { showAddDialog = true },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp)
                    .testTag("add_environment_fab")
            ) {
                Icon(Icons.Filled.Add, contentDescription = "Add SSH or Docker server")
            }
        }
    }

    if (showAddDialog) {
        AddEnvironmentDialog(
            onDismiss = { showAddDialog = false },
            onSave = { name, host, port, user, container, image, agentUrl ->
                onAddEnvironment(name, host, port, user, container, image, agentUrl)
                showAddDialog = false
            }
        )
    }

    execTargetEnv?.let { target ->
        RemoteExecDialog(
            env = target,
            onDismiss = { execTargetEnv = null },
            onRun = { cmd ->
                onExecuteCommand(target, cmd)
                execTargetEnv = null
            }
        )
    }
}

@Composable
private fun AddEnvironmentDialog(
    onDismiss: () -> Unit,
    onSave: (String, String, Int, String, String, String, String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var host by remember { mutableStateOf("") }
    var port by remember { mutableStateOf("22") }
    var username by remember { mutableStateOf("coder") }
    var container by remember { mutableStateOf("claude-code-dev") }
    var image by remember { mutableStateOf("ghcr.io/codepocket/claude-code:latest") }
    var agentUrl by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New SSH & Docker Target") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Environment Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("env_name_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = host,
                        onValueChange = { host = it },
                        label = { Text("SSH Host / IP") },
                        singleLine = true,
                        modifier = Modifier.weight(2f).testTag("env_host_input")
                    )
                    OutlinedTextField(
                        value = port,
                        onValueChange = { port = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Port") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text("SSH Username") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = container,
                    onValueChange = { container = it },
                    label = { Text("Docker Container Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = image,
                    onValueChange = { image = it },
                    label = { Text("Docker Image") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = agentUrl,
                    onValueChange = { agentUrl = it },
                    label = { Text("Agent HTTP URL (optional)") },
                    placeholder = { Text("https://my-agent.example.com") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isNotBlank() && host.isNotBlank()) {
                        onSave(name, host, port.toIntOrNull() ?: 22, username, container, image, agentUrl)
                    }
                },
                modifier = Modifier.testTag("save_env_button")
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun RemoteExecDialog(
    env: ServerEnvironmentEntity,
    onDismiss: () -> Unit,
    onRun: (String) -> Unit
) {
    var command by remember { mutableStateOf("node -v && python3 --version && claude --version") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Run on ${env.dockerContainerName}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = if (env.agentApiUrl.isBlank()) {
                        "Add an Agent HTTP URL to execute commands remotely over HTTPS."
                    } else {
                        "Target: ${env.agentApiUrl}/exec"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = command,
                    onValueChange = { command = it },
                    label = { Text("CLI Command") },
                    modifier = Modifier.fillMaxWidth().testTag("remote_cmd_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { if (command.isNotBlank()) onRun(command) },
                modifier = Modifier.testTag("run_remote_cmd_button")
            ) {
                Text("Execute")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}
