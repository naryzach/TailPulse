package com.naryzach.tailpulse.data

import kotlinx.serialization.Serializable
import java.time.Instant

@Serializable
data class TailscaleDevicesResponse(
    val devices: List<TailscaleDevice> = emptyList()
)

@Serializable
data class TailscaleDevice(
    val id: String = "",
    val name: String = "",
    val hostname: String = "",
    val os: String = "",
    val addresses: List<String> = emptyList(),
    val clientVersion: String = "",
    val lastSeen: String = "",
    val connectedToControl: Boolean? = null
) {
    val isOnline: Boolean
        get() = connectedToControl ?: runCatching { Instant.parse(lastSeen) }.getOrNull()?.isAfter(Instant.now().minusSeconds(300)) ?: false

    val tailscaleIpv4: String
        get() = addresses.firstOrNull { it.startsWith("100.") } ?: addresses.firstOrNull() ?: ""

    val cleanName: String
        get() = hostname.ifBlank { name.split(".").firstOrNull() ?: "Device" }

    val systemName: String
        get() = if (os == "iOS") os else os.replaceFirstChar { it.uppercase() }.replace("MacOS", "macOS")

    /** The agent runs on computers only. */
    val isComputer: Boolean
        get() = listOf("android", "ios", "tvos").none { os.equals(it, ignoreCase = true) }

    fun isAmong(servers: List<ServerNode>): Boolean {
        val names = (addresses + hostname + name + name.substringBefore('.')).filter { it.isNotBlank() }
        return servers.any { server -> names.any { it.equals(server.address, ignoreCase = true) } }
    }

    val inferredServerType: ServerType
        get() = when {
            cleanName.contains("pve", ignoreCase = true) || cleanName.contains("proxmox", ignoreCase = true) -> ServerType.PROXMOX
            os.contains("windows", ignoreCase = true) -> ServerType.WINDOWS
            os.equals("macOS", ignoreCase = true) || os.equals("darwin", ignoreCase = true) -> ServerType.MACOS
            os.equals("linux", ignoreCase = true) -> ServerType.LINUX
            else -> ServerType.GENERIC_HOST
        }
}
