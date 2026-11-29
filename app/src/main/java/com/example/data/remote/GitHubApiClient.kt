package com.example.data.remote

import android.util.Log
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class GitHubRepoSnapshot(
    val fullName: String,
    val defaultBranch: String,
    val stars: Int,
    val openIssues: Int,
    val description: String,
    val latestCommitSha: String,
    val latestCommitMessage: String
)

data class GitHubChangedFile(
    val filename: String,
    val status: String,
    val additions: Int,
    val deletions: Int,
    val patch: String
)

data class GitHubPullRequest(
    val number: Int,
    val title: String,
    val state: String,
    val author: String,
    val headRef: String,
    val baseRef: String,
    val htmlUrl: String
)

data class GitHubWorkflowRun(
    val id: Long,
    val workflowId: Long,
    val name: String,
    val status: String,
    val conclusion: String,
    val branch: String,
    val htmlUrl: String
)

data class GitHubDetailsBundle(
    val commitSha: String,
    val commitMessage: String,
    val changedFiles: List<GitHubChangedFile>,
    val pullRequests: List<GitHubPullRequest>,
    val workflowRuns: List<GitHubWorkflowRun>
)

class GitHubApiClient {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    fun isTokenConfigured(runtimeToken: String = ""): Boolean {
        val token = resolveToken(runtimeToken)
        return token.isNotBlank()
    }

    private fun resolveToken(runtimeToken: String = ""): String {
        val rt = runtimeToken.trim()
        if (rt.isNotEmpty()) return rt
        val buildToken = runCatching { BuildConfig.GITHUB_TOKEN }.getOrDefault("").trim()
        return if (buildToken.isNotEmpty() && !buildToken.startsWith("MY_")) buildToken else ""
    }

    private fun Request.Builder.withGitHubHeaders(token: String): Request.Builder {
        header("Accept", "application/vnd.github+json")
        header("User-Agent", "CodePocket-Android")
        if (token.isNotBlank()) {
            header("Authorization", "Bearer $token")
        }
        return this
    }

