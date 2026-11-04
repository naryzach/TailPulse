package com.naryzach.tailpulse.network

import com.naryzach.tailpulse.data.TailscaleDevice
import com.naryzach.tailpulse.data.TailscaleDevicesResponse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.Credentials
import okhttp3.Request

class TailscaleService {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    suspend fun fetchTailnetDevices(apiKey: String, tailnet: String): Result<List<TailscaleDevice>> = withContext(Dispatchers.IO) {
        val sanitizedKey = apiKey.trim().trim('"', '\'')
        if (sanitizedKey.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Tailscale API key is required."))
        }

        val primaryTailnet = tailnet.trim().trim('"', '\'').ifBlank { "-" }
        val candidateTailnets = buildList {
            add(primaryTailnet)
            if (primaryTailnet != "-") {
                if (primaryTailnet.endsWith(".ts.net")) {
                    add(primaryTailnet.removeSuffix(".ts.net"))
                } else {
                    add("$primaryTailnet.ts.net")
                }
                add("-")
            }
        }.distinct()

        val client = NetworkClientFactory.standardClient
        var lastError: Exception? = null

        for (candidate in candidateTailnets) {
            // Correct Tailscale REST API v2 path is /api/v2/tailnet/{tailnet}/devices
            val url = "https://api.tailscale.com/api/v2/tailnet/$candidate/devices"

            // 1. Try Bearer token
            val bearerReq = Request.Builder()
                .url(url)
                .addHeader("Authorization", "Bearer $sanitizedKey")
                .get()
                .build()

            try {
                client.newCall(bearerReq).execute().use { response ->
                    if (response.isSuccessful) {
                        val body = response.body?.string().orEmpty()
                        val parsed = json.decodeFromString<TailscaleDevicesResponse>(body)
                        return@withContext Result.success(parsed.devices)
                    } else if (response.code == 401) {
                        // 2. Tailscale API key can also authenticate via HTTP Basic (key as username, blank password)
                        val basicReq = Request.Builder()
                            .url(url)
                            .addHeader("Authorization", Credentials.basic(sanitizedKey, ""))
                            .get()
                            .build()

                        client.newCall(basicReq).execute().use { basicResp ->
                            if (basicResp.isSuccessful) {
                                val body = basicResp.body?.string().orEmpty()
                                val parsed = json.decodeFromString<TailscaleDevicesResponse>(body)
                                return@withContext Result.success(parsed.devices)
                            }
                        }
                        lastError = Exception("Tailscale API HTTP 401: Unauthorized. Please verify your API Key.")
                    } else if (response.code == 404) {
                        lastError = Exception("Tailscale API HTTP 404: Tailnet '$candidate' not found.")
                    } else {
                        val snippet = response.body?.string()?.take(150)
                        lastError = Exception("Tailscale API HTTP ${response.code}: ${response.message}${if (!snippet.isNullOrBlank()) " ($snippet)" else ""}")
                    }
                }
            } catch (e: Exception) {
                lastError = e
            }
        }

        Result.failure(lastError ?: Exception("Unable to discover devices from Tailscale API."))
    }
}
