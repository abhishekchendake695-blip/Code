package com.example.data.remote

import android.content.Context
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.TimeUnit

data class TerminalLine(
    val id: Long,
    val text: String,
    val isCommand: Boolean = false,
    val isError: Boolean = false,
    val isSuccess: Boolean = false
)

class TerminalEngine(private val context: Context) {

    private val workspaceRoot: File by lazy {
        File(context.filesDir, "workspace").apply {
            if (!exists()) mkdirs()
            val readme = File(this, "README.md")
            if (!readme.exists()) {
                readme.writeText(
                    "# CodePocket Local Workspace\n\nSandboxed mobile shell directory.\nRun `help` to inspect built-in commands.\n"
                )
            }
        }
    }

    fun getWorkspacePath(): String = workspaceRoot.absolutePath

    fun resolveSafePath(relative: String): File? {
        val baseCanonical = workspaceRoot.canonicalFile
        val target = File(baseCanonical, relative).canonicalFile
        val basePathWithSep = baseCanonical.path + File.separator
        return if (target == baseCanonical || target.path.startsWith(basePathWithSep)) target else null
    }

    suspend fun runLocalCommand(rawCommand: String): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        val cmd = rawCommand.trim()
        if (cmd.isEmpty()) return@withContext true to ""

        return@withContext when {
            cmd == "help" -> true to buildString {
                appendLine("CodePocket Terminal Commands:")
                appendLine("  help                  Show this command reference")
                appendLine("  sysinfo               Device, OS, ABI & APK build info")
                appendLine("  pwd / ls / cat <f>    Inspect sandboxed workspace files")
                appendLine("  mkdir <d> / touch <f> Create workspace folder or file")
                appendLine("  probe <host> [port]   Test live TCP reachability")
                appendLine("  ai <prompt>           Run coding prompt with AI assistant")
                appendLine("  download-apk          Save CodePocket-v1.0.apk to Downloads")
                appendLine("  clear                 Clear terminal scrollback")
                append("  <shell cmd>           Execute sandboxed POSIX command (e.g. uname -a, date, df -h)")
            }

            cmd == "sysinfo" -> true to buildString {
                appendLine("Device:  ${Build.MANUFACTURER} ${Build.MODEL}")
                appendLine("Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
                appendLine("ABIs:    ${Build.SUPPORTED_ABIS.joinToString(", ")}")
                appendLine("WorkDir: ${workspaceRoot.absolutePath}")
            }.trimEnd()

            cmd == "pwd" -> true to workspaceRoot.absolutePath

            cmd.startsWith("mkdir ") -> {
                val arg = cmd.removePrefix("mkdir ").trim()
                val target = resolveSafePath(arg)
                if (target == null) {
                    false to "Access denied: path escapes workspace."
                } else if (target.mkdirs() || target.exists()) {
                    true to "Created directory: ${target.name}"
                } else {
                    false to "Failed to create directory: $arg"
                }
            }

            cmd.startsWith("touch ") -> {
                val arg = cmd.removePrefix("touch ").trim()
                val target = resolveSafePath(arg)
                if (target == null) {
                    false to "Access denied: path escapes workspace."
                } else {
                    target.parentFile?.mkdirs()
                    if (!target.exists()) target.createNewFile()
                    true to "Touched file: ${target.name}"
                }
            }

            cmd.startsWith("cat ") -> {
                val arg = cmd.removePrefix("cat ").trim()
                val target = resolveSafePath(arg)
                if (target == null) {
                    false to "Access denied: path escapes workspace."
                } else if (!target.exists() || target.isDirectory) {
                    false to "File not found: $arg"
                } else {
                    true to target.readText().take(8000)
                }
            }

            else -> executeSandboxedShell(cmd)
        }
    }

    private fun executeSandboxedShell(cmd: String): Pair<Boolean, String> {
        return try {
            val process = ProcessBuilder("/system/bin/sh", "-c", cmd)
                .directory(workspaceRoot)
                .redirectErrorStream(true)
                .start()

            val finished = process.waitFor(5, TimeUnit.SECONDS)
            if (!finished) {
                process.destroyForcibly()
                return false to "Command timed out after 5s."
            }

            val output = process.inputStream.bufferedReader().use { it.readText() }
                .trimEnd()
                .take(12_000)
            val exitCode = process.exitValue()
            if (exitCode == 0) {
                true to (output.ifBlank { "(exit 0)" })
            } else {
                false to (output.ifBlank { "Exited with code $exitCode" })
            }
        } catch (e: Exception) {
            false to (e.localizedMessage ?: "Shell execution error")
        }
    }
}
