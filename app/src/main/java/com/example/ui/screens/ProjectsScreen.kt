package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Difference
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.ProjectTemplate
import com.example.data.TemplateCatalog
import com.example.data.local.CodingProjectEntity
import com.example.data.local.FileDiffItem
import com.example.data.local.MilestoneEntity
import com.example.data.remote.GitHubDetailsBundle
import com.example.ui.components.GitAndPrBottomSheet
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalCodePocketColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProjectsScreen(
    projects: List<CodingProjectEntity>,
    milestones: List<MilestoneEntity>,
    syncingProjectId: Long?,
    localDiffs: List<FileDiffItem>,
    gitHubDetails: GitHubDetailsBundle?,
    isLoadingGitDetails: Boolean,
    onCreateFromTemplate: (String, String, String, ProjectTemplate) -> Unit,
    onSyncGitHub: (CodingProjectEntity) -> Unit,
    onToggleMilestone: (MilestoneEntity) -> Unit,
    onGenerateDocs: (CodingProjectEntity) -> Unit,
    onLoadGitAndDiffs: (CodingProjectEntity, String) -> Unit,
    onCommitLocalWithAi: (CodingProjectEntity, String) -> Unit,
    onTriggerWorkflow: (CodingProjectEntity, Long, String) -> Unit,
    onAskAiReviewDiff: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedProjectForSheet by remember { mutableStateOf<CodingProjectEntity?>(null) }
    var selectedProjectForGitSheet by remember { mutableStateOf<CodingProjectEntity?>(null) }
    var templateForNewProject by remember { mutableStateOf<ProjectTemplate?>(null) }
    val extras = LocalCodePocketColors.current

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Projects & Templates",
                    style = MaterialTheme.typography.headlineSmall
                )
                Text(
                    text = "Bootstrap from templates, sync GitHub commits, and check off milestones.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TemplateCatalog.templates.forEach { template ->
                    Card(
                        modifier = Modifier
                            .width(220.dp)
                            .clickable { templateForNewProject = template }
                            .testTag("template_card_${template.stackBadge}"),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        border = BorderStroke(1.dp, extras.borderSubtle)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer
                                ) {
                                    Text(
                                        text = template.stackBadge,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Filled.Add,
                                    contentDescription = "Bootstrap template",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Text(
                                text = template.name,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = template.description,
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

        items(projects, key = { it.id }) { project ->
            val projectMilestones = milestones.filter { it.projectId == project.id }
            val completedCount = projectMilestones.count { it.isCompleted }
            val isSyncing = syncingProjectId == project.id

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { selectedProjectForSheet = project }
                    .testTag("project_card_${project.id}"),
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
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = project.name,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.AccountTree,
                                    contentDescription = null,
                                    tint = extras.accentCyan,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "${project.repoFullName} (${project.branch})",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        if (project.starsCount > 0) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Star,
                                        contentDescription = null,
                                        tint = extras.warning,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = "${project.starsCount}",
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            }
                        }
                    }

                    Text(
                        text = project.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Milestones ($completedCount/${projectMilestones.size})",
                                style = MaterialTheme.typography.labelSmall
                            )
                            Text(
                                text = "${project.progressPercent}%",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        LinearProgressIndicator(
                            progress = { (project.progressPercent / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                        )
                    }

                    Text(
                        text = "${project.lastCommitSha}: ${project.lastCommitMessage}",
                        fontFamily = JetBrainsMonoFontFamily,
                        style = MaterialTheme.typography.labelSmall,
                        color = extras.success,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onSyncGitHub(project) },
                            enabled = !isSyncing,
                            modifier = Modifier.weight(1f).testTag("sync_github_${project.id}")
                        ) {
                            if (isSyncing) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Filled.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Sync Repo")
                            }
                        }

                        OutlinedButton(
                            onClick = {
                                selectedProjectForGitSheet = project
                                onLoadGitAndDiffs(project, "")
                            },
                            modifier = Modifier.weight(1f).testTag("git_diff_${project.id}")
                        ) {
                            Icon(Icons.Filled.Difference, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Git & PR")
                        }

                        OutlinedButton(
                            onClick = { onGenerateDocs(project) },
                            modifier = Modifier.weight(1f).testTag("gen_docs_${project.id}")
                        ) {
                            Icon(Icons.Filled.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("AI Docs")
                        }
                    }
                }
            }
        }
    }

    selectedProjectForSheet?.let { sheetProj ->
        val latestProj = projects.firstOrNull { it.id == sheetProj.id } ?: sheetProj
        val projMilestones = milestones.filter { it.projectId == latestProj.id }

        ModalBottomSheet(
            onDismissRequest = { selectedProjectForSheet = null },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "${latestProj.name} Timeline",
                    style = MaterialTheme.typography.headlineSmall
                )
                Text(
                    text = "Tap any milestone to toggle completion and log a milestone commit.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(300.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(projMilestones, key = { it.id }) { m ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onToggleMilestone(m) }
                                .testTag("milestone_row_${m.id}"),
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = if (m.isCompleted) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                                    contentDescription = null,
                                    tint = if (m.isCompleted) extras.success else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${m.dayLabel} • ${m.title}",
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        text = m.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (m.commitSha.isNotBlank()) {
                                    Text(
                                        text = m.commitSha,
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
        }
    }

    templateForNewProject?.let { tpl ->
        CreateFromTemplateDialog(
            template = tpl,
            onDismiss = { templateForNewProject = null },
            onCreate = { name, repo, provider ->
                onCreateFromTemplate(name, repo, provider, tpl)
                templateForNewProject = null
            }
        )
    }

    selectedProjectForGitSheet?.let { gitProj ->
        val latestProj = projects.firstOrNull { it.id == gitProj.id } ?: gitProj
        GitAndPrBottomSheet(
            project = latestProj,
            localDiffs = localDiffs,
            gitHubDetails = gitHubDetails,
            isLoading = isLoadingGitDetails,
            onRefresh = { token -> onLoadGitAndDiffs(latestProj, token) },
            onCommitLocalWithAi = { msg -> onCommitLocalWithAi(latestProj, msg) },
            onTriggerWorkflow = { wfId, token -> onTriggerWorkflow(latestProj, wfId, token) },
            onAskAiReviewDiff = { prompt ->
                selectedProjectForGitSheet = null
                onAskAiReviewDiff(prompt)
            },
            onDismiss = { selectedProjectForGitSheet = null }
        )
    }
}

@Composable
private fun CreateFromTemplateDialog(
    template: ProjectTemplate,
    onDismiss: () -> Unit,
    onCreate: (String, String, String) -> Unit
) {
    var projectName by remember { mutableStateOf("") }
    var repoFullName by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Filled.AutoFixHigh, contentDescription = null) },
        title = { Text("Bootstrap ${template.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = projectName,
                    onValueChange = { projectName = it },
                    label = { Text("Project Name") },
                    placeholder = { Text("My Mobile Service") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("new_project_name_input")
                )
                OutlinedTextField(
                    value = repoFullName,
                    onValueChange = { repoFullName = it },
                    label = { Text("GitHub Repo (owner/repo)") },
                    placeholder = { Text("octocat/hello-world") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("new_project_repo_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (projectName.isNotBlank()) {
                        onCreate(projectName, repoFullName, "GitHub")
                    }
                },
                modifier = Modifier.testTag("confirm_create_project_button")
            ) {
                Text("Create")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
