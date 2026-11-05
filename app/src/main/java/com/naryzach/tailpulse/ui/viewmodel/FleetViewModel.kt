package com.naryzach.tailpulse.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.naryzach.tailpulse.data.ConnectionMode
import com.naryzach.tailpulse.data.PulseMetrics
import com.naryzach.tailpulse.data.PveNodeStatus
import com.naryzach.tailpulse.data.ServerHealthSnapshot
import com.naryzach.tailpulse.data.ServerNode
import com.naryzach.tailpulse.data.ServerRepository
import com.naryzach.tailpulse.data.ServerType
import com.naryzach.tailpulse.data.TailscaleDevice
import com.naryzach.tailpulse.network.ProxmoxService
import com.naryzach.tailpulse.network.PulseAgentService
import com.naryzach.tailpulse.network.TailscaleService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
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
import java.util.UUID

class FleetViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = ServerRepository(application)
    private val proxmoxService = ProxmoxService()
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
                        refreshServerInternal(focused)
                    }
                } else {
                    // Refresh enabled servers across the fleet
                    for (server in currentServers) {
                        refreshServerInternal(server)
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
            refreshServerInternal(server)
        }
    }

    fun refreshServer(server: ServerNode) {
        viewModelScope.launch {
            refreshServerInternal(server)
        }
    }

    private suspend fun refreshServerInternal(server: ServerNode) {
        when {
            server.connectionMode == ConnectionMode.PROXMOX_API || server.type == ServerType.PROXMOX -> {
                pollProxmox(server)
            }
            server.connectionMode == ConnectionMode.PULSE_AGENT ||
                    server.type == ServerType.WINDOWS ||
                    server.type == ServerType.MACOS ||
                    server.type == ServerType.LINUX ||
                    server.type == ServerType.GENERIC_HOST -> {
                pollPulseAgent(server)
            }
            server.connectionMode == ConnectionMode.DIRECT_SSH -> {
                // If direct SSH is chosen without agent, we probe port/host reachability
                pollSshHost(server)
            }
        }
    }

    private suspend fun pollProxmox(server: ServerNode) {
        val startPing = System.currentTimeMillis()
        val statusRes = proxmoxService.getNodeStatus(server)
        val pingMs = System.currentTimeMillis() - startPing

        if (statusRes.isSuccess) {
            val status = statusRes.getOrThrow()
            val guestsRes = proxmoxService.getGuests(server)
            val storageRes = proxmoxService.getStoragePools(server)

            val guests = guestsRes.getOrDefault(emptyList())
            val storage = storageRes.getOrDefault(emptyList())

            val cpuPct = (status.cpu * 100.0).toFloat().coerceIn(0f, 100f)
            val ramPct = if (status.memory.total > 0) {
                (status.memory.used.toFloat() / status.memory.total.toFloat() * 100f)
            } else 0f
            val diskPct = if (status.rootfs.total > 0) {
                (status.rootfs.used.toFloat() / status.rootfs.total.toFloat() * 100f)
            } else 0f

            val runningGuests = guests.count { it.status.equals("running", ignoreCase = true) }

            _snapshots.update { current ->
                current + (server.id to ServerHealthSnapshot(
                    serverId = server.id,
                    isOnline = true,
                    pingMs = pingMs,
                    cpuPercent = cpuPct,
                    ramPercent = ramPct,
                    diskPercent = diskPct,
                    guestCountRunning = runningGuests,
                    guestCountTotal = guests.size,
                    rawPveStatus = status,
                    pveGuests = guests,
                    pveStorage = storage
                ))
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
                    pveGuests = prev?.pveGuests ?: emptyList(),
                    pveStorage = prev?.pveStorage ?: emptyList()
                ))
            }
        }
    }

    private suspend fun pollPulseAgent(server: ServerNode) {
        val res = pulseService.fetchMetrics(server)
        if (res.isSuccess) {
            val (metrics, pingMs) = res.getOrThrow()
            val ramPct = if (metrics.ramTotalBytes > 0) {
                (metrics.ramUsedBytes.toFloat() / metrics.ramTotalBytes.toFloat() * 100f)
            } else 0f

            val primaryDisk = metrics.partitions.firstOrNull()
            val diskPct = primaryDisk?.percent ?: 0f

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
                    diskPercent = diskPct,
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
        // Quick socket reachability check for SSH port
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
            proxmoxService.executeGuestAction(server, vmid, isLxc, action)
            delay(1500)
            pollProxmox(server)
        }
    }

    fun saveServer(server: ServerNode) {
        viewModelScope.launch {
            repository.saveServer(server)
        }
    }

    fun deleteServer(serverId: String) {
        viewModelScope.launch {
            repository.deleteServer(serverId)
            _snapshots.update { it - serverId }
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
