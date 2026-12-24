package com.naryzach.tailpulse

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.naryzach.tailpulse.data.ConnectionMode
import com.naryzach.tailpulse.data.PveShellTarget
import com.naryzach.tailpulse.data.ServerNode
import com.naryzach.tailpulse.data.ServerType
import com.naryzach.tailpulse.data.TailscaleDevice
import com.naryzach.tailpulse.ui.AgentSetup
import com.naryzach.tailpulse.ui.screens.AddEditServerDialog
import com.naryzach.tailpulse.ui.screens.FleetScreen
import com.naryzach.tailpulse.ui.screens.HostDetailScreen
import com.naryzach.tailpulse.ui.screens.ProxmoxCockpitScreen
import com.naryzach.tailpulse.ui.screens.ProxmoxShellScreen
import com.naryzach.tailpulse.ui.screens.SetupGuideScreen
import com.naryzach.tailpulse.ui.screens.TailscaleDiscoveryDialog
import com.naryzach.tailpulse.ui.theme.TailPulseTheme
import com.naryzach.tailpulse.ui.viewmodel.FleetViewModel
import kotlinx.coroutines.launch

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

        // The servers are only asked while the app is visible.
        lifecycleScope.launch { repeatOnLifecycle(Lifecycle.State.STARTED) { viewModel.poll() } }

        setContent {
            TailPulseTheme {
                MainContent(viewModel = viewModel)
            }
        }
    }
}

