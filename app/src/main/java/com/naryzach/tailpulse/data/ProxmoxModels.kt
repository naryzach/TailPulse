package com.naryzach.tailpulse.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

@Serializable
data class PveApiResponse<T>(
    val data: T
)

@Serializable
data class PveNodeStatus(
    val uptime: Long = 0,
    val cpu: Double = 0.0,
    val wait: Double = 0.0,
    val memory: PveMemory = PveMemory(),
    val swap: PveSwap = PveSwap(),
    val rootfs: PveRootfs = PveRootfs(),
    val cpuinfo: PveCpuInfo = PveCpuInfo(),
    val kversion: String = "",
    val pveversion: String = "",
    val loadavg: List<String> = emptyList(),
    val thermalstate: String = ""
)

@Serializable
data class PveMemory(
    val total: Long = 0,
    val used: Long = 0,
    val free: Long = 0
)

@Serializable
data class PveSwap(
    val total: Long = 0,
    val used: Long = 0,
    val free: Long = 0
)

@Serializable
data class PveRootfs(
    val total: Long = 0,
    val used: Long = 0,
    val free: Long = 0,
    val avail: Long = 0
)

@Serializable
data class PveCpuInfo(
    val model: String = "",
    val cpus: Int = 1,
    val sockets: Int = 1,
    val cores: Int = 1,
    val mhz: String = ""
)

@Serializable
data class PveGuestItem(
    val vmid: Int,
    val name: String = "",
    val status: String = "stopped", // running, stopped, paused
    val cpu: Double = 0.0,
    val cpus: Int = 1,
    val mem: Long = 0,
    val maxmem: Long = 0,
    val disk: Long = 0,
    val maxdisk: Long = 0,
    val uptime: Long = 0,
    val pid: Long = 0,
    val template: Int = 0,
    // true if LXC container, false if QEMU VM
    var isLxc: Boolean = false
)

@Serializable
data class PveStorageItem(
    val storage: String,
    val type: String = "",
    val content: String = "",
    val active: Int = 0,
    val enabled: Int = 1,
    val used: Long = 0,
    val total: Long = 0,
    val avail: Long = 0
)
