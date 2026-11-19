package com.naryzach.tailpulse.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lan
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.SystemUpdateAlt
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.naryzach.tailpulse.data.PveAptUpdateItem
import com.naryzach.tailpulse.data.PveDiskItem
import com.naryzach.tailpulse.data.PveGuestItem
import com.naryzach.tailpulse.data.PveGuestNetworkInfo
import com.naryzach.tailpulse.data.PveNetworkInterface
import com.naryzach.tailpulse.data.PveServiceItem
import com.naryzach.tailpulse.data.PveShellTarget
import com.naryzach.tailpulse.data.PveStorageItem
import com.naryzach.tailpulse.data.PveTaskItem
import com.naryzach.tailpulse.data.ServerHealthSnapshot
import com.naryzach.tailpulse.data.ServerNode
import com.naryzach.tailpulse.data.formatByteSize
import com.naryzach.tailpulse.data.formatUptimeShort
import com.naryzach.tailpulse.ui.components.MetricBar
import com.naryzach.tailpulse.ui.components.MetricGaugeCard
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
fun ProxmoxCockpitScreen(
    server: ServerNode,
    snapshot: ServerHealthSnapshot?,
    isLiveMode: Boolean,
    onToggleLiveMode: () -> Unit,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onEdit: () -> Unit,
    onGuestAction: (vmid: Int, isLxc: Boolean, action: String) -> Unit,
    onNodePowerAction: (command: String) -> Unit,
    onOpenShell: (target: PveShellTarget) -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val resolvedNode = snapshot?.resolvedPveNodeName?.ifBlank { null } ?: server.pveNodeName.ifBlank { "pve" }
    val tabs = listOf(
        "Overview",
        "Guests (${snapshot?.pveGuests?.size ?: 0})",
        "Storage",
        "Advanced"
    )

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = server.name,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "$resolvedNode • ${server.host}",
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            color = AccentOrange,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.size(36.dp)) {
                        Icon(imageVector = Icons.Default.ArrowBack, contentDescription = "Back", tint = TextPrimary)
                    }
                },
                actions = {
                    com.naryzach.tailpulse.ui.components.LiveIndicator(
                        isLive = isLiveMode,
                        onToggle = onToggleLiveMode,
                        modifier = Modifier.padding(end = 2.dp)
                    )
                    IconButton(onClick = onRefresh, modifier = Modifier.size(36.dp)) {
                        Icon(imageVector = Icons.Default.Refresh, contentDescription = "Refresh", tint = PrimaryBlue, modifier = Modifier.size(20.dp))
                    }
                    IconButton(onClick = onEdit, modifier = Modifier.size(36.dp)) {
                        Icon(imageVector = Icons.Default.Settings, contentDescription = "Edit Configuration", tint = TextPrimary, modifier = Modifier.size(20.dp))
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = BgDark)
            )
        },
        containerColor = BgDark
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            PrimaryTabRow(
                selectedTabIndex = selectedTab,
                containerColor = BgDark,
                contentColor = PrimaryBlue
            ) {
                tabs.forEachIndexed { index, title ->
                    Tab(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        text = {
                            Text(
                                text = title,
                                fontSize = 12.sp,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                fontWeight = if (selectedTab == index) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    )
                }
            }

            when (selectedTab) {
                0 -> ProxmoxOverviewTab(
                    server = server,
                    snapshot = snapshot,
                    onEdit = onEdit,
                    onOpenAdvanced = { selectedTab = 3 }
                )
                1 -> ProxmoxGuestsTab(
                    nodeName = resolvedNode,
                    guests = snapshot?.pveGuests ?: emptyList(),
                    guestNetworkMap = snapshot?.pveGuestNetworkInfo ?: emptyMap(),
                    onGuestAction = onGuestAction,
                    onOpenShell = onOpenShell
                )
                2 -> ProxmoxStorageTab(
                    storageList = snapshot?.pveStorage ?: emptyList(),
                    disks = snapshot?.pveDisks ?: emptyList()
                )
                3 -> ProxmoxAdvancedTab(
                    server = server,
                    nodeName = resolvedNode,
                    snapshot = snapshot,
                    onOpenShell = onOpenShell,
                    onNodePowerAction = onNodePowerAction,
                    onRefresh = onRefresh
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProxmoxOverviewTab(
    server: ServerNode,
    snapshot: ServerHealthSnapshot?,
    onEdit: () -> Unit,
    onOpenAdvanced: () -> Unit
) {
    val context = LocalContext.current
    val status = snapshot?.rawPveStatus

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        if (status == null) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = SurfaceDark)
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        val isPermissionError = snapshot?.errorMessage?.contains("permission check", ignoreCase = true) == true ||
                                snapshot?.errorMessage?.contains("403", ignoreCase = true) == true

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(AccentOrange.copy(alpha = 0.2f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isPermissionError) Icons.Default.Security else Icons.Default.Dns,
                                    contentDescription = null,
                                    tint = AccentOrange,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = if (isPermissionError) "Permission Check Failed (HTTP 403)" else "Proxmox Status Unavailable",
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TextPrimary
                                )
                                Text(
                                    text = if (snapshot?.isOnline == true) {
                                        "Node Reachable (${snapshot.pingMs}ms) • API Token Issue"
                                    } else {
                                        "Connection / Authentication Error"
                                    },
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = if (snapshot?.isOnline == true) AccentYellow else AccentRed
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        if (isPermissionError) {
                            Text(
                                text = "Your Proxmox API Token was rejected. When creating new API tokens in Proxmox VE, the 'Privilege Separation' checkbox is checked by default, which gives the token zero permissions.\n\n" +
                                        "Two Ways to Fix in Proxmox:\n\n" +
                                        "Option 1: Web GUI (Re-create without Privilege Separation)\n" +
                                        "1. Open Proxmox (https://${server.host}:${server.port})\n" +
                                        "2. Go to Datacenter → Permissions → API Tokens\n" +
                                        "3. Remove and re-add your token (${server.tokenUser})\n" +
                                        "4. CRITICAL: UNCHECK the \"Privilege Separation\" checkbox!\n" +
                                        "5. Copy the new Secret UUID and update this server in TailPulse.\n\n" +
                                        "Option 2: Proxmox Shell (One CLI Command)\n" +
                                        "Run this in Proxmox Shell / SSH to grant Administrator role to the token:",
                                fontSize = 13.sp,
                                lineHeight = 20.sp,
                                color = TextSecondary
                            )

                            Spacer(modifier = Modifier.height(12.dp))

                            val pveCliCmd = "pveum acl modify / -token '${server.tokenUser}' -role Administrator"
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = SurfaceVariantDark,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = pveCliCmd,
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace,
                                        color = SecondaryTeal,
                                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                                    )
                                    IconButton(
                                        onClick = {
                                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                            clipboard.setPrimaryClip(ClipData.newPlainText("PVE Command", pveCliCmd))
                                            Toast.makeText(context, "Command copied to clipboard", Toast.LENGTH_SHORT).show()
                                        },
                                        modifier = Modifier.size(24.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.ContentCopy,
                                            contentDescription = "Copy",
                                            tint = PrimaryBlue,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            Button(
                                onClick = onEdit,
                                colors = ButtonDefaults.buttonColors(containerColor = AccentOrange),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Edit Server Configuration / Token")
                            }
                        } else {
                            Text(
                                text = snapshot?.errorMessage ?: "Unable to fetch status for node '${server.pveNodeName}'.",
                                fontSize = 13.sp,
                                lineHeight = 19.sp,
                                color = AccentRed
                            )

                            Spacer(modifier = Modifier.height(14.dp))

                            Button(
                                onClick = onEdit,
                                colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Edit Server Configuration")
                            }
                        }
                    }
                }
            }
        } else {
            item {
                // Node Info Card
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = SurfaceDark)
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(
                                    text = status.cpuinfo.model.ifBlank { "Proxmox VE Node" },
                                    fontSize = 16.sp,
                                    lineHeight = 22.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TextPrimary
                                )
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = "${status.cpuinfo.cpus} Threads (${status.cpuinfo.cores}C / ${status.cpuinfo.sockets}S) • ${status.cpuinfo.mhz} MHz",
                                    fontSize = 12.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = TextSecondary
                                )
                            }
                            StatusBadge(isOnline = snapshot.isOnline, pingMs = snapshot.pingMs)
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1.2f)) {
                                Text(text = "Kernel Version", fontSize = 11.sp, color = TextMuted)
                                Spacer(modifier = Modifier.height(2.dp))
                                val cleanKernel = status.kversion.removePrefix("Linux ").split(" ").firstOrNull()?.ifBlank { null } ?: status.kversion.take(15)
                                Text(
                                    text = cleanKernel,
                                    fontSize = 12.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(text = "PVE Version", fontSize = 11.sp, color = TextMuted)
                                Spacer(modifier = Modifier.height(2.dp))
                                val cleanPve = status.pveversion.removePrefix("pve-manager/").split("/").firstOrNull()?.let { "v$it" } ?: "PVE 8.x"
                                Text(
                                    text = cleanPve,
                                    fontSize = 12.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = AccentOrange,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Column(modifier = Modifier.weight(0.9f), horizontalAlignment = Alignment.End) {
                                Text(text = "Uptime", fontSize = 11.sp, color = TextMuted)
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = formatUptimeShort(status.uptime),
                                    fontSize = 12.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = TextPrimary,
                                    maxLines = 1
                                )
                            }
                        }

                        // Extra status badges: I/O Wait, Cluster Quorum, Pending Updates
                        val clusterEntry = snapshot.pveClusterStatus.firstOrNull { it.type == "cluster" }
                        val aptCount = snapshot.pveAptUpdates.size
                        val ioWaitPct = (status.wait * 100.0).toFloat()

                        Spacer(modifier = Modifier.height(12.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            InfoChipPill(
                                label = "IO Wait ${String.format("%.1f%%", ioWaitPct)}",
                                color = if (ioWaitPct > 10f) AccentYellow else TextSecondary
                            )
                            if (clusterEntry != null) {
                                InfoChipPill(
                                    label = "Cluster: ${clusterEntry.name} (${clusterEntry.nodes} nodes • ${if (clusterEntry.quorate == 1) "Quorate" else "No Quorum"})",
                                    color = if (clusterEntry.quorate == 1) SecondaryTeal else AccentRed
                                )
                            } else {
                                InfoChipPill(
                                    label = "Standalone Node",
                                    color = TextMuted
                                )
                            }
                            if (aptCount > 0) {
                                InfoChipPill(
                                    label = "$aptCount APT Updates",
                                    color = AccentOrange,
                                    onClick = onOpenAdvanced
                                )
                            }
                        }
                    }
                }
            }

            // Gauges Row
            item {
                val totalRamGb = status.memory.total / (1024f * 1024f * 1024f)
                val usedRamGb = status.memory.used / (1024f * 1024f * 1024f)
                val ramPct = if (totalRamGb > 0) (usedRamGb / totalRamGb * 100f) else 0f

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    MetricGaugeCard(
                        title = "CPU Load",
                        value = String.format("%.1f%%", status.cpu * 100),
                        percentage = (status.cpu * 100).toFloat(),
                        icon = Icons.Default.Memory,
                        subtitle = "Load: ${status.loadavg.joinToString(" ").ifBlank { "N/A" }}",
                        modifier = Modifier.weight(1f)
                    )
                    MetricGaugeCard(
                        title = "Memory",
                        value = String.format("%.1f GB", usedRamGb),
                        percentage = ramPct,
                        icon = Icons.Default.Storage,
                        subtitle = "of ${String.format("%.1f GB", totalRamGb)}",
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Detailed Metrics Section
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = SurfaceDark)
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Text(
                            text = "SYSTEM METRICS",
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            color = TextSecondary,
                            modifier = Modifier.padding(bottom = 14.dp)
                        )

                        val totalRamGb = status.memory.total / (1024f * 1024f * 1024f)
                        val usedRamGb = status.memory.used / (1024f * 1024f * 1024f)
                        MetricBar(
                            title = "Physical RAM",
                            percent = if (totalRamGb > 0) (usedRamGb / totalRamGb * 100f) else 0f,
                            detailText = String.format("%.1f / %.1f GB", usedRamGb, totalRamGb),
                            modifier = Modifier.padding(bottom = 12.dp)
                        )

                        val totalSwapGb = status.swap.total / (1024f * 1024f * 1024f)
                        val usedSwapGb = status.swap.used / (1024f * 1024f * 1024f)
                        MetricBar(
                            title = "Swap Memory",
                            percent = if (totalSwapGb > 0) (usedSwapGb / totalSwapGb * 100f) else 0f,
                            detailText = String.format("%.1f / %.1f GB", usedSwapGb, totalSwapGb),
                            modifier = Modifier.padding(bottom = 12.dp)
                        )

                        val totalRootGb = status.rootfs.total / (1024f * 1024f * 1024f)
                        val usedRootGb = status.rootfs.used / (1024f * 1024f * 1024f)
                        MetricBar(
                            title = "Root Filesystem (/)",
                            percent = if (totalRootGb > 0) (usedRootGb / totalRootGb * 100f) else 0f,
                            detailText = String.format("%.1f / %.1f GB", usedRootGb, totalRootGb)
                        )
                    }
                }
            }

            // Host Network Interfaces Card
            val networkIfaces = snapshot.pveNodeNetwork
            if (networkIfaces.isNotEmpty()) {
                item {
                    HostNetworkInterfacesCard(interfaces = networkIfaces)
                }
            }
        }
    }
}

