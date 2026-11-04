package com.naryzach.tailpulse.network

import com.naryzach.tailpulse.data.PveApiResponse
import com.naryzach.tailpulse.data.PveClusterNodeItem
import com.naryzach.tailpulse.data.PveGuestItem
import com.naryzach.tailpulse.data.PveNodeStatus
import com.naryzach.tailpulse.data.PveStorageItem
import com.naryzach.tailpulse.data.ServerNode
import com.naryzach.tailpulse.data.sanitizeProxmoxToken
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
        val (user, secret) = sanitizeProxmoxToken(server.tokenUser, server.tokenSecret)
        return "PVEAPIToken=$user=$secret"
    }

    private fun getBaseUrl(server: ServerNode): String {
        val host = server.host.trim().removePrefix("https://").removePrefix("http://")
        return "https://$host:${server.port}/api2/json"
    }

    private fun formatError(code: Int, rawBody: String, fallbackMsg: String): String {
        val bodyLower = rawBody.lowercase()
        return when {
            code == 403 || bodyLower.contains("permission check") -> {
                "HTTP 403: Permission check failed. In Proxmox VE (Datacenter → API Tokens), re-create token with 'Privilege Separation' UNCHECKED, or grant Administrator role on '/'."
            }
            code == 401 || bodyLower.contains("authentication failed") -> {
                "HTTP 401: Unauthorized. Verify your Token ID (e.g. root@pam!tailpulse) and Secret UUID."
            }
            code == 404 || bodyLower.contains("no such node") -> {
                "HTTP 404: Node name not found on Proxmox cluster."
            }
            rawBody.isNotBlank() -> "HTTP $code: $rawBody"
            else -> "HTTP $code: $fallbackMsg"
        }
    }

    suspend fun getClusterNodes(server: ServerNode): Result<List<PveClusterNodeItem>> = withContext(Dispatchers.IO) {
        try {
            val client = NetworkClientFactory.getClient(server.allowSelfSignedSsl)
            val url = "${getBaseUrl(server)}/nodes"
            val request = Request.Builder()
                .url(url)
                .addHeader("Authorization", buildAuthHeader(server))
                .get()
                .build()

            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext Result.failure(Exception(formatError(response.code, body, response.message)))
                }
                val parsed = json.decodeFromString<PveApiResponse<List<PveClusterNodeItem>>>(body)
                Result.success(parsed.data)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getNodeStatus(server: ServerNode): Result<PveNodeStatus> = withContext(Dispatchers.IO) {
        try {
            val client = NetworkClientFactory.getClient(server.allowSelfSignedSsl)
            var targetNode = server.pveNodeName.ifBlank { "pve" }
            var url = "${getBaseUrl(server)}/nodes/$targetNode/status"

            var request = Request.Builder()
                .url(url)
                .addHeader("Authorization", buildAuthHeader(server))
                .get()
                .build()

            var response = client.newCall(request).execute()
            var body = response.body?.string().orEmpty()

            // If node name wasn't found (e.g. default 'pve' doesn't match), query cluster nodes list
            if (response.code == 404 || body.contains("no such node", ignoreCase = true)) {
                response.close()
                val nodesRes = getClusterNodes(server)
                val firstNode = nodesRes.getOrNull()?.firstOrNull()?.node
                if (!firstNode.isNullOrBlank()) {
                    targetNode = firstNode
                    url = "${getBaseUrl(server)}/nodes/$targetNode/status"
                    request = Request.Builder()
                        .url(url)
                        .addHeader("Authorization", buildAuthHeader(server))
                        .get()
                        .build()
                    response = client.newCall(request).execute()
                    body = response.body?.string().orEmpty()
                }
            }

            response.use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(Exception(formatError(resp.code, body, resp.message)))
                }
                if (body.isBlank()) return@withContext Result.failure(Exception("Empty response body from Proxmox"))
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
            val targetNode = server.pveNodeName.ifBlank { "pve" }
            val qemuUrl = "${getBaseUrl(server)}/nodes/$targetNode/qemu"
            val lxcUrl = "${getBaseUrl(server)}/nodes/$targetNode/lxc"

            val guests = mutableListOf<PveGuestItem>()

            // Fetch VMs
            val qemuRequest = Request.Builder()
                .url(qemuUrl)
                .addHeader("Authorization", buildAuthHeader(server))
                .get()
                .build()
            client.newCall(qemuRequest).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (response.isSuccessful && body.isNotBlank()) {
                    try {
                        val parsed = json.decodeFromString<PveApiResponse<List<PveGuestItem>>>(body)
                        parsed.data.forEach { it.isLxc = false; guests.add(it) }
                    } catch (_: Exception) {}
                }
            }

            // Fetch Containers
            val lxcRequest = Request.Builder()
                .url(lxcUrl)
                .addHeader("Authorization", buildAuthHeader(server))
                .get()
                .build()
            client.newCall(lxcRequest).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (response.isSuccessful && body.isNotBlank()) {
                    try {
                        val parsed = json.decodeFromString<PveApiResponse<List<PveGuestItem>>>(body)
                        parsed.data.forEach { it.isLxc = true; guests.add(it) }
                    } catch (_: Exception) {}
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
            val targetNode = server.pveNodeName.ifBlank { "pve" }
            val url = "${getBaseUrl(server)}/nodes/$targetNode/storage"
            val request = Request.Builder()
                .url(url)
                .addHeader("Authorization", buildAuthHeader(server))
                .get()
                .build()

            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext Result.failure(Exception(formatError(response.code, body, response.message)))
                }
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
            val targetNode = server.pveNodeName.ifBlank { "pve" }
            val guestType = if (isLxc) "lxc" else "qemu"
            val url = "${getBaseUrl(server)}/nodes/$targetNode/$guestType/$vmid/status/$action"

            val body = "".toRequestBody("application/x-www-form-urlencoded".toMediaType())
            val request = Request.Builder()
                .url(url)
                .addHeader("Authorization", buildAuthHeader(server))
                .post(body)
                .build()

            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) Result.success(true)
                else {
                    val errBody = response.body?.string().orEmpty()
                    Result.failure(Exception(formatError(response.code, errBody, "Action $action failed")))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
