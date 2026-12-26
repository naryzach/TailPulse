package com.naryzach.tailpulse.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.Dns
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
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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
import com.naryzach.tailpulse.data.ThermalSensor
import com.naryzach.tailpulse.data.ConnectionMode
import com.naryzach.tailpulse.data.ServerHealthSnapshot
import com.naryzach.tailpulse.data.ServerNode
import com.naryzach.tailpulse.data.ServerType
import com.naryzach.tailpulse.data.StoragePartition
import com.naryzach.tailpulse.data.formatUptimeShort
import com.naryzach.tailpulse.data.state
import com.naryzach.tailpulse.ui.AgentSetup
import com.naryzach.tailpulse.ui.components.CommandBox
import com.naryzach.tailpulse.ui.components.CpuCoreGrid
import com.naryzach.tailpulse.ui.components.LiveIndicator
import com.naryzach.tailpulse.ui.components.MetricBar
import com.naryzach.tailpulse.ui.components.MetricGaugeCard
import com.naryzach.tailpulse.ui.components.ProblemBanner
import com.naryzach.tailpulse.ui.components.StatusBadge
import com.naryzach.tailpulse.ui.theme.AccentOrange
import com.naryzach.tailpulse.ui.theme.AccentPurple
import com.naryzach.tailpulse.ui.theme.AccentRed
import com.naryzach.tailpulse.ui.theme.AccentYellow
import com.naryzach.tailpulse.ui.theme.BgDark
import com.naryzach.tailpulse.ui.theme.PrimaryBlue
import com.naryzach.tailpulse.ui.theme.SecondaryTeal
import com.naryzach.tailpulse.ui.theme.SurfaceDark
import com.naryzach.tailpulse.ui.theme.TextMuted
import com.naryzach.tailpulse.ui.theme.TextPrimary
import com.naryzach.tailpulse.ui.theme.TextSecondary

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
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
    val metrics = snapshot?.rawPulseMetrics

    val detectedOs: String = when {
        !metrics?.os.isNullOrBlank() -> metrics!!.os
        !server.tailscaleOs.isBlank() -> {
            when {
                server.tailscaleOs.contains("windows", ignoreCase = true) -> "Windows"
                server.tailscaleOs.contains("linux", ignoreCase = true) -> "Linux"
                server.tailscaleOs.contains("mac", ignoreCase = true) || server.tailscaleOs.contains("darwin", ignoreCase = true) -> "macOS"
                else -> server.tailscaleOs
            }
        }
        server.type == ServerType.WINDOWS -> "Windows"
        server.type == ServerType.LINUX -> "Linux"
        server.type == ServerType.MACOS -> "macOS"
        server.type == ServerType.PROXMOX -> "Proxmox VE"
        else -> "Computer"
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
                    IconButton(onClick = onBack) {
                        Icon(imageVector = Icons.Default.ArrowBack, contentDescription = "Back", tint = TextPrimary)
                    }
                },
                actions = {
                    LiveIndicator(
                        isLive = isLiveMode,
                        onToggle = onToggleLiveMode
                    )
                    IconButton(onClick = onRefresh) {
                        Icon(imageVector = Icons.Default.Refresh, contentDescription = "Refresh", tint = PrimaryBlue, modifier = Modifier.size(20.dp))
                    }
                    IconButton(onClick = onEdit) {
                        Icon(imageVector = Icons.Default.Settings, contentDescription = "Edit server", tint = TextPrimary, modifier = Modifier.size(20.dp))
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
            if (snapshot?.errorMessage != null) {
                item { ProblemBanner(snapshot) }
            }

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
                                    val cpuTitle = metrics?.cpuModel?.ifBlank { null } ?: server.name

                                    Text(
                                        text = cpuTitle,
                                        fontSize = 16.sp,
                                        lineHeight = 22.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = TextPrimary
                                    )
                                    Spacer(modifier = Modifier.height(3.dp))

                                    val osAndVersion = metrics?.osVersion.orEmpty().let { if (detectedOs in it) it else "$detectedOs $it" }.trim()
                                    val cores = metrics?.let { "${it.cpuLogicalCores} cores • " }.orEmpty()
                                    Text(
                                        text = cores + osAndVersion,
                                        fontSize = 12.sp,
                                        fontFamily = FontFamily.Monospace,
                                        color = TextSecondary
                                    )
                                }
                            }
                            StatusBadge(state = snapshot.state, pingMs = snapshot?.pingMs ?: 0)
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(20.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Fact("Hostname", metrics?.hostname?.ifBlank { null } ?: server.host, TextPrimary)
                            if (!metrics?.loadAverage.isNullOrEmpty()) {
                                val load = metrics?.loadAverage.orEmpty().joinToString(" ") { String.format("%.2f", it) }
                                Fact("Load average", load, themeColor)
                            }
                            if ((metrics?.uptimeSeconds ?: 0) > 0) {
                                Fact("Uptime", formatUptimeShort(metrics?.uptimeSeconds ?: 0), TextPrimary)
                            }
                        }
                    }
                }
            }

            if (metrics == null) {
                item {
                    when {
                        snapshot == null -> Hint("Asking ${server.host} for its numbers…")
                        server.connectionMode == ConnectionMode.DIRECT_SSH -> Hint(
                            "TailPulse only checks whether port ${server.port} of this server answers. To see its CPU, memory and disks, " +
                                    "edit the server and choose the TailPulse agent."
                        )
                        else -> AgentSetupCard(port = server.port, isWindows = isWindows, color = themeColor)
                    }
                }
            } else {
                item {
                    val totalRamGb = (metrics.ramTotalBytes) / (1024f * 1024f * 1024f)
                    val usedRamGb = (metrics.ramUsedBytes) / (1024f * 1024f * 1024f)
                    val ramPct = if (totalRamGb > 0) (usedRamGb / totalRamGb * 100f) else 0f
                    val hottest = metrics.temperatures.maxByOrNull { it.tempCelsius }

                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            MetricGaugeCard(
                                title = "CPU",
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

                        if (hottest != null || metrics.thermalState.isNotEmpty()) {
                            MetricGaugeCard(
                                title = "Temperature",
                                value = when {
                                    hottest != null -> String.format("%.1f °C", hottest.tempCelsius)
                                    metrics.thermalState == "limited" -> "Slowed by heat"
                                    else -> "Normal"
                                },
                                percentage = null,
                                icon = Icons.Default.Thermostat,
                                subtitle = when {
                                    hottest == null -> "What macOS tells about its cooling"
                                    metrics.temperatures.size > 1 -> "Hottest of ${metrics.temperatures.size} sensors: ${hottest.label}"
                                    else -> hottest.label
                                },
                                modifier = Modifier.fillMaxWidth(),
                                color = when {
                                    hottest != null -> temperatureColor(hottest)
                                    metrics.thermalState == "limited" -> AccentYellow
                                    else -> SecondaryTeal
                                }
                            )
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

                // Memory
                item {
                    val totalRamGb = (metrics.ramTotalBytes) / (1024f * 1024f * 1024f)
                    val usedRamGb = (metrics.ramUsedBytes) / (1024f * 1024f * 1024f)
                    val freeRamGb = (metrics.ramFreeBytes) / (1024f * 1024f * 1024f)
                    val wiredGb = (metrics.ramWiredBytes) / (1024f * 1024f * 1024f)
                    val compressedGb = (metrics.ramCompressedBytes) / (1024f * 1024f * 1024f)
                    val swapTotalGb = (metrics.swapTotalBytes) / (1024f * 1024f * 1024f)
                    val swapUsedGb = (metrics.swapUsedBytes) / (1024f * 1024f * 1024f)

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = SurfaceDark)
                    ) {
                        Column(modifier = Modifier.padding(18.dp)) {
                            Text(
                                text = "MEMORY",
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                color = TextSecondary,
                                modifier = Modifier.padding(bottom = 14.dp)
                            )

                            MetricBar(
                                title = "Used",
                                percent = if (totalRamGb > 0) (usedRamGb / totalRamGb * 100f) else 0f,
                                detailText = String.format("%.1f / %.1f GB", usedRamGb, totalRamGb),
                                modifier = Modifier.padding(bottom = 12.dp)
                            )

                            if (isMac) {
                                if (wiredGb > 0) {
                                    MetricBar(
                                        title = "Wired (cannot be freed)",
                                        percent = if (totalRamGb > 0) (wiredGb / totalRamGb * 100f) else 0f,
                                        detailText = String.format("%.1f GB", wiredGb),
                                        overrideColor = AccentPurple,
                                        modifier = Modifier.padding(bottom = 12.dp)
                                    )
                                }

                                if (compressedGb > 0) {
                                    MetricBar(
                                        title = "Compressed",
                                        percent = if (totalRamGb > 0) (compressedGb / totalRamGb * 100f) else 0f,
                                        detailText = String.format("%.1f GB", compressedGb),
                                        overrideColor = SecondaryTeal,
                                        modifier = Modifier.padding(bottom = 12.dp)
                                    )
                                }
                            } else {
                                if (freeRamGb > 0) {
                                    MetricBar(
                                        title = "Available",
                                        percent = if (totalRamGb > 0) (freeRamGb / totalRamGb * 100f) else 0f,
                                        detailText = String.format("%.1f GB", freeRamGb),
                                        overrideColor = SecondaryTeal,
                                        modifier = Modifier.padding(bottom = 12.dp)
                                    )
                                }
                            }

                            if (swapTotalGb > 0) {
                                MetricBar(
                                    title = "Swap",
                                    percent = (swapUsedGb / swapTotalGb * 100f),
                                    detailText = String.format("%.1f / %.1f GB", swapUsedGb, swapTotalGb),
                                    overrideColor = AccentOrange,
                                    modifier = Modifier.padding(bottom = 12.dp)
                                )
                            }
                        }
                    }
                }

                // Disks
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = SurfaceDark)
                    ) {
                        Column(modifier = Modifier.padding(18.dp)) {
                            Text(
                                text = "DISKS",
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                color = TextSecondary,
                                modifier = Modifier.padding(bottom = 14.dp)
                            )

                            // Deterministically sort partitions: largest capacity first, then mountpoint alphabetically
                            val partitions = remember(metrics.partitions) {
                                metrics.partitions.sortedWith(
                                    compareByDescending<StoragePartition> { it.totalBytes }
                                        .thenBy { it.mountpoint }
                                )
                            }
                            if (partitions.isEmpty()) {
                                Text(text = "The agent reports no disks.", fontSize = 13.sp, color = TextMuted)
                            } else {
                                partitions.forEach { part ->
                                    val usedGb = part.usedBytes / (1024f * 1024f * 1024f)
                                    val totalGb = part.totalBytes / (1024f * 1024f * 1024f)
                                    val freeGb = part.freeBytes / (1024f * 1024f * 1024f)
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
                                            color = TextPrimary,
                                            modifier = Modifier.weight(1f).padding(end = 8.dp)
                                        )
                                        Text(
                                            text = String.format("%.1f °C", sensor.tempCelsius),
                                            fontSize = 13.sp,
                                            fontFamily = FontFamily.Monospace,
                                            fontWeight = FontWeight.Bold,
                                            color = temperatureColor(sensor)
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
private fun Fact(label: String, value: String, color: Color) {
    Column {
        Text(text = label, fontSize = 11.sp, color = TextSecondary)
        Spacer(modifier = Modifier.height(2.dp))
        Text(text = value, fontSize = 12.sp, lineHeight = 16.sp, fontFamily = FontFamily.Monospace, color = color)
    }
}

@Composable
private fun Hint(text: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceDark)
    ) {
        Text(text = text, fontSize = 13.sp, lineHeight = 19.sp, color = TextSecondary, modifier = Modifier.padding(18.dp))
    }
}

@Composable
private fun AgentSetupCard(port: Int, isWindows: Boolean, color: Color) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceDark)
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(imageVector = Icons.Default.Sensors, contentDescription = null, tint = color)
                Spacer(modifier = Modifier.width(12.dp))
                Text(text = "Start the agent", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
            }
            Spacer(modifier = Modifier.height(10.dp))

            @Composable
            fun Step(text: String, command: String) {
                Text(text = text, fontSize = 13.sp, lineHeight = 19.sp, color = TextSecondary)
                CommandBox(command, modifier = Modifier.padding(top = 6.dp, bottom = 12.dp))
            }
            if (isWindows) {
                Step("Allow the port in the Windows firewall, in PowerShell as administrator:", AgentSetup.allowOnWindows(port))
                Step("Then get the agent and start it:", AgentSetup.runOnWindows(port))
            } else {
                Step("Get the agent on this computer and start it:", AgentSetup.runOnUnix(port))
            }
            Text(
                text = "It is a single file and needs Python 3.8 or newer, but no packages.",
                fontSize = 12.sp,
                lineHeight = 17.sp,
                color = TextSecondary
            )
        }
    }
}

private fun temperatureColor(sensor: ThermalSensor) = when {
    sensor.tempCelsius >= sensor.criticalCelsius * 0.95f -> AccentRed
    sensor.tempCelsius >= sensor.criticalCelsius * 0.8f -> AccentYellow
    else -> SecondaryTeal
}
