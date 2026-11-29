package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Key
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.PromptSnippetEntity
import com.example.data.local.ServerEnvironmentEntity
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalCodePocketColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SnippetsManagerBottomSheet(
    snippets: List<PromptSnippetEntity>,
    onInsertSnippet: (PromptSnippetEntity) -> Unit,
    onAddSnippet: (slash: String, title: String, template: String, category: String) -> Unit,
    onDeleteSnippet: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val extras = LocalCodePocketColors.current
    var showCreateForm by remember { mutableStateOf(false) }
    var slashInput by remember { mutableStateOf("/") }
    var titleInput by remember { mutableStateOf("") }
    var templateInput by remember { mutableStateOf("") }
    var categoryInput by remember { mutableStateOf("Custom") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Filled.Code, contentDescription = null, tint = extras.accentCyan)
                    Text("Slash Commands & Snippets", style = MaterialTheme.typography.titleLarge)
                }
                OutlinedButton(
                    onClick = { showCreateForm = !showCreateForm },
                    modifier = Modifier.testTag("toggle_new_snippet_form")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (showCreateForm) "Close" else "New")
                }
            }

            if (showCreateForm) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, extras.borderSubtle)
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = slashInput,
                                onValueChange = { slashInput = it },
                                label = { Text("Slash (e.g. /perf)") },
                                singleLine = true,
                                modifier = Modifier.weight(1f).testTag("snippet_slash_input")
                            )
                            OutlinedTextField(
                                value = categoryInput,
                                onValueChange = { categoryInput = it },
                                label = { Text("Category") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        OutlinedTextField(
                            value = titleInput,
                            onValueChange = { titleInput = it },
                            label = { Text("Snippet Title") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("snippet_title_input")
                        )
                        OutlinedTextField(
                            value = templateInput,
                            onValueChange = { templateInput = it },
                            label = { Text("Prompt Template") },
                            maxLines = 3,
                            modifier = Modifier.fillMaxWidth().testTag("snippet_template_input")
                        )
                        Button(
                            onClick = {
                                if (slashInput.isNotBlank() && titleInput.isNotBlank() && templateInput.isNotBlank()) {
                                    onAddSnippet(slashInput, titleInput, templateInput, categoryInput)
                                    slashInput = "/"
                                    titleInput = ""
                                    templateInput = ""
                                    showCreateForm = false
                                }
                            },
                            modifier = Modifier.fillMaxWidth().testTag("save_snippet_button")
                        ) {
                            Text("Save Slash Command")
                        }
                    }
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxWidth().height(320.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(snippets, key = { it.id }) { snippet ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onInsertSnippet(snippet)
                                onDismiss()
                            }
                            .testTag("snippet_row_${snippet.slashCommand}"),
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, extras.borderSubtle)
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    text = snippet.slashCommand,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(snippet.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    text = snippet.promptTemplate,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (!snippet.isBuiltIn) {
                                IconButton(
                                    onClick = { onDeleteSnippet(snippet.id) },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.DeleteOutline,
                                        contentDescription = "Delete snippet",
                                        tint = MaterialTheme.colorScheme.error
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

@Composable
fun SshAuthDialog(
    env: ServerEnvironmentEntity,
    hasSavedVaultEntry: Boolean,
    onUnlockVaultAndConnect: () -> Unit,
    onDismiss: () -> Unit,
    onConnect: (password: String, privateKeyPem: String, passphrase: String, openLiveShell: Boolean, saveToVault: Boolean) -> Unit
) {
    var password by remember { mutableStateOf("") }
    var privateKeyPem by remember { mutableStateOf("") }
    var passphrase by remember { mutableStateOf("") }
    var saveToVault by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Filled.Key, contentDescription = null) },
        title = { Text("SSH2 Auth • ${env.username}@${env.host}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (hasSavedVaultEntry) {
                    Button(
                        onClick = onUnlockVaultAndConnect,
                        modifier = Modifier.fillMaxWidth().testTag("ssh_unlock_vault_button")
                    ) {
                        Icon(Icons.Filled.Fingerprint, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Unlock & Use Vault Key")
                    }
                }
                Text(
                    text = "Leave 'Save encrypted' unchecked for memory-only credentials, or encrypt inside Android Keystore vault.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("SSH Password (optional if using key)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("ssh_password_input")
                )
                OutlinedTextField(
                    value = privateKeyPem,
                    onValueChange = { privateKeyPem = it },
                    label = { Text("OpenSSH / PEM Private Key (optional)") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth().testTag("ssh_key_input")
                )
                if (privateKeyPem.isNotBlank()) {
                    OutlinedTextField(
                        value = passphrase,
                        onValueChange = { passphrase = it },
                        label = { Text("Key Passphrase (if encrypted)") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { saveToVault = !saveToVault },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = saveToVault,
                        onCheckedChange = { saveToVault = it },
                        modifier = Modifier.testTag("ssh_save_to_vault_checkbox")
                    )
                    Text(
                        text = "Save encrypted to Biometric Vault",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(
                    onClick = { onConnect(password, privateKeyPem, passphrase, false, saveToVault) },
                    enabled = password.isNotEmpty() || privateKeyPem.isNotBlank(),
                    modifier = Modifier.testTag("ssh_exec_connect_button")
                ) {
                    Text("Exec Mode")
                }
                Button(
                    onClick = { onConnect(password, privateKeyPem, passphrase, true, saveToVault) },
                    enabled = password.isNotEmpty() || privateKeyPem.isNotBlank(),
                    modifier = Modifier.testTag("ssh_live_connect_button")
                ) {
                    Text("Live Shell")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