@Composable
private fun HostNetworkInterfacesCard(interfaces: List<PveNetworkInterface>) {
    val context = LocalContext.current
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceDark)
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(bottom = 12.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Lan,
                    contentDescription = null,
                    tint = PrimaryBlue,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "HOST NETWORK INTERFACES (${interfaces.size})",
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    color = TextSecondary
                )
            }

            interfaces.forEachIndexed { idx, iface ->
                val displayIp = iface.cidr.ifBlank { iface.address }
                val isActive = iface.active == 1

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = iface.iface,
                                fontSize = 13.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(SurfaceVariantDark)
                                    .padding(horizontal = 5.dp, vertical = 1.dp)
                            ) {
                                Text(
                                    text = iface.type.uppercase().ifBlank { "NIC" },
                                    fontSize = 9.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = PrimaryBlue
                                )
                            }
                            if (iface.bridgePorts.isNotBlank()) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "→ ${iface.bridgePorts}",
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = TextMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        if (displayIp.isNotBlank()) {
                            Spacer(modifier = Modifier.height(3.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(5.dp))
                                    .clickable {
                                        val cleanIp = displayIp.substringBefore("/")
                                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        clipboard.setPrimaryClip(ClipData.newPlainText("Host IP", cleanIp))
                                        Toast.makeText(context, "Copied $cleanIp", Toast.LENGTH_SHORT).show()
                                    }
                            ) {
                                Text(
                                    text = displayIp,
                                    fontSize = 12.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = SecondaryTeal
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(
                                    imageVector = Icons.Default.ContentCopy,
                                    contentDescription = "Copy IP",
                                    tint = TextMuted,
                                    modifier = Modifier.size(11.dp)
                                )
                            }
                        }
                        if (iface.gateway.isNotBlank()) {
                            Text(
                                text = "GW: ${iface.gateway}",
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                                color = TextMuted
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (isActive) SecondaryTeal.copy(alpha = 0.16f) else SurfaceVariantDark)
                            .padding(horizontal = 7.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = if (isActive) "UP" else "DOWN",
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            color = if (isActive) SecondaryTeal else TextMuted
                        )
                    }
                }

                if (idx < interfaces.lastIndex) {
                    HorizontalDivider(color = BorderDark.copy(alpha = 0.45f))
                }
            }
        }
    }
}

