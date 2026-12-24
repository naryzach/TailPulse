package com.naryzach.tailpulse.network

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
import com.naryzach.tailpulse.data.addressAndPort
import com.naryzach.tailpulse.data.parseGuestConfigMetadata
import com.naryzach.tailpulse.data.parseLxcInterfacesToIps
import com.naryzach.tailpulse.data.parseQemuAgentInterfacesToIps
import com.naryzach.tailpulse.data.sanitizeProxmoxToken
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonObject
import okhttp3.FormBody
import okhttp3.Request
import java.net.URLEncoder

class ProxmoxService {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    // --- Asking ---

    private fun request(server: ServerNode, path: String) =
        Request.Builder().url("https://${server.addressAndPort}/api2/json$path")

    private fun Request.Builder.withToken(server: ServerNode): Request.Builder {
        val (user, secret) = sanitizeProxmoxToken(server.tokenUser, server.tokenSecret)
        return header("Authorization", "PVEAPIToken=${headerSafe(user)}=${headerSafe(secret)}")
    }

    /** Sends the request and gives the "data" of the answer to [read]. Every failure comes back as a [ServerException]. */
    private suspend fun <T> send(server: ServerNode, build: () -> Request.Builder, read: (JsonElement) -> T): Result<T> =
        withContext(Dispatchers.IO) {
            try {
                NetworkClientFactory.getClient(server.allowSelfSignedSsl).newCall(build().build()).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    if (!response.isSuccessful) throw proxmoxError(response.code, response.message, body)
                    Result.success(read(json.parseToJsonElement(body).jsonObject["data"] ?: JsonNull))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(explain(e, server))
            }
        }

    private suspend inline fun <reified T> get(server: ServerNode, path: String): Result<T> =
        send(server, { request(server, path).withToken(server) }) { json.decodeFromJsonElement<T>(it) }

    /** An entry that cannot be read is left out. It does not hide the others. */
    private suspend inline fun <reified T> getList(server: ServerNode, path: String): Result<List<T>> =
        send(server, { request(server, path).withToken(server) }) { data ->
            (data as? JsonArray).orEmpty().mapNotNull { runCatching { json.decodeFromJsonElement<T>(it) }.getOrNull() }
        }

    /** Proxmox explains errors in the status line, and newer versions also in the answer. */
    private fun proxmoxError(code: Int, reason: String, body: String): ServerException {
        val answer = runCatching { json.parseToJsonElement(body) as? JsonObject }.getOrNull()
        val details = (answer?.get("errors") as? JsonObject)?.map { (name, text) -> "$name: ${(text as? JsonPrimitive)?.contentOrNull}" }.orEmpty()
        val message = (answer?.get("message") as? JsonPrimitive)?.contentOrNull?.trim().orEmpty().ifBlank { reason.trim() }
        val why = (listOf(message) + details).filter { it.isNotBlank() }.joinToString(" ")
        val text = when (code) {
            401 -> "Proxmox did not accept the token${why.inBrackets()}. Check the token ID (such as root@pam!tailpulse) and the secret."
            403 -> "Proxmox does not allow this (HTTP 403)${why.inBrackets()}."
            else -> "Proxmox answered with an error (HTTP $code)${why.inBrackets()}."
        }
        return ServerException(text, code)
    }

    private fun String.inBrackets() = if (isBlank()) "" else ": ${trimEnd('.')}"

    // --- The node ---

    suspend fun getClusterNodes(server: ServerNode): Result<List<PveClusterNodeItem>> = getList(server, "/nodes")

    suspend fun getClusterStatus(server: ServerNode): Result<List<PveClusterStatusItem>> = getList(server, "/cluster/status")

    /**
     * The status of the node that was set up, and its name. If there is no node with that name, this is the node that
     * answers on this address. It is never just any node of a cluster, because reboot and shutdown go to it as well.
     * [knownName] is the name that was found the last time.
     */
    suspend fun getNodeStatusWithResolvedName(server: ServerNode, knownName: String? = null): Result<Pair<PveNodeStatus, String>> {
        suspend fun status(node: String) = get<PveNodeStatus>(server, "/nodes/$node/status").map { it to node }

        val wanted = knownName.orEmpty().ifBlank { server.pveNodeName.trim() }.ifBlank { "pve" }
        val first = status(wanted)
        val code = (first.exceptionOrNull() as? ServerException)?.code
        if (code == null || code == 401 || code == 403) return first

        val nodes = getClusterNodes(server).getOrNull().orEmpty().map { it.node }.filter { it.isNotBlank() }
        if (nodes.isEmpty() || wanted in nodes) return first
        val answering = nodes.singleOrNull()
            ?: getClusterStatus(server).getOrNull()?.firstOrNull { it.type == "node" && it.local == 1 }?.name?.takeIf { it in nodes }
            ?: return Result.failure(
                ServerException("There is no node named \"$wanted\". This cluster has: ${nodes.sorted().joinToString(", ")}.", code)
            )
        return status(answering)
    }

