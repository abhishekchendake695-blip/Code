package com.example.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class ApiTestResponse(
    val statusCode: Int,
    val statusMessage: String,
    val latencyMs: Long,
    val headersSummary: String,
    val bodyPretty: String,
    val isSuccess: Boolean
)

class ApiTesterClient {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    suspend fun executeRequest(
        method: String,
        rawUrl: String,
        headersText: String,
        bodyText: String
    ): Result<ApiTestResponse> = withContext(Dispatchers.IO) {
        val url = rawUrl.trim()
        if (!url.startsWith("https://") && !url.startsWith("http://")) {
            return@withContext Result.failure(IllegalArgumentException("Enter a valid http:// or https:// URL."))
        }

        val upperMethod = method.trim().uppercase().ifBlank { "GET" }
        val startMs = System.currentTimeMillis()

        try {
            val reqBuilder = Request.Builder().url(url)

            headersText.lines().forEach { line ->
                val idx = line.indexOf(':')
                if (idx > 0) {
                    val name = line.substring(0, idx).trim()
                    val value = line.substring(idx + 1).trim()
                    if (name.isNotEmpty()) {
                        reqBuilder.header(name, value)
                    }
                }
            }

            val mediaType = "application/json; charset=utf-8".toMediaType()
            val reqBody = if (upperMethod in listOf("POST", "PUT", "PATCH", "DELETE") && bodyText.isNotBlank()) {
                bodyText.toRequestBody(mediaType)
            } else if (upperMethod in listOf("POST", "PUT", "PATCH")) {
                "{}".toRequestBody(mediaType)
            } else null

            reqBuilder.method(upperMethod, reqBody)

            client.newCall(reqBuilder.build()).execute().use { resp ->
                val elapsed = System.currentTimeMillis() - startMs
                val rawBody = resp.body?.string().orEmpty()
                val prettyBody = tryPrettyPrintJson(rawBody)
                val headersOut = resp.headers.names().take(12).joinToString("\n") { h ->
                    "$h: ${resp.headers[h].orEmpty()}"
                }
                Result.success(
                    ApiTestResponse(
                        statusCode = resp.code,
                        statusMessage = resp.message,
                        latencyMs = elapsed,
                        headersSummary = headersOut,
                        bodyPretty = prettyBody.take(24_000),
                        isSuccess = resp.isSuccessful
                    )
                )
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun tryPrettyPrintJson(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return "(empty response body)"
        return try {
            when {
                trimmed.startsWith("{") -> JSONObject(trimmed).toString(2)
                trimmed.startsWith("[") -> JSONArray(trimmed).toString(2)
                else -> raw
            }
        } catch (_: Exception) {
            raw
        }
    }
}