    suspend fun fetchRepoSnapshot(repoFullName: String, runtimeToken: String = ""): Result<GitHubRepoSnapshot> = withContext(Dispatchers.IO) {
        val cleanRepo = repoFullName.trim().trim('/')
        if (!cleanRepo.contains('/') || cleanRepo.split('/').size != 2) {
            return@withContext Result.failure(IllegalArgumentException("Use owner/repo format (e.g. square/okhttp)."))
        }
        val token = resolveToken(runtimeToken)
        try {
            val repoReq = Request.Builder()
                .url("https://api.github.com/repos/$cleanRepo")
                .withGitHubHeaders(token)
                .get()
                .build()

            var defaultBranch = "main"
            var stars = 0
            var openIssues = 0
            var desc = ""

            client.newCall(repoReq).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException("GitHub HTTP ${resp.code}: ${resp.message}"))
                }
                val json = JSONObject(resp.body?.string().orEmpty())
                defaultBranch = json.optString("default_branch", "main")
                stars = json.optInt("stargazers_count", 0)
                openIssues = json.optInt("open_issues_count", 0)
                desc = json.optString("description", "")
            }

            var commitSha = "HEAD"
            var commitMsg = "Synced repository metadata"
            val commitsReq = Request.Builder()
                .url("https://api.github.com/repos/$cleanRepo/commits?per_page=1")
                .withGitHubHeaders(token)
                .get()
                .build()

            runCatching {
                client.newCall(commitsReq).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val arr = JSONArray(resp.body?.string().orEmpty())
                        val first = arr.optJSONObject(0)
                        if (first != null) {
                            commitSha = first.optString("sha", "HEAD").take(7)
                            commitMsg = first.optJSONObject("commit")
                                ?.optString("message", "")
                                ?.lineSequence()
                                ?.firstOrNull()
                                .orEmpty()
                        }
                    }
                }
            }

            Result.success(
                GitHubRepoSnapshot(
                    fullName = cleanRepo,
                    defaultBranch = defaultBranch,
                    stars = stars,
                    openIssues = openIssues,
                    description = desc,
                    latestCommitSha = commitSha,
                    latestCommitMessage = commitMsg
                )
            )
        } catch (e: Exception) {
            Log.e("GitHubApiClient", "Failed to sync repo $cleanRepo", e)
            Result.failure(e)
        }
    }

    suspend fun fetchRepoDetails(
        repoFullName: String,
        branch: String,
        runtimeToken: String = ""
    ): Result<GitHubDetailsBundle> = withContext(Dispatchers.IO) {
        val cleanRepo = repoFullName.trim().trim('/')
        if (!cleanRepo.contains('/') || cleanRepo.split('/').size != 2) {
            return@withContext Result.failure(IllegalArgumentException("Local repo or invalid owner/repo format."))
        }
        val token = resolveToken(runtimeToken)

        try {
            val safeBranch = branch.ifBlank { "main" }
            val commitReq = Request.Builder()
                .url("https://api.github.com/repos/$cleanRepo/commits/$safeBranch")
                .withGitHubHeaders(token)
                .get()
                .build()

            var commitSha = "HEAD"
            var commitMsg = ""
            val changedFiles = mutableListOf<GitHubChangedFile>()

            client.newCall(commitReq).execute().use { resp ->
                if (resp.isSuccessful) {
                    val json = JSONObject(resp.body?.string().orEmpty())
                    commitSha = json.optString("sha", "HEAD").take(7)
                    commitMsg = json.optJSONObject("commit")?.optString("message", "")?.lines()?.firstOrNull().orEmpty()
                    val filesArr = json.optJSONArray("files") ?: JSONArray()
                    for (i in 0 until minOf(filesArr.length(), 12)) {
                        val f = filesArr.optJSONObject(i) ?: continue
                        changedFiles.add(
                            GitHubChangedFile(
                                filename = f.optString("filename"),
                                status = f.optString("status", "modified").uppercase(),
                                additions = f.optInt("additions", 0),
                                deletions = f.optInt("deletions", 0),
                                patch = f.optString("patch", "(Binary or large diff omitted)")
                            )
                        )
                    }
                }
            }

            val prs = mutableListOf<GitHubPullRequest>()
            runCatching {
                val prReq = Request.Builder()
                    .url("https://api.github.com/repos/$cleanRepo/pulls?state=open&per_page=8")
                    .withGitHubHeaders(token)
                    .get()
                    .build()
                client.newCall(prReq).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val arr = JSONArray(resp.body?.string().orEmpty())
                        for (i in 0 until arr.length()) {
                            val pr = arr.optJSONObject(i) ?: continue
                            prs.add(
                                GitHubPullRequest(
                                    number = pr.optInt("number"),
                                    title = pr.optString("title"),
                                    state = pr.optString("state", "open").uppercase(),
                                    author = pr.optJSONObject("user")?.optString("login", "dev").orEmpty(),
                                    headRef = pr.optJSONObject("head")?.optString("ref", "").orEmpty(),
                                    baseRef = pr.optJSONObject("base")?.optString("ref", "").orEmpty(),
                                    htmlUrl = pr.optString("html_url")
                                )
                            )
                        }
                    }
                }
            }

            val runs = mutableListOf<GitHubWorkflowRun>()
            runCatching {
                val wfReq = Request.Builder()
                    .url("https://api.github.com/repos/$cleanRepo/actions/runs?per_page=6")
                    .withGitHubHeaders(token)
                    .get()
                    .build()
                client.newCall(wfReq).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val root = JSONObject(resp.body?.string().orEmpty())
                        val arr = root.optJSONArray("workflow_runs") ?: JSONArray()
                        for (i in 0 until arr.length()) {
                            val run = arr.optJSONObject(i) ?: continue
                            runs.add(
                                GitHubWorkflowRun(
                                    id = run.optLong("id"),
                                    workflowId = run.optLong("workflow_id"),
                                    name = run.optString("name", "CI Workflow"),
                                    status = run.optString("status", "completed").uppercase(),
                                    conclusion = run.optString("conclusion", "").uppercase(),
                                    branch = run.optString("head_branch", safeBranch),
                                    htmlUrl = run.optString("html_url")
                                )
                            )
                        }
                    }
                }
            }

            Result.success(
                GitHubDetailsBundle(
                    commitSha = commitSha,
                    commitMessage = commitMsg,
                    changedFiles = changedFiles,
                    pullRequests = prs,
                    workflowRuns = runs
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun triggerWorkflowDispatch(
        repoFullName: String,
        workflowId: Long,
        ref: String,
        runtimeToken: String = ""
    ): Result<String> = withContext(Dispatchers.IO) {
        val cleanRepo = repoFullName.trim().trim('/')
        val token = resolveToken(runtimeToken)
        if (token.isBlank()) {
            return@withContext Result.failure(
                IllegalStateException("Set GITHUB_TOKEN in AI Studio Secrets or enter a GitHub PAT to dispatch workflows.")
            )
        }
        try {
            val payload = JSONObject().apply { put("ref", ref.ifBlank { "main" }) }
                .toString()
                .toRequestBody("application/json".toMediaType())

            val req = Request.Builder()
                .url("https://api.github.com/repos/$cleanRepo/actions/workflows/$workflowId/dispatches")
                .withGitHubHeaders(token)
                .post(payload)
                .build()

            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    Result.success("Dispatched workflow #$workflowId on $cleanRepo ($ref)")
                } else {
                    val err = resp.body?.string().orEmpty().take(160)
                    Result.failure(IllegalStateException("GitHub HTTP ${resp.code}: $err"))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
