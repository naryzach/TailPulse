package com.naryzach.tailpulse

import android.os.Bundle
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
import androidx.compose.runtime.setValue
import com.naryzach.tailpulse.data.ServerNode
import com.naryzach.tailpulse.data.ServerType
import com.naryzach.tailpulse.ui.screens.AddEditServerDialog
import com.naryzach.tailpulse.ui.screens.FleetScreen
import com.naryzach.tailpulse.ui.screens.MacDetailScreen
import com.naryzach.tailpulse.ui.screens.ProxmoxCockpitScreen
import com.naryzach.tailpulse.ui.screens.SetupGuideScreen
import com.naryzach.tailpulse.ui.theme.TailPulseTheme
import com.naryzach.tailpulse.ui.viewmodel.FleetViewModel

enum class Screen {
    FLEET,
    PROXMOX_COCKPIT,
    MAC_DETAIL,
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
    val selectedServerId by viewModel.selectedServerId.collectAsState()

    var currentScreen by remember { mutableStateOf(Screen.FLEET) }
    var showAddServerDialog by remember { mutableStateOf(false) }
    var editingServer by remember { mutableStateOf<ServerNode?>(null) }

    val selectedServer = servers.find { it.id == selectedServerId }

    BackHandler(enabled = currentScreen != Screen.FLEET) {
        currentScreen = Screen.FLEET
        viewModel.selectServer(null)
    }

    when (currentScreen) {
        Screen.FLEET -> {
            FleetScreen(
                servers = servers,
                snapshots = snapshots,
                isRefreshing = isRefreshing,
                onRefresh = { viewModel.refreshAll() },
                onSelectServer = { server ->
                    viewModel.selectServer(server.id)
                    currentScreen = when (server.type) {
                        ServerType.PROXMOX -> Screen.PROXMOX_COCKPIT
                        ServerType.MACOS_PULSE, ServerType.LINUX_PULSE, ServerType.GENERIC_HTTP -> Screen.MAC_DETAIL
                    }
                },
                onAddServer = {
                    editingServer = null
                    showAddServerDialog = true
                },
                onOpenGuide = { currentScreen = Screen.GUIDE }
            )
        }

        Screen.PROXMOX_COCKPIT -> {
            if (selectedServer != null) {
                ProxmoxCockpitScreen(
                    server = selectedServer,
                    snapshot = snapshots[selectedServer.id],
                    onBack = {
                        currentScreen = Screen.FLEET
                        viewModel.selectServer(null)
                    },
                    onRefresh = { viewModel.refreshServer(selectedServer) },
                    onGuestAction = { vmid, isLxc, action ->
                        viewModel.triggerGuestAction(selectedServer, vmid, isLxc, action)
                    }
                )
            } else {
                currentScreen = Screen.FLEET
            }
        }

        Screen.MAC_DETAIL -> {
            if (selectedServer != null) {
                MacDetailScreen(
                    server = selectedServer,
                    snapshot = snapshots[selectedServer.id],
                    onBack = {
                        currentScreen = Screen.FLEET
                        viewModel.selectServer(null)
                    },
                    onRefresh = { viewModel.refreshServer(selectedServer) }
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
            onDismiss = { showAddServerDialog = false },
            onSave = { newServer ->
                viewModel.saveServer(newServer)
                showAddServerDialog = false
            }
        )
    }
}
