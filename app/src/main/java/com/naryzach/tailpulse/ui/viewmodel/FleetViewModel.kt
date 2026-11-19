package com.naryzach.tailpulse.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.naryzach.tailpulse.data.ConnectionMode
import com.naryzach.tailpulse.data.PveAuthTicket
import com.naryzach.tailpulse.data.ServerHealthSnapshot
import com.naryzach.tailpulse.data.ServerNode
import com.naryzach.tailpulse.data.ServerRepository
import com.naryzach.tailpulse.data.ServerType
import com.naryzach.tailpulse.data.StoragePartition
import com.naryzach.tailpulse.data.TailscaleDevice
import com.naryzach.tailpulse.network.ProxmoxService
import com.naryzach.tailpulse.network.PulseAgentService
import com.naryzach.tailpulse.network.TailscaleService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap

class FleetViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = ServerRepository(application)
    val proxmoxService = ProxmoxService()
    private val pulseService = PulseAgentService()
    private val tailscaleService = TailscaleService()

    private val _servers = MutableStateFlow<List<ServerNode>>(emptyList())
    val servers: StateFlow<List<ServerNode>> = _servers.asStateFlow()

    private val _snapshots = MutableStateFlow<Map<String, ServerHealthSnapshot>>(emptyMap())
    val snapshots: StateFlow<Map<String, ServerHealthSnapshot>> = _snapshots.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    private val _selectedServerId = MutableStateFlow<String?>(null)
    val selectedServerId: StateFlow<String?> = _selectedServerId.asStateFlow()

    // Tailscale discovery state
    private val _discoveredDevices = MutableStateFlow<List<TailscaleDevice>>(emptyList())
    val discoveredDevices: StateFlow<List<TailscaleDevice>> = _discoveredDevices.asStateFlow()

    private val _isDiscoveringTailnet = MutableStateFlow(false)
    val isDiscoveringTailnet: StateFlow<Boolean> = _isDiscoveringTailnet.asStateFlow()

    private val _tailnetError = MutableStateFlow<String?>(null)
    val tailnetError: StateFlow<String?> = _tailnetError.asStateFlow()

    private val _tailscaleApiKey = MutableStateFlow("")
    val tailscaleApiKey: StateFlow<String> = _tailscaleApiKey.asStateFlow()

    private val _tailscaleTailnet = MutableStateFlow("")
    val tailscaleTailnet: StateFlow<String> = _tailscaleTailnet.asStateFlow()

    // Live continuous streaming state (1-second refresh)
    private val _isLiveMode = MutableStateFlow(true)
    val isLiveMode: StateFlow<Boolean> = _isLiveMode.asStateFlow()

    // Track extended Proxmox polling throttle & in-flight state per server
    private val lastExtendedPveFetch = ConcurrentHashMap<String, Long>()
    private val lastGuestStateSignature = ConcurrentHashMap<String, String>()
    private val extendedFetchInFlight = ConcurrentHashMap<String, Boolean>()

    // In-memory cache for Proxmox WebSocket shell tickets (valid ~90 mins before refresh)
    private data class CachedTicket(val ticket: PveAuthTicket, val createdAtMs: Long)
    private val pveTicketCache = ConcurrentHashMap<String, CachedTicket>()

    private var pollingJob: Job? = null

    init {
        viewModelScope.launch {
            _tailscaleApiKey.value = repository.tailscaleApiKeyFlow.first()
            _tailscaleTailnet.value = repository.tailscaleTailnetFlow.first()
        }

        viewModelScope.launch {
            repository.serversFlow.collect { list ->
                _servers.value = list
                refreshAll()
            }
        }
        startPolling()
    }

    fun toggleLiveMode() {
        _isLiveMode.value = !_isLiveMode.value
        startPolling()
    }

    fun setLiveMode(enabled: Boolean) {
        _isLiveMode.value = enabled
        startPolling()
    }

    fun selectServer(serverId: String?) {
        _selectedServerId.value = serverId
        if (serverId != null) {
            val focused = _servers.value.find { it.id == serverId }
            if (focused != null && (focused.connectionMode == ConnectionMode.PROXMOX_API || focused.type == ServerType.PROXMOX)) {
                viewModelScope.launch {
                    pollProxmox(focused, forceExtended = true)
                }
            }
        }
    }

    private fun startPolling() {
        pollingJob?.cancel()
        pollingJob = viewModelScope.launch {
            while (isActive) {
                val delayMs = if (_isLiveMode.value) 1000L else 5000L
                delay(delayMs)

                val activeId = _selectedServerId.value
                val currentServers = _servers.value.filter { it.isEnabled }

                if (activeId != null) {
                    // Prioritize refreshing the currently focused server in real-time
                    val focused = currentServers.find { it.id == activeId }
                    if (focused != null) {
                        refreshServerInternal(focused, forceExtended = false)
                    }
                } else {
                    // Refresh enabled servers across the fleet
                    for (server in currentServers) {
                        refreshServerInternal(server, forceExtended = false)
                    }
                }
            }
        }
    }

    fun refreshAll() {
        viewModelScope.launch {
            _isRefreshing.value = true
            refreshEnabledServers()
            _isRefreshing.value = false
        }
    }

    private suspend fun refreshEnabledServers() {
        val currentServers = _servers.value.filter { it.isEnabled }
        for (server in currentServers) {
            refreshServerInternal(server, forceExtended = false)
        }
    }

    fun refreshServer(server: ServerNode) {
        viewModelScope.launch {
            refreshServerInternal(server, forceExtended = true)
        }
    }

    private suspend fun refreshServerInternal(server: ServerNode, forceExtended: Boolean) {
        when {
            server.connectionMode == ConnectionMode.PROXMOX_API || server.type == ServerType.PROXMOX -> {
                pollProxmox(server, forceExtended = forceExtended)
            }
            server.connectionMode == ConnectionMode.PULSE_AGENT ||
                    server.type == ServerType.WINDOWS ||
                    server.type == ServerType.MACOS ||
                    server.type == ServerType.LINUX ||
                    server.type == ServerType.GENERIC_HOST -> {
                pollPulseAgent(server)
            }
            server.connectionMode == ConnectionMode.DIRECT_SSH -> {
                pollSshHost(server)
            }
        }
    }

    private suspend fun pollProxmox(server: ServerNode, forceExtended: Boolean = false) {
        val startPing = System.currentTimeMillis()
        val statusRes = proxmoxService.getNodeStatusWithResolvedName(server)
        val pingMs = System.currentTimeMillis() - startPing

        if (statusRes.isSuccess) {
            val (status, resolvedNode) = statusRes.getOrThrow()
            val guestsRes = proxmoxService.getGuests(server, resolvedNode)
            val storageRes = proxmoxService.getStoragePools(server, resolvedNode)

            val guests = guestsRes.getOrDefault(emptyList())
            val storage = storageRes.getOrDefault(emptyList())

            val cpuPct = (status.cpu * 100.0).toFloat().coerceIn(0f, 100f)
            val ramPct = if (status.memory.total > 0) {
                (status.memory.used.toFloat() / status.memory.total.toFloat() * 100f)
            } else 0f

            // Pick main storage drive: largest active storage pool with total > 0, fallback to any pool, fallback to rootfs
            val mainPool = storage
                .filter { it.active == 1 && it.total > 0 }
                .maxByOrNull { it.total }
                ?: storage.filter { it.total > 0 }.maxByOrNull { it.total }

            val primaryStorageName: String
            val primaryStorageUsed: Long
            val primaryStorageTotal: Long
            val primaryStorageFree: Long
            val diskPct: Float

            if (mainPool != null) {
                primaryStorageName = mainPool.storage
                primaryStorageUsed = mainPool.used
                primaryStorageTotal = mainPool.total
                primaryStorageFree = if (mainPool.avail > 0) mainPool.avail else (mainPool.total - mainPool.used).coerceAtLeast(0L)
                diskPct = (mainPool.used.toFloat() / mainPool.total.toFloat() * 100f).coerceIn(0f, 100f)
            } else {
                primaryStorageName = "RootFS (/)"
                primaryStorageUsed = status.rootfs.used
                primaryStorageTotal = status.rootfs.total
                primaryStorageFree = if (status.rootfs.avail > 0) status.rootfs.avail else status.rootfs.free
                diskPct = if (status.rootfs.total > 0) {
                    (status.rootfs.used.toFloat() / status.rootfs.total.toFloat() * 100f).coerceIn(0f, 100f)
                } else 0f
            }

            val runningGuests = guests.count { it.status.equals("running", ignoreCase = true) }

            _snapshots.update { current ->
                val prev = current[server.id]
                current + (server.id to ServerHealthSnapshot(
                    serverId = server.id,
                    isOnline = true,
                    pingMs = pingMs,
                    cpuPercent = cpuPct,
                    ramPercent = ramPct,
                    ramUsedBytes = status.memory.used,
                    ramTotalBytes = status.memory.total,
                    diskPercent = diskPct,
                    primaryStorageName = primaryStorageName,
                    primaryStorageUsedBytes = primaryStorageUsed,
                    primaryStorageTotalBytes = primaryStorageTotal,
                    primaryStorageFreeBytes = primaryStorageFree,
                    guestCountRunning = runningGuests,
                    guestCountTotal = guests.size,
                    rawPveStatus = status,
                    resolvedPveNodeName = resolvedNode,
                    pveGuests = guests,
                    pveStorage = storage,
                    // Preserve cached extended info across 1-second ticks
                    pveGuestNetworkInfo = prev?.pveGuestNetworkInfo ?: emptyMap(),
                    pveNodeNetwork = prev?.pveNodeNetwork ?: emptyList(),
                    pveDisks = prev?.pveDisks ?: emptyList(),
                    pveServices = prev?.pveServices ?: emptyList(),
                    pveTasks = prev?.pveTasks ?: emptyList(),
                    pveClusterStatus = prev?.pveClusterStatus ?: emptyList(),
                    pveAptUpdates = prev?.pveAptUpdates ?: emptyList()
                ))
            }

            // Determine whether to refresh extended Proxmox info (guest IPs, host network, disks, services, tasks)
            val isViewingServer = _selectedServerId.value == server.id
            val now = System.currentTimeMillis()
            val lastExt = lastExtendedPveFetch[server.id] ?: 0L
            val guestSignature = guests.joinToString(",") { "${it.guestKey}:${it.status}" }
            val guestStateChanged = lastGuestStateSignature[server.id] != guestSignature
            val shouldFetchExtended = (forceExtended || (isViewingServer && (lastExt == 0L || guestStateChanged || now - lastExt > 20_000L)))

            if (shouldFetchExtended && extendedFetchInFlight.putIfAbsent(server.id, true) == null) {
                lastGuestStateSignature[server.id] = guestSignature
                viewModelScope.launch {
                    try {
                        fetchProxmoxExtendedDetails(server, resolvedNode, guests)
                        lastExtendedPveFetch[server.id] = System.currentTimeMillis()
                    } finally {
                        extendedFetchInFlight.remove(server.id)
                    }
                }
            }
        } else {
            val fallbackPing = probeHostReachable(server.host, listOf(server.port, 8006, 22))
            val baseErr = statusRes.exceptionOrNull()?.localizedMessage ?: "Failed to reach node"
            _snapshots.update { current ->
                val prev = current[server.id]
                val hostIsAlive = fallbackPing != null
                current + (server.id to ServerHealthSnapshot(
                    serverId = server.id,
                    isOnline = hostIsAlive,
                    pingMs = fallbackPing ?: 0,
                    errorMessage = baseErr,
                    rawPveStatus = prev?.rawPveStatus,
                    resolvedPveNodeName = prev?.resolvedPveNodeName ?: server.pveNodeName,
                    pveGuests = prev?.pveGuests ?: emptyList(),
                    pveStorage = prev?.pveStorage ?: emptyList(),
                    pveGuestNetworkInfo = prev?.pveGuestNetworkInfo ?: emptyMap(),
                    pveNodeNetwork = prev?.pveNodeNetwork ?: emptyList(),
                    pveDisks = prev?.pveDisks ?: emptyList(),
                    pveServices = prev?.pveServices ?: emptyList(),
                    pveTasks = prev?.pveTasks ?: emptyList(),
                    pveClusterStatus = prev?.pveClusterStatus ?: emptyList(),
                    pveAptUpdates = prev?.pveAptUpdates ?: emptyList()
                ))
            }
        }
    }

    private suspend fun fetchProxmoxExtendedDetails(
        server: ServerNode,
        nodeName: String,
        guests: List<com.naryzach.tailpulse.data.PveGuestItem>
    ) = coroutineScope {
        val guestNetDeferred = async { proxmoxService.getAllGuestsNetworkInfo(server, nodeName, guests) }
        val nodeNetDeferred = async { proxmoxService.getNodeNetwork(server, nodeName) }
        val disksDeferred = async { proxmoxService.getNodeDisks(server, nodeName) }
        val servicesDeferred = async { proxmoxService.getNodeServices(server, nodeName) }
        val tasksDeferred = async { proxmoxService.getNodeTasks(server, nodeName, limit = 15) }
        val clusterDeferred = async { proxmoxService.getClusterStatus(server) }
        val aptDeferred = async { proxmoxService.getAptUpdates(server, nodeName) }

        val guestNet = guestNetDeferred.await()
        val nodeNet = nodeNetDeferred.await().getOrNull()
        val disks = disksDeferred.await().getOrNull()
        val services = servicesDeferred.await().getOrNull()
        val tasks = tasksDeferred.await().getOrNull()
        val cluster = clusterDeferred.await().getOrNull()
        val apt = aptDeferred.await().getOrNull()

        _snapshots.update { current ->
            val existing = current[server.id] ?: return@update current
            current + (server.id to existing.copy(
                pveGuestNetworkInfo = if (guestNet.isNotEmpty()) guestNet else existing.pveGuestNetworkInfo,
                pveNodeNetwork = nodeNet ?: existing.pveNodeNetwork,
                pveDisks = disks ?: existing.pveDisks,
                pveServices = services ?: existing.pveServices,
                pveTasks = tasks ?: existing.pveTasks,
                pveClusterStatus = cluster ?: existing.pveClusterStatus,
                pveAptUpdates = apt ?: existing.pveAptUpdates
            ))
        }
    }

    private fun selectMainPartition(partitions: List<StoragePartition>, osName: String): StoragePartition? {
        if (partitions.isEmpty()) return null
        val isMac = osName.contains("mac", ignoreCase = true) || osName.contains("darwin", ignoreCase = true)
        if (isMac) {
            // On modern macOS APFS, /System/Volumes/Data holds user data while / is the sealed system volume
            val dataVol = partitions.find { it.mountpoint == "/System/Volumes/Data" && it.totalBytes > 0 }
            if (dataVol != null) return dataVol
        }
        return partitions
            .filter { it.totalBytes > 0 }
            .sortedWith(compareByDescending<StoragePartition> { it.totalBytes }.thenBy { it.mountpoint })
            .firstOrNull() ?: partitions.firstOrNull()
    }

    private fun formatPartitionDisplayName(partition: StoragePartition): String {
        return when (partition.mountpoint) {
            "/System/Volumes/Data" -> "Macintosh HD"
            "/" -> "Root (/)"
            else -> partition.mountpoint
        }
    }

    private suspend fun pollPulseAgent(server: ServerNode) {
        val res = pulseService.fetchMetrics(server)
        if (res.isSuccess) {
            val (metrics, pingMs) = res.getOrThrow()
            val ramPct = if (metrics.ramTotalBytes > 0) {
                (metrics.ramUsedBytes.toFloat() / metrics.ramTotalBytes.toFloat() * 100f)
            } else 0f

            val primaryDisk = selectMainPartition(metrics.partitions, metrics.os)
            val diskPct = primaryDisk?.let {
                if (it.percent > 0f) it.percent
                else if (it.totalBytes > 0L) (it.usedBytes.toFloat() / it.totalBytes.toFloat() * 100f)
                else 0f
            } ?: 0f

            val avgTemp = if (metrics.temperatures.isNotEmpty()) {
                metrics.temperatures.map { it.tempCelsius }.average().toFloat()
            } else null

            _snapshots.update { current ->
                current + (server.id to ServerHealthSnapshot(
                    serverId = server.id,
                    isOnline = true,
                    pingMs = pingMs,
                    cpuPercent = metrics.cpuUsagePercent,
                    ramPercent = ramPct,
                    ramUsedBytes = metrics.ramUsedBytes,
                    ramTotalBytes = metrics.ramTotalBytes,
                    diskPercent = diskPct,
                    primaryStorageName = primaryDisk?.let { formatPartitionDisplayName(it) } ?: "",
                    primaryStorageUsedBytes = primaryDisk?.usedBytes ?: 0L,
                    primaryStorageTotalBytes = primaryDisk?.totalBytes ?: 0L,
                    primaryStorageFreeBytes = primaryDisk?.let {
                        if (it.freeBytes > 0L) it.freeBytes else (it.totalBytes - it.usedBytes).coerceAtLeast(0L)
                    } ?: 0L,
                    avgTempCelsius = avgTemp,
                    rawPulseMetrics = metrics
                ))
            }
        } else {
            val probePorts = listOf(server.port, server.sshPort, 22, 3000, 80, 443)
            val fallbackPing = probeHostReachable(server.host, probePorts)
            _snapshots.update { current ->
                val prev = current[server.id]
                val hostIsAlive = fallbackPing != null
                current + (server.id to ServerHealthSnapshot(
                    serverId = server.id,
                    isOnline = hostIsAlive,
                    pingMs = fallbackPing ?: 0,
                    errorMessage = if (hostIsAlive) {
                        "Host reachable (${fallbackPing}ms) • Agent awaiting startup on :${server.port}"
                    } else {
                        res.exceptionOrNull()?.localizedMessage ?: "Host / Agent offline"
                    },
                    rawPulseMetrics = prev?.rawPulseMetrics
                ))
            }
        }
    }

    private suspend fun probeHostReachable(host: String, ports: List<Int>): Long? = withContext(Dispatchers.IO) {
        for (port in ports) {
            if (port <= 0) continue
            try {
                val start = System.currentTimeMillis()
                val socket = Socket()
                socket.connect(InetSocketAddress(host, port), 800)
                socket.close()
                return@withContext (System.currentTimeMillis() - start).coerceAtLeast(1L)
            } catch (_: Exception) {
            }
        }
        null
    }

    private suspend fun pollSshHost(server: ServerNode) {
        val startPing = System.currentTimeMillis()
        try {
            val socket = java.net.Socket()
            socket.connect(java.net.InetSocketAddress(server.host, server.sshPort), 3000)
            socket.close()
            val pingMs = System.currentTimeMillis() - startPing

            _snapshots.update { current ->
                current + (server.id to ServerHealthSnapshot(
                    serverId = server.id,
                    isOnline = true,
                    pingMs = pingMs,
                    cpuPercent = 0f,
                    ramPercent = 0f,
                    diskPercent = 0f
                ))
            }
        } catch (e: Exception) {
            _snapshots.update { current ->
                current + (server.id to ServerHealthSnapshot(
                    serverId = server.id,
                    isOnline = false,
                    pingMs = 0,
                    errorMessage = "SSH port unreachable: ${e.localizedMessage}"
                ))
            }
        }
    }

    fun discoverTailnet(apiKey: String, tailnet: String) {
        viewModelScope.launch {
            _isDiscoveringTailnet.value = true
            _tailnetError.value = null
            repository.setTailscaleConfig(apiKey, tailnet)
            _tailscaleApiKey.value = apiKey
            _tailscaleTailnet.value = tailnet

            val res = tailscaleService.fetchTailnetDevices(apiKey, tailnet)
            if (res.isSuccess) {
                _discoveredDevices.value = res.getOrThrow()
            } else {
                _tailnetError.value = res.exceptionOrNull()?.localizedMessage ?: "Tailnet discovery failed"
            }
            _isDiscoveringTailnet.value = false
        }
    }

    fun triggerGuestAction(server: ServerNode, vmid: Int, isLxc: Boolean, action: String) {
        viewModelScope.launch {
            val nodeName = _snapshots.value[server.id]?.resolvedPveNodeName?.ifBlank { null }
            proxmoxService.executeGuestAction(server, vmid, isLxc, action, nodeNameOverride = nodeName)
            delay(1500)
            pollProxmox(server, forceExtended = true)
        }
    }

    fun triggerNodePowerAction(server: ServerNode, command: String, onResult: (Result<Boolean>) -> Unit = {}) {
        viewModelScope.launch {
            val nodeName = _snapshots.value[server.id]?.resolvedPveNodeName?.ifBlank { null }
                ?: server.pveNodeName.ifBlank { "pve" }
            val result = proxmoxService.executeNodePowerAction(server, nodeName, command)
            onResult(result)
            delay(2000)
            pollProxmox(server, forceExtended = true)
        }
    }

    fun getCachedPveTicket(serverId: String): PveAuthTicket? {
        val cached = pveTicketCache[serverId] ?: return null
        // Proxmox tickets last 2 hours; refresh after 90 minutes
        val maxAgeMs = 90L * 60L * 1000L
        return if (System.currentTimeMillis() - cached.createdAtMs < maxAgeMs) {
            cached.ticket
        } else {
            pveTicketCache.remove(serverId)
            null
        }
    }

    fun cachePveTicket(serverId: String, ticket: PveAuthTicket) {
        pveTicketCache[serverId] = CachedTicket(ticket, System.currentTimeMillis())
    }

    fun clearCachedPveTicket(serverId: String) {
        pveTicketCache.remove(serverId)
    }

    fun saveServer(server: ServerNode) {
        viewModelScope.launch {
            repository.saveServer(server)
            pveTicketCache.remove(server.id)
        }
    }

    fun deleteServer(serverId: String) {
        viewModelScope.launch {
            repository.deleteServer(serverId)
            _snapshots.update { it - serverId }
            pveTicketCache.remove(serverId)
            lastExtendedPveFetch.remove(serverId)
        }
    }

    fun toggleServer(serverId: String) {
        viewModelScope.launch {
            repository.toggleServer(serverId)
        }
    }

    override fun onCleared() {
        super.onCleared()
        pollingJob?.cancel()
    }
}
