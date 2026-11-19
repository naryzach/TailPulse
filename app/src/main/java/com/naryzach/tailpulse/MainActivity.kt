package com.naryzach.tailpulse

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.naryzach.tailpulse.data.ConnectionMode
import com.naryzach.tailpulse.data.PveShellTarget
import com.naryzach.tailpulse.data.ServerNode
import com.naryzach.tailpulse.data.ServerType
import com.naryzach.tailpulse.ui.screens.AddEditServerDialog
import com.naryzach.tailpulse.ui.screens.FleetScreen
import com.naryzach.tailpulse.ui.screens.HostDetailScreen
import com.naryzach.tailpulse.ui.screens.ProxmoxCockpitScreen
import com.naryzach.tailpulse.ui.screens.ProxmoxShellScreen
import com.naryzach.tailpulse.ui.screens.SetupGuideScreen
import com.naryzach.tailpulse.ui.screens.TailscaleDiscoveryDialog
import com.naryzach.tailpulse.ui.theme.TailPulseTheme
import com.naryzach.tailpulse.ui.viewmodel.FleetViewModel
import java.util.UUID

enum class Screen {
    FLEET,
    PROXMOX_COCKPIT,
    PROXMOX_SHELL,
    HOST_DETAIL,
    GUIDE
}

class MainActivity : ComponentActivity() {
    private val viewModel: FleetViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            TailPulseTheme {
                MainContent(viewModel = viewModel)
            }
        }
    }
}

