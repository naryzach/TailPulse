package com.naryzach.tailpulse.ui.screens

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.LaptopMac
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Storage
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.naryzach.tailpulse.data.ServerHealthSnapshot
import com.naryzach.tailpulse.data.ServerNode
import com.naryzach.tailpulse.ui.components.CpuCoreGrid
import com.naryzach.tailpulse.ui.components.MetricBar
import com.naryzach.tailpulse.ui.components.MetricGaugeCard
import com.naryzach.tailpulse.ui.components.StatusBadge
import com.naryzach.tailpulse.ui.theme.AccentPurple
import com.naryzach.tailpulse.ui.theme.AccentYellow
import com.naryzach.tailpulse.ui.theme.BgDark
import com.naryzach.tailpulse.ui.theme.PrimaryBlue
import com.naryzach.tailpulse.ui.theme.SecondaryTeal
import com.naryzach.tailpulse.ui.theme.SurfaceDark
import com.naryzach.tailpulse.ui.theme.TextMuted
import com.naryzach.tailpulse.ui.theme.TextPrimary
import com.naryzach.tailpulse.ui.theme.TextSecondary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MacDetailScreen(
    server: ServerNode,
    snapshot: ServerHealthSnapshot?,
    isLiveMode: Boolean,
    onToggleLiveMode: () -> Unit,
    onBack: () -> Unit,
    onRefresh: () -> Unit
) {
    val metrics = snapshot?.rawPulseMetrics

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = server.name,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                        Text(
                            text = "${metrics?.os ?: "macOS"} • ${server.host}",
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            color = AccentPurple
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(imageVector = Icons.Default.ArrowBack, contentDescription = "Back", tint = TextPrimary)
                    }
                },
                actions = {
                    com.naryzach.tailpulse.ui.components.LiveIndicator(
                        isLive = isLiveMode,
                        onToggle = onToggleLiveMode,
                        modifier = Modifier.padding(end = 4.dp)
                    )
                    IconButton(onClick = onRefresh) {
                        Icon(imageVector = Icons.Default.Refresh, contentDescription = "Refresh", tint = PrimaryBlue)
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
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(
                                    text = metrics?.cpuModel?.ifBlank { "Apple Silicon" } ?: "Apple Mac",
                                    fontSize = 16.sp,
                                    lineHeight = 22.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TextPrimary
                                )
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = "${metrics?.cpuLogicalCores ?: 0} CPU Cores • macOS ${metrics?.osVersion ?: ""}",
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
                                    text = metrics?.loadAverage?.joinToString(", ") { String.format("%.2f", it) } ?: "N/A",
                                    fontSize = 12.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = AccentPurple
                                )
                            }
                            Column {
                                Text(text = "Uptime", fontSize = 11.sp, color = TextMuted)
                                Spacer(modifier = Modifier.height(2.dp))
                                val days = (metrics?.uptimeSeconds ?: 0) / 86400
                                val hours = ((metrics?.uptimeSeconds ?: 0) % 86400) / 3600
                                Text(
                                    text = "${days}d ${hours}h",
                                    fontSize = 12.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = TextPrimary
                                )
                            }
                        }
                    }
                }
            }

            // Quick Gauges (CPU, Memory, Temp)
            item {
                val totalRamGb = (metrics?.ramTotalBytes ?: 0) / (1024f * 1024f * 1024f)
                val usedRamGb = (metrics?.ramUsedBytes ?: 0) / (1024f * 1024f * 1024f)
                val ramPct = if (totalRamGb > 0) (usedRamGb / totalRamGb * 100f) else 0f

                val avgTemp = metrics?.temperatures?.map { it.tempCelsius }?.average()?.toFloat()

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    MetricGaugeCard(
                        title = "CPU Load",
                        value = String.format("%.1f%%", metrics?.cpuUsagePercent ?: 0f),
                        percentage = metrics?.cpuUsagePercent,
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
                    MetricGaugeCard(
                        title = "Thermals",
                        value = avgTemp?.let { String.format("%.0f°C", it) } ?: "Nominal",
                        percentage = avgTemp?.let { (it / 100f * 100f) },
                        icon = Icons.Default.Thermostat,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // CPU Cores Grid
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = SurfaceDark)
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        CpuCoreGrid(coreUsages = metrics?.coreUsages ?: emptyList())
                    }
                }
            }

            // macOS Unified Memory Details
            item {
                val totalRamGb = (metrics?.ramTotalBytes ?: 0) / (1024f * 1024f * 1024f)
                val usedRamGb = (metrics?.ramUsedBytes ?: 0) / (1024f * 1024f * 1024f)
                val wiredGb = (metrics?.ramWiredBytes ?: 0) / (1024f * 1024f * 1024f)
                val compressedGb = (metrics?.ramCompressedBytes ?: 0) / (1024f * 1024f * 1024f)

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = SurfaceDark)
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Text(
                            text = "UNIFIED MEMORY BREAKDOWN",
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
                    }
                }
            }

            // APFS Storage Partitions
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = SurfaceDark)
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Text(
                            text = "APFS DISK VOLUMES",
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            color = TextSecondary,
                            modifier = Modifier.padding(bottom = 14.dp)
                        )

                        val partitions = metrics?.partitions ?: emptyList()
                        if (partitions.isEmpty()) {
                            Text(text = "No partition data available", fontSize = 13.sp, color = TextMuted)
                        } else {
                            partitions.forEach { part ->
                                val usedGb = part.usedBytes / (1024f * 1024f * 1024f)
                                val totalGb = part.totalBytes / (1024f * 1024f * 1024f)
                                MetricBar(
                                    title = "${part.mountpoint} (${part.fstype})",
                                    percent = part.percent,
                                    detailText = String.format("%.1f / %.1f GB", usedGb, totalGb),
                                    modifier = Modifier.padding(bottom = 12.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Temperature Sensor Breakdown
            val temps = metrics?.temperatures ?: emptyList()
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
