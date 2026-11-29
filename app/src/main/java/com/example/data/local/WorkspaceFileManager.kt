package com.example.data.local

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest

data class WorkspaceFileItem(
    val name: String,
    val relativePath: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val lastModified: Long,
    val hasUncommittedChanges: Boolean = false
)

data class DiffHunkLine(
    val prefix: Char, // '+', '-', ' '
    val text: String
)

data class FileDiffItem(
    val relativePath: String,
    val status: String, // "MODIFIED", "ADDED", "DELETED"
    val additions: Int,
    val deletions: Int,
    val lines: List<DiffHunkLine>
)

data class SearchMatchItem(
    val relativePath: String,
    val lineNumber: Int,
    val linePreview: String
)

class WorkspaceFileManager(private val context: Context) {

    private val workspaceRoot: File by lazy {
        File(context.filesDir, "workspace").apply {
            if (!exists()) mkdirs()
            seedStarterFilesIfNeeded(this)
        }
    }

    private val snapshotsRoot: File by lazy {
        File(context.filesDir, "workspace_snapshots").apply {
            if (!exists()) mkdirs()
        }
    }

    private fun seedStarterFilesIfNeeded(root: File) {
        val marker = File(context.filesDir, ".workspace_seeded_v1")
        if (marker.exists()) return

        val starterFiles = mapOf(
            "README.md" to "# CodePocket Mobile Workspace\n\nEdit files directly on your phone, inspect diffs, and run AI-powered commits.\n",
            "app.py" to "from fastapi import FastAPI\n\napp = FastAPI(title=\"CodePocket Agent\")\n\n@app.get(\"/health\")\ndef health():\n    return {\"status\": \"ok\", \"runtime\": \"python3\"}\n",
            "index.js" to "const http = require('http');\n\nconst server = http.createServer((req, res) => {\n  res.writeHead(200, { 'Content-Type': 'application/json' });\n  res.end(JSON.stringify({ ok: true, agent: 'codepocket' }));\n});\n\nserver.listen(8080, () => console.log('Agent listening on :8080'));\n",
            "Dockerfile" to "FROM node:22-alpine\nRUN apk add --no-cache python3 py3-pip git openssh-client\nRUN npm install -g @anthropic-ai/claude-code @openai/codex\nWORKDIR /workspace\nCMD [\"sh\"]\n"
        )

        starterFiles.forEach { (name, content) ->
            val target = File(root, name)
            if (!target.exists()) {
                target.writeText(content)
            }
            val snap = File(snapshotsRoot, name)
            if (!snap.exists()) {
                snap.writeText(content)
            }
        }
        marker.writeText("1")
    }

    fun resolveSafeWorkspacePath(relativePath: String): File? {
        val cleaned = relativePath.trim().trimStart('/')
        val baseCanonical = workspaceRoot.canonicalFile
        val target = if (cleaned.isEmpty()) baseCanonical else File(baseCanonical, cleaned).canonicalFile
        val baseWithSep = baseCanonical.path + File.separator
        return if (target == baseCanonical || target.path.startsWith(baseWithSep)) target else null
    }

    private fun resolveSafeSnapshotPath(relativePath: String): File? {
        val cleaned = relativePath.trim().trimStart('/')
        val baseCanonical = snapshotsRoot.canonicalFile
        val target = if (cleaned.isEmpty()) baseCanonical else File(baseCanonical, cleaned).canonicalFile
        val baseWithSep = baseCanonical.path + File.separator
        return if (target == baseCanonical || target.path.startsWith(baseWithSep)) target else null
    }

    suspend fun listFiles(relativeDir: String = ""): Result<List<WorkspaceFileItem>> = withContext(Dispatchers.IO) {
        val dir = resolveSafeWorkspacePath(relativeDir)
            ?: return@withContext Result.failure(SecurityException("Path escapes workspace."))
        if (!dir.exists() || !dir.isDirectory) {
            return@withContext Result.failure(IllegalArgumentException("Directory does not exist: $relativeDir"))
        }

        val items = dir.listFiles().orEmpty()
            .sortedWith(compareBy<File>({ !it.isDirectory }, { it.name.lowercase() }))
            .map { file ->
                val rel = file.canonicalFile.relativeTo(workspaceRoot.canonicalFile).path
                val snapFile = resolveSafeSnapshotPath(rel)
                val dirty = if (file.isDirectory) {
                    false
                } else {
                    snapFile == null || !snapFile.exists() || snapFile.readText() != file.readText()
                }
                WorkspaceFileItem(
                    name = file.name,
                    relativePath = rel,
                    isDirectory = file.isDirectory,
                    sizeBytes = if (file.isDirectory) 0L else file.length(),
                    lastModified = file.lastModified(),
                    hasUncommittedChanges = dirty
                )
            }
        Result.success(items)
    }

