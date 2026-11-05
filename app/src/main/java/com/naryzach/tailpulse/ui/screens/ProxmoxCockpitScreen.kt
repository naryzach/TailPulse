package com.naryzach.tailpulse.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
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
import com.naryzach.tailpulse.data.PveGuestItem
import com.naryzach.tailpulse.data.PveStorageItem
import com.naryzach.tailpulse.data.ServerHealthSnapshot
import com.naryzach.tailpulse.data.ServerNode
import com.naryzach.tailpulse.ui.components.MetricBar
import com.naryzach.tailpulse.ui.components.MetricGaugeCard
import com.naryzach.tailpulse.ui.components.StatusBadge
import com.naryzach.tailpulse.ui.theme.AccentOrange
import com.naryzach.tailpulse.ui.theme.AccentRed
import com.naryzach.tailpulse.ui.theme.AccentYellow
import com.naryzach.tailpulse.ui.theme.BgDark
import com.naryzach.tailpulse.ui.theme.BorderDark
import com.naryzach.tailpulse.ui.theme.PrimaryBlue
import com.naryzach.tailpulse.ui.theme.SecondaryTeal
import com.naryzach.tailpulse.ui.theme.StatusOnline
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
    onGuestAction: (vmid: Int, isLxc: Boolean, action: String) -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Overview", "Guests (${snapshot?.pveGuests?.size ?: 0})", "Storage")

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
                            text = "Proxmox VE (${server.pveNodeName}) • ${server.host}",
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
                                fontSize = 13.sp,
                                fontWeight = if (selectedTab == index) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    )
                }
            }

            when (selectedTab) {
                0 -> ProxmoxOverviewTab(server = server, snapshot = snapshot, onEdit = onEdit)
                1 -> ProxmoxGuestsTab(
                    guests = snapshot?.pveGuests ?: emptyList(),
                    onGuestAction = onGuestAction
                )
                2 -> ProxmoxStorageTab(storageList = snapshot?.pveStorage ?: emptyList())
            }
        }
    }
}

@Composable
fun ProxmoxOverviewTab(
    server: ServerNode,
    snapshot: ServerHealthSnapshot?,
    onEdit: () -> Unit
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
                                    text = "${status.cpuinfo.cpus} Cores (${status.cpuinfo.sockets} Socket) • ${status.cpuinfo.mhz} MHz",
                                    fontSize = 12.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = TextSecondary
                                )
                            }
                            StatusBadge(isOnline = snapshot?.isOnline == true, pingMs = snapshot?.pingMs ?: 0)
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
                                val days = status.uptime / 86400
                                val hours = (status.uptime % 86400) / 3600
                                Text(
                                    text = "${days}d ${hours}h",
                                    fontSize = 12.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = TextPrimary,
                                    maxLines = 1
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
        }
    }
}

@Composable
fun ProxmoxGuestsTab(
    guests: List<PveGuestItem>,
    onGuestAction: (vmid: Int, isLxc: Boolean, action: String) -> Unit
) {
    var guestPendingAction by remember { mutableStateOf<Pair<PveGuestItem, String>?>(null) }

    guestPendingAction?.let { (guest, action) ->
        AlertDialog(
            onDismissRequest = { guestPendingAction = null },
            title = { Text(text = "Confirm $action") },
            text = { Text("Are you sure you want to $action ${if (guest.isLxc) "LXC" else "VM"} '${guest.name}' (ID ${guest.vmid})?") },
            confirmButton = {
                Button(
                    onClick = {
                        onGuestAction(guest.vmid, guest.isLxc, action.lowercase())
                        guestPendingAction = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (action.equals("Stop", ignoreCase = true)) AccentRed else PrimaryBlue
                    )
                ) {
                    Text(action)
                }
            },
            dismissButton = {
                TextButton(onClick = { guestPendingAction = null }) {
                    Text("Cancel")
                }
            },
            containerColor = SurfaceDark,
            titleContentColor = TextPrimary,
            textContentColor = TextSecondary
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (guests.isEmpty()) {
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
                            text = "No VMs or Containers found on this node.",
                            fontSize = 14.sp,
                            color = TextSecondary
                        )
                    }
                }
            }
        } else {
            items(guests, key = { "${it.isLxc}_${it.vmid}" }) { guest ->
                GuestCard(
                    guest = guest,
                    onRequestAction = { action -> guestPendingAction = Pair(guest, action) }
                )
            }
        }
    }
}

@Composable
fun GuestCard(
    guest: PveGuestItem,
    onRequestAction: (String) -> Unit
) {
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
                        color = TextPrimary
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

            if (isRunning) {
                Spacer(modifier = Modifier.height(14.dp))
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
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Action Buttons (Cockpit level control)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                if (isRunning) {
                    OutlinedButton(
                        onClick = { onRequestAction("Reboot") },
                        modifier = Modifier.padding(end = 8.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Icon(imageVector = Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(text = "Reboot", fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = { onRequestAction("Shutdown") },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Icon(imageVector = Icons.Default.PowerSettingsNew, contentDescription = null, modifier = Modifier.size(15.dp), tint = AccentRed)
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
fun ProxmoxStorageTab(storageList: List<PveStorageItem>) {
    // Stably sort storage pools: largest capacity first, then pool name alphabetically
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
                            Column {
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
                                    color = TextSecondary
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
    }
}
