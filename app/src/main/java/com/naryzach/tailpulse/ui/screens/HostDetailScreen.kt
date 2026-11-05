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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LaptopMac
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.naryzach.tailpulse.data.ConnectionMode
import com.naryzach.tailpulse.data.ServerHealthSnapshot
import com.naryzach.tailpulse.data.ServerNode
import com.naryzach.tailpulse.data.ServerType
import com.naryzach.tailpulse.ui.components.CpuCoreGrid
import com.naryzach.tailpulse.ui.components.LiveIndicator
import com.naryzach.tailpulse.ui.components.MetricBar
import com.naryzach.tailpulse.ui.components.MetricGaugeCard
import com.naryzach.tailpulse.ui.components.StatusBadge
import com.naryzach.tailpulse.ui.theme.AccentOrange
import com.naryzach.tailpulse.ui.theme.AccentPurple
import com.naryzach.tailpulse.ui.theme.AccentYellow
import com.naryzach.tailpulse.ui.theme.BgDark
import com.naryzach.tailpulse.ui.theme.PrimaryBlue
import com.naryzach.tailpulse.ui.theme.SecondaryTeal
import com.naryzach.tailpulse.ui.theme.SurfaceDark
import com.naryzach.tailpulse.ui.theme.SurfaceVariantDark
import com.naryzach.tailpulse.ui.theme.TextMuted
import com.naryzach.tailpulse.ui.theme.TextPrimary
import com.naryzach.tailpulse.ui.theme.TextSecondary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HostDetailScreen(
    server: ServerNode,
    snapshot: ServerHealthSnapshot?,
    isLiveMode: Boolean,
    onToggleLiveMode: () -> Unit,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onEdit: () -> Unit
) {
    val context = LocalContext.current
    val metrics = snapshot?.rawPulseMetrics

    val detectedOs: String = when {
        !metrics?.os.isNullOrBlank() -> metrics!!.os
        !server.tailscaleOs.isBlank() -> {
            when {
                server.tailscaleOs.contains("windows", ignoreCase = true) -> "Windows"
                server.tailscaleOs.contains("linux", ignoreCase = true) -> "Linux (Debian)"
                server.tailscaleOs.contains("mac", ignoreCase = true) || server.tailscaleOs.contains("darwin", ignoreCase = true) -> "macOS"
                else -> server.tailscaleOs
            }
        }
        server.type == ServerType.WINDOWS -> "Windows"
        server.type == ServerType.LINUX -> "Linux (Debian)"
        server.type == ServerType.MACOS -> "macOS"
        server.type == ServerType.PROXMOX -> "Proxmox VE"
        else -> "Unix / Windows"
    }

    val isWindows = server.type == ServerType.WINDOWS ||
            detectedOs.contains("windows", ignoreCase = true)

    val isMac = server.type == ServerType.MACOS ||
            detectedOs.contains("mac", ignoreCase = true) ||
            detectedOs.contains("darwin", ignoreCase = true)

    val isLinux = server.type == ServerType.LINUX ||
            detectedOs.contains("linux", ignoreCase = true) ||
            detectedOs.contains("debian", ignoreCase = true) ||
            detectedOs.contains("ubuntu", ignoreCase = true)

    val themeColor: Color = when {
        isWindows -> PrimaryBlue
        isMac -> AccentPurple
        isLinux -> SecondaryTeal
        server.type == ServerType.PROXMOX -> AccentOrange
        else -> PrimaryBlue
    }

    val osIcon: ImageVector = when {
        isWindows -> Icons.Default.Computer
        isMac -> Icons.Default.LaptopMac
        isLinux -> Icons.Default.Terminal
        server.type == ServerType.PROXMOX -> Icons.Default.Dns
        else -> Icons.Default.Computer
    }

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
                            text = "$detectedOs • ${server.host}",
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            color = themeColor,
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
                    LiveIndicator(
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
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Machine Specs Card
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
                            Row(
                                modifier = Modifier.weight(1f).padding(end = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(themeColor.copy(alpha = 0.15f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = osIcon,
                                        contentDescription = null,
                                        tint = themeColor,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    val defaultCpuTitle = when {
                                        isMac -> "Apple Silicon"
                                        isLinux -> "Linux Server (x86_64 / ARM)"
                                        server.type == ServerType.PROXMOX -> "Proxmox Host CPU"
                                        else -> "Host Processor"
                                    }
                                    val cpuTitle = metrics?.cpuModel?.ifBlank { defaultCpuTitle } ?: defaultCpuTitle

                                    Text(
                                        text = cpuTitle,
                                        fontSize = 16.sp,
                                        lineHeight = 22.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = TextPrimary
                                    )
                                    Spacer(modifier = Modifier.height(3.dp))

                                    val coresCount = metrics?.cpuLogicalCores ?: 0
                                    val coresStr = if (coresCount > 0) "$coresCount Cores" else "Host"
                                    val osVer = metrics?.osVersion?.ifBlank { null }
                                    val fullOsSubtitle = if (osVer != null) "$detectedOs $osVer" else detectedOs

                                    Text(
                                        text = "$coresStr • $fullOsSubtitle",
                                        fontSize = 12.sp,
                                        fontFamily = FontFamily.Monospace,
                                        color = TextSecondary
                                    )
                                }
                            }
                            StatusBadge(isOnline = snapshot?.isOnline == true, pingMs = snapshot?.pingMs ?: 0)
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(text = "Hostname", fontSize = 11.sp, color = TextMuted)
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = metrics?.hostname?.ifBlank { server.host } ?: server.host,
                                    fontSize = 12.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = TextPrimary
                                )
                            }
                            Column {
                                Text(text = "Load Average", fontSize = 11.sp, color = TextMuted)
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = metrics?.loadAverage?.takeIf { it.isNotEmpty() }?.joinToString(", ") { String.format("%.2f", it) } ?: "N/A",
                                    fontSize = 12.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = themeColor
                                )
                            }
                            Column {
                                Text(text = "Uptime", fontSize = 11.sp, color = TextMuted)
                                Spacer(modifier = Modifier.height(2.dp))
                                val totalSec = metrics?.uptimeSeconds ?: 0
                                val days = totalSec / 86400
                                val hours = (totalSec % 86400) / 3600
                                val uptimeStr = if (totalSec > 0) "${days}d ${hours}h" else if (snapshot?.isOnline == true) "Active" else "Offline"
                                Text(
                                    text = uptimeStr,
                                    fontSize = 12.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = TextPrimary
                                )
                            }
                        }
                    }
                }
            }

            // If metrics are not yet connected / received
            if (metrics == null) {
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
                                        .size(38.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(themeColor.copy(alpha = 0.2f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (isLinux) Icons.Default.Terminal else Icons.Default.Sensors,
                                        contentDescription = null,
                                        tint = themeColor
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = when {
                                            isWindows -> "Windows Pulse Micro-Agent"
                                            isLinux -> "Linux Pulse Micro-Agent"
                                            else -> "Pulse Micro-Agent"
                                        },
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = TextPrimary
                                    )
                                    Text(
                                        text = if (snapshot?.isOnline == true) {
                                            "Host Reachable (${snapshot.pingMs}ms) • Awaiting Agent on :${server.port}"
                                        } else {
                                            "Awaiting metrics stream on port ${server.port}"
                                        },
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace,
                                        color = if (snapshot?.isOnline == true) SecondaryTeal else AccentYellow
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            if (isWindows) {
                                Text(
                                    text = "To monitor CPU cores, RAM, disks, and thermals on this Windows machine:\n\n" +
                                            "Step 1: Open Port 9190 in Windows Defender Firewall (Run in Admin PowerShell):",
                                    fontSize = 13.sp,
                                    lineHeight = 19.sp,
                                    color = TextSecondary
                                )

                                Spacer(modifier = Modifier.height(8.dp))

                                val fwCmd = "New-NetFirewallRule -DisplayName \"TailPulse Agent\" -Direction Inbound -LocalPort 9190 -Protocol TCP -Action Allow"
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = SurfaceVariantDark,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = fwCmd,
                                            fontSize = 11.sp,
                                            fontFamily = FontFamily.Monospace,
                                            color = SecondaryTeal,
                                            modifier = Modifier.weight(1f).padding(end = 8.dp)
                                        )
                                        IconButton(
                                            onClick = {
                                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                                clipboard.setPrimaryClip(ClipData.newPlainText("Firewall Rule", fwCmd))
                                                Toast.makeText(context, "Firewall rule copied", Toast.LENGTH_SHORT).show()
                                            },
                                            modifier = Modifier.size(24.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.ContentCopy,
                                                contentDescription = "Copy",
                                                tint = PrimaryBlue,
                                                modifier = Modifier.size(15.dp)
                                            )
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(12.dp))

                                Text(
                                    text = "Step 2: Download & Run Micro-Agent (PowerShell):",
                                    fontSize = 13.sp,
                                    color = TextSecondary
                                )

                                Spacer(modifier = Modifier.height(8.dp))

                                val winAgentCmd = "irm https://raw.githubusercontent.com/naryzach/TailPulse/main/agent/pulse_agent.py -OutFile pulse_agent.py; python pulse_agent.py"
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = SurfaceVariantDark,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = winAgentCmd,
                                            fontSize = 11.sp,
                                            fontFamily = FontFamily.Monospace,
                                            color = AccentOrange,
                                            modifier = Modifier.weight(1f).padding(end = 8.dp)
                                        )
                                        IconButton(
                                            onClick = {
                                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                                clipboard.setPrimaryClip(ClipData.newPlainText("Run Agent", winAgentCmd))
                                                Toast.makeText(context, "PowerShell command copied", Toast.LENGTH_SHORT).show()
                                            },
                                            modifier = Modifier.size(24.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.ContentCopy,
                                                contentDescription = "Copy",
                                                tint = PrimaryBlue,
                                                modifier = Modifier.size(15.dp)
                                            )
                                        }
                                    }
                                }
                            } else {
                                Text(
                                    text = if (isLinux) {
                                        "This Debian / Linux node is responding on your Tailnet. To stream per-core CPU utilization, system RAM, disk partitions, and thermal zones, run the single-file Python micro-agent:"
                                    } else {
                                        "To stream live CPU core breakdown, unified memory, APFS disks, and thermals, run the micro-agent on this host:"
                                    },
                                    fontSize = 13.sp,
                                    lineHeight = 20.sp,
                                    color = TextSecondary
                                )

                                Spacer(modifier = Modifier.height(12.dp))

                                val agentCommand = "python3 pulse_agent.py &"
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
                                            text = agentCommand,
                                            fontSize = 12.sp,
                                            fontFamily = FontFamily.Monospace,
                                            color = SecondaryTeal
                                        )
                                        IconButton(
                                            onClick = {
                                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                                clipboard.setPrimaryClip(ClipData.newPlainText("Agent Command", agentCommand))
                                                Toast.makeText(context, "Command copied to clipboard", Toast.LENGTH_SHORT).show()
                                            },
                                            modifier = Modifier.size(24.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.ContentCopy,
                                                contentDescription = "Copy Command",
                                                tint = PrimaryBlue,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            Text(
                                text = "Zero packages required: runs on standard Python 3.8+ library (<15 MB RAM, 0% CPU idle). Alternatively, edit server to configure Direct SSH (Port 22).",
                                fontSize = 11.sp,
                                lineHeight = 16.sp,
                                color = TextMuted
                            )

                            Spacer(modifier = Modifier.height(14.dp))

                            OutlinedButton(
                                onClick = onEdit,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Icon(Icons.Default.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Edit Server Configuration / SSH Key")
                            }
                        }
                    }
                }
            } else {
                // Quick Gauges (CPU, Memory, Thermals, Uptime)
                item {
                    val totalRamGb = (metrics.ramTotalBytes) / (1024f * 1024f * 1024f)
                    val usedRamGb = (metrics.ramUsedBytes) / (1024f * 1024f * 1024f)
                    val ramPct = if (totalRamGb > 0) (usedRamGb / totalRamGb * 100f) else 0f
                    val avgTemp = metrics.temperatures.map { it.tempCelsius }.average().toFloat().takeIf { !it.isNaN() }

                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            MetricGaugeCard(
                                title = "CPU Load",
                                value = String.format("%.1f%%", metrics.cpuUsagePercent),
                                percentage = metrics.cpuUsagePercent,
                                icon = Icons.Default.Memory,
                                modifier = Modifier.weight(1f)
                            )
                            MetricGaugeCard(
                                title = "RAM",
                                value = String.format("%.1f GB", usedRamGb),
                                percentage = ramPct,
                                icon = Icons.Default.Storage,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        if (avgTemp != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                MetricGaugeCard(
                                    title = "Thermals",
                                    value = String.format("%.1f°C", avgTemp),
                                    percentage = avgTemp.coerceIn(0f, 100f),
                                    icon = Icons.Default.Thermostat,
                                    subtitle = if (metrics.temperatures.isNotEmpty()) "${metrics.temperatures.size} sensors" else "",
                                    modifier = Modifier.weight(1f)
                                )
                                val uptimeSec = metrics.uptimeSeconds
                                val uptimeDays = uptimeSec / 86400
                                val uptimeHours = (uptimeSec % 86400) / 3600
                                val uptimeStr = if (uptimeSec > 0) "${uptimeDays}d ${uptimeHours}h" else "Active"
                                MetricGaugeCard(
                                    title = "Uptime",
                                    value = uptimeStr,
                                    percentage = null,
                                    icon = Icons.Default.Sensors,
                                    subtitle = "System running",
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                // CPU Cores Grid
                if (metrics.coreUsages.isNotEmpty()) {
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = SurfaceDark)
                        ) {
                            Column(modifier = Modifier.padding(18.dp)) {
                                CpuCoreGrid(coreUsages = metrics.coreUsages)
                            }
                        }
                    }
                }

                // Memory Breakdown (Adaptive for macOS Unified vs Linux RAM)
                item {
                    val totalRamGb = (metrics.ramTotalBytes) / (1024f * 1024f * 1024f)
                    val usedRamGb = (metrics.ramUsedBytes) / (1024f * 1024f * 1024f)
                    val freeRamGb = (metrics.ramFreeBytes) / (1024f * 1024f * 1024f)
                    val wiredGb = (metrics.ramWiredBytes) / (1024f * 1024f * 1024f)
                    val compressedGb = (metrics.ramCompressedBytes) / (1024f * 1024f * 1024f)
                    val swapTotalGb = (metrics.swapTotalBytes) / (1024f * 1024f * 1024f)
                    val swapUsedGb = (metrics.swapUsedBytes) / (1024f * 1024f * 1024f)

                    val memoryHeader = if (isMac) "UNIFIED MEMORY BREAKDOWN" else "SYSTEM MEMORY (RAM)"

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = SurfaceDark)
                    ) {
                        Column(modifier = Modifier.padding(18.dp)) {
                            Text(
                                text = memoryHeader,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                color = TextSecondary,
                                modifier = Modifier.padding(bottom = 14.dp)
                            )

                            MetricBar(
                                title = "Total Memory Used",
                                percent = if (totalRamGb > 0) (usedRamGb / totalRamGb * 100f) else 0f,
                                detailText = String.format("%.1f / %.1f GB", usedRamGb, totalRamGb),
                                modifier = Modifier.padding(bottom = 12.dp)
                            )

                            if (isMac) {
                                if (wiredGb > 0) {
                                    MetricBar(
                                        title = "Wired Memory (Kernel)",
                                        percent = if (totalRamGb > 0) (wiredGb / totalRamGb * 100f) else 0f,
                                        detailText = String.format("%.1f GB", wiredGb),
                                        overrideColor = AccentPurple,
                                        modifier = Modifier.padding(bottom = 12.dp)
                                    )
                                }

                                if (compressedGb > 0) {
                                    MetricBar(
                                        title = "Compressed Memory",
                                        percent = if (totalRamGb > 0) (compressedGb / totalRamGb * 100f) else 0f,
                                        detailText = String.format("%.1f GB", compressedGb),
                                        overrideColor = SecondaryTeal,
                                        modifier = Modifier.padding(bottom = 12.dp)
                                    )
                                }
                            } else {
                                if (freeRamGb > 0) {
                                    MetricBar(
                                        title = "Free / Available Memory",
                                        percent = if (totalRamGb > 0) (freeRamGb / totalRamGb * 100f) else 0f,
                                        detailText = String.format("%.1f GB", freeRamGb),
                                        overrideColor = SecondaryTeal,
                                        modifier = Modifier.padding(bottom = 12.dp)
                                    )
                                }

                                if (swapTotalGb > 0) {
                                    MetricBar(
                                        title = "Swap Memory Used",
                                        percent = (swapUsedGb / swapTotalGb * 100f),
                                        detailText = String.format("%.1f / %.1f GB", swapUsedGb, swapTotalGb),
                                        overrideColor = AccentOrange,
                                        modifier = Modifier.padding(bottom = 12.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Storage Partitions (Adaptive for macOS APFS vs Linux Partitions)
                item {
                    val storageHeader = when {
                        isMac -> "APFS DISK VOLUMES"
                        isLinux -> "DISK PARTITIONS (EXT4 / BTRFS / ZFS)"
                        else -> "STORAGE VOLUMES"
                    }

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = SurfaceDark)
                    ) {
                        Column(modifier = Modifier.padding(18.dp)) {
                            Text(
                                text = storageHeader,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                color = TextSecondary,
                                modifier = Modifier.padding(bottom = 14.dp)
                            )

                            // Deterministically sort partitions: largest capacity first, then mountpoint alphabetically
                            val partitions = remember(metrics.partitions) {
                                metrics.partitions.sortedWith(
                                    compareByDescending<com.naryzach.tailpulse.data.StoragePartition> { it.totalBytes }
                                        .thenBy { it.mountpoint }
                                )
                            }
                            if (partitions.isEmpty()) {
                                Text(text = "No partition data available", fontSize = 13.sp, color = TextMuted)
                            } else {
                                partitions.forEach { part ->
                                    val usedGb = part.usedBytes / (1024f * 1024f * 1024f)
                                    val totalGb = part.totalBytes / (1024f * 1024f * 1024f)
                                    val freeGb = (part.totalBytes - part.usedBytes).coerceAtLeast(0L) / (1024f * 1024f * 1024f)
                                    val fsLabel = if (part.fstype.isNotBlank()) " (${part.fstype.uppercase()})" else ""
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
                                        title = "${part.mountpoint}$fsLabel",
                                        percent = part.percent,
                                        subtitle = freeText,
                                        detailText = capacityText,
                                        modifier = Modifier.padding(bottom = 10.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Temperature Sensor Breakdown
                val temps = metrics.temperatures
                if (temps.isNotEmpty()) {
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = SurfaceDark)
                        ) {
                            Column(modifier = Modifier.padding(18.dp)) {
                                Text(
                                    text = "TEMPERATURE SENSORS",
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    color = TextSecondary,
                                    modifier = Modifier.padding(bottom = 14.dp)
                                )
                                temps.forEach { sensor ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 5.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = sensor.label,
                                            fontSize = 13.sp,
                                            color = TextPrimary
                                        )
                                        Text(
                                            text = String.format("%.1f °C", sensor.tempCelsius),
                                            fontSize = 13.sp,
                                            fontFamily = FontFamily.Monospace,
                                            fontWeight = FontWeight.Bold,
                                            color = if (sensor.tempCelsius > 80f) AccentYellow else SecondaryTeal
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MacDetailScreen(
    server: ServerNode,
    snapshot: ServerHealthSnapshot?,
    isLiveMode: Boolean,
    onToggleLiveMode: () -> Unit,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onEdit: () -> Unit = {}
) {
    HostDetailScreen(
        server = server,
        snapshot = snapshot,
        isLiveMode = isLiveMode,
        onToggleLiveMode = onToggleLiveMode,
        onBack = onBack,
        onRefresh = onRefresh,
        onEdit = onEdit
    )
}