@Composable
fun MainContent(viewModel: FleetViewModel) {
    val servers by viewModel.servers.collectAsState()
    val snapshots by viewModel.snapshots.collectAsState()
    val isRefreshing by viewModel.isRefreshing.collectAsState()
    val isLiveMode by viewModel.isLiveMode.collectAsState()
    val selectedServerId by viewModel.selectedServerId.collectAsState()

    // Tailscale auto-discovery state
    val discoveredDevices by viewModel.discoveredDevices.collectAsState()
    val isDiscoveringTailnet by viewModel.isDiscoveringTailnet.collectAsState()
    val tailnetError by viewModel.tailnetError.collectAsState()
    val tailscaleApiKey by viewModel.tailscaleApiKey.collectAsState()
    val tailscaleTailnet by viewModel.tailscaleTailnet.collectAsState()

    val context = LocalContext.current
    var currentScreen by rememberSaveable { mutableStateOf(Screen.FLEET) }
    var showAddServerDialog by rememberSaveable { mutableStateOf(false) }
    var showDiscoveryDialog by rememberSaveable { mutableStateOf(false) }
    var editingServer by remember { mutableStateOf<ServerNode?>(null) }
    var activeShellTarget by remember { mutableStateOf<PveShellTarget?>(null) }

    val selectedServer = servers.find { it.id == selectedServerId }

    BackHandler(enabled = currentScreen != Screen.FLEET) {
        if (currentScreen == Screen.PROXMOX_SHELL) {
            currentScreen = Screen.PROXMOX_COCKPIT
            activeShellTarget = null
        } else {
            currentScreen = Screen.FLEET
            viewModel.selectServer(null)
        }
    }

    when (currentScreen) {
        Screen.FLEET -> {
            FleetScreen(
                servers = servers,
                snapshots = snapshots,
                discoveredDevices = discoveredDevices,
                isRefreshing = isRefreshing,
                isLiveMode = isLiveMode,
                onToggleLiveMode = { viewModel.toggleLiveMode() },
                onRefresh = { viewModel.refreshAll() },
                onSelectServer = { server ->
                    viewModel.selectServer(server.id)
                    currentScreen = when {
                        server.type == ServerType.PROXMOX && server.connectionMode == ConnectionMode.PROXMOX_API -> {
                            Screen.PROXMOX_COCKPIT
                        }
                        else -> Screen.HOST_DETAIL
                    }
                },
                onEditServer = { server ->
                    editingServer = server
                    showAddServerDialog = true
                },
                onAddServer = {
                    editingServer = null
                    showAddServerDialog = true
                },
                onOpenDiscovery = { showDiscoveryDialog = true },
                onOpenGuide = { currentScreen = Screen.GUIDE },
                onConfigureDiscoveredDevice = { device ->
                    val inferredType = device.inferredServerType
                    editingServer = ServerNode(
                        id = UUID.randomUUID().toString(),
                        name = device.cleanName,
                        type = inferredType,
                        host = device.tailscaleIpv4,
                        port = if (inferredType == ServerType.PROXMOX) 8006 else 9190,
                        connectionMode = if (inferredType == ServerType.PROXMOX) ConnectionMode.PROXMOX_API else ConnectionMode.PULSE_AGENT,
                        isAutoDiscovered = true,
                        tailscaleOs = device.os
                    )
                    showAddServerDialog = true
                }
            )
        }

        Screen.PROXMOX_COCKPIT -> {
            if (selectedServer != null) {
                ProxmoxCockpitScreen(
                    server = selectedServer,
                    snapshot = snapshots[selectedServer.id],
                    isLiveMode = isLiveMode,
                    onToggleLiveMode = { viewModel.toggleLiveMode() },
                    onBack = {
                        currentScreen = Screen.FLEET
                        viewModel.selectServer(null)
                    },
                    onRefresh = { viewModel.refreshServer(selectedServer) },
                    onEdit = {
                        editingServer = selectedServer
                        showAddServerDialog = true
                    },
                    onGuestAction = { vmid, isLxc, action ->
                        viewModel.triggerGuestAction(selectedServer, vmid, isLxc, action)
                    },
                    onNodePowerAction = { command ->
                        viewModel.triggerNodePowerAction(selectedServer, command) { result ->
                            val msg = if (result.isSuccess) {
                                "Sent '$command' to ${selectedServer.name}"
                            } else {
                                result.exceptionOrNull()?.localizedMessage ?: "Failed to $command node"
                            }
                            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                        }
                    },
                    onOpenShell = { target ->
                        activeShellTarget = target
                        currentScreen = Screen.PROXMOX_SHELL
                    }
                )
            } else {
                currentScreen = Screen.FLEET
            }
        }

        Screen.PROXMOX_SHELL -> {
            val target = activeShellTarget
            if (selectedServer != null && target != null) {
                ProxmoxShellScreen(
                    server = selectedServer,
                    target = target,
                    proxmoxService = viewModel.proxmoxService,
                    cachedTicket = viewModel.getCachedPveTicket(selectedServer.id),
                    onTicketAcquired = { ticket ->
                        viewModel.cachePveTicket(selectedServer.id, ticket)
                    },
                    onClearCachedTicket = {
                        viewModel.clearCachedPveTicket(selectedServer.id)
                    },
                    onSavePassword = { newPassword ->
                        viewModel.saveServer(selectedServer.copy(pvePassword = newPassword))
                    },
                    onBack = {
                        currentScreen = Screen.PROXMOX_COCKPIT
                        activeShellTarget = null
                    }
                )
            } else {
                currentScreen = Screen.PROXMOX_COCKPIT
            }
        }

        Screen.HOST_DETAIL -> {
            if (selectedServer != null) {
                HostDetailScreen(
                    server = selectedServer,
                    snapshot = snapshots[selectedServer.id],
                    isLiveMode = isLiveMode,
                    onToggleLiveMode = { viewModel.toggleLiveMode() },
                    onBack = {
                        currentScreen = Screen.FLEET
                        viewModel.selectServer(null)
                    },
                    onRefresh = { viewModel.refreshServer(selectedServer) },
                    onEdit = {
                        editingServer = selectedServer
                        showAddServerDialog = true
                    }
                )
            } else {
                currentScreen = Screen.FLEET
            }
        }

        Screen.GUIDE -> {
            SetupGuideScreen(
                onBack = { currentScreen = Screen.FLEET }
            )
        }
    }

    if (showAddServerDialog) {
        AddEditServerDialog(
            initialServer = editingServer,
            onDismiss = {
                showAddServerDialog = false
                editingServer = null
            },
            onSave = { newServer ->
                viewModel.saveServer(newServer)
                showAddServerDialog = false
                editingServer = null
            },
            onDelete = { serverToDelete ->
                viewModel.deleteServer(serverToDelete.id)
                showAddServerDialog = false
                editingServer = null
                if (selectedServerId == serverToDelete.id) {
                    currentScreen = Screen.FLEET
                    viewModel.selectServer(null)
                }
            }
        )
    }

    if (showDiscoveryDialog) {
        TailscaleDiscoveryDialog(
            initialApiKey = tailscaleApiKey,
            initialTailnet = tailscaleTailnet,
            discoveredDevices = discoveredDevices,
            configuredServers = servers,
            isLoading = isDiscoveringTailnet,
            errorMessage = tailnetError,
            onDismiss = { showDiscoveryDialog = false },
            onDiscover = { key, net -> viewModel.discoverTailnet(key, net) },
            onSelectDeviceToConfigure = { device ->
                showDiscoveryDialog = false
                val inferredType = device.inferredServerType
                editingServer = ServerNode(
                    id = UUID.randomUUID().toString(),
                    name = device.cleanName,
                    type = inferredType,
                    host = device.tailscaleIpv4,
                    port = if (inferredType == ServerType.PROXMOX) 8006 else 9190,
                    connectionMode = if (inferredType == ServerType.PROXMOX) ConnectionMode.PROXMOX_API else ConnectionMode.PULSE_AGENT,
                    isAutoDiscovered = true,
                    tailscaleOs = device.os
                )
                showAddServerDialog = true
            }
        )
    }
}
