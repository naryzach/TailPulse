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
    val partitions: List<StoragePartition> = emptyList(),
    val networkRxBytesSec: Long = 0,
    val networkTxBytesSec: Long = 0
)

data class ServerHealthSnapshot(
    val serverId: String,
    val isOnline: Boolean,
    val pingMs: Long = 0,
    val lastUpdated: Long = System.currentTimeMillis(),
    val cpuPercent: Float = 0f,
    val ramPercent: Float = 0f,
    val diskPercent: Float = 0f,
    val avgTempCelsius: Float? = null,
    val guestCountRunning: Int = 0,
    val guestCountTotal: Int = 0,
    val errorMessage: String? = null,
    val rawPulseMetrics: PulseMetrics? = null,
    val rawPveStatus: PveNodeStatus? = null,
    val pveGuests: List<PveGuestItem> = emptyList(),
    val pveStorage: List<PveStorageItem> = emptyList()
)
