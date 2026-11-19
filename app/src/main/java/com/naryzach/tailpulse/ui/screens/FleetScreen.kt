package com.naryzach.tailpulse.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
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
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.LaptopMac
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.naryzach.tailpulse.data.ConnectionMode
import com.naryzach.tailpulse.data.ServerHealthSnapshot
import com.naryzach.tailpulse.data.ServerNode
import com.naryzach.tailpulse.data.ServerType
import com.naryzach.tailpulse.data.TailscaleDevice
import com.naryzach.tailpulse.data.formatByteSize
import com.naryzach.tailpulse.data.formatStorageUsagePair
import com.naryzach.tailpulse.data.formatUptimeShort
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
import com.naryzach.tailpulse.ui.theme.StatusOffline
import com.naryzach.tailpulse.ui.theme.StatusOnline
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
    discoveredDevices: List<TailscaleDevice>,
    isRefreshing: Boolean,
    isLiveMode: Boolean,
    onToggleLiveMode: () -> Unit,
    onRefresh: () -> Unit,
    onSelectServer: (ServerNode) -> Unit,
    onAddServer: () -> Unit,
    onOpenDiscovery: () -> Unit,
    onOpenGuide: () -> Unit,
    onConfigureDiscoveredDevice: (TailscaleDevice) -> Unit,
    onEditServer: (ServerNode) -> Unit
) {
    val onlineCount = snapshots.values.count { it.isOnline }
    val totalCount = servers.size
    val totalGuests = snapshots.values.sumOf { it.guestCountRunning }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(vertical = 4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(if (onlineCount > 0) SecondaryTeal else if (totalCount == 0) PrimaryBlue else AccentYellow)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "TailPulse",
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                    }
                },
                actions = {
                    com.naryzach.tailpulse.ui.components.LiveIndicator(
                        isLive = isLiveMode,
                        onToggle = onToggleLiveMode,
                        modifier = Modifier.padding(end = 4.dp)
                    )
                    IconButton(onClick = onOpenDiscovery) {
                        Icon(
                            imageVector = Icons.Default.Security,
                            contentDescription = "Tailnet Discovery",
                            tint = PrimaryBlue
                        )
                    }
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
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = BgDark)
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
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Fleet Stats Banner
            item {
                FleetStatsBanner(
                    onlineCount = onlineCount,
                    totalCount = totalCount,
                    totalGuests = totalGuests,
                    onOpenDiscovery = onOpenDiscovery
                )
            }

            // Unconfigured Tailnet Devices Section (if any were discovered)
            val unconfigured = discoveredDevices.filter { dev ->
                servers.none {
                    it.host.equals(dev.tailscaleIpv4, ignoreCase = true) ||
                            it.host.equals(dev.hostname, ignoreCase = true) ||
                            it.host.equals(dev.name, ignoreCase = true)
                }
            }

            if (unconfigured.isNotEmpty()) {
                item {
                    Column(modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "DISCOVERED ON TAILNET (${unconfigured.size})",
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                color = PrimaryBlue
                            )
                            Text(
                                text = "Add Credentials",
                                fontSize = 11.sp,
                                color = TextMuted
                            )
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            unconfigured.take(3).forEach { device ->
                                UnconfiguredDeviceCard(
                                    device = device,
                                    onConfigure = { onConfigureDiscoveredDevice(device) }
                                )
                            }
                        }
                    }
                }
            }

            // Configured Servers Section
            item {
                Text(
                    text = "MONITORED SERVERS",
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    color = TextSecondary,
                    modifier = Modifier.padding(top = 6.dp, bottom = 2.dp)
                )
            }

            if (servers.isEmpty()) {
                item {
                    EmptyFleetState(
                        onAddServer = onAddServer,
                        onOpenDiscovery = onOpenDiscovery
                    )
                }
            } else {
                items(servers, key = { it.id }) { server ->
                    val snapshot = snapshots[server.id]
                    ServerCard(
                        server = server,
                        snapshot = snapshot,
                        onClick = { onSelectServer(server) },
                        onEdit = { onEditServer(server) }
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
    totalGuests: Int,
    onOpenDiscovery: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceDark)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            StatItem(
                label = "Nodes Online",
                value = "$onlineCount / $totalCount",
                color = if (onlineCount == totalCount && totalCount > 0) SecondaryTeal else AccentYellow,
                modifier = Modifier.weight(1f)
            )
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(30.dp)
                    .background(BorderDark)
            )
            StatItem(
                label = "VMs & LXCs",
                value = "$totalGuests Active",
                color = PrimaryBlue,
                modifier = Modifier.weight(1f)
            )
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(30.dp)
                    .background(BorderDark)
            )
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .weight(1f)
                    .clickable(onClick = onOpenDiscovery)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Security,
                        contentDescription = null,
                        tint = AccentPurple,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = "Tailnet",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        color = AccentPurple,
                        maxLines = 1
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Auto-Scan",
                    fontSize = 10.sp,
                    color = TextSecondary,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
