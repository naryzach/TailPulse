package com.naryzach.tailpulse.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.LaptopMac
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.naryzach.tailpulse.data.ServerHealthSnapshot
import com.naryzach.tailpulse.data.ServerNode
import com.naryzach.tailpulse.data.ServerType
import com.naryzach.tailpulse.ui.components.MetricBar
import com.naryzach.tailpulse.ui.components.StatusBadge
import com.naryzach.tailpulse.ui.theme.AccentOrange
import com.naryzach.tailpulse.ui.theme.AccentPurple
import com.naryzach.tailpulse.ui.theme.AccentRed
import com.naryzach.tailpulse.ui.theme.AccentYellow
import com.naryzach.tailpulse.ui.theme.BgDark
import com.naryzach.tailpulse.ui.theme.BorderDark
import com.naryzach.tailpulse.ui.theme.PrimaryBlue
import com.naryzach.tailpulse.ui.theme.SecondaryTeal
import com.naryzach.tailpulse.ui.theme.SurfaceDark
import com.naryzach.tailpulse.ui.theme.SurfaceVariantDark
import com.naryzach.tailpulse.ui.theme.TextMuted
import com.naryzach.tailpulse.ui.theme.TextPrimary
import com.naryzach.tailpulse.ui.theme.TextSecondary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FleetScreen(
    servers: List<ServerNode>,
    snapshots: Map<String, ServerHealthSnapshot>,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    onSelectServer: (ServerNode) -> Unit,
    onAddServer: () -> Unit,
    onOpenGuide: () -> Unit
) {
    val onlineCount = snapshots.values.count { it.isOnline }
    val totalCount = servers.size
    val totalGuests = snapshots.values.sumOf { it.guestCountRunning }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(if (onlineCount > 0) SecondaryTeal else AccentYellow)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "TailPulse",
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                    }
                },
                actions = {
                    IconButton(onClick = onOpenGuide) {
                        Icon(
                            imageVector = Icons.Default.HelpOutline,
                            contentDescription = "Setup Guide",
                            tint = TextSecondary
                        )
                    }
                    IconButton(onClick = onRefresh) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Refresh",
                            tint = if (isRefreshing) PrimaryBlue else TextPrimary
                        )
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = BgDark
                )
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = onAddServer,
                containerColor = PrimaryBlue,
                contentColor = TextPrimary
            ) {
                Icon(imageVector = Icons.Default.Add, contentDescription = "Add Server")
            }
        },
        containerColor = BgDark
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Homelab Fleet Overview Stats Banner
            item {
                FleetStatsBanner(
                    onlineCount = onlineCount,
                    totalCount = totalCount,
                    totalGuests = totalGuests
                )
            }

            item {
                Text(
                    text = "SERVERS & NODES",
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    color = TextSecondary,
                    modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)
                )
            }

            if (servers.isEmpty()) {
                item {
                    EmptyFleetState(onAddServer = onAddServer)
                }
            } else {
                items(servers, key = { it.id }) { server ->
                    val snapshot = snapshots[server.id]
                    ServerCard(
                        server = server,
                        snapshot = snapshot,
                        onClick = { onSelectServer(server) }
                    )
                }
            }

            item {
                Spacer(modifier = Modifier.height(72.dp))
            }
        }
    }
}

@Composable
fun FleetStatsBanner(
    onlineCount: Int,
    totalCount: Int,
    totalGuests: Int
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceDark)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically
        ) {
            StatItem(
                label = "Nodes Online",
                value = "$onlineCount / $totalCount",
                color = if (onlineCount == totalCount && totalCount > 0) SecondaryTeal else AccentYellow
            )
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(36.dp)
                    .background(BorderDark)
            )
            StatItem(
                label = "VMs & LXCs",
                value = "$totalGuests Active",
                color = PrimaryBlue
            )
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(36.dp)
                    .background(BorderDark)
            )
            StatItem(
                label = "Tailnet",
                value = "Protected",
                color = AccentPurple
            )
        }
    }
}

@Composable
fun StatItem(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            color = color
        )
        Text(
            text = label,
            fontSize = 11.sp,
            color = TextSecondary
        )
    }
}

@Composable
fun ServerCard(
    server: ServerNode,
    snapshot: ServerHealthSnapshot?,
    onClick: () -> Unit
) {
    val isOnline = snapshot?.isOnline == true
    val typeIcon: ImageVector = when (server.type) {
        ServerType.PROXMOX -> Icons.Default.Dns
        ServerType.MACOS_PULSE -> Icons.Default.LaptopMac
        ServerType.LINUX_PULSE -> Icons.Default.Computer
        ServerType.GENERIC_HTTP -> Icons.Default.Storage
    }

    val typeColor: Color = when (server.type) {
        ServerType.PROXMOX -> AccentOrange
        ServerType.MACOS_PULSE -> AccentPurple
        ServerType.LINUX_PULSE -> SecondaryTeal
        ServerType.GENERIC_HTTP -> PrimaryBlue
    }

    val typeLabel = when (server.type) {
        ServerType.PROXMOX -> "PROXMOX VE"
        ServerType.MACOS_PULSE -> "MACOS"
        ServerType.LINUX_PULSE -> "LINUX"
        ServerType.GENERIC_HTTP -> "HTTP AGENT"
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceDark)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(typeColor.copy(alpha = 0.15f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = typeIcon,
                            contentDescription = null,
                            tint = typeColor,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = server.name,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = typeLabel,
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.SemiBold,
                                color = typeColor
                            )
                            Text(
                                text = " • ${server.host}",
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                color = TextMuted
                            )
                        }
                    }
                }
                StatusBadge(
                    isOnline = isOnline,
                    pingMs = snapshot?.pingMs ?: 0
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (isOnline && snapshot != null) {
                // Metric Bars
                MetricBar(
                    title = "CPU Usage",
                    percent = snapshot.cpuPercent,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
                MetricBar(
                    title = "RAM Usage",
                    percent = snapshot.ramPercent,
                    modifier = Modifier.padding(bottom = 8.dp)
                )

                // Sub-info row (Storage / Temps / Guests)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    if (server.type == ServerType.PROXMOX) {
                        Text(
                            text = "RootFS: ${String.format("%.1f%%", snapshot.diskPercent)}",
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            color = TextSecondary
                        )
                        Text(
                            text = "${snapshot.guestCountRunning} / ${snapshot.guestCountTotal} VMs/LXCs",
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold,
                            color = PrimaryBlue
                        )
                    } else {
                        val tempText = snapshot.avgTempCelsius?.let { String.format("%.1f°C", it) } ?: "Nominal"
                        Text(
                            text = "Disk: ${String.format("%.1f%%", snapshot.diskPercent)}",
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            color = TextSecondary
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Thermostat,
                                contentDescription = null,
                                tint = AccentYellow,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(modifier = Modifier.width(2.dp))
                            Text(
                                text = tempText,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                color = TextSecondary
                            )
                        }
                    }
                }
            } else {
                // Offline banner
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(SurfaceVariantDark)
                        .padding(10.dp)
                ) {
                    Text(
                        text = snapshot?.errorMessage ?: "Host unreachable. Verify Tailscale connection.",
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace,
                        color = AccentRed
                    )
                }
            }
        }
    }
}

@Composable
fun EmptyFleetState(onAddServer: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceDark)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Default.Dns,
                contentDescription = null,
                tint = TextSecondary,
                modifier = Modifier.size(48.dp)
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "No Servers Configured",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = TextPrimary
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Add your Proxmox VE server or Mac over Tailscale to begin monitoring.",
                fontSize = 13.sp,
                color = TextSecondary
            )
        }
    }
}