    suspend fun readFile(relativePath: String): Result<String> = withContext(Dispatchers.IO) {
        val file = resolveSafeWorkspacePath(relativePath)
            ?: return@withContext Result.failure(SecurityException("Access denied: invalid path."))
        if (!file.exists() || file.isDirectory) {
            return@withContext Result.failure(IllegalArgumentException("File not found: $relativePath"))
        }
        Result.success(file.readText().take(200_000))
    }

    suspend fun writeFile(relativePath: String, content: String): Result<Unit> = withContext(Dispatchers.IO) {
        val file = resolveSafeWorkspacePath(relativePath)
            ?: return@withContext Result.failure(SecurityException("Access denied: invalid path."))
        if (file == workspaceRoot.canonicalFile) {
            return@withContext Result.failure(IllegalArgumentException("Cannot overwrite workspace root."))
        }
        file.parentFile?.mkdirs()
        file.writeText(content)
        Result.success(Unit)
    }

    suspend fun createFolder(relativePath: String): Result<Unit> = withContext(Dispatchers.IO) {
        val dir = resolveSafeWorkspacePath(relativePath)
            ?: return@withContext Result.failure(SecurityException("Access denied: invalid path."))
        if (dir.exists() || dir.mkdirs()) {
            Result.success(Unit)
        } else {
            Result.failure(IllegalStateException("Could not create folder $relativePath"))
        }
    }

    suspend fun deleteEntry(relativePath: String): Result<Unit> = withContext(Dispatchers.IO) {
        val target = resolveSafeWorkspacePath(relativePath)
            ?: return@withContext Result.failure(SecurityException("Access denied: invalid path."))
        if (target == workspaceRoot.canonicalFile) {
            return@withContext Result.failure(IllegalArgumentException("Cannot delete workspace root."))
        }
        val deleted = if (target.isDirectory) target.deleteRecursively() else target.delete()
        if (deleted) Result.success(Unit) else Result.failure(IllegalStateException("Failed to delete $relativePath"))
    }

    suspend fun computeLocalDiffs(): List<FileDiffItem> = withContext(Dispatchers.IO) {
        val workBase = workspaceRoot.canonicalFile
        val snapBase = snapshotsRoot.canonicalFile

        val workFiles = workBase.walkTopDown()
            .filter { it.isFile }
            .associateBy { it.canonicalFile.relativeTo(workBase).path }

        val snapFiles = snapBase.walkTopDown()
            .filter { it.isFile }
            .associateBy { it.canonicalFile.relativeTo(snapBase).path }

        val allPaths = (workFiles.keys + snapFiles.keys).sorted()
        val diffs = mutableListOf<FileDiffItem>()

        for (rel in allPaths) {
            val wFile = workFiles[rel]
            val sFile = snapFiles[rel]
            val oldLines = sFile?.readLines().orEmpty()
            val newLines = wFile?.readLines().orEmpty()

            if (oldLines == newLines) continue

            val status = when {
                sFile == null -> "ADDED"
                wFile == null -> "DELETED"
                else -> "MODIFIED"
            }

            val hunks = computeLineDiff(oldLines, newLines)
            diffs.add(
                FileDiffItem(
                    relativePath = rel,
                    status = status,
                    additions = hunks.count { it.prefix == '+' },
                    deletions = hunks.count { it.prefix == '-' },
                    lines = hunks
                )
            )
        }
        diffs
    }

    suspend fun commitLocalSnapshot(commitMessage: String): Result<Pair<String, Int>> = withContext(Dispatchers.IO) {
        val diffs = computeLocalDiffs()
        if (diffs.isEmpty()) {
            return@withContext Result.failure(IllegalStateException("Working tree clean — no local changes to commit."))
        }

        val workBase = workspaceRoot.canonicalFile
        val snapBase = snapshotsRoot.canonicalFile
        snapBase.deleteRecursively()
        snapBase.mkdirs()

        workBase.walkTopDown().filter { it.isFile }.forEach { src ->
            val rel = src.canonicalFile.relativeTo(workBase).path
            val dst = File(snapBase, rel)
            dst.parentFile?.mkdirs()
            src.copyTo(dst, overwrite = true)
        }

        val digestInput = "${System.currentTimeMillis()}:$commitMessage:${diffs.size}"
        val sha = MessageDigest.getInstance("SHA-1")
            .digest(digestInput.toByteArray())
            .joinToString("") { "%02x".format(it) }
            .take(7)

        Result.success(sha to diffs.size)
    }

