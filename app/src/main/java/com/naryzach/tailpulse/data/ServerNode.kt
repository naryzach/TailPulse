package com.naryzach.tailpulse.data

import kotlinx.serialization.Serializable

enum class ServerType {
    PROXMOX,
    MACOS_PULSE,
    LINUX_PULSE,
    GENERIC_HTTP
}

enum class AuthType {
    PROXMOX_TOKEN, // PVEAPIToken=USER@REALM!TOKENID=UUID
    BEARER_TOKEN,  // Optional HTTP token
    NONE
}

@Serializable
data class ServerNode(
    val id: String,
    val name: String,
    val type: ServerType,
    val host: String, // e.g. "100.64.0.124" or "mac-mini.your-tailnet.ts.net"
    val port: Int, // 8006 for Proxmox, 9190 for Pulse Agent
    val authType: AuthType = AuthType.NONE,
    val tokenUser: String = "", // e.g. "root@pam!tailpulse"
    val tokenSecret: String = "", // Token UUID secret
    val pveNodeName: String = "pve", // Proxmox node name
    val allowSelfSignedSsl: Boolean = true,
    val refreshIntervalSec: Int = 5,
    val isEnabled: Boolean = true
)