    suspend fun getStoragePools(server: ServerNode, nodeName: String): Result<List<PveStorageItem>> =
        getList(server, "/nodes/$nodeName/storage")

    suspend fun getNodeNetwork(server: ServerNode, nodeName: String): Result<List<PveNetworkInterface>> =
        getList<PveNetworkInterface>(server, "/nodes/$nodeName/network").map { list ->
            list.sortedWith(compareByDescending<PveNetworkInterface> { it.cidr.isNotBlank() || it.address.isNotBlank() }.thenBy { it.iface })
        }

    suspend fun getNodeDisks(server: ServerNode, nodeName: String): Result<List<PveDiskItem>> =
        getList<PveDiskItem>(server, "/nodes/$nodeName/disks/list").map { list ->
            list.sortedWith(compareByDescending<PveDiskItem> { it.size }.thenBy { it.devpath })
        }

    suspend fun getNodeServices(server: ServerNode, nodeName: String): Result<List<PveServiceItem>> =
        getList<PveServiceItem>(server, "/nodes/$nodeName/services").map { list -> list.sortedBy { it.service.ifBlank { it.name } } }

    suspend fun getNodeTasks(server: ServerNode, nodeName: String, limit: Int = 15): Result<List<PveTaskItem>> =
        getList<PveTaskItem>(server, "/nodes/$nodeName/tasks?limit=$limit").map { list -> list.sortedByDescending { it.starttime } }

    suspend fun getAptUpdates(server: ServerNode, nodeName: String): Result<List<PveAptUpdateItem>> =
        getList(server, "/nodes/$nodeName/apt/update")

    // --- Virtual machines and containers ---

    /** Fails if one of the two lists fails, so that a lost connection does not look like deleted machines. */
    suspend fun getGuests(server: ServerNode, nodeName: String): Result<List<PveGuestItem>> {
        val vms = getList<PveGuestItem>(server, "/nodes/$nodeName/qemu").getOrElse { return Result.failure(it) }
        val containers = getList<PveGuestItem>(server, "/nodes/$nodeName/lxc").getOrElse { return Result.failure(it) }
        vms.forEach { it.isLxc = false }
        containers.forEach { it.isLxc = true }
        return Result.success((vms + containers).sortedBy { it.vmid })
    }

    suspend fun getAllGuestsNetworkInfo(
        server: ServerNode,
        nodeName: String,
        guests: List<PveGuestItem>
    ): Map<String, PveGuestNetworkInfo> = coroutineScope {
        val semaphore = Semaphore(6)
        guests.map { guest ->
            async { semaphore.withPermit { guest.guestKey to getGuestNetworkInfo(server, nodeName, guest) } }
        }.awaitAll().toMap()
    }

    suspend fun getGuestNetworkInfo(server: ServerNode, nodeName: String, guest: PveGuestItem): PveGuestNetworkInfo {
        val path = "/nodes/$nodeName/${if (guest.isLxc) "lxc" else "qemu"}/${guest.vmid}"
        val config = parseGuestConfigMetadata(get<JsonObject>(server, "$path/config").getOrNull(), guest.isLxc)
        if (!guest.status.equals("running", ignoreCase = true)) return config

        val (liveIps, liveMac) = if (guest.isLxc) {
            parseLxcInterfacesToIps(getList<PveLxcInterfaceItem>(server, "$path/interfaces").getOrDefault(emptyList()))
        } else {
            val answer = get<PveQemuAgentInterfacesWrapper>(server, "$path/agent/network-get-interfaces").getOrNull()
                ?: return config.copy(hasGuestAgent = false)
            parseQemuAgentInterfacesToIps(answer.result)
        }
        return config.copy(
            ips = (liveIps + config.ips).distinctBy { it.address },
            macAddress = liveMac.ifBlank { config.macAddress },
            hasGuestAgent = if (guest.isLxc) null else true
        )
    }