@Composable
fun MainContent(viewModel: FleetViewModel) {
    val servers by viewModel.servers.collectAsStateWithLifecycle()
    val snapshots by viewModel.snapshots.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()
    val isLiveMode by viewModel.isLiveMode.collectAsStateWithLifecycle()

    val discoveredDevices by viewModel.discoveredDevices.collectAsStateWithLifecycle()
    val isDiscoveringTailnet by viewModel.isDiscoveringTailnet.collectAsStateWithLifecycle()
    val tailnetError by viewModel.tailnetError.collectAsStateWithLifecycle()
    val tailscaleApiKey by viewModel.tailscaleApiKey.collectAsStateWithLifecycle()
    val tailscaleTailnet by viewModel.tailscaleTailnet.collectAsStateWithLifecycle()

    val context = LocalContext.current
    var currentScreen by rememberSaveable { mutableStateOf(Screen.FLEET) }
    var selectedServerId by rememberSaveable { mutableStateOf<String?>(null) }
    var activeShellTarget by remember { mutableStateOf<PveShellTarget?>(null) }

    // The server in the dialog: its id, an empty text for a new one, or null if the dialog is closed
    var editedServerId by rememberSaveable { mutableStateOf<String?>(null) }
    var suggestion by remember { mutableStateOf<ServerNode?>(null) }
    var showDiscoveryDialog by rememberSaveable { mutableStateOf(false) }

    val selectedServer = servers?.find { it.id == selectedServerId }

    // The server can be deleted or connected in another way while it is open.
    val screen = when {
        currentScreen == Screen.FLEET || currentScreen == Screen.GUIDE -> currentScreen
        selectedServer == null -> Screen.FLEET
        selectedServer.connectionMode != ConnectionMode.PROXMOX_API -> Screen.HOST_DETAIL
        currentScreen == Screen.PROXMOX_SHELL && activeShellTarget != null -> Screen.PROXMOX_SHELL
        else -> Screen.PROXMOX_COCKPIT
    }

    LaunchedEffect(selectedServer?.id) { viewModel.selectServer(selectedServer?.id) }
    LaunchedEffect(viewModel) {
        viewModel.messages.collect { Toast.makeText(context, it, Toast.LENGTH_LONG).show() }
    }

    fun goBack() {
        if (screen == Screen.PROXMOX_SHELL) {
            currentScreen = Screen.PROXMOX_COCKPIT
            activeShellTarget = null
        } else {
            currentScreen = Screen.FLEET
            selectedServerId = null
        }
    }

    fun configure(device: TailscaleDevice) {
        val isProxmox = device.inferredServerType == ServerType.PROXMOX
        suggestion = ServerNode(
            id = "",
            name = device.cleanName,
            type = device.inferredServerType,
            host = device.tailscaleIpv4,
            port = if (isProxmox) 8006 else AgentSetup.DEFAULT_PORT,
            connectionMode = if (isProxmox) ConnectionMode.PROXMOX_API else ConnectionMode.PULSE_AGENT,
            isAutoDiscovered = true,
            tailscaleOs = device.os
        )
        editedServerId = ""
    }

    BackHandler(enabled = screen != Screen.FLEET) { goBack() }

    // Keeps the tab and the scroll position of a screen while another one is open
    rememberSaveableStateHolder().SaveableStateProvider("$screen ${selectedServer?.id}") {
        when (screen) {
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
                        selectedServerId = server.id
                        currentScreen = Screen.HOST_DETAIL
                    },
                    onEditServer = { server -> editedServerId = server.id },
                    onAddServer = {
                        suggestion = null
                        editedServerId = ""
                    },
                    onOpenDiscovery = { showDiscoveryDialog = true },
                    onOpenGuide = { currentScreen = Screen.GUIDE },
                    onConfigureDiscoveredDevice = ::configure
                )
            }

            Screen.PROXMOX_COCKPIT -> selectedServer?.let { server ->
                ProxmoxCockpitScreen(
                    server = server,
                    snapshot = snapshots[server.id],
                    isLiveMode = isLiveMode,
                    onToggleLiveMode = { viewModel.toggleLiveMode() },
                    onBack = ::goBack,
                    onRefresh = { viewModel.refreshServer(server.id) },
                    onEdit = { editedServerId = server.id },
                    onGuestAction = { guest, action -> viewModel.triggerGuestAction(server, guest, action) },
                    onNodePowerAction = { command -> viewModel.triggerNodePowerAction(server, command) },
                    onOpenShell = { target ->
                        activeShellTarget = target
                        currentScreen = Screen.PROXMOX_SHELL
                    }
                )
            }

            Screen.PROXMOX_SHELL -> selectedServer?.let { server ->
                activeShellTarget?.let { target ->
                    ProxmoxShellScreen(
                        server = server,
                        target = target,
                        proxmoxService = viewModel.proxmoxService,
                        cachedTicket = viewModel.getCachedPveTicket(server.id),
                        onTicketAcquired = { ticket -> viewModel.cachePveTicket(server.id, ticket) },
                        onClearCachedTicket = { viewModel.clearCachedPveTicket(server.id) },
                        onSavePassword = { password -> viewModel.saveServer(server.copy(pvePassword = password)) },
                        onBack = ::goBack
                    )
                }
            }

            Screen.HOST_DETAIL -> selectedServer?.let { server ->
                HostDetailScreen(
                    server = server,
                    snapshot = snapshots[server.id],
                    isLiveMode = isLiveMode,
                    onToggleLiveMode = { viewModel.toggleLiveMode() },
                    onBack = ::goBack,
                    onRefresh = { viewModel.refreshServer(server.id) },
                    onEdit = { editedServerId = server.id }
                )
            }

            Screen.GUIDE -> SetupGuideScreen(onBack = ::goBack)
        }
    }

    val savedServers = servers.orEmpty()
    val editedServer = savedServers.find { it.id == editedServerId }
    if (editedServer != null || editedServerId == "") {
        AddEditServerDialog(
            server = editedServer,
            suggestion = suggestion,
            otherServers = savedServers.filter { it.id != editedServerId },
            onDismiss = { editedServerId = null },
            onSave = { server ->
                viewModel.saveServer(server)
                editedServerId = null
            },
            onDelete = { server ->
                viewModel.deleteServer(server.id)
                editedServerId = null
            }
        )
    }

    val savedApiKey = tailscaleApiKey
    val savedTailnet = tailscaleTailnet
    if (showDiscoveryDialog && savedApiKey != null && savedTailnet != null) {
        TailscaleDiscoveryDialog(
            initialApiKey = savedApiKey,
            initialTailnet = savedTailnet,
            discoveredDevices = discoveredDevices,
            configuredServers = savedServers,
            isLoading = isDiscoveringTailnet,
            errorMessage = tailnetError,
            onDismiss = { showDiscoveryDialog = false },
            onDiscover = { key, net -> viewModel.discoverTailnet(key, net) },
            onSelectDeviceToConfigure = { device ->
                showDiscoveryDialog = false
                configure(device)
            }
        )
    }
}