fun StatItem(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = modifier) {
        Text(
            text = value,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            color = color,
            maxLines = 1
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            fontSize = 10.sp,
            color = TextSecondary,
            maxLines = 1
        )
    }
}

@Composable
fun UnconfiguredDeviceCard(
    device: TailscaleDevice,
    onConfigure: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceDark)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f).padding(end = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(PrimaryBlue.copy(alpha = 0.15f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = when (device.inferredServerType) {
                            ServerType.PROXMOX -> Icons.Default.Dns
                            ServerType.MACOS -> Icons.Default.LaptopMac
                            else -> Icons.Default.Computer
                        },
                        contentDescription = null,
                        tint = PrimaryBlue,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = device.cleanName,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(if (device.online) StatusOnline else StatusOffline)
                        )
                    }
                    Text(
                        text = "${device.tailscaleIpv4} • ${device.os}",
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        color = TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Button(
                onClick = onConfigure,
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                modifier = Modifier.defaultMinSize(minHeight = 32.dp)
            ) {
                Icon(imageVector = Icons.Default.VpnKey, contentDescription = null, modifier = Modifier.size(13.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(text = "Add Keys", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
        }
    }
}

@Composable
fun ServerCard(
    server: ServerNode,
    snapshot: ServerHealthSnapshot?,
    onClick: () -> Unit,
    onEdit: () -> Unit
) {
    val isOnline = snapshot?.isOnline == true
    val typeIcon: ImageVector = when (server.type) {
        ServerType.PROXMOX -> Icons.Default.Dns
        ServerType.WINDOWS -> Icons.Default.Computer
        ServerType.MACOS -> Icons.Default.LaptopMac
        ServerType.LINUX -> Icons.Default.Computer
        ServerType.GENERIC_HOST -> Icons.Default.Storage
    }

    val typeColor: Color = when (server.type) {
        ServerType.PROXMOX -> AccentOrange
        ServerType.WINDOWS -> PrimaryBlue
        ServerType.MACOS -> AccentPurple
        ServerType.LINUX -> SecondaryTeal
        ServerType.GENERIC_HOST -> PrimaryBlue
    }

    val typeLabel = when (server.type) {
        ServerType.PROXMOX -> if (server.connectionMode == ConnectionMode.DIRECT_SSH) "PVE (SSH)" else "PROXMOX VE"
        ServerType.WINDOWS -> if (server.connectionMode == ConnectionMode.DIRECT_SSH) "WINDOWS (SSH)" else "WINDOWS"
        ServerType.MACOS -> if (server.connectionMode == ConnectionMode.DIRECT_SSH) "MACOS (SSH)" else "MACOS"
        ServerType.LINUX -> if (server.connectionMode == ConnectionMode.DIRECT_SSH) "LINUX (SSH)" else "LINUX"
        ServerType.GENERIC_HOST -> "HOST"
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceDark)
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            // Header Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(10.dp))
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
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = typeLabel,
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                color = typeColor
                            )
                            Text(
                                text = " • ${server.host}",
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                color = TextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StatusBadge(
                        isOnline = isOnline,
                        pingMs = snapshot?.pingMs ?: 0
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    IconButton(
                        onClick = onEdit,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = "Edit Configuration",
                            tint = TextMuted,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            if (isOnline && snapshot != null) {
                // Metric Bars
                MetricBar(
                    title = "CPU Usage",
                    percent = snapshot.cpuPercent,
                    modifier = Modifier.padding(bottom = 8.dp)
                )

                val ramDetail = if (snapshot.ramTotalBytes > 0L) {
                    formatStorageUsagePair(snapshot.ramUsedBytes, snapshot.ramTotalBytes)
                } else ""
                MetricBar(
                    title = "RAM Usage",
                    percent = snapshot.ramPercent,
                    detailText = ramDetail,
                    modifier = Modifier.padding(bottom = 8.dp)
                )

                // Main Storage Drive Metric Bar (name, % used, space used / total, free space)
                val storageTitle = if (snapshot.primaryStorageName.isNotBlank()) {
                    "Storage • ${snapshot.primaryStorageName}"
                } else {
                    "Main Storage"
                }
                val storageUsageDetail = if (snapshot.primaryStorageTotalBytes > 0L) {
                    "${formatStorageUsagePair(snapshot.primaryStorageUsedBytes, snapshot.primaryStorageTotalBytes)} used"
                } else ""
                val storageFreeSubtitle = if (snapshot.primaryStorageTotalBytes > 0L) {
                    "${formatByteSize(snapshot.primaryStorageFreeBytes)} free"
                } else ""

                MetricBar(
                    title = storageTitle,
                    percent = snapshot.diskPercent,
                    subtitle = storageFreeSubtitle,
                    detailText = storageUsageDetail,
                    modifier = Modifier.padding(bottom = 8.dp)
                )

                // Sub-info Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (server.type == ServerType.PROXMOX) {
                        val pveStatus = snapshot.rawPveStatus
                        val leftLabel = when {
                            pveStatus != null && pveStatus.uptime > 0L -> "Up ${formatUptimeShort(pveStatus.uptime)}"
                            pveStatus != null && pveStatus.rootfs.total > 0L -> {
                                val rootPct = pveStatus.rootfs.used.toFloat() / pveStatus.rootfs.total.toFloat() * 100f
                                "RootFS: ${String.format("%.1f%%", rootPct)}"
                            }
                            else -> "Proxmox VE"
                        }
                        Text(
                            text = leftLabel,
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
                        val uptimeSec = snapshot.rawPulseMetrics?.uptimeSeconds ?: 0L
                        val leftText = if (uptimeSec > 0L) {
                            "Up ${formatUptimeShort(uptimeSec)}"
                        } else {
                            "Disk: ${String.format("%.1f%%", snapshot.diskPercent)}"
                        }
                        val tempText = snapshot.avgTempCelsius?.let { String.format("%.1f°C", it) } ?: "Nominal"
                        Text(
                            text = leftText,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            color = TextSecondary
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Thermostat,
                                contentDescription = null,
                                tint = AccentYellow,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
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
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = snapshot?.errorMessage ?: "Host unreachable. Verify Tailscale / credentials.",
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        fontFamily = FontFamily.Monospace,
                        color = AccentRed
                    )
                }
            }
        }
    }
}

@Composable
fun EmptyFleetState(
    onAddServer: () -> Unit,
    onOpenDiscovery: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceDark)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(26.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(CircleShape)
                    .background(PrimaryBlue.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Security,
                    contentDescription = null,
                    tint = PrimaryBlue,
                    modifier = Modifier.size(28.dp)
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "No Hardcoded Servers",
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                color = TextPrimary
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Auto-discover nodes online on your Tailnet, or manually add your Proxmox and Mac server credentials.",
                fontSize = 13.sp,
                lineHeight = 18.sp,
                color = TextSecondary,
                modifier = Modifier.padding(horizontal = 8.dp)
            )

            Spacer(modifier = Modifier.height(20.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onOpenDiscovery,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                    contentPadding = PaddingValues(vertical = 12.dp)
                ) {
                    Icon(imageVector = Icons.Default.Security, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Auto-Discover on Tailnet", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
                OutlinedButton(
                    onClick = onAddServer,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = TextPrimary),
                    contentPadding = PaddingValues(vertical = 12.dp)
                ) {
                    Icon(imageVector = Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Add Node Manually", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