    /** Proxmox answers as soon as it has started the task, not when it is done. */
    suspend fun executeGuestAction(
        server: ServerNode,
        nodeName: String,
        vmid: Int,
        isLxc: Boolean,
        action: String // start, stop, shutdown, reboot
    ): Result<Unit> = post(server, "/nodes/$nodeName/${if (isLxc) "lxc" else "qemu"}/$vmid/status/$action")

    suspend fun executeNodePowerAction(server: ServerNode, nodeName: String, command: String): Result<Unit> =
        post(server, "/nodes/$nodeName/status", "command" to command)

    private suspend fun post(server: ServerNode, path: String, vararg fields: Pair<String, String>): Result<Unit> =
        send(server, { request(server, path).withToken(server).post(form(*fields)) }) { }

    private fun form(vararg fields: Pair<String, String>) =
        FormBody.Builder().apply { fields.forEach { (name, value) -> add(name, value) } }.build()

    // --- Terminal ---

    /**
     * Signs in with a password, as the terminal needs it. Accounts with two-step sign-in need a second request, in which
     * the code takes the place of the password.
     */
    suspend fun createAuthTicket(server: ServerNode, username: String, password: String, otp: String? = null): Result<PveAuthTicket> {
        suspend fun ask(vararg fields: Pair<String, String>) =
            send(server, { request(server, "/access/ticket").post(form(*fields)) }) { json.decodeFromJsonElement<PveAuthTicket>(it) }

        fun refused(e: Throwable, text: String) =
            Result.failure<PveAuthTicket>(if ((e as? ServerException)?.code == 401) ServerException(text, 401) else e)

        val user = username.trim().ifBlank { "root" }.let { if ("@" in it) it else "$it@pam" }
        val first = ask("username" to user, "password" to password)
            .getOrElse { return refused(it, "Proxmox did not accept this username and password. The username looks like root@pam.") }
        if (first.needTfa == 0 && !first.ticket.startsWith("PVE:!tfa!")) return Result.success(first)

        val code = otp.orEmpty().filterNot { it.isWhitespace() }
        if (code.isEmpty()) {
            return Result.failure(ServerException("This account uses two-step sign-in. Enter the code from your authenticator app."))
        }
        return Result.success(
            ask("username" to user, "tfa-challenge" to first.ticket, "password" to "totp:$code")
                .getOrElse { return refused(it, "Proxmox did not accept the code. Wait for the next one and try again.") }
        )
    }

    /** Asks Proxmox to open a terminal on a node, container or virtual machine. */
    suspend fun createTermProxy(server: ServerNode, authTicket: PveAuthTicket, target: PveShellTarget): Result<PveTermProxyResponse> {
        val answer = send(server, {
            request(server, "${target.path}/termproxy")
                .header("Cookie", "PVEAuthCookie=${authTicket.ticket}")
                .header("CSRFPreventionToken", authTicket.csrfToken)
                .post(form())
        }) { json.decodeFromJsonElement<PveTermProxyResponse>(it) }
        val code = (answer.exceptionOrNull() as? ServerException)?.code
        return when {
            code == 401 -> Result.failure(ServerException("The sign-in has expired. Sign in again.", code))
            code == 500 && target is PveShellTarget.QemuVm -> Result.failure(
                ServerException("This VM has no serial console. In Proxmox, add a serial port (serial0) under Hardware to use it from here.", code)
            )
            else -> answer
        }
    }

    fun buildTermWebSocketRequest(
        server: ServerNode,
        authTicket: PveAuthTicket,
        target: PveShellTarget,
        proxy: PveTermProxyResponse
    ): Request {
        val ticket = URLEncoder.encode(proxy.ticket, "UTF-8")
        return request(server, "${target.path}/vncwebsocket?port=${proxy.portString}&vncticket=$ticket")
            .header("Cookie", "PVEAuthCookie=${authTicket.ticket}")
            .header("Sec-WebSocket-Protocol", "binary")
            .build()
    }

    private val PveShellTarget.path: String
        get() = when (this) {
            is PveShellTarget.HostNode -> "/nodes/$nodeName"
            is PveShellTarget.LxcContainer -> "/nodes/$nodeName/lxc/$vmid"
            is PveShellTarget.QemuVm -> "/nodes/$nodeName/qemu/$vmid"
        }
}
