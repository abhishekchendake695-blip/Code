package com.example.data.remote

import com.jcraft.jsch.ChannelExec
import com.jcraft.jsch.ChannelSftp
import com.jcraft.jsch.ChannelShell
import com.jcraft.jsch.JSch
import com.jcraft.jsch.Session
import java.io.ByteArrayInputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.nio.charset.StandardCharsets
import java.util.Properties
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class SshCredentials(
    val password: String = "",
    val privateKeyPem: String = "",
    val passphrase: String = ""
)

data class SftpFileItem(
    val name: String,
    val fullPath: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val permissions: String
)

class SshAndWebSocketManager(
    private val scope: CoroutineScope
) {
    private val credentialCache = ConcurrentHashMap<Long, SshCredentials>()
    private val wsClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .pingInterval(20, TimeUnit.SECONDS)
        .build()

    @Volatile
    private var activeWebSocket: WebSocket? = null

    @Volatile
    private var activeSshSession: Session? = null

    @Volatile
    private var activeSshShell: ChannelShell? = null

    @Volatile
    private var activeSshOut: OutputStream? = null

    fun saveRuntimeCredentials(envId: Long, credentials: SshCredentials) {
        credentialCache[envId] = credentials
    }

    fun hasCredentials(envId: Long): Boolean {
        val c = credentialCache[envId] ?: return false
        return c.password.isNotEmpty() || c.privateKeyPem.isNotBlank()
    }

    fun isWebSocketConnected(): Boolean = activeWebSocket != null

    fun isSshShellConnected(): Boolean = activeSshSession?.isConnected == true && activeSshShell?.isConnected == true

    suspend fun runSshCommand(
        envId: Long,
        host: String,
        port: Int,
        username: String,
        command: String
    ): Result<String> = withContext(Dispatchers.IO) {
        val cleanHost = host.trim()
        val cleanUser = username.trim().ifBlank { "root" }
        if (cleanHost.isBlank() || port !in 1..65535) {
            return@withContext Result.failure(IllegalArgumentException("Invalid SSH host or port."))
        }
        val creds = credentialCache[envId]
            ?: return@withContext Result.failure(IllegalStateException("SSH_AUTH_REQUIRED"))

        var session: Session? = null
        var channel: ChannelExec? = null
        try {
            session = openJschSession(cleanHost, port, cleanUser, creds)
            val hostKeyInfo = session.hostKey?.let { hk ->
                "Host ${hk.host} (${hk.type}) fingerprint: ${hk.getFingerPrint(JSch())}"
            }

            channel = (session.openChannel("exec") as ChannelExec).apply {
                setCommand(command)
                inputStream = null
            }

            val stdout = ByteArrayOutputStream()
            val stderr = ByteArrayOutputStream()
            channel.outputStream = null
            channel.setErrStream(stderr)
            val inputStream = channel.inputStream
            channel.connect(8000)

            val buffer = ByteArray(2048)
            val deadline = System.currentTimeMillis() + 15_000L
            while (System.currentTimeMillis() < deadline) {
                while (inputStream.available() > 0) {
                    val read = inputStream.read(buffer, 0, buffer.size)
                    if (read < 0) break
                    stdout.write(buffer, 0, read)
                }
                if (channel.isClosed) {
                    if (inputStream.available() > 0) continue
                    break
                }
                Thread.sleep(60)
            }

            val outStr = stdout.toString(StandardCharsets.UTF_8.name()).trimEnd()
            val errStr = stderr.toString(StandardCharsets.UTF_8.name()).trimEnd()
            val exitStatus = channel.exitStatus

            val combined = buildString {
                if (!hostKeyInfo.isNullOrBlank()) appendLine("[$hostKeyInfo]")
                if (outStr.isNotEmpty()) appendLine(outStr)
                if (errStr.isNotEmpty()) appendLine("[stderr] $errStr")
                if (outStr.isEmpty() && errStr.isEmpty()) append("(exit $exitStatus)")
            }.trimEnd()

            if (exitStatus == 0 || exitStatus == -1) {
                Result.success(combined.take(16_000))
            } else {
                Result.failure(IllegalStateException("SSH exit $exitStatus:\n$combined"))
            }
        } catch (e: Exception) {
            Result.failure(IllegalStateException(e.localizedMessage ?: "SSH2 connection failed."))
        } finally {
            runCatching { channel?.disconnect() }
            runCatching { session?.disconnect() }
        }
    }

    fun startInteractiveSshShell(
        envId: Long,
        host: String,
        port: Int,
        username: String,
        onLine: (text: String, isError: Boolean, isSuccess: Boolean) -> Unit,
        onStateChanged: (connected: Boolean) -> Unit
    ) {
        val creds = credentialCache[envId]
        if (creds == null) {
            onLine("SSH credentials required before opening live shell.", true, false)
            onStateChanged(false)
            return
        }

        disconnectAll()

        scope.launch(Dispatchers.IO) {
            try {
                val session = openJschSession(host.trim(), port, username.trim().ifBlank { "root" }, creds)
                val shell = session.openChannel("shell") as ChannelShell
                shell.setPty(true)
                shell.setPtyType("vt100")

                val outStream = shell.outputStream
                val inStream = shell.inputStream
                shell.connect(8000)

                activeSshSession = session
                activeSshShell = shell
                activeSshOut = outStream

                onStateChanged(true)
                onLine("SSH2 live shell connected to $username@$host:$port", false, true)

                val buf = ByteArray(2048)
                while (shell.isConnected && !shell.isClosed) {
                    val available = inStream.available()
                    if (available > 0) {
                        val read = inStream.read(buf, 0, minOf(buf.size, available))
                        if (read > 0) {
                            val chunk = stripAnsi(String(buf, 0, read, StandardCharsets.UTF_8))
                            if (chunk.isNotBlank()) {
                                onLine(chunk.trimEnd(), false, false)
                            }
                        }
                    } else {
                        Thread.sleep(60)
                    }
                }
            } catch (e: Exception) {
                onLine("SSH2 shell closed: ${e.localizedMessage ?: "Disconnected"}", true, false)
            } finally {
                disconnectSshShell()
                onStateChanged(false)
            }
        }
    }

    fun sendToInteractiveSshShell(command: String): Boolean {
        val out = activeSshOut ?: return false
        return try {
            scope.launch(Dispatchers.IO) {
                out.write((command + "\n").toByteArray(StandardCharsets.UTF_8))
                out.flush()
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    fun connectWebSocketTerminal(
        rawUrl: String,
        onLine: (text: String, isError: Boolean, isSuccess: Boolean) -> Unit,
        onStateChanged: (connected: Boolean) -> Unit
    ) {
        val wsUrl = toWebSocketUrl(rawUrl)
        if (wsUrl == null) {
            onLine("Invalid WebSocket URL. Use ws:// or wss:// (or http/https agent URL).", true, false)
            onStateChanged(false)
            return
        }

        disconnectAll()

        val req = Request.Builder().url(wsUrl).build()
        activeWebSocket = wsClient.newWebSocket(req, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                onStateChanged(true)
                onLine("WebSocket terminal connected -> $wsUrl", false, true)
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                val cleaned = stripAnsi(text).trimEnd()
                if (cleaned.isNotEmpty()) {
                    onLine(cleaned, false, false)
                }
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(1000, null)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                activeWebSocket = null
                onStateChanged(false)
                onLine("WebSocket closed ($code): ${reason.ifBlank { "Disconnected" }}", false, false)
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                activeWebSocket = null
                onStateChanged(false)
                onLine("WebSocket error: ${t.localizedMessage ?: "Connection failed"}", true, false)
            }
        })
    }

    fun sendToWebSocket(command: String): Boolean {
        val ws = activeWebSocket ?: return false
        return ws.send(command + "\n")
    }

    fun disconnectSshShell() {
        runCatching { activeSshOut?.close() }
        runCatching { activeSshShell?.disconnect() }
        runCatching { activeSshSession?.disconnect() }
        activeSshOut = null
        activeSshShell = null
        activeSshSession = null
    }

    fun disconnectAll() {
        disconnectSshShell()
        runCatching { activeWebSocket?.close(1000, "User disconnected") }
        activeWebSocket = null
    }

    suspend fun listSftpDirectory(
        envId: Long,
        host: String,
        port: Int,
        username: String,
        remoteDir: String
    ): Result<List<SftpFileItem>> = withContext(Dispatchers.IO) {
        val creds = credentialCache[envId]
            ?: return@withContext Result.failure(IllegalStateException("SSH_AUTH_REQUIRED"))
        var session: Session? = null
        var sftp: ChannelSftp? = null
        try {
            session = openJschSession(host.trim(), port, username.trim().ifBlank { "root" }, creds)
            sftp = (session.openChannel("sftp") as ChannelSftp).apply { connect(8000) }
            val cleanDir = remoteDir.trim().ifBlank { sftp.home ?: "/" }
            @Suppress("UNCHECKED_CAST")
            val entries = sftp.ls(cleanDir) as java.util.Vector<ChannelSftp.LsEntry>
            val items = entries
                .filter { it.filename != "." && it.filename != ".." }
                .map { entry ->
                    val sep = if (cleanDir.endsWith("/")) "" else "/"
                    SftpFileItem(
                        name = entry.filename,
                        fullPath = "$cleanDir$sep${entry.filename}",
                        isDirectory = entry.attrs.isDir,
                        sizeBytes = entry.attrs.size,
                        permissions = entry.attrs.permissionsString ?: ""
                    )
                }
                .sortedWith(compareBy<SftpFileItem>({ !it.isDirectory }, { it.name.lowercase() }))
            Result.success(items)
        } catch (e: Exception) {
            Result.failure(IllegalStateException(e.localizedMessage ?: "SFTP listing failed."))
        } finally {
            runCatching { sftp?.disconnect() }
            runCatching { session?.disconnect() }
        }
    }

    suspend fun readSftpFile(
        envId: Long,
        host: String,
        port: Int,
        username: String,
        remoteFilePath: String
    ): Result<String> = withContext(Dispatchers.IO) {
        val creds = credentialCache[envId]
            ?: return@withContext Result.failure(IllegalStateException("SSH_AUTH_REQUIRED"))
        var session: Session? = null
        var sftp: ChannelSftp? = null
        try {
            session = openJschSession(host.trim(), port, username.trim().ifBlank { "root" }, creds)
            sftp = (session.openChannel("sftp") as ChannelSftp).apply { connect(8000) }
            val out = ByteArrayOutputStream()
            sftp.get(remoteFilePath, out)
            Result.success(out.toString(StandardCharsets.UTF_8.name()).take(200_000))
        } catch (e: Exception) {
            Result.failure(IllegalStateException(e.localizedMessage ?: "SFTP download failed."))
        } finally {
            runCatching { sftp?.disconnect() }
            runCatching { session?.disconnect() }
        }
    }

    suspend fun writeSftpFile(
        envId: Long,
        host: String,
        port: Int,
        username: String,
        remoteFilePath: String,
        content: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val creds = credentialCache[envId]
            ?: return@withContext Result.failure(IllegalStateException("SSH_AUTH_REQUIRED"))
        var session: Session? = null
        var sftp: ChannelSftp? = null
        try {
            session = openJschSession(host.trim(), port, username.trim().ifBlank { "root" }, creds)
            sftp = (session.openChannel("sftp") as ChannelSftp).apply { connect(8000) }
            val input = ByteArrayInputStream(content.toByteArray(StandardCharsets.UTF_8))
            sftp.put(input, remoteFilePath, ChannelSftp.OVERWRITE)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(IllegalStateException(e.localizedMessage ?: "SFTP upload failed."))
        } finally {
            runCatching { sftp?.disconnect() }
            runCatching { session?.disconnect() }
        }
    }

    private fun openJschSession(
        host: String,
        port: Int,
        username: String,
        creds: SshCredentials
    ): Session {
        val jsch = JSch()
        if (creds.privateKeyPem.isNotBlank()) {
            val keyBytes = creds.privateKeyPem.trim().toByteArray(StandardCharsets.UTF_8)
            val passBytes = if (creds.passphrase.isNotEmpty()) {
                creds.passphrase.toByteArray(StandardCharsets.UTF_8)
            } else null
            jsch.addIdentity("codepocket_runtime_key", keyBytes, null, passBytes)
        }
        val session = jsch.getSession(username, host, port)
        if (creds.password.isNotEmpty()) {
            session.setPassword(creds.password)
        }
        val config = Properties().apply {
            put("StrictHostKeyChecking", "no")
            put("PreferredAuthentications", "publickey,password,keyboard-interactive")
        }
        session.setConfig(config)
        session.connect(8000)
        return session
    }

    private fun toWebSocketUrl(raw: String): String? {
        val trimmed = raw.trim().trimEnd('/')
        return when {
            trimmed.startsWith("wss://") || trimmed.startsWith("ws://") -> trimmed
            trimmed.startsWith("https://") -> "wss://" + trimmed.removePrefix("https://") + "/ws/terminal"
            trimmed.startsWith("http://") -> "ws://" + trimmed.removePrefix("http://") + "/ws/terminal"
            else -> null
        }
    }

    private fun stripAnsi(input: String): String =
        input.replace(Regex("\u001B\\[[;\\d]*[ -/]*[@-~]"), "")
}
