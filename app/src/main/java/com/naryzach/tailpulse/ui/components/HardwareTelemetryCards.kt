package com.naryzach.tailpulse.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.naryzach.tailpulse.data.GpuMetrics
import com.naryzach.tailpulse.data.ThermalSensor
import com.naryzach.tailpulse.data.formatStorageUsagePair
import com.naryzach.tailpulse.data.percentOf
import com.naryzach.tailpulse.ui.theme.AccentOrange
import com.naryzach.tailpulse.ui.theme.AccentRed
import com.naryzach.tailpulse.ui.theme.AccentYellow
import com.naryzach.tailpulse.ui.theme.BorderDark
import com.naryzach.tailpulse.ui.theme.PrimaryBlue
import com.naryzach.tailpulse.ui.theme.SecondaryTeal
import com.naryzach.tailpulse.ui.theme.SurfaceDark
import com.naryzach.tailpulse.ui.theme.TextPrimary
import com.naryzach.tailpulse.ui.theme.TextSecondary

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GpuMetricsCard(gpus: List<GpuMetrics>, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceDark)
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(bottom = 14.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Memory,
                    contentDescription = null,
                    tint = SecondaryTeal,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (gpus.size == 1) "GPU" else "GPUS (${gpus.size})",
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    color = TextSecondary
                )
            }

            gpus.forEachIndexed { idx, gpu ->
                if (idx > 0) {
                    HorizontalDivider(
                        color = BorderDark,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = gpu.name.ifBlank { "GPU ${gpu.index}" },
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimary,
                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                    )
                    if (gpu.pstate.isNotBlank()) {
                        GpuStatPill(text = gpu.pstate, color = PrimaryBlue)
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                MetricBar(
                    title = "GPU Load",
                    percent = gpu.utilizationPercent.coerceIn(0f, 100f),
                    detailText = String.format("%.0f%%", gpu.utilizationPercent),
                    modifier = Modifier.padding(bottom = 10.dp)
                )

                if (gpu.memoryTotalBytes > 0) {
                    val vramPct = percentOf(gpu.memoryUsedBytes, gpu.memoryTotalBytes)
                    MetricBar(
                        title = "VRAM",
                        percent = vramPct,
                        detailText = formatStorageUsagePair(gpu.memoryUsedBytes, gpu.memoryTotalBytes),
                        modifier = Modifier.padding(bottom = 12.dp)
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (gpu.tempCelsius > 0f) {
                        val tempColor = when {
                            gpu.tempCelsius >= 85f -> AccentRed
                            gpu.tempCelsius >= 75f -> AccentYellow
                            else -> SecondaryTeal
                        }
                        GpuStatPill(text = String.format("%.0f °C", gpu.tempCelsius), color = tempColor)
                    }
                    if (gpu.powerWatts > 0f) {
                        val powerLabel = if (gpu.powerLimitWatts > 0f) {
                            String.format("%.1f / %.0f W", gpu.powerWatts, gpu.powerLimitWatts)
                        } else {
                            String.format("%.1f W", gpu.powerWatts)
                        }
                        GpuStatPill(text = powerLabel, color = AccentOrange)
                    }
                    if (gpu.fanPercent != null) {
                        GpuStatPill(text = String.format("Fan %.0f%%", gpu.fanPercent), color = TextSecondary)
                    }
                }
            }
        }
    }
}

@Composable
fun ThermalSensorsCard(sensors: List<ThermalSensor>, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceDark)
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(bottom = 14.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Thermostat,
                    contentDescription = null,
                    tint = AccentOrange,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "TEMPERATURE SENSORS",
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    color = TextSecondary
                )
            }
            sensors.forEach { sensor ->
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
                        color = thermalSensorColor(sensor)
                    )
                }
            }
        }
    }
}

@Composable
private fun GpuStatPill(text: String, color: Color) {
    Text(
        text = text,
        fontSize = 11.sp,
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        color = color,
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(color.copy(alpha = 0.14f))
            .padding(horizontal = 8.dp, vertical = 4.dp)
    )
}

fun thermalSensorColor(sensor: ThermalSensor): Color = when {
    sensor.tempCelsius >= sensor.criticalCelsius * 0.95f -> AccentRed
    sensor.tempCelsius >= sensor.criticalCelsius * 0.8f -> AccentYellow
    else -> SecondaryTeal
}
