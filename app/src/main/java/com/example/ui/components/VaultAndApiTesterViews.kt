package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Http
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import com.example.data.remote.ApiTestResponse
import com.example.security.BiometricHelper
import com.example.security.VaultApiKeyType
import com.example.security.VaultMetadata
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalCodePocketColors
import com.example.viewmodel.ConfiguredProvidersState

@Composable
fun BiometricVaultCard(
    metadata: VaultMetadata,
    isVaultUnlocked: Boolean,
    isBiometricAvailable: Boolean,
    onUnlockSuccess: () -> Unit,
    onLockVault: () -> Unit,
    onToggleBiometricEnabled: (Boolean) -> Unit,
    onToggleLockAppOnLaunch: (Boolean) -> Unit,
    onSaveGitHubPat: (String) -> Unit,
    onClearVault: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val extras = LocalCodePocketColors.current
    val activity = LocalContext.current as? FragmentActivity
    var patInput by remember { mutableStateOf("") }
    var showClearConfirm by remember { mutableStateOf(false) }

    val triggerPrompt: (title: String, subtitle: String, afterAuth: () -> Unit) -> Unit = { title, sub, afterAuth ->
        if (activity != null && isBiometricAvailable) {
            BiometricHelper.authenticate(
                activity = activity,
                title = title,
                subtitle = sub,
                onSuccess = afterAuth,
                onError = onShowMessage
            )
        } else {
            afterAuth()
        }
    }

    Card(
        modifier = modifier.fillMaxWidth(),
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
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (isVaultUnlocked) Icons.Filled.LockOpen else Icons.Filled.Fingerprint,
                        contentDescription = null,
                        tint = if (isVaultUnlocked) extras.success else extras.accentCyan
                    )
                    Column {
                        Text("Biometric Credential Vault", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "AES-256-GCM Keystore • ${metadata.configuredApiKeys.size} API key(s) • ${metadata.savedSshEnvIds.size} SSH key(s)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (isVaultUnlocked) extras.successContainer else extras.warningContainer
                ) {
                    Text(
                        text = if (isVaultUnlocked) "UNLOCKED" else "LOCKED",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isVaultUnlocked) extras.success else extras.warning,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Biometric Vault Protection", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        text = "Require fingerprint/PIN before unlocking saved SSH keys & GitHub PAT",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = metadata.biometricLockEnabled,
                    onCheckedChange = { enable ->
                        if (enable && !isBiometricAvailable) {
                            onShowMessage("Set up fingerprint or device PIN in Android Settings first.")
                        } else {
                            onToggleBiometricEnabled(enable)
                        }
                    },
                    modifier = Modifier.testTag("biometric_vault_switch")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Lock App on Launch", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        text = "Show biometric lock screen when opening CodePocket",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = metadata.lockAppOnLaunch,
                    enabled = metadata.biometricLockEnabled && isBiometricAvailable,
                    onCheckedChange = onToggleLockAppOnLaunch,
                    modifier = Modifier.testTag("lock_app_launch_switch")
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!isVaultUnlocked) {
                    Button(
                        onClick = {
                            triggerPrompt(
                                "Unlock CodePocket Vault",
                                "Authenticate to access encrypted SSH keys & GitHub token",
                                onUnlockSuccess
                            )
                        },
                        modifier = Modifier.weight(1f).testTag("unlock_vault_button")
                    ) {
                        Icon(Icons.Filled.Fingerprint, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Unlock Vault")
                    }
                } else {
                    OutlinedButton(
                        onClick = onLockVault,
                        modifier = Modifier.weight(1f).testTag("lock_vault_button")
                    ) {
                        Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Lock Vault")
                    }
                }

                OutlinedButton(
                    onClick = { showClearConfirm = true },
                    enabled = metadata.savedSshEnvIds.isNotEmpty() || metadata.configuredApiKeys.isNotEmpty(),
                    modifier = Modifier.testTag("clear_vault_button")
                ) {
                    Text("Wipe Secrets")
                }
            }

            OutlinedTextField(
                value = patInput,
                onValueChange = { patInput = it },
                label = {
                    Text(
                        if (metadata.hasGitHubPat) "GitHub PAT stored (enter new to replace)"
                        else "GitHub PAT (optional, encrypted at rest)"
                    )
                },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("vault_github_pat_input")
            )

            Button(
                onClick = {
                    val token = patInput.trim()
                    if (token.isNotEmpty()) {
                        onSaveGitHubPat(token)
                        patInput = ""
                    }
                },
                enabled = patInput.isNotBlank(),
                modifier = Modifier.fillMaxWidth().testTag("save_vault_pat_button")
            ) {
                Text("Encrypt & Store GitHub Token")
            }
        }
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("Wipe Encrypted Vault?") },
            text = { Text("Remove all saved SSH credentials and GitHub PAT from the encrypted vault?") },
            confirmButton = {
                Button(onClick = {
                    showClearConfirm = false
                    onClearVault()
                }) {
                    Text("Wipe")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
fun ApiKeysSettingsCard(
    vaultMetadata: VaultMetadata,
    configuredProviders: ConfiguredProvidersState,
    isVaultUnlocked: Boolean,
    onSaveApiKey: (VaultApiKeyType, String) -> Unit,
    onClearApiKey: (VaultApiKeyType) -> Unit,
    onUnlockVaultClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extras = LocalCodePocketColors.current
    val keyDrafts = remember { mutableStateMapOf<VaultApiKeyType, String>() }
    val keyVisibility = remember { mutableStateMapOf<VaultApiKeyType, Boolean>() }

    fun isActiveForType(type: VaultApiKeyType): Boolean = when (type) {
        VaultApiKeyType.GROQ -> configuredProviders.groq
        VaultApiKeyType.CLAUDE -> configuredProviders.claude
        VaultApiKeyType.OPENAI -> configuredProviders.openAi
        VaultApiKeyType.GEMINI -> configuredProviders.gemini
        VaultApiKeyType.CUSTOM -> configuredProviders.customApi
        VaultApiKeyType.GITHUB -> configuredProviders.gitHub
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, extras.borderSubtle)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.Key, contentDescription = null, tint = extras.accentCyan)
                    Column {
                        Text("All API Keys & Tokens", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "Enter provider keys directly on-device (AES-256-GCM encrypted)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = extras.successContainer
                ) {
                    Text(
                        text = "${vaultMetadata.configuredApiKeys.size}/${VaultApiKeyType.entries.size} SAVED",
                        style = MaterialTheme.typography.labelSmall,
                        color = extras.success,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            if (vaultMetadata.biometricLockEnabled && !isVaultUnlocked) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = extras.warningContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Biometric vault is locked. Unlock to activate saved keys.",
                            style = MaterialTheme.typography.bodySmall,
                            color = extras.warning,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onUnlockVaultClick) {
                            Text("Unlock")
                        }
                    }
                }
            }

            VaultApiKeyType.entries.forEachIndexed { index, keyType ->
                val storedInSettings = keyType in vaultMetadata.configuredApiKeys
                val isActive = isActiveForType(keyType)
                val draft = keyDrafts[keyType].orEmpty()
                val visible = keyVisibility[keyType] ?: false

                if (index > 0) {
                    HorizontalDivider(color = extras.borderSubtle.copy(alpha = 0.5f))
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = keyType.label,
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.weight(1f)
                        )
                        val badgeText = when {
                            storedInSettings && isActive -> "ACTIVE (SETTINGS)"
                            storedInSettings -> "LOCKED IN VAULT"
                            isActive -> "ACTIVE (BUILD)"
                            else -> "NOT SET"
                        }
                        val badgeBg = if (isActive) extras.successContainer else MaterialTheme.colorScheme.surfaceVariant
                        val badgeFg = if (isActive) extras.success else MaterialTheme.colorScheme.onSurfaceVariant
                        Surface(shape = RoundedCornerShape(6.dp), color = badgeBg) {
                            Text(
                                text = badgeText,
                                style = MaterialTheme.typography.labelSmall,
                                color = badgeFg,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                            )
                        }
                    }

                    OutlinedTextField(
                        value = draft,
                        onValueChange = { keyDrafts[keyType] = it },
                        placeholder = {
                            Text(
                                text = if (storedInSettings) "Stored encrypted (enter new key to replace)" else keyType.hint,
                                maxLines = 1
                            )
                        },
                        singleLine = true,
                        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(
                                onClick = { keyVisibility[keyType] = !visible },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = if (visible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                    contentDescription = if (visible) "Hide ${keyType.label}" else "Show ${keyType.label}"
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_api_input_${keyType.id}")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                val clean = draft.trim()
                                if (clean.isNotEmpty()) {
                                    onSaveApiKey(keyType, clean)
                                    keyDrafts[keyType] = ""
                                }
                            },
                            enabled = draft.isNotBlank(),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_api_save_${keyType.id}")
                        ) {
                            Text(if (storedInSettings) "Update Key" else "Save Key")
                        }
                        if (storedInSettings) {
                            OutlinedButton(
                                onClick = {
                                    onClearApiKey(keyType)
                                    keyDrafts[keyType] = ""
                                },
                                modifier = Modifier.testTag("settings_api_clear_${keyType.id}")
                            ) {
                                Text("Clear")
                            }
                        }
                    }
                }
            }

            val hasMultipleDrafts = keyDrafts.values.count { it.isNotBlank() } > 1
            if (hasMultipleDrafts) {
                Button(
                    onClick = {
                        VaultApiKeyType.entries.forEach { type ->
                            val value = keyDrafts[type]?.trim().orEmpty()
                            if (value.isNotEmpty()) {
                                onSaveApiKey(type, value)
                                keyDrafts[type] = ""
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_api_save_all")
                ) {
                    Text("Save All Entered Keys")
                }
            }
        }
    }
}

