package com.naryzach.tailpulse.network

import com.naryzach.tailpulse.data.PveApiResponse
import com.naryzach.tailpulse.data.PveGuestItem
import com.naryzach.tailpulse.data.PveNodeStatus
import com.naryzach.tailpulse.data.PveStorageItem
import com.naryzach.tailpulse.data.ServerNode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

class ProxmoxService {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    private fun buildAuthHeader(server: ServerNode): String {
        return "PVEAPIToken=${server.tokenUser}=${server.tokenSecret}"
    }

    private fun getBaseUrl(server: ServerNode): String {
        val host = server.host.trim().removePrefix("https://").removePrefix("http://")
        return "https://$host:${server.port}/api2/json"
    }

    suspend fun getNodeStatus(server: ServerNode): Result<PveNodeStatus> = withContext(Dispatchers.IO) {
        try {
            val client = NetworkClientFactory.getClient(server.allowSelfSignedSsl)
            val url = "${getBaseUrl(server)}/nodes/${server.pveNodeName}/status"
            val request = Request.Builder()
                .url(url)
                .addHeader("Authorization", buildAuthHeader(server))
                .get()
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(Exception("HTTP ${response.code}: ${response.message}"))
                }
                val body = response.body?.string() ?: return@withContext Result.failure(Exception("Empty body"))
                val parsed = json.decodeFromString<PveApiResponse<PveNodeStatus>>(body)
                Result.success(parsed.data)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getGuests(server: ServerNode): Result<List<PveGuestItem>> = withContext(Dispatchers.IO) {
        try {
            val client = NetworkClientFactory.getClient(server.allowSelfSignedSsl)
            val qemuUrl = "${getBaseUrl(server)}/nodes/${server.pveNodeName}/qemu"
            val lxcUrl = "${getBaseUrl(server)}/nodes/${server.pveNodeName}/lxc"

            val guests = mutableListOf<PveGuestItem>()

            // Fetch VMs
            val qemuRequest = Request.Builder()
                .url(qemuUrl)
                .addHeader("Authorization", buildAuthHeader(server))
                .get()
                .build()
            client.newCall(qemuRequest).execute().use { response ->
                if (response.isSuccessful) {
                    val body = response.body?.string().orEmpty()
                    val parsed = json.decodeFromString<PveApiResponse<List<PveGuestItem>>>(body)
                    parsed.data.forEach { it.isLxc = false; guests.add(it) }
                }
            }

            // Fetch Containers
            val lxcRequest = Request.Builder()
                .url(lxcUrl)
                .addHeader("Authorization", buildAuthHeader(server))
                .get()
                .build()
            client.newCall(lxcRequest).execute().use { response ->
                if (response.isSuccessful) {
                    val body = response.body?.string().orEmpty()
                    val parsed = json.decodeFromString<PveApiResponse<List<PveGuestItem>>>(body)
                    parsed.data.forEach { it.isLxc = true; guests.add(it) }
                }
            }

            Result.success(guests.sortedBy { it.vmid })
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getStoragePools(server: ServerNode): Result<List<PveStorageItem>> = withContext(Dispatchers.IO) {
        try {
            val client = NetworkClientFactory.getClient(server.allowSelfSignedSsl)
            val url = "${getBaseUrl(server)}/nodes/${server.pveNodeName}/storage"
            val request = Request.Builder()
                .url(url)
                .addHeader("Authorization", buildAuthHeader(server))
                .get()
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(Exception("HTTP ${response.code}"))
                }
                val body = response.body?.string().orEmpty()
                val parsed = json.decodeFromString<PveApiResponse<List<PveStorageItem>>>(body)
                Result.success(parsed.data)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun executeGuestAction(
        server: ServerNode,
        vmid: Int,
        isLxc: Boolean,
        action: String // start, stop, shutdown, reboot
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val client = NetworkClientFactory.getClient(server.allowSelfSignedSsl)
            val guestType = if (isLxc) "lxc" else "qemu"
            val url = "${getBaseUrl(server)}/nodes/${server.pveNodeName}/$guestType/$vmid/status/$action"

            val body = "".toRequestBody("application/x-www-form-urlencoded".toMediaType())
            val request = Request.Builder()
                .url(url)
                .addHeader("Authorization", buildAuthHeader(server))
                .post(body)
                .build()

            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) Result.success(true)
                else Result.failure(Exception("Action $action failed: HTTP ${response.code}"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
