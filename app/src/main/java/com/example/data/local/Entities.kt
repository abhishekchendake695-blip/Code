package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "coding_projects")
data class CodingProjectEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val description: String,
    val repoFullName: String,
    val repoProvider: String, // "GitHub", "GitLab", "Local"
    val branch: String,
    val templateName: String,
    val activeEnvironmentId: Long?,
    val progressPercent: Int,
    val lastCommitSha: String,
    val lastCommitMessage: String,
    val starsCount: Int = 0,
    val openIssuesCount: Int = 0,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "chat_sessions")
data class ChatSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val projectId: Long,
    val title: String,
    val providerId: String, // "GROQ", "GEMINI", "CUSTOM_API"
    val modelId: String,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "chat_messages")
data class ChatMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val sessionId: Long,
    val role: String, // "user", "assistant", "system"
    val content: String,
    val providerId: String,
    val modelId: String,
    val isPlaceholderNotice: Boolean = false,
    val executionTimeMs: Long = 0L,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "server_environments")
data class ServerEnvironmentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val host: String,
    val sshPort: Int,
    val username: String,
    val authMethod: String, // "SSH Key Fingerprint", "Agent Bearer Token"
    val keyFingerprint: String,
    val remoteWorkspacePath: String,
    val dockerContainerName: String,
    val dockerImage: String,
    val containerStatus: String, // "RUNNING", "STOPPED", "PROVISIONING"
    val agentApiUrl: String,
    val cpuPercent: Int,
    val memoryMb: Int,
    val isReachable: Boolean = false,
    val lastCheckedAt: Long = System.currentTimeMillis(),
    val logsPreview: String = ""
)

@Entity(tableName = "project_milestones")
data class MilestoneEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val projectId: Long,
    val dayLabel: String,
    val title: String,
    val description: String,
    val isCompleted: Boolean,
    val commitSha: String = "",
    val sortOrder: Int = 0
)

@Entity(tableName = "pipeline_runs")
data class PipelineRunEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val projectId: Long,
    val taskName: String,
    val status: String, // "PASSED", "RUNNING", "FAILED", "QUEUED"
    val durationMs: Long,
    val summary: String,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "prompt_snippets")
data class PromptSnippetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val slashCommand: String, // e.g. "/fix"
    val title: String,
    val promptTemplate: String,
    val category: String, // "Coding", "CLI", "Git", "Custom"
    val isBuiltIn: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)
