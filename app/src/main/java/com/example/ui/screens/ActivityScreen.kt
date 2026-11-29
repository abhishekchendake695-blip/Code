package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Http
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.example.R
import com.example.data.local.AppSettings
import com.example.data.local.CodingProjectEntity
import com.example.data.local.PipelineRunEntity
import com.example.data.remote.AiModelInfo
import com.example.data.remote.ApiTestResponse
import com.example.data.remote.ModelCatalog
import com.example.security.BiometricHelper
import com.example.security.VaultApiKeyType
import com.example.security.VaultMetadata
import com.example.ui.components.ApiKeysSettingsCard
import com.example.ui.components.ApiTesterView
import com.example.ui.components.BiometricVaultCard
import com.example.ui.components.FirebaseNoticeBanner
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalCodePocketColors
import com.example.util.ApkExporter
import com.example.viewmodel.ConfiguredProvidersState
import com.example.worker.BackgroundTaskWorker
import kotlinx.coroutines.launch

@Composable
fun ActivityScreen(
    settings: AppSettings,
    projects: List<CodingProjectEntity>,
    liveGroqModels: List<AiModelInfo>,
    configuredProviders: ConfiguredProvidersState,
    pipelineRuns: List<PipelineRunEntity>,
    apkSizeFormatted: String,
    lastExportedApkLocation: String?,
    vaultMetadata: VaultMetadata,
    isVaultUnlocked: Boolean,
    isBiometricAvailable: Boolean,
    apiTestResponse: ApiTestResponse?,
    isRunningApiTest: Boolean,
    onUnlockVaultSuccess: () -> Unit,
    onLockVault: () -> Unit,
    onToggleBiometricEnabled: (Boolean) -> Unit,
    onToggleLockAppOnLaunch: (Boolean) -> Unit,
    onSaveApiKey: (VaultApiKeyType, String) -> Unit,
    onClearApiKey: (VaultApiKeyType) -> Unit,
    onSaveGitHubPat: (String) -> Unit,
    onClearVault: () -> Unit,
    onRunApiTest: (method: String, url: String, headers: String, body: String) -> Unit,
    onAskAiDebugApiResponse: (String) -> Unit,
    onDownloadApk: (onNeedSafPicker: () -> Unit) -> Unit,
    onExportApkToUri: (Uri) -> Unit,
    onEnqueueBackgroundTask: (taskType: String, project: CodingProjectEntity?) -> Unit,
    onRefreshGroqModels: () -> Unit,
    onSaveCustomEndpoint: (String, String) -> Unit,
    onTestCustomEndpoint: (String) -> Unit,
    onToggleDarkTheme: (Boolean) -> Unit,
    onToggleAutoSendVoice: (Boolean) -> Unit,
    onToggleNotifications: (Boolean) -> Unit,
    onToggleAutoFailover: (Boolean) -> Unit,
    onToggleRouteViaGroq: (Boolean) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val extras = LocalCodePocketColors.current
    val scope = rememberCoroutineScope()
    val activity = context as? FragmentActivity
    val isGroqConfigured = configuredProviders.groq
    val isClaudeConfigured = configuredProviders.claude
    val isOpenAiConfigured = configuredProviders.openAi
    val isGeminiConfigured = configuredProviders.gemini
    val isCustomApiConfigured = configuredProviders.customApi
    var subTab by rememberSaveable { mutableIntStateOf(0) } // 0 = Settings & APIs, 1 = Vault & Ops, 2 = API Tester
    var baseUrlInput by remember(settings.customApiBaseUrl) { mutableStateOf(settings.customApiBaseUrl) }
    var customModelInput by remember(settings.customModelId) { mutableStateOf(settings.customModelId) }

    val safCreateDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/vnd.android.package-archive")
    ) { uri ->
        if (uri != null) {
            onExportApkToUri(uri)
        }
    }

    val notifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            onToggleNotifications(true)
            onShowMessage("Pipeline notifications enabled.")
        } else {
            onToggleNotifications(false)
            onShowMessage("Notification permission denied.")
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Settings, APIs & Vault",
                    style = MaterialTheme.typography.headlineSmall
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = subTab == 0,
                        onClick = { subTab = 0 },
                        leadingIcon = { Icon(Icons.Filled.Tune, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("API Keys & Settings") },
                        modifier = Modifier.testTag("activity_tab_providers")
                    )
                    FilterChip(
                        selected = subTab == 1,
                        onClick = { subTab = 1 },
                        leadingIcon = { Icon(Icons.Filled.Fingerprint, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("Vault & Ops") },
                        modifier = Modifier.testTag("activity_tab_vault")
                    )
                    FilterChip(
                        selected = subTab == 2,
                        onClick = { subTab = 2 },
                        leadingIcon = { Icon(Icons.Filled.Http, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("API Tester") },
                        modifier = Modifier.testTag("activity_tab_api")
                    )
                }
            }
        }

        if (subTab == 1) {
            item {
                BiometricVaultCard(
                    metadata = vaultMetadata,
                    isVaultUnlocked = isVaultUnlocked,
                    isBiometricAvailable = isBiometricAvailable,
                    onUnlockSuccess = onUnlockVaultSuccess,
                    onLockVault = onLockVault,
                    onToggleBiometricEnabled = onToggleBiometricEnabled,
                    onToggleLockAppOnLaunch = onToggleLockAppOnLaunch,
                    onSaveGitHubPat = onSaveGitHubPat,
                    onClearVault = onClearVault,
                    onShowMessage = onShowMessage
                )
            }

            // In-App APK Download & Share Card
            item {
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
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.Android, contentDescription = null, tint = extras.success)
                            Column {
                                Text("CodePocket APK Export", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = "${ApkExporter.EXPORT_FILE_NAME} • $apkSizeFormatted",
                                    fontFamily = JetBrainsMonoFontFamily,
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
                                text = "READY",
                                style = MaterialTheme.typography.labelSmall,
                                color = extras.success,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Text(
                        text = if (lastExportedApkLocation != null) {
                            "Last saved: $lastExportedApkLocation"
                        } else {
                            "Save the packaged CodePocket APK straight to your Downloads folder or share it."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                onDownloadApk {
                                    safCreateDocLauncher.launch(ApkExporter.EXPORT_FILE_NAME)
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("download_apk_button")
                        ) {
                            Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Download APK")
                        }
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    ApkExporter.createShareApkIntent(context)
                                        .onSuccess { chooserIntent ->
                                            context.startActivity(chooserIntent)
                                        }
                                        .onFailure { err ->
                                            onShowMessage(err.message ?: "Unable to share APK.")
                                        }
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("share_apk_button")
                        ) {
                            Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Share APK")
                        }
                    }
                }
            }
        }

        // Background Task Runner (WorkManager + Smart Notifications)
        item {
            val activeProj = projects.firstOrNull()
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
                        Icon(Icons.Filled.PlayCircle, contentDescription = null, tint = extras.accentCyan)
                        Column {
                            Text("Background Runner & Alerts", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "Run WorkManager checks even when app is backgrounded.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { onEnqueueBackgroundTask(BackgroundTaskWorker.TASK_WORKSPACE_VERIFY, activeProj) },
                            modifier = Modifier.weight(1f).testTag("bg_verify_workspace_button")
                        ) {
                            Text("Verify Files", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { onEnqueueBackgroundTask(BackgroundTaskWorker.TASK_GITHUB_VERIFY, activeProj) },
                            modifier = Modifier.weight(1f).testTag("bg_sync_github_button")
                        ) {
                            Text("Bg GitHub Sync", maxLines = 1)
                        }
                    }
                    OutlinedButton(
                        onClick = { onEnqueueBackgroundTask(BackgroundTaskWorker.TASK_CONTAINER_HEALTH, activeProj) },
                        modifier = Modifier.fillMaxWidth().testTag("bg_probe_button")
                    ) {
                        Text("Run Network & Container Probe in Background")
                    }
                }
            }
        }
        } else if (subTab == 2) {
            item {
                ApiTesterView(
                    response = apiTestResponse,
                    isRunning = isRunningApiTest,
                    onRunRequest = onRunApiTest,
                    onAskAiDebugResponse = onAskAiDebugApiResponse
                )
            }
        } else {

        // All API Keys & Tokens Card (Settings)
        item {
            ApiKeysSettingsCard(
                vaultMetadata = vaultMetadata,
                configuredProviders = configuredProviders,
                isVaultUnlocked = isVaultUnlocked,
                onSaveApiKey = onSaveApiKey,
                onClearApiKey = onClearApiKey,
                onUnlockVaultClick = {
                    if (activity != null && isBiometricAvailable) {
                        BiometricHelper.authenticate(
                            activity = activity,
                            title = "Unlock CodePocket Vault",
                            subtitle = "Authenticate to unlock saved API keys",
                            onSuccess = onUnlockVaultSuccess,
                            onError = onShowMessage
                        )
                    } else {
                        onUnlockVaultSuccess()
                    }
                }
            )
        }

        // Groq Provider Card
        item {
            Card(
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
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.Bolt, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text("Groq Cloud LPU", style = MaterialTheme.typography.titleMedium)
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (isGroqConfigured) extras.successContainer else extras.warningContainer
                        ) {
                            Text(
                                text = if (isGroqConfigured) "ACTIVE" else "SECRET NEEDED",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isGroqConfigured) extras.success else extras.warning,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    val groqCount = if (liveGroqModels.isNotEmpty()) liveGroqModels.size else ModelCatalog.defaultGroqModels.size
                    Text(
                        text = if (isGroqConfigured) {
                            "Groq API key active. $groqCount models ready for SSE streaming."
                        } else {
                            stringResource(R.string.groq_key_missing_notice)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    OutlinedButton(
                        onClick = onRefreshGroqModels,
                        enabled = isGroqConfigured,
                        modifier = Modifier.testTag("sync_groq_catalog_button")
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Discover All Groq Models")
                    }
                }
            }
        }

        // Claude (Anthropic) & OpenAI Codex Readiness Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, extras.borderSubtle)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Claude Code & Codex APIs", style = MaterialTheme.typography.titleMedium)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Anthropic Claude (${ModelCatalog.claudeModels.size} models)", style = MaterialTheme.typography.bodyLarge)
                            Text("Claude Opus 4, Sonnet 4, 3.7 Sonnet, 3.5 Haiku", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (isClaudeConfigured) extras.successContainer else extras.warningContainer
                        ) {
                            Text(
                                text = if (isClaudeConfigured) "ACTIVE" else "ANTHROPIC_API_KEY",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isClaudeConfigured) extras.success else extras.warning,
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
                            Text("OpenAI Codex (${ModelCatalog.codexModels.size} models)", style = MaterialTheme.typography.bodyLarge)
                            Text("codex-mini-latest, GPT-4.1, o4-mini, o3", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (isOpenAiConfigured) extras.successContainer else extras.warningContainer
                        ) {
                            Text(
                                text = if (isOpenAiConfigured) "ACTIVE" else "OPENAI_API_KEY",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isOpenAiConfigured) extras.success else extras.warning,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }

        // Gemini Provider Card
        item {
            Card(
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
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = extras.warning)
                            Text(
                                text = "Gemini (${ModelCatalog.geminiModels.size} models cataloged)",
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (isGeminiConfigured) extras.successContainer else extras.warningContainer
                        ) {
                            Text(
                                text = if (isGeminiConfigured) "ACTIVE" else "KEY OPTIONAL",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isGeminiConfigured) extras.success else extras.warning,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                    if (!isGeminiConfigured) {
                        FirebaseNoticeBanner()
                    } else {
                        Text(
                            text = "Google Gemini API key active via Settings for live SSE streaming.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Custom OpenAI-Compatible / Remote Agent API Card
        item {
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
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.Hub, contentDescription = null, tint = extras.accentCyan)
                            Text("Custom / Remote API", style = MaterialTheme.typography.titleMedium)
                        }
                        Text(
                            text = if (isCustomApiConfigured) "TOKEN SET" else "OPTIONAL TOKEN",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    OutlinedTextField(
                        value = baseUrlInput,
                        onValueChange = { baseUrlInput = it },
                        label = { Text("Base URL (OpenAI / Agent API)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("custom_api_url_input")
                    )

                    OutlinedTextField(
                        value = customModelInput,
                        onValueChange = { customModelInput = it },
                        label = { Text("Default Model ID") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("custom_model_id_input")
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { onSaveCustomEndpoint(baseUrlInput, customModelInput) },
                            modifier = Modifier.weight(1f).testTag("save_custom_api_button")
                        ) {
                            Text("Save Endpoint")
                        }
                        OutlinedButton(
                            onClick = { onTestCustomEndpoint(baseUrlInput) },
                            modifier = Modifier.weight(1f).testTag("test_custom_api_button")
                        ) {
                            Text("Health Check")
                        }
                    }
                }
            }
        }

        // Workspace Preferences Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, extras.borderSubtle)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Workspace Preferences", style = MaterialTheme.typography.titleMedium)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Dark Terminal Theme", style = MaterialTheme.typography.bodyLarge)
                            Text("Obsidian developer contrast mode", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = settings.darkTheme,
                            onCheckedChange = onToggleDarkTheme,
                            modifier = Modifier.testTag("dark_theme_switch")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Auto-Send Voice Dictation", style = MaterialTheme.typography.bodyLarge)
                            Text("Submit spoken prompts immediately", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = settings.autoSendVoice,
                            onCheckedChange = onToggleAutoSendVoice,
                            modifier = Modifier.testTag("auto_voice_switch")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Seamless Auto-Failover", style = MaterialTheme.typography.bodyLarge)
                            Text("If one provider or model fails, automatically switch to the next working API", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = settings.autoFailoverEnabled,
                            onCheckedChange = onToggleAutoFailover,
                            modifier = Modifier.testTag("auto_failover_switch")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Run Claude & Codex via Groq", style = MaterialTheme.typography.bodyLarge)
                            Text("Execute Claude Code & Codex personas on Groq API when native keys are unset", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = settings.routeAgentsViaGroq,
                            onCheckedChange = onToggleRouteViaGroq,
                            modifier = Modifier.testTag("route_via_groq_switch")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Pipeline Completion Alerts", style = MaterialTheme.typography.bodyLarge)
                            Text("Notify when background tasks finish", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = settings.notificationsEnabled,
                            onCheckedChange = { wantEnable ->
                                if (wantEnable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    val granted = ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.POST_NOTIFICATIONS
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (granted) onToggleNotifications(true) else notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    onToggleNotifications(wantEnable)
                                }
                            },
                            modifier = Modifier.testTag("notifications_switch")
                        )
                    }
                }
            }
        }

        item {
            Text(
                text = "Verification Pipeline Log",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
        }

        items(pipelineRuns, key = { it.id }) { run ->
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, extras.borderSubtle)
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = extras.success,
                        modifier = Modifier.size(20.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = run.taskName,
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = run.summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = "${run.durationMs}ms",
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