private val HttpMethods = listOf("GET", "POST", "PUT", "PATCH", "DELETE")

@Composable
fun ApiTesterView(
    response: ApiTestResponse?,
    isRunning: Boolean,
    onRunRequest: (method: String, url: String, headers: String, body: String) -> Unit,
    onAskAiDebugResponse: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val extras = LocalCodePocketColors.current
    val clipboard = LocalClipboardManager.current

    var method by rememberSaveable { mutableStateOf("GET") }
    var url by rememberSaveable { mutableStateOf("https://api.github.com/zen") }
    var headersText by rememberSaveable { mutableStateOf("Accept: application/json") }
    var bodyText by rememberSaveable { mutableStateOf("{\n  \"hello\": \"codepocket\"\n}") }
    var responseTab by rememberSaveable { mutableIntStateOf(0) } // 0 = Body, 1 = Headers

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, extras.borderSubtle)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Filled.Http, contentDescription = null, tint = extras.accentCyan)
                    Text("In-App API & Webhook Tester", style = MaterialTheme.typography.titleMedium)
                }

                // Presets
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AssistChip(
                        onClick = {
                            method = "GET"
                            url = "https://api.github.com/zen"
                            headersText = "Accept: application/vnd.github+json"
                        },
                        label = { Text("GitHub Zen") }
                    )
                    AssistChip(
                        onClick = {
                            method = "POST"
                            url = "https://httpbin.org/post"
                            headersText = "Content-Type: application/json"
                            bodyText = "{\n  \"source\": \"CodePocket\",\n  \"test\": true\n}"
                        },
                        label = { Text("Webhook POST") }
                    )
                    AssistChip(
                        onClick = {
                            method = "GET"
                            url = "https://httpbin.org/get"
                            headersText = "Accept: application/json"
                        },
                        label = { Text("HTTPBin GET") }
                    )
                }

                // HTTP Method chips
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    HttpMethods.forEach { m ->
                        FilterChip(
                            selected = method == m,
                            onClick = { method = m },
                            label = {
                                Text(
                                    text = m,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            },
                            modifier = Modifier.testTag("api_method_$m")
                        )
                    }
                }

                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("Endpoint URL") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("api_tester_url_input")
                )

                OutlinedTextField(
                    value = headersText,
                    onValueChange = { headersText = it },
                    label = { Text("Headers (Key: Value per line)") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth().testTag("api_tester_headers_input")
                )

                if (method != "GET") {
                    OutlinedTextField(
                        value = bodyText,
                        onValueChange = { bodyText = it },
                        label = { Text("JSON Request Body") },
                        maxLines = 5,
                        modifier = Modifier.fillMaxWidth().testTag("api_tester_body_input")
                    )
                }

                Button(
                    onClick = { onRunRequest(method, url, headersText, bodyText) },
                    enabled = url.isNotBlank() && !isRunning,
                    modifier = Modifier.fillMaxWidth().testTag("api_tester_send_button")
                ) {
                    if (isRunning) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("Sending...")
                    } else {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Send $method Request")
                    }
                }
            }
        }

        if (response != null) {
            Card(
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
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (response.isSuccess) extras.successContainer else MaterialTheme.colorScheme.errorContainer
                            ) {
                                Text(
                                    text = "${response.statusCode} ${response.statusMessage}".trim(),
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (response.isSuccess) extras.success else MaterialTheme.colorScheme.error,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                            Text(
                                text = "${response.latencyMs}ms",
                                fontFamily = JetBrainsMonoFontFamily,
                                style = MaterialTheme.typography.labelMedium,
                                color = extras.accentCyan
                            )
                        }

                        Row {
                            IconButton(
                                onClick = { clipboard.setText(AnnotatedString(response.bodyPretty)) },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Filled.ContentCopy, contentDescription = "Copy response body")
                            }
                            OutlinedButton(
                                onClick = {
                                    onAskAiDebugResponse(
                                        "Analyze this $method $url API response (${response.statusCode} in ${response.latencyMs}ms):\n```\n${response.bodyPretty.take(3000)}\n```"
                                    )
                                }
                            ) {
                                Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("AI Inspect")
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = responseTab == 0,
                            onClick = { responseTab = 0 },
                            label = { Text("Body") }
                        )
                        FilterChip(
                            selected = responseTab == 1,
                            onClick = { responseTab = 1 },
                            label = { Text("Headers") }
                        )
                    }

                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.small,
                        color = extras.codeBackground,
                        border = BorderStroke(1.dp, extras.borderSubtle)
                    ) {
                        SelectionContainer {
                            Text(
                                text = if (responseTab == 0) response.bodyPretty else response.headersSummary.ifBlank { "(no headers)" },
                                fontFamily = JetBrainsMonoFontFamily,
                                style = MaterialTheme.typography.bodySmall,
                                color = extras.codeOnBackground,
                                modifier = Modifier
                                    .padding(12.dp)
                                    .horizontalScroll(rememberScrollState())
                            )
                        }
                    }
                }
            }
        }
    }
}
