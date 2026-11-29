package com.example.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Commit
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.CodingProjectEntity
import com.example.data.local.FileDiffItem
import com.example.data.remote.GitHubDetailsBundle
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalCodePocketColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GitAndPrBottomSheet(
    project: CodingProjectEntity,
    localDiffs: List<FileDiffItem>,
    gitHubDetails: GitHubDetailsBundle?,
    isLoading: Boolean,
    onRefresh: (runtimeToken: String) -> Unit,
    onCommitLocalWithAi: (customMsg: String) -> Unit,
    onTriggerWorkflow: (workflowId: Long, runtimeToken: String) -> Unit,
    onAskAiReviewDiff: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val extras = LocalCodePocketColors.current
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Local Diffs, 1 = GitHub Diff, 2 = PRs & Actions
    var commitMessageInput by remember { mutableStateOf("") }
    var runtimePatInput by remember { mutableStateOf("") }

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
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${project.name} • Git & Actions",
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${project.repoFullName} (${project.branch})",
                        fontFamily = JetBrainsMonoFontFamily,
                        style = MaterialTheme.typography.bodySmall,
                        color = extras.accentCyan
                    )
                }
                IconButton(
                    onClick = { onRefresh(runtimePatInput) },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = "Refresh GitHub diffs and Actions")
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    label = { Text("Local (${localDiffs.size})") }
                )
                FilterChip(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    label = { Text("GitHub Diff") }
                )
                FilterChip(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    label = { Text("PRs & CI") }
                )
            }

            if (isLoading) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Text("Fetching commit patches, PRs & Actions...", style = MaterialTheme.typography.bodySmall)
                }
            }

            when (selectedTab) {
                0 -> {
                    OutlinedTextField(
                        value = commitMessageInput,
                        onValueChange = { commitMessageInput = it },
                        label = { Text("Commit message (blank = AI generated)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("local_commit_msg_input")
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { onCommitLocalWithAi(commitMessageInput) },
                            enabled = localDiffs.isNotEmpty(),
                            modifier = Modifier.weight(1f).testTag("ai_auto_commit_button")
                        ) {
                            Icon(Icons.Filled.Commit, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (commitMessageInput.isBlank()) "AI Auto-Commit" else "Commit Snapshot")
                        }
                        if (localDiffs.isNotEmpty()) {
                            OutlinedButton(
                                onClick = {
                                    val summary = localDiffs.joinToString("\n") { d ->
                                        "${d.relativePath} (+${d.additions}/-${d.deletions}):\n" +
                                            d.lines.filter { it.prefix != ' ' }.take(20).joinToString("\n") { "${it.prefix}${it.text}" }
                                    }
                                    onAskAiReviewDiff("Review these local file diffs for bugs or improvements:\n```diff\n$summary\n```")
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("AI Review")
                            }
                        }
                    }

                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().height(270.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (localDiffs.isEmpty()) {
                            item {
                                Text(
                                    text = "Working tree clean. Edit any file in Terminal > Files to view live diffs and commit.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            items(localDiffs, key = { it.relativePath }) { diff ->
                                DiffFileCard(
                                    fileName = diff.relativePath,
                                    status = diff.status,
                                    additions = diff.additions,
                                    deletions = diff.deletions,
                                    rawLines = diff.lines.map { "${it.prefix}${it.text}" }
                                )
                            }
                        }
                    }
                }

                1 -> {
                    val files = gitHubDetails?.changedFiles.orEmpty()
                    if (gitHubDetails != null) {
                        Text(
                            text = "Latest commit ${gitHubDetails.commitSha}: ${gitHubDetails.commitMessage}",
                            fontFamily = JetBrainsMonoFontFamily,
                            style = MaterialTheme.typography.labelSmall,
                            color = extras.success,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().height(320.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (files.isEmpty()) {
                            item {
                                Text(
                                    text = "No remote commit patches loaded. Tap refresh on a public/authorized GitHub repo.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            items(files, key = { it.filename }) { f ->
                                DiffFileCard(
                                    fileName = f.filename,
                                    status = f.status,
                                    additions = f.additions,
                                    deletions = f.deletions,
                                    rawLines = f.patch.lines().take(50)
                                )
                            }
                        }
                    }
                }

                else -> {
                    OutlinedTextField(
                        value = runtimePatInput,
                        onValueChange = { runtimePatInput = it },
                        label = { Text("GitHub PAT (optional session token for Actions dispatch)") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().height(290.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val prs = gitHubDetails?.pullRequests.orEmpty()
                        val runs = gitHubDetails?.workflowRuns.orEmpty()

                        item {
                            Text("Open Pull Requests (${prs.size})", style = MaterialTheme.typography.titleSmall)
                        }
                        if (prs.isEmpty()) {
                            item {
                                Text("No open pull requests found.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        } else {
                            items(prs, key = { it.number }) { pr ->
                                Surface(
                                    shape = MaterialTheme.shapes.medium,
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    border = BorderStroke(1.dp, extras.borderSubtle)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("#${pr.number} ${pr.title}", style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text("${pr.headRef} -> ${pr.baseRef} by @${pr.author}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        IconButton(
                                            onClick = {
                                                runCatching {
                                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(pr.htmlUrl)))
                                                }
                                            },
                                            modifier = Modifier.minimumInteractiveComponentSize()
                                        ) {
                                            Icon(Icons.Filled.OpenInNew, contentDescription = "Open PR in browser")
                                        }
                                    }
                                }
                            }
                        }

                        item {
                            Text("GitHub Actions Runs (${runs.size})", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 6.dp))
                        }
                        if (runs.isEmpty()) {
                            item {
                                Text("No recent workflow runs.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        } else {
                            items(runs, key = { it.id }) { run ->
                                Surface(
                                    shape = MaterialTheme.shapes.medium,
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    border = BorderStroke(1.dp, extras.borderSubtle)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(run.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(
                                                text = "${run.status} ${run.conclusion} • ${run.branch}",
                                                fontFamily = JetBrainsMonoFontFamily,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (run.conclusion == "SUCCESS") extras.success else extras.warning
                                            )
                                        }
                                        OutlinedButton(
                                            onClick = { onTriggerWorkflow(run.workflowId, runtimePatInput) }
                                        ) {
                                            Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Re-run")
                                        }
                                    }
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
private fun DiffFileCard(
    fileName: String,
    status: String,
    additions: Int,
    deletions: Int,
    rawLines: List<String>
) {
    val extras = LocalCodePocketColors.current
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = extras.codeBackground,
        border = BorderStroke(1.dp, extras.borderSubtle),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = fileName,
                    fontFamily = JetBrainsMonoFontFamily,
                    style = MaterialTheme.typography.labelLarge,
                    color = extras.accentCyan,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Text(
                        text = "$status +$additions -$deletions",
                        fontFamily = JetBrainsMonoFontFamily,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                rawLines.forEach { line ->
                    val color = when {
                        line.startsWith("+") && !line.startsWith("+++") -> extras.success
                        line.startsWith("-") && !line.startsWith("---") -> MaterialTheme.colorScheme.error
                        line.startsWith("@@") -> extras.accentCyan
                        else -> extras.codeOnBackground.copy(alpha = 0.85f)
                    }
                    Text(
                        text = line,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                        color = color
                    )
                }
            }
        }
    }
}
