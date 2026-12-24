package com.naryzach.tailpulse.data

import kotlinx.serialization.Serializable

enum class ServerType {
    PROXMOX,
    WINDOWS,
    MACOS,
    LINUX,
    GENERIC_HOST
}

enum class ConnectionMode {
    PROXMOX_API, // Proxmox VE REST API over HTTPS:8006
    DIRECT_SSH,   // Only checks that the SSH port answers. The app cannot sign in over SSH.
    PULSE_AGENT   // Micro-agent over HTTP:9190
}

enum class AuthType {
    PROXMOX_TOKEN, // PVEAPIToken=USER@REALM!TOKENID=SECRET
    SSH_KEY,       // SSH private key (ed25519, rsa)
    SSH_PASSWORD,  // Standard SSH password
    NONE
}

@Serializable
data class ServerNode(
    val id: String,
    val name: String,
    val type: ServerType,
    val host: String, // Tailscale address or name
    val port: Int = 8006,
    val connectionMode: ConnectionMode = ConnectionMode.PROXMOX_API,
    val authType: AuthType = AuthType.PROXMOX_TOKEN,
    // Proxmox REST API credentials
    val pveNodeName: String = "pve",
    val tokenUser: String = "root@pam!tailpulse",
    val tokenSecret: String = "",
    val pvePassword: String = "", // Optional PAM/PVE password for native WebSocket shell (termproxy)
    // Asked for by older versions, but never used
    val sshUser: String = "root",
    val sshPort: Int = 22,
    val sshPrivateKey: String = "",
    val sshPassword: String = "",
    // Options
    val allowSelfSignedSsl: Boolean = true,
    val refreshIntervalSec: Int = 5,
    val isEnabled: Boolean = true,
    val isAutoDiscovered: Boolean = false,
    val tailscaleOs: String = ""
)
