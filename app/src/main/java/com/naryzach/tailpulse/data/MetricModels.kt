package com.naryzach.tailpulse.data

import kotlinx.serialization.Serializable

@Serializable
data class CoreUsage(
    val coreId: Int,
    val usagePercent: Float
)

@Serializable
data class ThermalSensor(
    val label: String,
    val tempCelsius: Float,
    val criticalCelsius: Float = 100f
)

@Serializable
data class GpuMetrics(
    val index: Int = 0,
    val name: String = "",
    val utilizationPercent: Float = 0f,
    val memoryUsedBytes: Long = 0,
    val memoryTotalBytes: Long = 0,
    val tempCelsius: Float = 0f,
    val powerWatts: Float = 0f,
    val powerLimitWatts: Float = 0f,
    val pstate: String = "",
    val fanPercent: Float? = null
)

@Serializable
data class StoragePartition(
    val mountpoint: String,
    val device: String,
    val fstype: String,
    val totalBytes: Long,
    val usedBytes: Long,
    val freeBytes: Long,
    val percent: Float
)

@Serializable
data class PulseMetrics(
    val hostname: String = "",
    val os: String = "", // "macOS", "Linux", "Windows"
    val osVersion: String = "",
    val kernel: String = "",
    val uptimeSeconds: Long = 0,
    val cpuModel: String = "",
    val cpuPhysicalCores: Int = 1,
    val cpuLogicalCores: Int = 1,
    val cpuUsagePercent: Float = 0f,
    val coreUsages: List<Float> = emptyList(),
    val loadAverage: List<Float> = emptyList(), // 1m, 5m, 15m
    val ramTotalBytes: Long = 0,
    val ramUsedBytes: Long = 0,
    val ramFreeBytes: Long = 0,
    val ramCachedBytes: Long = 0,
    val ramWiredBytes: Long = 0, // Mac specific
    val ramCompressedBytes: Long = 0, // Mac specific
    val swapTotalBytes: Long = 0,
    val swapUsedBytes: Long = 0,
    val temperatures: List<ThermalSensor> = emptyList(),
    val gpus: List<GpuMetrics> = emptyList(),
    val thermalState: String = "", // Macs only: "normal", or "limited" when slowed down by heat
    val partitions: List<StoragePartition> = emptyList(),
    val networkRxBytesSec: Long = 0,
    val networkTxBytesSec: Long = 0
)

enum class ServerState {
    /** Not asked yet. */
    CHECKING,
    ONLINE,
    /** The computer is on, but does not give its numbers. */
    NO_DATA,
    OFFLINE
}

val ServerHealthSnapshot?.state: ServerState
    get() = when {
        this == null -> ServerState.CHECKING
        !isOnline -> ServerState.OFFLINE
        errorMessage != null -> ServerState.NO_DATA
        else -> ServerState.ONLINE
    }

data class ServerHealthSnapshot(
    val serverId: String,
    val isOnline: Boolean,
    val pingMs: Long = 0,
    /** When the numbers below were measured. They stay when the server cannot be reached later. */
    val metricsAt: Long? = null,
    val cpuPercent: Float = 0f,
    val ramPercent: Float = 0f,
    val ramUsedBytes: Long = 0,
    val ramTotalBytes: Long = 0,
    val diskPercent: Float = 0f,
    val primaryStorageName: String = "",
    val primaryStorageUsedBytes: Long = 0,
    val primaryStorageTotalBytes: Long = 0,
    val primaryStorageFreeBytes: Long = 0,
    /** The hottest sensor */
    val maxTempCelsius: Float? = null,
    val guestCountRunning: Int = 0,
    val guestCountTotal: Int = 0,
    val errorMessage: String? = null,
    val rawPulseMetrics: PulseMetrics? = null,
    val rawPveStatus: PveNodeStatus? = null,
    val resolvedPveNodeName: String = "",
    val pveGuests: List<PveGuestItem> = emptyList(),
    val pveStorage: List<PveStorageItem> = emptyList(),
    val pveGuestNetworkInfo: Map<String, PveGuestNetworkInfo> = emptyMap(),
    val pveNodeNetwork: List<PveNetworkInterface> = emptyList(),
    val pveDisks: List<PveDiskItem> = emptyList(),
    val pveServices: List<PveServiceItem> = emptyList(),
    val pveTasks: List<PveTaskItem> = emptyList(),
    val pveClusterStatus: List<PveClusterStatusItem> = emptyList(),
    val pveAptUpdates: List<PveAptUpdateItem> = emptyList()
)

fun formatByteSize(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    val gb = mb / 1024.0
    val tb = gb / 1024.0
    return when {
        tb >= 1.0 -> String.format("%.2f TB", tb)
        gb >= 1.0 -> String.format("%.1f GB", gb)
        mb >= 1.0 -> String.format("%.1f MB", mb)
        kb >= 1.0 -> String.format("%.0f KB", kb)
        else -> "$bytes B"
    }
}

fun formatStorageUsagePair(usedBytes: Long, totalBytes: Long): String {
    if (totalBytes <= 0L) return ""
    val totalGb = totalBytes / (1024.0 * 1024.0 * 1024.0)
    val usedGb = usedBytes / (1024.0 * 1024.0 * 1024.0)
    return when {
        totalGb >= 1000.0 -> String.format("%.2f / %.2f TB", usedGb / 1024.0, totalGb / 1024.0)
        totalGb >= 1.0 -> String.format("%.1f / %.1f GB", usedGb, totalGb)
        else -> String.format(
            "%.0f / %.0f MB",
            usedBytes / (1024.0 * 1024.0),
            totalBytes / (1024.0 * 1024.0)
        )
    }
}

fun formatUptimeShort(seconds: Long): String {
    if (seconds <= 0L) return "0m"
    val days = seconds / 86400
    val hours = (seconds % 86400) / 3600
    val mins = (seconds % 3600) / 60
    return when {
        days > 0 -> "${days}d ${hours}h"
        hours > 0 -> "${hours}h ${mins}m"
        else -> "${mins}m"
    }
}
