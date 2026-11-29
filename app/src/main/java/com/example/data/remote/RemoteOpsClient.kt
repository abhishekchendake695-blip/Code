package com.example.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.TimeUnit

data class HostProbeResult(
    val reachable: Boolean,
    val latencyMs: Long,
    val diagnosticMessage: String
)

class RemoteOpsClient {
    private val client = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    suspend fun probeServer(host: String, port: Int, agentApiUrl: String): HostProbeResult = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()

        // 1. Check Agent HTTP endpoint if configured
        val cleanUrl = agentApiUrl.trim().trimEnd('/')
        if (cleanUrl.startsWith("https://") || cleanUrl.startsWith("http://")) {
            val probeUrl = if (cleanUrl.endsWith("/health") || cleanUrl.endsWith("/_ping")) {
                cleanUrl
            } else {
                "$cleanUrl/health"
            }
            val httpOutcome = runCatching {
                val req = Request.Builder().url(probeUrl).get().build()
                client.newCall(req).execute().use { resp ->
                    HostProbeResult(
                        reachable = resp.isSuccessful,
                        latencyMs = System.currentTimeMillis() - start,
                        diagnosticMessage = "Agent HTTP ${resp.code} at $probeUrl"
                    )
                }
            }.getOrNull()
            if (httpOutcome != null && httpOutcome.reachable) {
                return@withContext httpOutcome
            }
        }

        // 2. Fall back to TCP socket check on SSH host:port
        val cleanHost = host.trim()
        if (cleanHost.isBlank() || port !in 1..65535) {
            return@withContext HostProbeResult(
                reachable = false,
                latencyMs = 0L,
                diagnosticMessage = "Invalid host or SSH port"
            )
        }

        return@withContext try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(cleanHost, port), 3000)
            }
            HostProbeResult(
                reachable = true,
                latencyMs = System.currentTimeMillis() - start,
                diagnosticMessage = "TCP handshake succeeded on $cleanHost:$port"
            )
        } catch (e: Exception) {
            HostProbeResult(
                reachable = false,
                latencyMs = System.currentTimeMillis() - start,
                diagnosticMessage = e.localizedMessage ?: "Connection refused / timed out on $cleanHost:$port"
            )
        }
    }

    suspend fun executeRemoteCommand(agentApiUrl: String, command: String): Result<String> = withContext(Dispatchers.IO) {
        val cleanUrl = agentApiUrl.trim().trimEnd('/')
        if (!cleanUrl.startsWith("https://") && !cleanUrl.startsWith("http://")) {
            return@withContext Result.failure(
                IllegalStateException("No HTTP/HTTPS Remote Agent URL configured for this container.")
            )
        }
        try {
            val body = JSONObject().apply {
                put("command", command)
            }.toString().toRequestBody("application/json".toMediaType())

            val req = Request.Builder()
                .url("$cleanUrl/exec")
                .post(body)
                .build()

            client.newCall(req).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                if (resp.isSuccessful) {
                    Result.success(text.ifBlank { "Command executed (HTTP ${resp.code})." })
                } else {
                    Result.failure(IllegalStateException("Agent HTTP ${resp.code}: ${text.take(160)}"))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
