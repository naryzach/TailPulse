package com.naryzach.tailpulse.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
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
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.naryzach.tailpulse.data.ServerHealthSnapshot
import com.naryzach.tailpulse.data.ServerNode
import com.naryzach.tailpulse.data.ServerType
import com.naryzach.tailpulse.data.TailscaleDevice
import com.naryzach.tailpulse.data.formatByteSize
import com.naryzach.tailpulse.data.formatStorageUsagePair
import com.naryzach.tailpulse.data.formatUptimeShort
import com.naryzach.tailpulse.data.state
import com.naryzach.tailpulse.ui.components.LiveIndicator
import com.naryzach.tailpulse.ui.components.MetricBar
import com.naryzach.tailpulse.ui.components.ProblemBanner
import com.naryzach.tailpulse.ui.components.StatusBadge
import com.naryzach.tailpulse.ui.theme.AccentOrange
import com.naryzach.tailpulse.ui.theme.AccentPurple
import com.naryzach.tailpulse.ui.theme.AccentYellow
import com.naryzach.tailpulse.ui.theme.BgDark
import com.naryzach.tailpulse.ui.theme.BorderDark
import com.naryzach.tailpulse.ui.theme.PrimaryBlue
import com.naryzach.tailpulse.ui.theme.SecondaryTeal
import com.naryzach.tailpulse.ui.theme.StatusOffline
import com.naryzach.tailpulse.ui.theme.StatusOnline
import com.naryzach.tailpulse.ui.theme.SurfaceDark
import com.naryzach.tailpulse.ui.theme.TextMuted
import com.naryzach.tailpulse.ui.theme.TextPrimary
import com.naryzach.tailpulse.ui.theme.TextSecondary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FleetScreen(
    servers: List<ServerNode>?,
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
    val serverList = servers.orEmpty()
    val onlineCount = serverList.count { snapshots[it.id]?.isOnline == true }
    val totalGuests = serverList.sumOf { snapshots[it.id]?.guestCountRunning ?: 0 }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "TailPulse",
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                actions = {
                    LiveIndicator(isLive = isLiveMode, onToggle = onToggleLiveMode)
                    IconButton(onClick = onOpenGuide) {
                        Icon(
                            imageVector = Icons.Default.HelpOutline,
                            contentDescription = "Setup guide",
                            tint = TextSecondary
                        )
                    }
                    IconButton(onClick = onRefresh, enabled = !isRefreshing) {
                        if (isRefreshing) {
                            CircularProgressIndicator(color = PrimaryBlue, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                        } else {
                            Icon(imageVector = Icons.Default.Refresh, contentDescription = "Refresh", tint = TextPrimary)
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = BgDark)
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = onAddServer,
                containerColor = PrimaryBlue,
                contentColor = TextPrimary
            ) {
                Icon(imageVector = Icons.Default.Add, contentDescription = "Add server")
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
                    totalCount = serverList.size,
                    totalGuests = totalGuests,
                    onOpenDiscovery = onOpenDiscovery
                )
            }

            val unconfigured = discoveredDevices.filter { it.isComputer && !it.isAmong(serverList) }

            if (unconfigured.isNotEmpty()) {
                item {
                    Column(modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "FOUND ON THE TAILNET (${unconfigured.size})",
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                color = PrimaryBlue,
                                modifier = Modifier.weight(1f)
                            )
                            if (unconfigured.size > 3) {
                                TextButton(onClick = onOpenDiscovery) {
                                    Text(text = "See all", fontSize = 12.sp, color = PrimaryBlue)
                                }
                            }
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
                    text = "SERVERS",
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    color = TextSecondary,
                    modifier = Modifier.padding(top = 6.dp, bottom = 2.dp)
                )
            }

            if (servers == null) {
                return@LazyColumn // They are being read.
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
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            StatItem(
                label = "Online",
                value = "$onlineCount / $totalCount",
                color = when {
                    totalCount == 0 -> TextSecondary
                    onlineCount == totalCount -> SecondaryTeal
                    else -> AccentYellow
                },
                modifier = Modifier.weight(1f)
            )
            Box(
                modifier = Modifier
                    .align(Alignment.CenterVertically)
                    .width(1.dp)
                    .height(30.dp)
                    .background(BorderDark)
            )
            StatItem(
                label = "Running guests",
                value = "$totalGuests",
                color = PrimaryBlue,
                modifier = Modifier.weight(1f)
            )
            Box(
                modifier = Modifier
                    .align(Alignment.CenterVertically)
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
                    text = "Find computers",
                    fontSize = 10.sp,
                    lineHeight = 14.sp,
                    color = TextSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 6.dp)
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
            lineHeight = 14.sp,
            color = TextSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 6.dp)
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
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(if (device.isOnline) StatusOnline else StatusOffline)
                        )
                    }
                    Text(
                        text = "${device.tailscaleIpv4} • ${device.systemName}",
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        color = TextMuted
                    )
                }
            }

            Button(
                onClick = onConfigure,
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 14.dp)
            ) {
                Text(text = "Add", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ServerCard(
    server: ServerNode,
    snapshot: ServerHealthSnapshot?,
    onClick: () -> Unit,
    onEdit: () -> Unit
) {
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
        ServerType.PROXMOX -> "PROXMOX VE"
        ServerType.WINDOWS -> "WINDOWS"
        ServerType.MACOS -> "macOS"
        ServerType.LINUX -> "LINUX"
        ServerType.GENERIC_HOST -> "HOST"
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceDark)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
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
                            lineHeight = 20.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = typeLabel,
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                color = typeColor,
                                maxLines = 1,
                                modifier = Modifier.align(Alignment.CenterVertically)
                            )
                            StatusBadge(state = snapshot.state, pingMs = snapshot?.pingMs ?: 0)
                        }
                    }
                }
                // The gear ends where the bars below end, its touch area reaches further.
                IconButton(onClick = onEdit, modifier = Modifier.offset(x = 14.dp)) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = "Edit ${server.name}",
                        tint = TextMuted,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Text(
                text = server.host,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 4.dp)
            )
            ProblemBanner(snapshot, modifier = Modifier.padding(top = 12.dp))

            if (snapshot?.metricsAt != null) {
                Spacer(modifier = Modifier.height(12.dp))
                MetricBar(
                    title = "CPU",
                    percent = snapshot.cpuPercent,
                    modifier = Modifier.padding(bottom = 8.dp)
                )

                val ramDetail = if (snapshot.ramTotalBytes > 0L) {
                    formatStorageUsagePair(snapshot.ramUsedBytes, snapshot.ramTotalBytes)
                } else ""
                MetricBar(
                    title = "RAM",
                    percent = snapshot.ramPercent,
                    detailText = ramDetail,
                    modifier = Modifier.padding(bottom = 8.dp)
                )

                // Main Storage Drive Metric Bar (name, % used, space used / total, free space)
                val storageTitle = if (snapshot.primaryStorageName.isNotBlank()) {
                    "Disk • ${snapshot.primaryStorageName}"
                } else {
                    "Disk"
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
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (server.type == ServerType.PROXMOX) {
                        val pveStatus = snapshot.rawPveStatus
                        val leftLabel = when {
                            pveStatus != null && pveStatus.uptime > 0L -> "Up ${formatUptimeShort(pveStatus.uptime)}"
                            pveStatus != null && pveStatus.rootfs.total > 0L -> {
                                val rootPct = pveStatus.rootfs.used.toFloat() / pveStatus.rootfs.total.toFloat() * 100f
                                "Root ${String.format("%.1f%%", rootPct)}"
                            }
                            else -> ""
                        }
                        Text(
                            text = leftLabel,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            color = TextSecondary
                        )
                        Text(
                            text = when {
                                snapshot.guestCountTotal > 0 -> "${snapshot.guestCountRunning} of ${snapshot.guestCountTotal} guests running"
                                pveStatus != null -> "No guests"
                                else -> ""
                            },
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
                        val heatText = snapshot.maxTempCelsius?.let { String.format("%.1f°C", it) }
                            ?: "Slowed by heat".takeIf { snapshot.rawPulseMetrics?.thermalState == "limited" }
                        Text(
                            text = leftText,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            color = TextSecondary
                        )
                        if (heatText != null) Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Thermostat,
                                contentDescription = null,
                                tint = AccentYellow,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = heatText,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                color = TextSecondary
                            )
                        }
                    }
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
                text = "No servers yet",
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                color = TextPrimary
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Let TailPulse find the computers on your tailnet, or add one yourself.",
                fontSize = 13.sp,
                lineHeight = 18.sp,
                color = TextSecondary,
                textAlign = TextAlign.Center,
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
                    Text("Find on the tailnet", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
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
                    Text("Add a server", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
