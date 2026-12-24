package com.naryzach.tailpulse.network

import com.naryzach.tailpulse.data.PulseMetrics
import com.naryzach.tailpulse.data.ServerNode
import com.naryzach.tailpulse.data.addressAndPort
import kotlinx.coroutines.CancellationException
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

    /** The numbers, and how many milliseconds the answer took. */
    suspend fun fetchMetrics(server: ServerNode): Result<Pair<PulseMetrics, Long>> = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder().url("http://${server.addressAndPort}/metrics").build()
            val start = System.nanoTime()
            NetworkClientFactory.standardClient.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                val durationMs = ((System.nanoTime() - start) / 1_000_000).coerceAtLeast(1)
                if (!response.isSuccessful) {
                    throw ServerException("The agent on ${server.addressAndPort} reports an error (HTTP ${response.code}).", response.code)
                }
                Result.success(json.decodeFromString<PulseMetrics>(body) to durationMs)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(explain(e, server))
        }
    }
}