@Composable
fun ProxmoxGuestsTab(
    nodeName: String,
    guests: List<PveGuestItem>,
    guestNetworkMap: Map<String, PveGuestNetworkInfo>,
    onGuestAction: (vmid: Int, isLxc: Boolean, action: String) -> Unit,
    onOpenShell: (target: PveShellTarget) -> Unit
) {
    var guestPendingAction by remember { mutableStateOf<Pair<PveGuestItem, String>?>(null) }
    var activeFilter by remember { mutableIntStateOf(0) } // 0=All, 1=Running, 2=VMs, 3=LXCs

    val filteredGuests = remember(guests, activeFilter) {
        when (activeFilter) {
            1 -> guests.filter { it.status.equals("running", ignoreCase = true) }
            2 -> guests.filter { !it.isLxc }
            3 -> guests.filter { it.isLxc }
            else -> guests
        }
    }

    guestPendingAction?.let { (guest, action) ->
        AlertDialog(
            onDismissRequest = { guestPendingAction = null },
            title = { Text(text = "Confirm $action") },
            text = {
                Text(
                    "Are you sure you want to $action ${if (guest.isLxc) "LXC" else "VM"} '${guest.name}' (ID ${guest.vmid})?"
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onGuestAction(guest.vmid, guest.isLxc, action.lowercase())
                        guestPendingAction = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (action.equals("Stop", ignoreCase = true) || action.equals("Shutdown", ignoreCase = true)) AccentRed else PrimaryBlue
                    )
                ) {
                    Text(action)
                }
            },
            dismissButton = {
                Row {
                    if (action.equals("Shutdown", ignoreCase = true)) {
                        TextButton(onClick = {
                            onGuestAction(guest.vmid, guest.isLxc, "stop")
                            guestPendingAction = null
                        }) {
                            Text("Force Stop", color = AccentRed)
                        }
                    }
                    TextButton(onClick = { guestPendingAction = null }) {
                        Text("Cancel")
                    }
                }
            },
            containerColor = SurfaceDark,
            titleContentColor = TextPrimary,
            textContentColor = TextSecondary
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Filter Chips Row
        if (guests.isNotEmpty()) {
            val runningCount = guests.count { it.status.equals("running", ignoreCase = true) }
            val vmCount = guests.count { !it.isLxc }
            val lxcCount = guests.count { it.isLxc }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    "All (${guests.size})",
                    "Running ($runningCount)",
                    "VMs ($vmCount)",
                    "LXCs ($lxcCount)"
                ).forEachIndexed { idx, label ->
                    FilterChip(
                        selected = activeFilter == idx,
                        onClick = { activeFilter = idx },
                        label = { Text(label, fontSize = 11.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = PrimaryBlue.copy(alpha = 0.22f),
                            selectedLabelColor = PrimaryBlue
                        )
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (filteredGuests.isEmpty()) {
                item {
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
                            Text(
                                text = if (guests.isEmpty()) "No VMs or Containers found on this node." else "No guests match this filter.",
                                fontSize = 14.sp,
                                color = TextSecondary
                            )
                        }
                    }
                }
            } else {
                items(filteredGuests, key = { it.guestKey }) { guest ->
                    GuestCard(
                        guest = guest,
                        networkInfo = guestNetworkMap[guest.guestKey],
                        onRequestAction = { action -> guestPendingAction = Pair(guest, action) },
                        onOpenShell = {
                            val target = if (guest.isLxc) {
                                PveShellTarget.LxcContainer(nodeName, guest.vmid, guest.name)
                            } else {
                                PveShellTarget.QemuVm(nodeName, guest.vmid, guest.name)
                            }
                            onOpenShell(target)
                        }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GuestCard(
    guest: PveGuestItem,
    networkInfo: PveGuestNetworkInfo?,
    onRequestAction: (String) -> Unit,
    onOpenShell: () -> Unit
) {
    val context = LocalContext.current
    val isRunning = guest.status.equals("running", ignoreCase = true)
    val statusColor = if (isRunning) SecondaryTeal else TextMuted
    val guestTypeLabel = if (guest.isLxc) "LXC" else "VM"
    val guestTypeColor = if (guest.isLxc) PrimaryBlue else AccentOrange

    val ramUsedMb = guest.mem / (1024f * 1024f)
    val ramTotalMb = guest.maxmem / (1024f * 1024f)
    val ramPct = if (ramTotalMb > 0) (ramUsedMb / ramTotalMb * 100f) else 0f

    val diskUsedGb = guest.disk / (1024f * 1024f * 1024f)
    val diskTotalGb = guest.maxdisk / (1024f * 1024f * 1024f)
    val diskPct = if (diskTotalGb > 0) (diskUsedGb / diskTotalGb * 100f) else 0f

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceDark)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(guestTypeColor.copy(alpha = 0.2f))
                            .padding(horizontal = 7.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = guestTypeLabel,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            color = guestTypeColor
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = guest.name.ifBlank { "ID ${guest.vmid}" },
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Text(
                        text = " (${guest.vmid})",
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace,
                        color = TextSecondary
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(SurfaceVariantDark)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(statusColor)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = guest.status.uppercase(),
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        color = statusColor
                    )
                }
            }

            // Network / IP Info Block
            val ips = networkInfo?.ips.orEmpty()
            val hasNetworkMeta = ips.isNotEmpty() || !networkInfo?.bridge.isNullOrBlank() || !networkInfo?.macAddress.isNullOrBlank() || (!guest.isLxc && isRunning && networkInfo != null)

            if (hasNetworkMeta) {
                Spacer(modifier = Modifier.height(10.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(SurfaceVariantDark.copy(alpha = 0.7f))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (ips.isNotEmpty()) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            ips.forEach { ip ->
                                val isIpv4 = ip.type.equals("ipv4", ignoreCase = true)
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (isIpv4) SecondaryTeal.copy(alpha = 0.16f) else PrimaryBlue.copy(alpha = 0.14f))
                                        .clickable {
                                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                            clipboard.setPrimaryClip(ClipData.newPlainText("Guest IP", ip.address))
                                            Toast.makeText(context, "Copied ${ip.address}", Toast.LENGTH_SHORT).show()
                                        }
                                        .padding(horizontal = 8.dp, vertical = 5.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Lan,
                                        contentDescription = null,
                                        tint = if (isIpv4) SecondaryTeal else PrimaryBlue,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = ip.address + (ip.prefix?.let { "/$it" } ?: ""),
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (isIpv4) SecondaryTeal else PrimaryBlue,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (ip.interfaceName.isNotBlank()) {
                                        Text(
                                            text = " (${ip.interfaceName})",
                                            fontSize = 10.sp,
                                            fontFamily = FontFamily.Monospace,
                                            color = TextMuted,
                                            maxLines = 1
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Icon(
                                        imageVector = Icons.Default.ContentCopy,
                                        contentDescription = "Copy IP",
                                        tint = TextMuted,
                                        modifier = Modifier.size(11.dp)
                                    )
                                }
                            }
                        }
                    } else if (!guest.isLxc && isRunning && networkInfo?.hasGuestAgent == false) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Lan,
                                contentDescription = null,
                                tint = TextMuted,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "IP unavailable (QEMU Guest Agent not running)",
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                color = TextMuted
                            )
                        }
                    }

                    // Bridge, MAC, OS Type, Auto-start chips
                    val metaParts = buildList {
                        if (!networkInfo?.bridge.isNullOrBlank()) add("Bridge: ${networkInfo!!.bridge}")
                        if (!networkInfo?.macAddress.isNullOrBlank()) add("MAC: ${networkInfo!!.macAddress}")
                        if (!networkInfo?.osType.isNullOrBlank()) add("OS: ${networkInfo!!.osType}")
                        if (networkInfo?.onBoot == true) add("OnBoot")
                    }
                    if (metaParts.isNotEmpty()) {
                        Text(
                            text = metaParts.joinToString(" • "),
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            color = TextSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Proxmox Tags & Uptime Row
            val tags = guest.tagList
            if (tags.isNotEmpty() || (isRunning && guest.uptime > 0)) {
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (isRunning && guest.uptime > 0) {
                        InfoChipPill(label = "Up ${formatUptimeShort(guest.uptime)}", color = TextSecondary)
                    }
                    tags.forEach { tag ->
                        InfoChipPill(label = "#$tag", color = AccentPurple)
                    }
                }
            }

            if (isRunning) {
                Spacer(modifier = Modifier.height(12.dp))
                MetricBar(
                    title = "vCPU Usage (${guest.cpus} vCPUs)",
                    percent = (guest.cpu * 100.0).toFloat().coerceIn(0f, 100f),
                    modifier = Modifier.padding(bottom = 6.dp)
                )
                MetricBar(
                    title = "Memory Allocation",
                    percent = ramPct,
                    detailText = String.format("%.0f / %.0f MB", ramUsedMb, ramTotalMb),
                    modifier = Modifier.padding(bottom = 6.dp)
                )
                if (diskTotalGb > 0) {
                    MetricBar(
                        title = "Disk Usage",
                        percent = diskPct,
                        detailText = String.format("%.1f / %.1f GB", diskUsedGb, diskTotalGb)
                    )
                }

                // Network & Disk I/O counters
                if (guest.netin > 0 || guest.netout > 0 || guest.diskread > 0 || guest.diskwrite > 0) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Net ↓ ${formatByteSize(guest.netin)}  ↑ ${formatByteSize(guest.netout)}",
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            color = TextMuted
                        )
                        if (guest.diskread > 0 || guest.diskwrite > 0) {
                            Text(
                                text = "IO R ${formatByteSize(guest.diskread)} W ${formatByteSize(guest.diskwrite)}",
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                                color = TextMuted
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Action Buttons (Shell + Power Controls)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isRunning) {
                    OutlinedButton(
                        onClick = onOpenShell,
                        modifier = Modifier.padding(end = 6.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Terminal,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = SecondaryTeal
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(text = "Shell", fontSize = 12.sp, color = SecondaryTeal)
                    }
                    OutlinedButton(
                        onClick = { onRequestAction("Reboot") },
                        modifier = Modifier.padding(end = 6.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Icon(imageVector = Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(text = "Reboot", fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = { onRequestAction("Shutdown") },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Icon(imageVector = Icons.Default.PowerSettingsNew, contentDescription = null, modifier = Modifier.size(14.dp), tint = AccentRed)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(text = "Shutdown", fontSize = 12.sp, color = AccentRed)
                    }
                } else {
                    Button(
                        onClick = { onRequestAction("Start") },
                        colors = ButtonDefaults.buttonColors(containerColor = SecondaryTeal),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Icon(imageVector = Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(text = "Start", fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
fun ProxmoxStorageTab(
    storageList: List<PveStorageItem>,
    disks: List<PveDiskItem>
) {
    val sortedStorage = remember(storageList) {
        storageList.sortedWith(
            compareByDescending<PveStorageItem> { it.total }
                .thenBy { it.storage }
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text(
                text = "STORAGE POOLS (${sortedStorage.size})",
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                color = TextSecondary
            )
        }

        if (sortedStorage.isEmpty()) {
            item {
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
                        Text(text = "No Storage Pools returned", fontSize = 14.sp, color = TextSecondary)
                    }
                }
            }
        } else {
            items(sortedStorage, key = { it.storage }) { pool ->
                val usedGb = pool.used / (1024f * 1024f * 1024f)
                val totalGb = pool.total / (1024f * 1024f * 1024f)
                val freeGb = pool.avail / (1024f * 1024f * 1024f)
                val pct = if (totalGb > 0) (usedGb / totalGb * 100f) else 0f

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = SurfaceDark)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(
                                    text = pool.storage,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TextPrimary
                                )
                                Text(
                                    text = "Type: ${pool.type} • Content: ${pool.content}",
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (pool.active == 1) SecondaryTeal.copy(alpha = 0.2f) else AccentRed.copy(alpha = 0.2f))
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = if (pool.active == 1) "ACTIVE" else "INACTIVE",
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    color = if (pool.active == 1) SecondaryTeal else AccentRed
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        val capacityText = if (totalGb >= 1000f) {
                            String.format("%.2f / %.2f TB", usedGb / 1024f, totalGb / 1024f)
                        } else {
                            String.format("%.1f / %.1f GB", usedGb, totalGb)
                        }
                        val freeText = if (freeGb >= 1000f) {
                            String.format("%.2f TB free", freeGb / 1024f)
                        } else {
                            String.format("%.1f GB free", freeGb)
                        }

                        MetricBar(
                            title = pool.storage,
                            percent = pct,
                            subtitle = freeText,
                            detailText = capacityText
                        )
                    }
                }
            }
        }

        // Physical Disks & SMART Health Section
        if (disks.isNotEmpty()) {
            item {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "PHYSICAL DISKS & SMART HEALTH (${disks.size})",
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    color = TextSecondary
                )
            }
            items(disks, key = { it.devpath.ifBlank { it.serial } }) { disk ->
                PhysicalDiskCard(disk = disk)
            }
        }
    }
}

@Composable
private fun PhysicalDiskCard(disk: PveDiskItem) {
    val healthUpper = disk.health.uppercase().ifBlank { "UNKNOWN" }
    val isHealthy = healthUpper == "PASSED" || healthUpper == "OK"
    val healthColor = when {
        isHealthy -> SecondaryTeal
        healthUpper == "UNKNOWN" -> TextMuted
        else -> AccentRed
    }
    val typeLabel = disk.type.uppercase().ifBlank { "DISK" }
    val wearout = disk.wearoutPercent

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceDark)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(5.dp))
                                .background(PrimaryBlue.copy(alpha = 0.18f))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = typeLabel,
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                color = PrimaryBlue
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = disk.devpath.ifBlank { "Disk" },
                            fontSize = 13.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = disk.model.ifBlank { disk.vendor.ifBlank { "Physical Drive" } },
                        fontSize = 13.sp,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = formatByteSize(disk.size),
                        fontSize = 13.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(healthColor.copy(alpha = 0.18f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "SMART: $healthUpper",
                            fontSize = 9.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            color = healthColor
                        )
                    }
                }
            }

            if (disk.used.isNotBlank() || wearout != null || disk.serial.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                val details = buildList {
                    if (disk.used.isNotBlank()) add("Usage: ${disk.used}")
                    if (wearout != null) add("Wearout: $wearout%")
                    if (disk.serial.isNotBlank()) add("S/N: ${disk.serial}")
                }
                Text(
                    text = details.joinToString(" • "),
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    color = TextMuted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun ProxmoxAdvancedTab(
    server: ServerNode,
    nodeName: String,
    snapshot: ServerHealthSnapshot?,
    onOpenShell: (target: PveShellTarget) -> Unit,
    onNodePowerAction: (command: String) -> Unit,
    onRefresh: () -> Unit
) {
    var pendingNodePower by remember { mutableStateOf<String?>(null) }

    pendingNodePower?.let { cmd ->
        val isShutdown = cmd.equals("shutdown", ignoreCase = true)
        AlertDialog(
            onDismissRequest = { pendingNodePower = null },
            title = { Text("Confirm Host ${cmd.replaceFirstChar { it.uppercase() }}") },
            text = {
                Text(
                    "Are you sure you want to ${cmd.lowercase()} the Proxmox host node '$nodeName' (${server.host})? All running VMs and containers on this node will be interrupted."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onNodePowerAction(cmd.lowercase())
                        pendingNodePower = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = if (isShutdown) AccentRed else AccentOrange)
                ) {
                    Text(cmd.replaceFirstChar { it.uppercase() })
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingNodePower = null }) {
                    Text("Cancel")
                }
            },
            containerColor = SurfaceDark,
            titleContentColor = TextPrimary,
            textContentColor = TextSecondary
        )
    }

    val runningLxcs = remember(snapshot?.pveGuests) {
        snapshot?.pveGuests.orEmpty().filter { it.isLxc && it.status.equals("running", ignoreCase = true) }
    }
    val runningVms = remember(snapshot?.pveGuests) {
        snapshot?.pveGuests.orEmpty().filter { !it.isLxc && it.status.equals("running", ignoreCase = true) }
    }
    val services = snapshot?.pveServices.orEmpty()
    val tasks = snapshot?.pveTasks.orEmpty()
    val aptUpdates = snapshot?.pveAptUpdates.orEmpty()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Interactive Proxmox Shell Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = SurfaceDark)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(SecondaryTeal.copy(alpha = 0.18f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Terminal,
                                contentDescription = null,
                                tint = SecondaryTeal,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Proxmox Interactive Shell",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary
                            )
                            Text(
                                text = "Native xterm.js WebSocket terminal over HTTPS :${server.port}",
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                color = TextSecondary
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Button(
                        onClick = { onOpenShell(PveShellTarget.HostNode(nodeName)) },
                        colors = ButtonDefaults.buttonColors(containerColor = SecondaryTeal),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(vertical = 12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Terminal,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = Color(0xFF04130D)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Open Host Shell ($nodeName)",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF04130D)
                        )
                    }

                    if (runningLxcs.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = "CONTAINER SHELLS (${runningLxcs.size} RUNNING)",
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            color = TextMuted,
                            modifier = Modifier.padding(bottom = 8.dp)
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            runningLxcs.forEach { lxc ->
                                val ip = snapshot?.pveGuestNetworkInfo?.get(lxc.guestKey)?.ipv4Addresses?.firstOrNull()?.address
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(SurfaceVariantDark)
                                        .clickable {
                                            onOpenShell(PveShellTarget.LxcContainer(nodeName, lxc.vmid, lxc.name))
                                        }
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                        Text(
                                            text = "${lxc.name.ifBlank { "LXC ${lxc.vmid}" }} (${lxc.vmid})",
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (!ip.isNullOrBlank()) {
                                            Text(
                                                text = ip,
                                                fontSize = 11.sp,
                                                fontFamily = FontFamily.Monospace,
                                                color = SecondaryTeal
                                            )
                                        }
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Default.Terminal,
                                            contentDescription = null,
                                            tint = PrimaryBlue,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = "Shell",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = PrimaryBlue
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (runningVms.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "VM SERIAL CONSOLES (${runningVms.size} RUNNING)",
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            color = TextMuted,
                            modifier = Modifier.padding(bottom = 8.dp)
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            runningVms.forEach { vm ->
                                val ip = snapshot?.pveGuestNetworkInfo?.get(vm.guestKey)?.ipv4Addresses?.firstOrNull()?.address
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(SurfaceVariantDark)
                                        .clickable {
                                            onOpenShell(PveShellTarget.QemuVm(nodeName, vm.vmid, vm.name))
                                        }
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                        Text(
                                            text = "${vm.name.ifBlank { "VM ${vm.vmid}" }} (${vm.vmid})",
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (!ip.isNullOrBlank()) {
                                            Text(
                                                text = ip,
                                                fontSize = 11.sp,
                                                fontFamily = FontFamily.Monospace,
                                                color = AccentOrange
                                            )
                                        }
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Default.Terminal,
                                            contentDescription = null,
                                            tint = AccentOrange,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = "Console",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = AccentOrange
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2. Pending APT Updates Card (if any)
        if (aptUpdates.isNotEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = SurfaceDark)
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.SystemUpdateAlt,
                                contentDescription = null,
                                tint = AccentOrange,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "PENDING APT UPDATES (${aptUpdates.size})",
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                color = AccentOrange
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        aptUpdates.take(6).forEach { pkg ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 3.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = pkg.packageName.ifBlank { pkg.title },
                                    fontSize = 12.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                                )
                                Text(
                                    text = pkg.version,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = TextMuted,
                                    maxLines = 1
                                )
                            }
                        }
                        if (aptUpdates.size > 6) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "+ ${aptUpdates.size - 6} more packages • Run 'apt update && apt dist-upgrade' in Host Shell",
                                fontSize = 11.sp,
                                color = TextMuted
                            )
                        }
                    }
                }
            }
        }

        // 3. System Services Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = SurfaceDark)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Tune,
                                contentDescription = null,
                                tint = PrimaryBlue,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "PROXMOX SERVICES (${services.size})",
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                color = TextSecondary
                            )
                        }
                        TextButton(
                            onClick = onRefresh,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            modifier = Modifier.defaultMinSize(minHeight = 28.dp)
                        ) {
                            Text("Refresh", fontSize = 11.sp, color = PrimaryBlue)
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    if (services.isEmpty()) {
                        Text(
                            text = "No service telemetry loaded yet.",
                            fontSize = 12.sp,
                            color = TextMuted
                        )
                    } else {
                        services.forEachIndexed { idx, svc ->
                            val isRunning = svc.state.equals("running", ignoreCase = true)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 5.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                    Text(
                                        text = svc.service.ifBlank { svc.name },
                                        fontSize = 13.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.SemiBold,
                                        color = TextPrimary
                                    )
                                    if (svc.desc.isNotBlank()) {
                                        Text(
                                            text = svc.desc,
                                            fontSize = 11.sp,
                                            color = TextMuted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (isRunning) SecondaryTeal.copy(alpha = 0.16f) else AccentRed.copy(alpha = 0.16f))
                                        .padding(horizontal = 7.dp, vertical = 3.dp)
                                ) {
                                    Text(
                                        text = svc.state.uppercase().ifBlank { "UNKNOWN" },
                                        fontSize = 10.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isRunning) SecondaryTeal else AccentRed
                                    )
                                }
                            }
                            if (idx < services.lastIndex) {
                                HorizontalDivider(color = BorderDark.copy(alpha = 0.4f))
                            }
                        }
                    }
                }
            }
        }

        // 4. Recent Tasks / Activity Log Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = SurfaceDark)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(bottom = 10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.History,
                            contentDescription = null,
                            tint = AccentPurple,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "RECENT TASKS (${tasks.size})",
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            color = TextSecondary
                        )
                    }

                    if (tasks.isEmpty()) {
                        Text(
                            text = "No recent tasks recorded.",
                            fontSize = 12.sp,
                            color = TextMuted
                        )
                    } else {
                        tasks.take(10).forEachIndexed { idx, task ->
                            TaskRowItem(task = task)
                            if (idx < tasks.take(10).lastIndex) {
                                HorizontalDivider(color = BorderDark.copy(alpha = 0.4f))
                            }
                        }
                    }
                }
            }
        }

        // 5. Node Power Controls (Dangerous / Advanced)
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = SurfaceDark)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text(
                        text = "HOST NODE POWER CONTROLS",
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        color = AccentRed,
                        modifier = Modifier.padding(bottom = 10.dp)
                    )
                    Text(
                        text = "Directly reboot or power off Proxmox node '$nodeName'.",
                        fontSize = 12.sp,
                        color = TextSecondary,
                        modifier = Modifier.padding(bottom = 12.dp)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { pendingNodePower = "reboot" },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.RestartAlt,
                                contentDescription = null,
                                tint = AccentOrange,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Reboot Node", fontSize = 12.sp, color = AccentOrange)
                        }
                        OutlinedButton(
                            onClick = { pendingNodePower = "shutdown" },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.PowerSettingsNew,
                                contentDescription = null,
                                tint = AccentRed,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Shutdown", fontSize = 12.sp, color = AccentRed)
                        }
                    }
                }
            }
        }

        item {
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun TaskRowItem(task: PveTaskItem) {
    val isOk = task.status.equals("OK", ignoreCase = true)
    val isRunning = task.status.isBlank() || task.endtime == 0L
    val statusColor = when {
        isRunning -> AccentYellow
        isOk -> SecondaryTeal
        else -> AccentRed
    }
    val statusText = when {
        isRunning -> "RUNNING"
        isOk -> "OK"
        else -> task.status.take(18)
    }

    val ageText = remember(task.starttime) {
        if (task.starttime <= 0L) "" else {
            val deltaSec = ((System.currentTimeMillis() / 1000L) - task.starttime).coerceAtLeast(0L)
            when {
                deltaSec < 60 -> "${deltaSec}s ago"
                deltaSec < 3600 -> "${deltaSec / 60}m ago"
                deltaSec < 86400 -> "${deltaSec / 3600}h ago"
                else -> "${deltaSec / 86400}d ago"
            }
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f).padding(end = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (isOk || isRunning) Icons.Default.CheckCircle else Icons.Default.ErrorOutline,
                contentDescription = null,
                tint = statusColor,
                modifier = Modifier.size(15.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column {
                val targetLabel = if (task.id.isNotBlank()) "${task.type} (${task.id})" else task.type
                Text(
                    text = targetLabel.ifBlank { "Task" },
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = listOf(task.user, ageText).filter { it.isNotBlank() }.joinToString(" • "),
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    color = TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(5.dp))
                .background(statusColor.copy(alpha = 0.16f))
                .padding(horizontal = 6.dp, vertical = 2.dp)
        ) {
            Text(
                text = statusText,
                fontSize = 9.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                color = statusColor,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun InfoChipPill(
    label: String,
    color: Color,
    onClick: (() -> Unit)? = null
) {
    val baseMod = Modifier
        .clip(RoundedCornerShape(6.dp))
        .background(color.copy(alpha = 0.14f))
        .let { if (onClick != null) it.clickable(onClick = onClick) else it }
        .padding(horizontal = 8.dp, vertical = 4.dp)

    Box(modifier = baseMod) {
        Text(
            text = label,
            fontSize = 10.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.SemiBold,
            color = color
        )
    }
}
