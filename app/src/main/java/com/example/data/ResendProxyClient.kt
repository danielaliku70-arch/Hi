package com.example.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.URI
import java.util.concurrent.TimeUnit

data class ProxyCheckResult(
    val reachable: Boolean,
    val statusCode: Int,
    val message: String
)

/**
 * Communicates strictly with a server-side Resend Edge Function / Cloud Function proxy URL.
 * Never embeds or accepts raw Resend API keys inside the Android client APK.
 */
object ResendProxyClient {
    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    internal fun validateHttpsUrl(rawUrl: String): Result<String> {
        val trimmed = rawUrl.trim()
        if (trimmed.isBlank()) {
            return Result.failure(IllegalArgumentException("No server-side proxy URL configured."))
        }
        return try {
            val uri = URI(trimmed)
            if (!uri.scheme.equals("https", ignoreCase = true)) {
                return Result.failure(IllegalArgumentException("URL must use HTTPS."))
            }
            if (!uri.userInfo.isNullOrBlank()) {
                return Result.failure(IllegalArgumentException("Credentials in URLs are not allowed."))
            }
            val rawHost = uri.host?.lowercase() ?: return Result.failure(
                IllegalArgumentException("URL is missing a valid hostname.")
            )
            val host = rawHost.removePrefix("[").removeSuffix("]")
            val blockedHosts = setOf(
                "localhost",
                "127.0.0.1",
                "0.0.0.0",
                "::1",
                "169.254.169.254",
                "metadata.google.internal"
            )
            val isPrivateV4 = host.startsWith("10.") ||
                host.startsWith("127.") ||
                host.startsWith("169.254.") ||
                host.startsWith("192.168.") ||
                (host.startsWith("172.") && run {
                    val secondOctet = host.split(".").getOrNull(1)?.toIntOrNull()
                    secondOctet != null && secondOctet in 16..31
                })
            val isPrivateV6 = host.startsWith("fc") || host.startsWith("fd") || host.startsWith("fe80:")
            if (host in blockedHosts || host.endsWith(".localhost") || isPrivateV4 || isPrivateV6) {
                return Result.failure(IllegalArgumentException("Private, loopback, or metadata endpoints are not allowed."))
            }
            Result.success(trimmed)
        } catch (e: Exception) {
            Result.failure(IllegalArgumentException("Invalid HTTPS URL: ${e.localizedMessage}"))
        }
    }

    suspend fun testConnectivity(proxyUrl: String): ProxyCheckResult = withContext(Dispatchers.IO) {
        val validated = validateHttpsUrl(proxyUrl)
            .getOrElse { return@withContext ProxyCheckResult(false, 0, it.message ?: "Invalid URL") }

        try {
            val request = Request.Builder()
                .url(validated)
                .head()
                .build()
            client.newCall(request).execute().use { response ->
                val isHeadBlockedButAlive = response.code == 405
                val reachable = response.isSuccessful || isHeadBlockedButAlive
                ProxyCheckResult(
                    reachable = reachable,
                    statusCode = response.code,
                    message = when {
                        response.isSuccessful -> "Connected (HTTP ${response.code})"
                        isHeadBlockedButAlive -> "Endpoint reachable (HTTP 405 — HEAD disabled; verify POST handler)."
                        response.code in 300..399 -> "Blocked redirect response (HTTP ${response.code}). Use the final HTTPS endpoint directly."
                        else -> "Endpoint returned HTTP ${response.code}."
                    }
                )
            }
        } catch (e: Exception) {
            ProxyCheckResult(false, 0, "Connection failed: ${e.localizedMessage ?: "Network error"}")
        }
    }

    suspend fun sendViaProxy(
        proxyUrl: String,
        bearerToken: String,
        senderName: String,
        senderEmail: String,
        recipientEmail: String,
        subject: String,
        body: String
    ): Result<String> = withContext(Dispatchers.IO) {
        val validated = validateHttpsUrl(proxyUrl).getOrElse { return@withContext Result.failure(it) }
        try {
            val payload = JSONObject().apply {
                put("from", "$senderName <$senderEmail>")
                put("to", recipientEmail)
                put("subject", subject)
                put("text", body)
            }.toString()

            val request = Request.Builder()
                .url(validated)
                .addHeader("Authorization", "Bearer $bearerToken")
                .addHeader("Content-Type", "application/json")
                .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()

            client.newCall(request).execute().use { response ->
                val responseBody = response.body?.string().orEmpty().take(300)
                if (response.isSuccessful) {
                    Result.success("Delivered via proxy (HTTP ${response.code})")
                } else {
                    Result.failure(Exception("Proxy error HTTP ${response.code}: $responseBody"))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
