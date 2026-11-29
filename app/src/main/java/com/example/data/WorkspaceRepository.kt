package com.example.data

import com.example.data.local.AppDatabase
import com.example.data.local.ChatMessageEntity
import com.example.data.local.ChatSessionEntity
import com.example.data.local.CodingProjectEntity
import com.example.data.local.MilestoneEntity
import com.example.data.local.PipelineRunEntity
import com.example.data.local.PromptSnippetEntity
import com.example.data.local.ServerEnvironmentEntity
import com.example.data.remote.GitHubApiClient
import com.example.data.remote.GitHubDetailsBundle
import com.example.data.remote.HostProbeResult
import com.example.data.remote.RemoteOpsClient
import kotlinx.coroutines.flow.Flow

data class ProjectTemplate(
    val name: String,
    val stackBadge: String,
    val dockerImage: String,
    val defaultBranch: String,
    val description: String,
    val starterMilestones: List<Pair<String, String>>
)

object TemplateCatalog {
    val templates = listOf(
        ProjectTemplate(
            name = "Flutter Cross-Platform",
            stackBadge = "Flutter 3.x",
            dockerImage = "ghcr.io/codepocket/flutter-claude:3.27",
            defaultBranch = "main",
            description = "Mobile & web app with Bloc/Provider state, Hive cache, and CLI agent loop.",
            starterMilestones = listOf(
                "Day 1" to "Architecture & local storage schema",
                "Day 2" to "Core navigation & SSH connection form",
                "Day 3" to "Docker container auto-deploy & health probe",
                "Day 4" to "Streaming AI coding chat & voice input"
            )
        ),
        ProjectTemplate(
            name = "Kotlin Compose M3",
            stackBadge = "Android M3",
            dockerImage = "ghcr.io/codepocket/android-sdk36:latest",
            defaultBranch = "main",
            description = "Modern Jetpack Compose Material 3 app with Room, Retrofit, and Coroutines.",
            starterMilestones = listOf(
                "Day 1" to "Gradle setup & Material 3 theme tokens",
                "Day 2" to "Room database & repository layer",
                "Day 3" to "API integration & unit verification",
                "Day 4" to "Release build & Play policy audit"
            )
        ),
        ProjectTemplate(
            name = "Python 3 + uv Service",
            stackBadge = "Python 3.12",
            dockerImage = "python:3.12-slim",
            defaultBranch = "main",
            description = "Async FastAPI + pip/uv + pytest backend with Aider & WebSocket CLI bridge.",
            starterMilestones = listOf(
                "Day 1" to "Python 3 venv, uv/pip deps & Pydantic schemas",
                "Day 2" to "WebSocket CLI tunnel & auth middleware",
                "Day 3" to "Docker multi-stage build & pytest suite",
                "Day 4" to "OpenAPI docs & deployment manifest"
            )
        ),
        ProjectTemplate(
            name = "Node.js + npm Full-Stack",
            stackBadge = "npm / Node 22",
            dockerImage = "node:22-alpine",
            defaultBranch = "main",
            description = "TypeScript + npm + Next.js/Express workspace preloaded for Claude Code & Codex CLI.",
            starterMilestones = listOf(
                "Day 1" to "npm init, TypeScript config & lint rules",
                "Day 2" to "API routes & streaming SSE handler",
                "Day 3" to "npm test suite & production build"
            )
        ),
        ProjectTemplate(
            name = "Claude Code + Codex Sandbox",
            stackBadge = "AI CLI Box",
            dockerImage = "ghcr.io/codepocket/ai-cli-box:latest",
            defaultBranch = "main",
            description = "Pre-bundled Docker container with npm, Python 3, Claude Code, Codex CLI, Gemini CLI & Aider.",
            starterMilestones = listOf(
                "Day 1" to "Install @anthropic-ai/claude-code & @openai/codex",
                "Day 2" to "Configure Python 3 aider-chat & Git hooks",
                "Day 3" to "Verify headless SSH & Docker exec runner"
            )
        ),
        ProjectTemplate(
            name = "Go + Rust Systems CLI",
            stackBadge = "Go / Cargo",
            dockerImage = "golang:1.23-alpine",
            defaultBranch = "main",
            description = "High-speed compiled microservice or terminal agent with go test / cargo clippy.",
            starterMilestones = listOf(
                "Day 1" to "Module init & CLI command parser",
                "Day 2" to "SSH tunnel & concurrent worker pool",
                "Day 3" to "Static binary build & integration tests"
            )
        )
    )
}

