package com.naryzach.tailpulse.network

import com.naryzach.tailpulse.data.PveApiResponse
import com.naryzach.tailpulse.data.PveAptUpdateItem
import com.naryzach.tailpulse.data.PveAuthTicket
import com.naryzach.tailpulse.data.PveClusterNodeItem
import com.naryzach.tailpulse.data.PveClusterStatusItem
import com.naryzach.tailpulse.data.PveDiskItem
import com.naryzach.tailpulse.data.PveGuestItem
import com.naryzach.tailpulse.data.PveGuestNetworkInfo
import com.naryzach.tailpulse.data.PveLxcInterfaceItem
import com.naryzach.tailpulse.data.PveNetworkInterface
import com.naryzach.tailpulse.data.PveNodeStatus
import com.naryzach.tailpulse.data.PveQemuAgentInterfacesWrapper
import com.naryzach.tailpulse.data.PveServiceItem
import com.naryzach.tailpulse.data.PveShellTarget
import com.naryzach.tailpulse.data.PveStorageItem
import com.naryzach.tailpulse.data.PveTaskItem
import com.naryzach.tailpulse.data.PveTermProxyResponse
import com.naryzach.tailpulse.data.ServerNode
import com.naryzach.tailpulse.data.parseGuestConfigMetadata
import com.naryzach.tailpulse.data.parseLxcInterfacesToIps
import com.naryzach.tailpulse.data.parseQemuAgentInterfacesToIps
import com.naryzach.tailpulse.data.sanitizeProxmoxToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URLEncoder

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

    private fun getWsBaseUrl(server: ServerNode): String {
        val host = server.host.trim().removePrefix("https://").removePrefix("http://")
        return "wss://$host:${server.port}/api2/json"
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

    suspend fun getNodeStatusWithResolvedName(server: ServerNode): Result<Pair<PveNodeStatus, String>> = withContext(Dispatchers.IO) {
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
                Result.success(Pair(parsed.data, targetNode))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getNodeStatus(server: ServerNode): Result<PveNodeStatus> {
        return getNodeStatusWithResolvedName(server).map { it.first }
    }

    suspend fun getGuests(
        server: ServerNode,
        nodeNameOverride: String? = null
    ): Result<List<PveGuestItem>> = withContext(Dispatchers.IO) {
        try {
            val client = NetworkClientFactory.getClient(server.allowSelfSignedSsl)
            val targetNode = nodeNameOverride?.ifBlank { null } ?: server.pveNodeName.ifBlank { "pve" }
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

    suspend fun getAllGuestsNetworkInfo(
        server: ServerNode,
        nodeName: String,
        guests: List<PveGuestItem>
    ): Map<String, PveGuestNetworkInfo> = coroutineScope {
        val semaphore = Semaphore(6)
        guests.map { guest ->
            async(Dispatchers.IO) {
                semaphore.withPermit {
                    guest.guestKey to getGuestNetworkInfo(server, nodeName, guest)
                }
            }
        }.awaitAll().toMap()
    }

    suspend fun getGuestNetworkInfo(
        server: ServerNode,
        nodeName: String,
        guest: PveGuestItem
    ): PveGuestNetworkInfo = withContext(Dispatchers.IO) {
        val client = NetworkClientFactory.getClient(server.allowSelfSignedSsl)
        val authHeader = buildAuthHeader(server)
        val baseUrl = getBaseUrl(server)
        val guestType = if (guest.isLxc) "lxc" else "qemu"
        val isRunning = guest.status.equals("running", ignoreCase = true)

        // 1. Fetch static config for bridge, MAC, static IP fallback, ostype, onboot, agent
        var configInfo = PveGuestNetworkInfo()
        try {
            val configReq = Request.Builder()
                .url("$baseUrl/nodes/$nodeName/$guestType/${guest.vmid}/config")
                .addHeader("Authorization", authHeader)
                .get()
                .build()
            client.newCall(configReq).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (resp.isSuccessful && body.isNotBlank()) {
                    val parsed = json.decodeFromString<PveApiResponse<JsonObject>>(body)
                    configInfo = parseGuestConfigMetadata(parsed.data, guest.isLxc)
                }
            }
        } catch (_: Exception) {}

        // 2. If running, query live IP interfaces
        if (!isRunning) {
            return@withContext configInfo
        }

        var liveIps = emptyList<com.naryzach.tailpulse.data.PveGuestIpAddress>()
        var liveMac = ""
        var agentResponded: Boolean? = configInfo.hasGuestAgent

        if (guest.isLxc) {
            try {
                val ifReq = Request.Builder()
                    .url("$baseUrl/nodes/$nodeName/lxc/${guest.vmid}/interfaces")
                    .addHeader("Authorization", authHeader)
                    .get()
                    .build()
                client.newCall(ifReq).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (resp.isSuccessful && body.isNotBlank()) {
                        val parsed = json.decodeFromString<PveApiResponse<List<PveLxcInterfaceItem>>>(body)
                        val (ips, mac) = parseLxcInterfacesToIps(parsed.data)
                        liveIps = ips
                        liveMac = mac
                    }
                }
            } catch (_: Exception) {}
        } else {
            try {
                val agentReq = Request.Builder()
                    .url("$baseUrl/nodes/$nodeName/qemu/${guest.vmid}/agent/network-get-interfaces")
                    .addHeader("Authorization", authHeader)
                    .get()
                    .build()
                client.newCall(agentReq).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (resp.isSuccessful && body.isNotBlank()) {
                        val parsed = json.decodeFromString<PveApiResponse<PveQemuAgentInterfacesWrapper>>(body)
                        val (ips, mac) = parseQemuAgentInterfacesToIps(parsed.data.result)
                        liveIps = ips
                        liveMac = mac
                        agentResponded = true
                    } else {
                        agentResponded = false
                    }
                }
            } catch (_: Exception) {
                agentResponded = false
            }
        }

        // Merge live IPs first, then any static config IPs not already present
        val seen = mutableSetOf<String>()
        val mergedIps = buildList {
            for (ip in liveIps) {
                if (seen.add(ip.address)) add(ip)
            }
            for (ip in configInfo.ips) {
                if (seen.add(ip.address)) add(ip)
            }
        }

        configInfo.copy(
            ips = mergedIps,
            macAddress = liveMac.ifBlank { configInfo.macAddress },
            hasGuestAgent = if (guest.isLxc) null else agentResponded
        )
    }

    suspend fun getStoragePools(
        server: ServerNode,
        nodeNameOverride: String? = null
    ): Result<List<PveStorageItem>> = withContext(Dispatchers.IO) {
        try {
            val client = NetworkClientFactory.getClient(server.allowSelfSignedSsl)
            val targetNode = nodeNameOverride?.ifBlank { null } ?: server.pveNodeName.ifBlank { "pve" }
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

    suspend fun getNodeNetwork(
        server: ServerNode,
        nodeName: String
    ): Result<List<PveNetworkInterface>> = withContext(Dispatchers.IO) {
        try {
            val client = NetworkClientFactory.getClient(server.allowSelfSignedSsl)
            val request = Request.Builder()
                .url("${getBaseUrl(server)}/nodes/$nodeName/network")
                .addHeader("Authorization", buildAuthHeader(server))
                .get()
                .build()
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext Result.failure(Exception(formatError(response.code, body, response.message)))
                }
                val parsed = json.decodeFromString<PveApiResponse<List<PveNetworkInterface>>>(body)
                Result.success(parsed.data.sortedWith(compareByDescending<PveNetworkInterface> { it.cidr.isNotBlank() || it.address.isNotBlank() }.thenBy { it.iface }))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getNodeDisks(
        server: ServerNode,
        nodeName: String
    ): Result<List<PveDiskItem>> = withContext(Dispatchers.IO) {
        try {
            val client = NetworkClientFactory.getClient(server.allowSelfSignedSsl)
            val request = Request.Builder()
                .url("${getBaseUrl(server)}/nodes/$nodeName/disks/list")
                .addHeader("Authorization", buildAuthHeader(server))
                .get()
                .build()
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext Result.failure(Exception(formatError(response.code, body, response.message)))
                }
                val parsed = json.decodeFromString<PveApiResponse<List<PveDiskItem>>>(body)
                Result.success(parsed.data.sortedWith(compareByDescending<PveDiskItem> { it.size }.thenBy { it.devpath }))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getNodeServices(
        server: ServerNode,
        nodeName: String
    ): Result<List<PveServiceItem>> = withContext(Dispatchers.IO) {
        try {
            val client = NetworkClientFactory.getClient(server.allowSelfSignedSsl)
            val request = Request.Builder()
                .url("${getBaseUrl(server)}/nodes/$nodeName/services")
                .addHeader("Authorization", buildAuthHeader(server))
                .get()
                .build()
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext Result.failure(Exception(formatError(response.code, body, response.message)))
                }
                val parsed = json.decodeFromString<PveApiResponse<List<PveServiceItem>>>(body)
                Result.success(parsed.data.sortedBy { it.service.ifBlank { it.name } })
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getNodeTasks(
        server: ServerNode,
        nodeName: String,
        limit: Int = 15
    ): Result<List<PveTaskItem>> = withContext(Dispatchers.IO) {
        try {
            val client = NetworkClientFactory.getClient(server.allowSelfSignedSsl)
            val request = Request.Builder()
                .url("${getBaseUrl(server)}/nodes/$nodeName/tasks?limit=$limit")
                .addHeader("Authorization", buildAuthHeader(server))
                .get()
                .build()
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext Result.failure(Exception(formatError(response.code, body, response.message)))
                }
                val parsed = json.decodeFromString<PveApiResponse<List<PveTaskItem>>>(body)
                Result.success(parsed.data.sortedByDescending { it.starttime })
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getClusterStatus(server: ServerNode): Result<List<PveClusterStatusItem>> = withContext(Dispatchers.IO) {
        try {
            val client = NetworkClientFactory.getClient(server.allowSelfSignedSsl)
            val request = Request.Builder()
                .url("${getBaseUrl(server)}/cluster/status")
                .addHeader("Authorization", buildAuthHeader(server))
                .get()
                .build()
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext Result.failure(Exception(formatError(response.code, body, response.message)))
                }
                val parsed = json.decodeFromString<PveApiResponse<List<PveClusterStatusItem>>>(body)
                Result.success(parsed.data)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getAptUpdates(
        server: ServerNode,
        nodeName: String
    ): Result<List<PveAptUpdateItem>> = withContext(Dispatchers.IO) {
        try {
            val client = NetworkClientFactory.getClient(server.allowSelfSignedSsl)
            val request = Request.Builder()
                .url("${getBaseUrl(server)}/nodes/$nodeName/apt/update")
                .addHeader("Authorization", buildAuthHeader(server))
                .get()
                .build()
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext Result.failure(Exception(formatError(response.code, body, response.message)))
                }
                val parsed = json.decodeFromString<PveApiResponse<List<PveAptUpdateItem>>>(body)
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
        action: String, // start, stop, shutdown, reboot
        nodeNameOverride: String? = null
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val client = NetworkClientFactory.getClient(server.allowSelfSignedSsl)
            val targetNode = nodeNameOverride?.ifBlank { null } ?: server.pveNodeName.ifBlank { "pve" }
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

    suspend fun executeNodePowerAction(
        server: ServerNode,
        nodeName: String,
        command: String // reboot or shutdown
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val client = NetworkClientFactory.getClient(server.allowSelfSignedSsl)
            val url = "${getBaseUrl(server)}/nodes/$nodeName/status"
            val formBody = FormBody.Builder()
                .add("command", command)
                .build()
            val request = Request.Builder()
                .url(url)
                .addHeader("Authorization", buildAuthHeader(server))
                .post(formBody)
                .build()

            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) Result.success(true)
                else {
                    val errBody = response.body?.string().orEmpty()
                    Result.failure(Exception(formatError(response.code, errBody, "Node $command failed")))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Authenticates a Proxmox user (e.g. root@pam) via /access/ticket to obtain a
     * PVEAuthCookie ticket and CSRFPreventionToken required for native termproxy WebSocket shells.
     */
    suspend fun createAuthTicket(
        server: ServerNode,
        username: String,
        password: String,
        otp: String? = null
    ): Result<PveAuthTicket> = withContext(Dispatchers.IO) {
        try {
            val client = NetworkClientFactory.getClient(server.allowSelfSignedSsl)
            val normalizedUser = if (username.contains("@")) username.trim() else "${username.trim().ifBlank { "root" }}@pam"
            val formBuilder = FormBody.Builder()
                .add("username", normalizedUser)
                .add("password", password)
            if (!otp.isNullOrBlank()) {
                formBuilder.add("otp", otp.trim())
            }

            val request = Request.Builder()
                .url("${getBaseUrl(server)}/access/ticket")
                .post(formBuilder.build())
                .build()

            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        Exception(
                            if (response.code == 401) "Authentication failed. Check your Proxmox username (e.g. root@pam) and password."
                            else formatError(response.code, body, response.message)
                        )
                    )
                }
                val parsed = json.decodeFromString<PveApiResponse<PveAuthTicket>>(body)
                if (parsed.data.needTfa == 1 && parsed.data.ticket.isBlank()) {
                    return@withContext Result.failure(Exception("Two-Factor Authentication (2FA/OTP) code required."))
                }
                Result.success(parsed.data)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Requests a Proxmox xterm.js terminal proxy session (port + vncticket) for a node, LXC, or VM.
     */
    suspend fun createTermProxy(
        server: ServerNode,
        authTicket: PveAuthTicket,
        target: PveShellTarget
    ): Result<PveTermProxyResponse> = withContext(Dispatchers.IO) {
        try {
            val client = NetworkClientFactory.getClient(server.allowSelfSignedSsl)
            val path = when (target) {
                is PveShellTarget.HostNode -> "/nodes/${target.nodeName}/termproxy"
                is PveShellTarget.LxcContainer -> "/nodes/${target.nodeName}/lxc/${target.vmid}/termproxy"
                is PveShellTarget.QemuVm -> "/nodes/${target.nodeName}/qemu/${target.vmid}/termproxy"
            }

            val body = "".toRequestBody("application/x-www-form-urlencoded".toMediaType())
            val request = Request.Builder()
                .url("${getBaseUrl(server)}$path")
                .addHeader("Cookie", "PVEAuthCookie=${authTicket.ticket}")
                .addHeader("CSRFPreventionToken", authTicket.csrfToken)
                .post(body)
                .build()

            client.newCall(request).execute().use { response ->
                val respBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        Exception(
                            if (target is PveShellTarget.QemuVm && response.code == 500) {
                                "VM serial console unavailable. Add a Serial Port (serial0) to this VM in Proxmox Hardware settings to use terminal mode."
                            } else {
                                formatError(response.code, respBody, "Failed to start termproxy")
                            }
                        )
                    )
                }
                val parsed = json.decodeFromString<PveApiResponse<PveTermProxyResponse>>(respBody)
                Result.success(parsed.data)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun buildTermWebSocketRequest(
        server: ServerNode,
        authTicket: PveAuthTicket,
        target: PveShellTarget,
        proxy: PveTermProxyResponse
    ): Request {
        val path = when (target) {
            is PveShellTarget.HostNode -> "/nodes/${target.nodeName}/vncwebsocket"
            is PveShellTarget.LxcContainer -> "/nodes/${target.nodeName}/lxc/${target.vmid}/vncwebsocket"
            is PveShellTarget.QemuVm -> "/nodes/${target.nodeName}/qemu/${target.vmid}/vncwebsocket"
        }
        val encodedTicket = URLEncoder.encode(proxy.ticket, "UTF-8")
        val wsUrl = "${getWsBaseUrl(server)}$path?port=${proxy.portString}&vncticket=$encodedTicket"

        return Request.Builder()
            .url(wsUrl)
            .addHeader("Cookie", "PVEAuthCookie=${authTicket.ticket}")
            .addHeader("Sec-WebSocket-Protocol", "binary")
            .build()
    }
}