    private fun computeLineDiff(oldLines: List<String>, newLines: List<String>): List<DiffHunkLine> {
        val maxLines = 160
        val a = oldLines.take(maxLines)
        val b = newLines.take(maxLines)
        val n = a.size
        val m = b.size
        val dp = Array(n + 1) { IntArray(m + 1) }

        for (i in n - 1 downTo 0) {
            for (j in m - 1 downTo 0) {
                dp[i][j] = if (a[i] == b[j]) {
                    1 + dp[i + 1][j + 1]
                } else {
                    maxOf(dp[i + 1][j], dp[i][j + 1])
                }
            }
        }

        val result = mutableListOf<DiffHunkLine>()
        var i = 0
        var j = 0
        while (i < n && j < m) {
            when {
                a[i] == b[j] -> {
                    result.add(DiffHunkLine(' ', a[i]))
                    i++
                    j++
                }
                dp[i + 1][j] >= dp[i][j + 1] -> {
                    result.add(DiffHunkLine('-', a[i]))
                    i++
                }
                else -> {
                    result.add(DiffHunkLine('+', b[j]))
                    j++
                }
            }
        }
        while (i < n) {
            result.add(DiffHunkLine('-', a[i++]))
        }
        while (j < m) {
            result.add(DiffHunkLine('+', b[j++]))
        }
        return result
    }

    suspend fun searchWorkspace(
        query: String,
        isRegex: Boolean,
        ignoreCase: Boolean
    ): Result<List<SearchMatchItem>> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@withContext Result.success(emptyList())

        try {
            val regex = buildSearchRegex(trimmed, isRegex, ignoreCase)
            val base = workspaceRoot.canonicalFile
            val matches = mutableListOf<SearchMatchItem>()

            base.walkTopDown().filter { it.isFile && it.length() <= 512_000 }.forEach { file ->
                val rel = file.canonicalFile.relativeTo(base).path
                file.readLines().forEachIndexed { idx, line ->
                    if (regex.containsMatchIn(line)) {
                        matches.add(
                            SearchMatchItem(
                                relativePath = rel,
                                lineNumber = idx + 1,
                                linePreview = line.trim().take(160)
                            )
                        )
                    }
                    if (matches.size >= 200) return@forEach
                }
            }
            Result.success(matches)
        } catch (e: Exception) {
            Result.failure(IllegalArgumentException(e.localizedMessage ?: "Invalid search pattern."))
        }
    }

    suspend fun replaceInWorkspace(
        query: String,
        replacement: String,
        isRegex: Boolean,
        ignoreCase: Boolean
    ): Result<Pair<Int, Int>> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@withContext Result.failure(IllegalArgumentException("Enter a search query."))

        try {
            val regex = buildSearchRegex(trimmed, isRegex, ignoreCase)
            val base = workspaceRoot.canonicalFile
            var filesUpdated = 0
            var totalReplacements = 0

            base.walkTopDown().filter { it.isFile && it.length() <= 512_000 }.forEach { file ->
                val original = file.readText()
                val count = regex.findAll(original).count()
                if (count > 0) {
                    val replaced = if (isRegex) {
                        regex.replace(original, replacement)
                    } else {
                        regex.replace(original) { java.util.regex.Matcher.quoteReplacement(replacement) }
                    }
                    file.writeText(replaced)
                    filesUpdated++
                    totalReplacements += count
                }
            }
            Result.success(filesUpdated to totalReplacements)
        } catch (e: Exception) {
            Result.failure(IllegalArgumentException(e.localizedMessage ?: "Replace failed."))
        }
    }

    private fun buildSearchRegex(pattern: String, isRegex: Boolean, ignoreCase: Boolean): Regex {
        val opts = if (ignoreCase) setOf(RegexOption.IGNORE_CASE) else emptySet()
        return if (isRegex) Regex(pattern, opts) else Regex(Regex.escape(pattern), opts)
    }
}
