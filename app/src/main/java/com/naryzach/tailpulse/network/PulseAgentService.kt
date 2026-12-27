package com.naryzach.tailpulse.network

import com.naryzach.tailpulse.data.PulseMetrics
import com.naryzach.tailpulse.data.ServerNode
import com.naryzach.tailpulse.data.addressAndPort
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.Request
import java.util.concurrent.TimeUnit

class PulseAgentService {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    private val probeClient by lazy {
        NetworkClientFactory.standardClient.newBuilder()
            .connectTimeout(1500, TimeUnit.MILLISECONDS)
            .readTimeout(2500, TimeUnit.MILLISECONDS)
            .callTimeout(3500, TimeUnit.MILLISECONDS)
            .build()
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

    /** Best-effort sidecar agent check (e.g. for GPU & HBA sensors on a Proxmox host). Returns null if unavailable. */
    suspend fun fetchOptionalMetrics(address: String, port: Int = 9190): PulseMetrics? = withContext(Dispatchers.IO) {
        try {
            val host = if (address.contains(':') && !address.startsWith('[')) "[$address]" else address
            val request = Request.Builder().url("http://$host:$port/metrics").build()
            probeClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext null
                val body = response.body?.string().orEmpty()
                if (body.isBlank()) null else json.decodeFromString<PulseMetrics>(body)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }
}