class WorkspaceRepository(
    private val db: AppDatabase,
    private val gitHubClient: GitHubApiClient = GitHubApiClient(),
    private val remoteOpsClient: RemoteOpsClient = RemoteOpsClient()
) {
    val projects: Flow<List<CodingProjectEntity>> = db.codingProjectDao().observeAll()
    val sessions: Flow<List<ChatSessionEntity>> = db.chatSessionDao().observeAll()
    val environments: Flow<List<ServerEnvironmentEntity>> = db.serverEnvironmentDao().observeAll()
    val allMilestones: Flow<List<MilestoneEntity>> = db.milestoneDao().observeAll()
    val pipelineRuns: Flow<List<PipelineRunEntity>> = db.pipelineRunDao().observeAll()
    val promptSnippets: Flow<List<PromptSnippetEntity>> = db.promptSnippetDao().observeAll()

    fun observeMessages(sessionId: Long): Flow<List<ChatMessageEntity>> =
        db.chatMessageDao().observeForSession(sessionId)

    suspend fun ensureSeededWorkspace() {
        if (db.promptSnippetDao().count() == 0) {
            db.promptSnippetDao().insertAll(
                listOf(
                    PromptSnippetEntity(0, "/claude", "Claude Code Refactor", "Generate a Claude Code CLI workflow and multi-file refactor plan for this workspace.", "CLI", true),
                    PromptSnippetEntity(0, "/codex", "Codex Test Automation", "Write an OpenAI Codex CLI automation script for tests and code review.", "CLI", true),
                    PromptSnippetEntity(0, "/fix", "Fix Bug & Root Cause", "Diagnose the root cause of this bug, explain the minimal safe fix, and provide patched code.", "Coding", true),
                    PromptSnippetEntity(0, "/test", "Write Unit Tests", "Generate thorough unit tests covering edge cases, error paths, and happy paths.", "Coding", true),
                    PromptSnippetEntity(0, "/review", "Security & Code Review", "Review our current code and diffs for bugs, edge cases, and security issues.", "Git", true),
                    PromptSnippetEntity(0, "/refactor", "Clean Modular Refactor", "Refactor this module into clean, testable functions without changing external behavior.", "Coding", true),
                    PromptSnippetEntity(0, "/npm", "Node.js + npm Setup", "Create a clean Node.js + npm package.json and TypeScript setup with lint and test scripts.", "CLI", true),
                    PromptSnippetEntity(0, "/python3", "Python 3 FastAPI + uv", "Generate a Python 3 FastAPI + uv/pip + pytest project structure.", "CLI", true),
                    PromptSnippetEntity(0, "/docker", "Docker Compose DevBox", "Show a Dockerfile and docker-compose setup with Node.js, Python 3, Claude Code, and Codex CLI.", "CLI", true),
                    PromptSnippetEntity(0, "/plan", "Milestone Architecture Plan", "Create a concise step-by-step implementation plan for the next milestone.", "Git", true)
                )
            )
        }
        if (db.serverEnvironmentDao().count() == 0) {
            val envId = db.serverEnvironmentDao().insert(
                ServerEnvironmentEntity(
                    name = "Cloud Dev Container",
                    host = "dev-sandbox.internal",
                    sshPort = 22,
                    username = "coder",
                    authMethod = "SSH Key Fingerprint",
                    keyFingerprint = "SHA256:Ed25519-CodePocket-LocalProfile",
                    remoteWorkspacePath = "/workspace/codepocket-mobile",
                    dockerContainerName = "claude-code-runner",
                    dockerImage = "ghcr.io/codepocket/claude-code:latest",
                    containerStatus = "RUNNING",
                    agentApiUrl = "",
                    cpuPercent = 18,
                    memoryMb = 640,
                    isReachable = false,
                    logsPreview = "[boot] Container initialized\n[cli] Ready for remote agent URL or SSH probe"
                )
            )
            if (db.codingProjectDao().count() == 0) {
                val projectId = db.codingProjectDao().insert(
                    CodingProjectEntity(
                        name = "CodePocket Mobile",
                        description = "On-the-go AI coding CLI workspace with multi-provider LLMs, voice dictation, and Docker container management.",
                        repoFullName = "square/okhttp",
                        repoProvider = "GitHub",
                        branch = "master",
                        templateName = "Kotlin Compose M3",
                        activeEnvironmentId = envId,
                        progressPercent = 62,
                        lastCommitSha = "7a4c91e",
                        lastCommitMessage = "feat: wire multi-provider Groq & Gemini router",
                        starsCount = 0,
                        openIssuesCount = 0
                    )
                )

                val starterMilestones = listOf(
                    MilestoneEntity(0, projectId, "Day 1", "Foundation & Architecture", "Room offline schema, Material 3 tokens & theme.", true, "a14d9f2", 1),
                    MilestoneEntity(0, projectId, "Day 2", "Multi-Model Chat Core", "Groq live SSE streaming, Gemini notice & model picker.", true, "3f8b21c", 2),
                    MilestoneEntity(0, projectId, "Day 3", "SSH & Docker Ops", "Server profiles, host TCP/HTTP probe & container controls.", true, "9c2e10a", 3),
                    MilestoneEntity(0, projectId, "Day 4", "Voice-to-Code & GitHub Sync", "SpeechRecognizer hands-free input & live repo sync.", true, "7a4c91e", 4),
                    MilestoneEntity(0, projectId, "Day 5", "Automated Review & Docs", "Generate architecture docs and milestone commits.", false, "", 5),
                    MilestoneEntity(0, projectId, "Day 6", "Background Pipeline Alerts", "Verification runs and notification status tracking.", false, "", 6)
                )
                db.milestoneDao().insertAll(starterMilestones)

                db.pipelineRunDao().insert(
                    PipelineRunEntity(
                        projectId = projectId,
                        taskName = "Workspace Schema & Offline Cache Verification",
                        status = "PASSED",
                        durationMs = 1420L,
                        summary = "Room local storage and multi-provider router initialized."
                    )
                )

                val sessionId = db.chatSessionDao().insert(
                    ChatSessionEntity(
                        projectId = projectId,
                        title = "Architecture & API Setup",
                        providerId = "GROQ",
                        modelId = "llama-3.3-70b-versatile"
                    )
                )

                db.chatMessageDao().insert(
                    ChatMessageEntity(
                        sessionId = sessionId,
                        role = "assistant",
                        content = "Welcome to **CodePocket**! Ask coding questions, debug errors, or generate scripts directly from your phone.\n\nTap a quick command above or use the mic for hands-free voice coding.",
                        providerId = "GROQ",
                        modelId = "llama-3.3-70b-versatile"
                    )
                )
            }
        }
    }

    suspend fun createSession(projectId: Long, title: String, providerId: String, modelId: String): Long {
        return db.chatSessionDao().insert(
            ChatSessionEntity(
                projectId = projectId,
                title = title,
                providerId = providerId,
                modelId = modelId
            )
        )
    }

    suspend fun updateSessionModel(sessionId: Long, providerId: String, modelId: String) {
        db.chatSessionDao().updateModel(sessionId, providerId, modelId, System.currentTimeMillis())
    }

    suspend fun addMessage(message: ChatMessageEntity): Long {
        return db.chatMessageDao().insert(message)
    }

    suspend fun clearSessionMessages(sessionId: Long) {
        db.chatMessageDao().clearSession(sessionId)
    }

    suspend fun addEnvironment(env: ServerEnvironmentEntity): Long {
        return db.serverEnvironmentDao().insert(env)
    }

    suspend fun updateEnvironment(env: ServerEnvironmentEntity) {
        db.serverEnvironmentDao().update(env)
    }

    suspend fun deleteEnvironment(id: Long) {
        db.serverEnvironmentDao().deleteById(id)
    }

    suspend fun probeEnvironment(env: ServerEnvironmentEntity): HostProbeResult {
        val result = remoteOpsClient.probeServer(env.host, env.sshPort, env.agentApiUrl)
        val updatedLogs = buildString {
            appendLine(env.logsPreview.lines().takeLast(6).joinToString("\n"))
            append("[probe] ${if (result.reachable) "OK" else "FAIL"} (${result.latencyMs}ms): ${result.diagnosticMessage}")
        }.trim()
        db.serverEnvironmentDao().update(
            env.copy(
                isReachable = result.reachable,
                lastCheckedAt = System.currentTimeMillis(),
                logsPreview = updatedLogs
            )
        )
        return result
    }

    suspend fun executeRemoteCommand(env: ServerEnvironmentEntity, command: String): Result<String> {
        val res = remoteOpsClient.executeRemoteCommand(env.agentApiUrl, command)
        val logLine = res.fold(
            onSuccess = { "[exec] $ $command\n$it" },
            onFailure = { "[exec-err] $ $command -> ${it.message}" }
        )
        db.serverEnvironmentDao().update(
            env.copy(
                lastCheckedAt = System.currentTimeMillis(),
                logsPreview = (env.logsPreview.lines().takeLast(5) + logLine).joinToString("\n")
            )
        )
        return res
    }

    suspend fun createProjectFromTemplate(
        name: String,
        repoFullName: String,
        repoProvider: String,
        template: ProjectTemplate,
        envId: Long?
    ): Long {
        val projectId = db.codingProjectDao().insert(
            CodingProjectEntity(
                name = name.trim(),
                description = template.description,
                repoFullName = repoFullName.trim().ifBlank { "local/${name.lowercase().replace(" ", "-")}" },
                repoProvider = repoProvider,
                branch = template.defaultBranch,
                templateName = template.name,
                activeEnvironmentId = envId,
                progressPercent = 0,
                lastCommitSha = "init",
                lastCommitMessage = "chore: bootstrap ${template.name} workspace"
            )
        )
        val milestones = template.starterMilestones.mapIndexed { idx, (day, title) ->
            MilestoneEntity(
                projectId = projectId,
                dayLabel = day,
                title = title,
                description = "Milestone for ${name.trim()}",
                isCompleted = false,
                sortOrder = idx + 1
            )
        }
        db.milestoneDao().insertAll(milestones)
        return projectId
    }

    suspend fun syncProjectWithGitHub(
        project: CodingProjectEntity,
        runtimeToken: String = ""
    ): Result<CodingProjectEntity> {
        val snapResult = gitHubClient.fetchRepoSnapshot(project.repoFullName, runtimeToken)
        return snapResult.map { snap ->
            val updated = project.copy(
                branch = snap.defaultBranch,
                starsCount = snap.stars,
                openIssuesCount = snap.openIssues,
                description = snap.description.ifBlank { project.description },
                lastCommitSha = snap.latestCommitSha,
                lastCommitMessage = snap.latestCommitMessage,
                updatedAt = System.currentTimeMillis()
            )
            db.codingProjectDao().update(updated)
            db.pipelineRunDao().insert(
                PipelineRunEntity(
                    projectId = project.id,
                    taskName = "GitHub Sync (${snap.fullName})",
                    status = "PASSED",
                    durationMs = 450L,
                    summary = "Synced branch ${snap.defaultBranch} @ ${snap.latestCommitSha} (${snap.stars} stars)"
                )
            )
            updated
        }
    }

    suspend fun toggleMilestone(milestone: MilestoneEntity, project: CodingProjectEntity?, projectMilestones: List<MilestoneEntity>) {
        val toggled = milestone.copy(
            isCompleted = !milestone.isCompleted,
            commitSha = if (!milestone.isCompleted && milestone.commitSha.isBlank()) {
                Integer.toHexString((milestone.title + System.currentTimeMillis()).hashCode()).take(7)
            } else milestone.commitSha
        )
        db.milestoneDao().update(toggled)
        if (project != null && projectMilestones.isNotEmpty()) {
            val doneCount = projectMilestones.count {
                if (it.id == milestone.id) toggled.isCompleted else it.isCompleted
            }
            val pct = (doneCount * 100) / projectMilestones.size
            db.codingProjectDao().update(
                project.copy(
                    progressPercent = pct,
                    lastCommitSha = toggled.commitSha.ifBlank { project.lastCommitSha },
                    lastCommitMessage = if (toggled.isCompleted) "feat: complete ${toggled.title}" else project.lastCommitMessage,
                    updatedAt = System.currentTimeMillis()
                )
            )
            if (toggled.isCompleted) {
                db.pipelineRunDao().insert(
                    PipelineRunEntity(
                        projectId = project.id,
                        taskName = "Milestone Commit: ${toggled.dayLabel}",
                        status = "PASSED",
                        durationMs = 310L,
                        summary = "${toggled.title} (${toggled.commitSha})"
                    )
                )
            }
        }
    }

    suspend fun logPipelineRun(projectId: Long, taskName: String, status: String, durationMs: Long, summary: String) {
        db.pipelineRunDao().insert(
            PipelineRunEntity(
                projectId = projectId,
                taskName = taskName,
                status = status,
                durationMs = durationMs,
                summary = summary
            )
        )
    }

    suspend fun addSnippet(slashCommand: String, title: String, promptTemplate: String, category: String) {
        val cleanSlash = slashCommand.trim().let { if (it.startsWith("/")) it else "/$it" }.lowercase()
        db.promptSnippetDao().insert(
            PromptSnippetEntity(
                slashCommand = cleanSlash,
                title = title.trim(),
                promptTemplate = promptTemplate.trim(),
                category = category.trim().ifBlank { "Custom" },
                isBuiltIn = false
            )
        )
    }

    suspend fun deleteSnippet(id: Long) {
        db.promptSnippetDao().deleteById(id)
    }

    fun isGitHubTokenConfigured(runtimeToken: String = ""): Boolean =
        gitHubClient.isTokenConfigured(runtimeToken)

    suspend fun fetchGitHubDetails(
        repoFullName: String,
        branch: String,
        runtimeToken: String = ""
    ): Result<GitHubDetailsBundle> = gitHubClient.fetchRepoDetails(repoFullName, branch, runtimeToken)

    suspend fun triggerGitHubWorkflow(
        repoFullName: String,
        workflowId: Long,
        ref: String,
        runtimeToken: String = ""
    ): Result<String> = gitHubClient.triggerWorkflowDispatch(repoFullName, workflowId, ref, runtimeToken)

    suspend fun recordLocalCommit(project: CodingProjectEntity?, sha: String, message: String, fileCount: Int) {
        if (project != null) {
            db.codingProjectDao().update(
                project.copy(
                    lastCommitSha = sha,
                    lastCommitMessage = message,
                    updatedAt = System.currentTimeMillis()
                )
            )
            db.pipelineRunDao().insert(
                PipelineRunEntity(
                    projectId = project.id,
                    taskName = "Local Snapshot Commit ($sha)",
                    status = "PASSED",
                    durationMs = 120L,
                    summary = "$message ($fileCount file(s))"
                )
            )
        }
    }
}
