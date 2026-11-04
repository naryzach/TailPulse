package com.naryzach.tailpulse.network

import com.naryzach.tailpulse.data.PulseMetrics
import com.naryzach.tailpulse.data.ServerNode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.Request

class PulseAgentService {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    suspend fun fetchMetrics(server: ServerNode): Result<Pair<PulseMetrics, Long>> = withContext(Dispatchers.IO) {
        val startTime = System.currentTimeMillis()
        try {
            val client = NetworkClientFactory.getClient(server.allowSelfSignedSsl)
            val host = server.host.trim().removePrefix("http://").removePrefix("https://")
            val url = "http://$host:${server.port}/metrics"

            val request = Request.Builder()
                .url(url)
                .get()
                .build()

            client.newCall(request).execute().use { response ->
                val durationMs = System.currentTimeMillis() - startTime
                if (!response.isSuccessful) {
                    return@withContext Result.failure(Exception("HTTP ${response.code}: ${response.message}"))
                }
                val body = response.body?.string().orEmpty()
                val metrics = json.decodeFromString<PulseMetrics>(body)
                Result.success(Pair(metrics, durationMs))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun ping(server: ServerNode): Result<Long> = withContext(Dispatchers.IO) {
        val startTime = System.currentTimeMillis()
        try {
            val client = NetworkClientFactory.getClient(server.allowSelfSignedSsl)
            val host = server.host.trim().removePrefix("http://").removePrefix("https://")
            val url = "http://$host:${server.port}/ping"

            val request = Request.Builder()
                .url(url)
                .get()
                .build()

            client.newCall(request).execute().use { response ->
                val durationMs = System.currentTimeMillis() - startTime
                if (response.isSuccessful) {
                    Result.success(durationMs)
                } else {
                    Result.failure(Exception("Ping HTTP ${response.code}"))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
