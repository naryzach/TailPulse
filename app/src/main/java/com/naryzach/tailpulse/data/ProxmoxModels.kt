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

@Serializable
data class PveClusterNodeItem(
    val node: String = "",
    val status: String = "online",
    val cpu: Double = 0.0,
    val maxcpu: Int = 1,
    val mem: Long = 0,
    val maxmem: Long = 0,
    val uptime: Long = 0
)

/**
 * Normalizes and sanitizes Proxmox API token user & secret strings.
 * Handles inputs like:
 * - "tailpulse" -> "root@pam!tailpulse"
 * - "PVEAPIToken=root@pam!tailpulse=UUID" -> ("root@pam!tailpulse", "UUID")
 * - "root@pam!tailpulse=UUID" -> ("root@pam!tailpulse", "UUID")
 * - Extra quotes, spaces, or missing @pam realms.
 */
fun sanitizeProxmoxToken(rawUser: String, rawSecret: String): Pair<String, String> {
    var user = rawUser.trim().removeSurrounding("\"").removeSurrounding("'")
    var secret = rawSecret.trim().removeSurrounding("\"").removeSurrounding("'")

    // Check if either field contains the full PVEAPIToken string
    val fullCandidate = when {
        secret.contains("PVEAPIToken=") -> secret
        user.contains("PVEAPIToken=") -> user
        else -> ""
    }

    if (fullCandidate.isNotBlank()) {
        val stripped = fullCandidate.substringAfter("PVEAPIToken=").trim()
        val parts = stripped.split("=")
        if (parts.size >= 2) {
            user = parts[0].trim()
            secret = parts.drop(1).joinToString("=").trim()
        }
    } else if (secret.contains("=") && secret.contains("!")) {
        val parts = secret.split("=")
        if (parts.size >= 2) {
            user = parts[0].trim()
            secret = parts.drop(1).joinToString("=").trim()
        }
    } else if (user.contains("=") && user.contains("!")) {
        val parts = user.split("=")
        if (parts.size >= 2) {
            user = parts[0].trim()
            secret = parts.drop(1).joinToString("=").trim()
        }
    }

    // Normalize user/realm/token structure
    if (!user.contains("@") && !user.contains("!")) {
        user = if (user.isBlank()) "root@pam!tailpulse" else "root@pam!$user"
    } else if (!user.contains("@") && user.contains("!")) {
        val tokenName = user.substringAfter("!")
        val userName = user.substringBefore("!").ifBlank { "root" }
        user = "$userName@pam!$tokenName"
    } else if (user.contains("@") && !user.contains("!")) {
        user = "$user!tailpulse"
    }

    return Pair(user, secret)
}

