package com.naryzach.tailpulse.network

import com.naryzach.tailpulse.data.TailscaleDevice
import com.naryzach.tailpulse.data.TailscaleDevicesResponse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.Request

class TailscaleService {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    suspend fun fetchTailnetDevices(apiKey: String, tailnet: String): Result<List<TailscaleDevice>> = withContext(Dispatchers.IO) {
        if (apiKey.isBlank() || tailnet.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Tailscale API key and Tailnet name are required."))
        }

        try {
            val client = NetworkClientFactory.standardClient
            val cleanTailnet = tailnet.trim().removeSuffix(".ts.net")
            val url = "https://api.tailscale.com/v2/tailnet/$cleanTailnet/devices"

            val request = Request.Builder()
                .url(url)
                .addHeader("Authorization", "Bearer $apiKey")
                .get()
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(Exception("Tailscale API HTTP ${response.code}: ${response.message}"))
                }
                val body = response.body?.string().orEmpty()
                val parsed = json.decodeFromString<TailscaleDevicesResponse>(body)
                Result.success(parsed.devices)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
