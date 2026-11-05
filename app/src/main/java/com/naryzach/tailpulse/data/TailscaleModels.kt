package com.naryzach.tailpulse.data

import kotlinx.serialization.Serializable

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
    val online: Boolean = false
) {
    val tailscaleIpv4: String
        get() = addresses.firstOrNull { it.startsWith("100.") } ?: addresses.firstOrNull() ?: ""

    val cleanName: String
        get() = hostname.ifBlank { name.split(".").firstOrNull() ?: "Device" }

    val inferredServerType: ServerType
        get() = when {
            cleanName.contains("pve", ignoreCase = true) || cleanName.contains("proxmox", ignoreCase = true) -> ServerType.PROXMOX
            os.contains("windows", ignoreCase = true) -> ServerType.WINDOWS
            os.equals("macOS", ignoreCase = true) || os.equals("darwin", ignoreCase = true) -> ServerType.MACOS
            os.equals("linux", ignoreCase = true) -> ServerType.LINUX
            else -> ServerType.GENERIC_HOST
        }
}
