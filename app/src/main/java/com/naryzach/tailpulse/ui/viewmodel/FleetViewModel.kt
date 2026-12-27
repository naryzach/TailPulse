package com.naryzach.tailpulse.ui.viewmodel

import android.app.Application
import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.naryzach.tailpulse.data.ConnectionMode
import com.naryzach.tailpulse.data.PveAuthTicket
import com.naryzach.tailpulse.data.PveGuestItem
import com.naryzach.tailpulse.data.ServerHealthSnapshot
import com.naryzach.tailpulse.data.ServerNode
import com.naryzach.tailpulse.data.ServerRepository
import com.naryzach.tailpulse.data.TailscaleDevice
import com.naryzach.tailpulse.data.address
import com.naryzach.tailpulse.data.agentSnapshot
import com.naryzach.tailpulse.data.withProxmox
import com.naryzach.tailpulse.network.ProxmoxService
import com.naryzach.tailpulse.network.PulseAgentService
import com.naryzach.tailpulse.network.ServerException
import com.naryzach.tailpulse.network.TailscaleService
import com.naryzach.tailpulse.network.connect
import com.naryzach.tailpulse.network.explain
import com.naryzach.tailpulse.network.ping
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import java.net.SocketTimeoutException

/** Everything here runs on the main thread. The services switch to other threads by themselves. */
class FleetViewModel @JvmOverloads constructor(
    application: Application,
    private val repository: ServerRepository = ServerRepository(application),
    private val agentService: PulseAgentService = PulseAgentService(),
    val proxmoxService: ProxmoxService = ProxmoxService(),
    private val tailscaleService: TailscaleService = TailscaleService()
) : AndroidViewModel(application) {

    private val _servers = MutableStateFlow<List<ServerNode>?>(null)
    /** Null until the saved list has been read. */
    val servers: StateFlow<List<ServerNode>?> = _servers.asStateFlow()

    private val _snapshots = MutableStateFlow<Map<String, ServerHealthSnapshot>>(emptyMap())
    /** What is known about the servers. A server that has not been asked yet has no entry. */
    val snapshots: StateFlow<Map<String, ServerHealthSnapshot>> = _snapshots.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    private val selectedServerId = MutableStateFlow<String?>(null)

    private val _discoveredDevices = MutableStateFlow<List<TailscaleDevice>>(emptyList())
    val discoveredDevices: StateFlow<List<TailscaleDevice>> = _discoveredDevices.asStateFlow()

    private val _isDiscoveringTailnet = MutableStateFlow(false)
    val isDiscoveringTailnet: StateFlow<Boolean> = _isDiscoveringTailnet.asStateFlow()

    private val _tailnetError = MutableStateFlow<String?>(null)
    val tailnetError: StateFlow<String?> = _tailnetError.asStateFlow()

    /** Null until they have been read. */
    val tailscaleApiKey: StateFlow<String?> = repository.tailscaleApiKeyFlow.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val tailscaleTailnet: StateFlow<String?> = repository.tailscaleTailnetFlow.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _isLiveMode = MutableStateFlow(true)
    /** Whether the servers are asked every second instead of every five. */
    val isLiveMode: StateFlow<Boolean> = _isLiveMode.asStateFlow()

    private val _messages = Channel<String>(Channel.BUFFERED)
    /** Short messages to show once. */
    val messages: Flow<String> = _messages.receiveAsFlow()

    private class Failures(val count: Int, val retryAt: Long)
    private class Details(val at: Long, val guests: String, val job: Job)
    private class CachedTicket(val ticket: PveAuthTicket, val at: Long)

    private val checks = mutableMapOf<String, Job>()
    private val failures = mutableMapOf<String, Failures>()
    private val details = mutableMapOf<String, Details>()
    private val tickets = mutableMapOf<String, CachedTicket>()
    private val sidecarCooldownUntil = mutableMapOf<String, Long>()

    init {
        viewModelScope.launch {
            repository.serversFlow.collect { list ->
                _servers.value.orEmpty().filterNot { old -> list.any { it.id == old.id && it.source == old.source } }.forEach { forget(it.id) }
                _servers.value = list
            }
        }
        save("The saved passwords could not be encrypted") { repository.encryptOldSecrets() }
    }

    /** What the numbers of a server depend on. */
    private val ServerNode.source: List<Any>
        get() = listOf(host, port, connectionMode, pveNodeName, tokenUser, tokenSecret, allowSelfSignedSsl)

    private fun forget(serverId: String) {
        checks.remove(serverId)?.cancel()
        details.remove(serverId)?.job?.cancel()
        failures.remove(serverId)
        sidecarCooldownUntil.remove(serverId)
        tickets.remove(serverId)
        _snapshots.update { it - serverId }
    }

    // --- Asking the servers ---

    /** Asks the servers again and again, or only the one that is open. To be cancelled when the app is not visible. */
    suspend fun poll() {
        failures.clear()
        combine(_servers.filterNotNull(), selectedServerId, _isLiveMode, ::Triple).collectLatest { (servers, selectedId, isLive) ->
            while (true) {
                val now = SystemClock.elapsedRealtime()
                servers.filter { (selectedId == null || it.id == selectedId) && now >= (failures[it.id]?.retryAt ?: 0) }.forEach { check(it) }
                delay(if (isLive) 1_000 else 5_000)
            }
        }
    }

    /** Every server has a check of its own, so that one that does not answer does not hold up the others. */
    private fun check(server: ServerNode): Job {
        checks[server.id]?.let { if (it.isActive) return it }
        return viewModelScope.launch {
            val answer = when (server.connectionMode) {
                ConnectionMode.PROXMOX_API -> askProxmox(server)
                ConnectionMode.PULSE_AGENT -> askAgent(server)
                ConnectionMode.DIRECT_SSH -> askPort(server)
            }
            if (answer.isSuccess) {
                failures.remove(server.id)
            } else {
                // After 2, 4, 8, 16 and then every 30 seconds
                val count = (failures[server.id]?.count ?: 0) + 1
                val pause = (1_000L shl count.coerceAtMost(5)).coerceAtMost(30_000)
                failures[server.id] = Failures(count, SystemClock.elapsedRealtime() + pause)
            }
            val change = answer.getOrElse { noNumbers(server, it) }
            _snapshots.update { it + (server.id to change(it[server.id])) }
        }.also { checks[server.id] = it }
    }

    private suspend fun askAgent(server: ServerNode): Result<(ServerHealthSnapshot?) -> ServerHealthSnapshot> =
        agentService.fetchMetrics(server).map { (metrics, pingMs) ->
            { _: ServerHealthSnapshot? -> agentSnapshot(server.id, metrics, pingMs) }
        }

    private suspend fun askPort(server: ServerNode): Result<(ServerHealthSnapshot?) -> ServerHealthSnapshot> = try {
        val pingMs = connect(server.address, server.port)
        Result.success({ _: ServerHealthSnapshot? -> ServerHealthSnapshot(server.id, isOnline = true, pingMs = pingMs) })
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(explain(e, server))
    }

    private suspend fun askProxmox(server: ServerNode): Result<(ServerHealthSnapshot?) -> ServerHealthSnapshot> = coroutineScope {
        val start = SystemClock.elapsedRealtime()
        val knownName = _snapshots.value[server.id]?.resolvedPveNodeName
        val (status, node) = proxmoxService.getNodeStatusWithResolvedName(server, knownName)
            .getOrElse { return@coroutineScope Result.failure(it) }
        val pingMs = SystemClock.elapsedRealtime() - start
        val storageAnswer = async { proxmoxService.getStoragePools(server, node).getOrNull() }
        val nowMs = SystemClock.elapsedRealtime()
        val shouldProbeSidecar = nowMs >= (sidecarCooldownUntil[server.id] ?: 0L)
        val sidecarAnswer = if (shouldProbeSidecar) {
            async { agentService.fetchOptionalMetrics(server.address) }
        } else {
            null
        }
        val guests = proxmoxService.getGuests(server, node).getOrNull()
        val storage = storageAnswer.await()
        val sidecar = sidecarAnswer?.await()
        if (shouldProbeSidecar) {
            if (sidecar != null) {
                sidecarCooldownUntil.remove(server.id)
            } else {
                sidecarCooldownUntil[server.id] = SystemClock.elapsedRealtime() + 60_000L
            }
        }
        if (guests != null && selectedServerId.value == server.id) fetchDetails(server, node, guests)
        Result.success({ previous: ServerHealthSnapshot? ->
            previous.withProxmox(server.id, status, node, guests, storage, pingMs, pulseMetrics = sidecar)
        })
    }

    /** The numbers from before stay, together with the time when they were measured. */
    private suspend fun noNumbers(server: ServerNode, error: Throwable): (ServerHealthSnapshot?) -> ServerHealthSnapshot {
        val pingMs = ping(server.address, listOf(server.port, 22, 80, 443))
        val isOnline = pingMs != null || (error as? ServerException)?.code != null
        val message = if (pingMs != null && error.cause is SocketTimeoutException) {
            "${server.address} is on, but port ${server.port} does not answer. Its firewall may be blocking the port."
        } else {
            error.message ?: "The server did not answer."
        }
        return { previous ->
            (previous ?: ServerHealthSnapshot(server.id, isOnline)).copy(isOnline = isOnline, pingMs = pingMs ?: 0, errorMessage = message)
        }
    }

    /** Things that hardly change, and only for the server that is open: every 20 seconds, or when a machine starts or stops. */
    private fun fetchDetails(server: ServerNode, node: String, guests: List<PveGuestItem>) {
        val now = SystemClock.elapsedRealtime()
        val states = guests.joinToString { "${it.guestKey}:${it.status}" }
        details[server.id]?.let { if (it.job.isActive || (it.guests == states && now - it.at < 20_000)) return }
        details[server.id] = Details(now, states, viewModelScope.launch {
            val networkAnswer = async { proxmoxService.getNodeNetwork(server, node).getOrNull() }
            val disksAnswer = async { proxmoxService.getNodeDisks(server, node).getOrNull() }
            val servicesAnswer = async { proxmoxService.getNodeServices(server, node).getOrNull() }
            val tasksAnswer = async { proxmoxService.getNodeTasks(server, node).getOrNull() }
            val clusterAnswer = async { proxmoxService.getClusterStatus(server).getOrNull() }
            val updatesAnswer = async { proxmoxService.getAptUpdates(server, node).getOrNull() }
            val guestNetwork = proxmoxService.getAllGuestsNetworkInfo(server, node, guests)
            val network = networkAnswer.await()
            val disks = disksAnswer.await()
            val services = servicesAnswer.await()
            val tasks = tasksAnswer.await()
            val cluster = clusterAnswer.await()
            val updates = updatesAnswer.await()
            _snapshots.update { all ->
                val current = all[server.id] ?: return@update all
                all + (server.id to current.copy(
                    pveGuestNetworkInfo = guestNetwork,
                    pveNodeNetwork = network ?: current.pveNodeNetwork,
                    pveDisks = disks ?: current.pveDisks,
                    pveServices = services ?: current.pveServices,
                    pveTasks = tasks ?: current.pveTasks,
                    pveClusterStatus = cluster ?: current.pveClusterStatus,
                    pveAptUpdates = updates ?: current.pveAptUpdates
                ))
            }
        })
    }

    fun toggleLiveMode() = _isLiveMode.update { !it }

    /** Asks only this server from now on, or all of them again. */
    fun selectServer(serverId: String?) {
        selectedServerId.value = serverId
    }

    fun refreshAll() {
        if (_isRefreshing.value) return
        viewModelScope.launch {
            _isRefreshing.value = true
            try {
                _servers.value.orEmpty().map { check(it) }.joinAll()
            } finally {
                _isRefreshing.value = false
            }
        }
    }

    fun refreshServer(serverId: String) {
        details.remove(serverId)?.job?.cancel()
        sidecarCooldownUntil.remove(serverId)
        _servers.value?.find { it.id == serverId }?.let { check(it) }
    }

    // --- Starting and stopping ---

    fun triggerGuestAction(server: ServerNode, guest: PveGuestItem, action: String) =
        act(server, "${action.replaceFirstChar { it.uppercase() }} ${guest.name.ifBlank { guest.vmid.toString() }}") { node ->
            proxmoxService.executeGuestAction(server, node, guest.vmid, guest.isLxc, action)
        }

    fun triggerNodePowerAction(server: ServerNode, command: String) =
        act(server, "${command.replaceFirstChar { it.uppercase() }} ${server.name}") { node ->
            proxmoxService.executeNodePowerAction(server, node, command)
        }

    private fun act(server: ServerNode, what: String, send: suspend (node: String) -> Result<Unit>) {
        viewModelScope.launch {
            // Only ever the node whose numbers are on the screen
            val node = _snapshots.value[server.id]?.resolvedPveNodeName.orEmpty()
            val result = if (node.isEmpty()) Result.failure(ServerException("The server has not answered yet.")) else send(node)
            _messages.send(result.fold({ "$what: sent to Proxmox" }, { "$what: failed. ${it.message}" }))
            delay(1_500)
            refreshServer(server.id)
        }
    }

    // --- Sign-ins for the terminal ---

    fun getCachedPveTicket(serverId: String): PveAuthTicket? =
        // Proxmox accepts them for two hours.
        tickets[serverId]?.takeIf { SystemClock.elapsedRealtime() - it.at < 90 * 60_000 }?.ticket

    fun cachePveTicket(serverId: String, ticket: PveAuthTicket) {
        tickets[serverId] = CachedTicket(ticket, SystemClock.elapsedRealtime())
    }

    fun clearCachedPveTicket(serverId: String) {
        tickets.remove(serverId)
    }

    // --- Settings ---

    fun saveServer(server: ServerNode) = save("${server.name} could not be saved") { repository.saveServer(server) }

    fun deleteServer(serverId: String) = save("The server could not be deleted") { repository.deleteServer(serverId) }

    private fun save(problem: String, change: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                change()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("FleetViewModel", problem, e)
                _messages.send("$problem: ${e.localizedMessage ?: e.javaClass.simpleName}")
            }
        }
    }

    fun discoverTailnet(apiKey: String, tailnet: String) {
        if (_isDiscoveringTailnet.value) return
        save("The API key could not be saved") { repository.setTailscaleConfig(apiKey, tailnet) }
        viewModelScope.launch {
            _isDiscoveringTailnet.value = true
            _tailnetError.value = null
            try {
                tailscaleService.fetchTailnetDevices(apiKey, tailnet)
                    .onSuccess { _discoveredDevices.value = it }
                    .onFailure { _tailnetError.value = it.message }
            } finally {
                _isDiscoveringTailnet.value = false
            }
        }
    }
}
