package com.naryzach.tailpulse.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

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
    val cpus: Double = 1.0, // containers can be limited to a part of a core
    val mem: Long = 0,
    val maxmem: Long = 0,
    val disk: Long = 0,
    val maxdisk: Long = 0,
    val uptime: Long = 0,
    val pid: Long = 0,
    val template: Int = 0,
    val netin: Long = 0,
    val netout: Long = 0,
    val diskread: Long = 0,
    val diskwrite: Long = 0,
    val tags: String = "",
    val swap: Long = 0,
    val maxswap: Long = 0,
    // true if LXC container, false if QEMU VM
    var isLxc: Boolean = false
) {
    val guestKey: String get() = "${if (isLxc) "lxc" else "qemu"}_$vmid"

    val tagList: List<String>
        get() = tags.split(";", ",", " ").map { it.trim() }.filter { it.isNotEmpty() }
}

@Serializable
data class PveGuestIpAddress(
    val address: String,
    val type: String = "ipv4", // ipv4 or ipv6
    val prefix: Int? = null,
    val interfaceName: String = ""
)

data class PveGuestNetworkInfo(
    val ips: List<PveGuestIpAddress> = emptyList(),
    val macAddress: String = "",
    val bridge: String = "",
    val osType: String = "",
    val onBoot: Boolean = false,
    val hasGuestAgent: Boolean? = null,
    val description: String = ""
) {
    val ipv4Addresses: List<PveGuestIpAddress>
        get() = ips.filter { it.type.equals("ipv4", ignoreCase = true) }

    val ipv6Addresses: List<PveGuestIpAddress>
        get() = ips.filter { it.type.equals("ipv6", ignoreCase = true) }
}

@Serializable
data class PveLxcInterfaceItem(
    val name: String = "",
    val hwaddr: String = "",
    val inet: String = "",
    val inet6: String = "",
    @SerialName("ip-addresses")
    val ipAddresses: List<PveRawIpEntry> = emptyList()
)

@Serializable
data class PveRawIpEntry(
    @SerialName("ip-address")
    val ipAddress: String = "",
    @SerialName("ip-address-type")
    val ipAddressType: String = "",
    val prefix: Int? = null
)

@Serializable
data class PveQemuAgentInterfacesWrapper(
    val result: List<PveQemuAgentInterface> = emptyList()
)

@Serializable
data class PveQemuAgentInterface(
    val name: String = "",
    @SerialName("hardware-address")
    val hardwareAddress: String = "",
    @SerialName("ip-addresses")
    val ipAddresses: List<PveRawIpEntry> = emptyList()
)

@Serializable
data class PveNetworkInterface(
    val iface: String = "",
    val type: String = "",
    val active: Int = 0,
    val address: String = "",
    val cidr: String = "",
    val gateway: String = "",
    val method: String = "",
    @SerialName("bridge_ports")
    val bridgePorts: String = "",
    val comments: String = "",
    val autostart: Int = 0
)

@Serializable
data class PveDiskItem(
    val devpath: String = "",
    val model: String = "",
    val serial: String = "",
    val size: Long = 0,
    val type: String = "",
    val health: String = "",
    val wearout: JsonElement? = null,
    val used: String = "",
    val rpm: JsonElement? = null,
    val vendor: String = ""
) {
    /** 100 for a new SSD, 0 for a worn out one. The web page of Proxmox shows 100 minus this as "Wearout". */
    val lifeLeftPercent: Int?
        get() {
            val raw = (wearout as? JsonPrimitive)?.contentOrNull?.trim() ?: return null
            if (raw.equals("N/A", ignoreCase = true) || raw.isBlank()) return null
            return raw.toIntOrNull()?.takeIf { it in 0..100 }
        }
}

@Serializable
data class PveServiceItem(
    val service: String = "",
    val name: String = "",
    val state: String = "",
    val desc: String = "",
    @SerialName("unit-state")
    val unitState: String = ""
) {
    val isRunning: Boolean get() = state.equals("running", ignoreCase = true)

    /**
     * Not every service that stands still is a problem: some are turned off, some only run at the start, and corosync
     * has nothing to do on a server that is not in a cluster.
     */
    val isProblem: Boolean
        get() = state == "failed" || (!isRunning && state != "exited" && unitState == "enabled" && service != "corosync")
}

@Serializable
data class PveTaskItem(
    val upid: String = "",
    val type: String = "",
    val id: String = "",
    val user: String = "",
    val status: String = "",
    val starttime: Long = 0,
    val endtime: Long = 0
)

@Serializable
data class PveClusterStatusItem(
    val type: String = "",
    val name: String = "",
    val id: String = "",
    val online: Int = 0,
    val quorate: Int = 0,
    val nodes: Int = 0,
    val ip: String = "",
    val local: Int = 0
)

@Serializable
data class PveAptUpdateItem(
    @SerialName("Package")
    val packageName: String = "",
    @SerialName("Title")
    val title: String = "",
    @SerialName("OldVersion")
    val oldVersion: String = "",
    @SerialName("Version")
    val version: String = ""
)

@Serializable
data class PveAuthTicket(
    val username: String = "",
    val ticket: String = "",
    @SerialName("CSRFPreventionToken")
    val csrfToken: String = "",
    @SerialName("NeedTFA")
    val needTfa: Int = 0
)

@Serializable
data class PveTermProxyResponse(
    val port: JsonElement? = null,
    val ticket: String = "",
    val user: String = "",
    val upid: String = ""
) {
    val portString: String
        get() = (port as? JsonPrimitive)?.contentOrNull?.trim() ?: ""
}

sealed class PveShellTarget {
    abstract val nodeName: String
    abstract val displayTitle: String
    abstract val displaySubtitle: String

    data class HostNode(override val nodeName: String) : PveShellTarget() {
        override val displayTitle: String = nodeName
        override val displaySubtitle: String = "Proxmox server"
    }

    data class LxcContainer(
        override val nodeName: String,
        val vmid: Int,
        val name: String
    ) : PveShellTarget() {
        override val displayTitle: String = "${name.ifBlank { "LXC $vmid" }} ($vmid)"
        override val displaySubtitle: String = "Container on $nodeName"
    }

    data class QemuVm(
        override val nodeName: String,
        val vmid: Int,
        val name: String
    ) : PveShellTarget() {
        override val displayTitle: String = "${name.ifBlank { "VM $vmid" }} ($vmid)"
        override val displaySubtitle: String = "Serial console of a VM on $nodeName"
    }
}

private fun isFilteredIp(ip: String): Boolean {
    val clean = ip.substringBefore("/").trim().lowercase()
    return clean.isBlank() ||
            clean == "dhcp" ||
            clean == "manual" ||
            clean == "auto" ||
            clean.startsWith("127.") ||
            clean == "::1" ||
            clean.startsWith("fe80:") ||
            clean.startsWith("169.254.")
}

fun parseLxcInterfacesToIps(interfaces: List<PveLxcInterfaceItem>): Pair<List<PveGuestIpAddress>, String> {
    val result = mutableListOf<PveGuestIpAddress>()
    val seen = mutableSetOf<String>()
    var firstMac = ""

    for (iface in interfaces) {
        if (iface.name.equals("lo", ignoreCase = true)) continue
        if (firstMac.isBlank() && iface.hwaddr.isNotBlank() && iface.hwaddr != "00:00:00:00:00:00") {
            firstMac = iface.hwaddr
        }

        if (iface.inet.isNotBlank() && !isFilteredIp(iface.inet)) {
            val parts = iface.inet.split("/")
            val addr = parts[0].trim()
            val prefix = parts.getOrNull(1)?.toIntOrNull()
            if (seen.add(addr)) {
                result.add(PveGuestIpAddress(addr, "ipv4", prefix, iface.name))
            }
        }
        if (iface.inet6.isNotBlank() && !isFilteredIp(iface.inet6)) {
            val parts = iface.inet6.split("/")
            val addr = parts[0].trim()
            val prefix = parts.getOrNull(1)?.toIntOrNull()
            if (seen.add(addr)) {
                result.add(PveGuestIpAddress(addr, "ipv6", prefix, iface.name))
            }
        }
        for (entry in iface.ipAddresses) {
            val addr = entry.ipAddress.substringBefore("/").trim()
            if (!isFilteredIp(addr) && seen.add(addr)) {
                val type = entry.ipAddressType.ifBlank { if (addr.contains(":")) "ipv6" else "ipv4" }
                result.add(PveGuestIpAddress(addr, type, entry.prefix, iface.name))
            }
        }
    }
    return Pair(result, firstMac)
}

fun parseQemuAgentInterfacesToIps(interfaces: List<PveQemuAgentInterface>): Pair<List<PveGuestIpAddress>, String> {
    val result = mutableListOf<PveGuestIpAddress>()
    val seen = mutableSetOf<String>()
    var firstMac = ""

    for (iface in interfaces) {
        if (iface.name.equals("lo", ignoreCase = true) || iface.name.startsWith("Loopback", ignoreCase = true)) continue
        if (firstMac.isBlank() && iface.hardwareAddress.isNotBlank() && iface.hardwareAddress != "00:00:00:00:00:00") {
            firstMac = iface.hardwareAddress
        }
        for (entry in iface.ipAddresses) {
            val addr = entry.ipAddress.substringBefore("/").trim()
            if (!isFilteredIp(addr) && seen.add(addr)) {
                val type = entry.ipAddressType.ifBlank { if (addr.contains(":")) "ipv6" else "ipv4" }
                result.add(PveGuestIpAddress(addr, type, entry.prefix, iface.name))
            }
        }
    }
    return Pair(result, firstMac)
}

fun parseGuestConfigMetadata(config: JsonObject?, isLxc: Boolean): PveGuestNetworkInfo {
    if (config == null) return PveGuestNetworkInfo()

    val ips = mutableListOf<PveGuestIpAddress>()
    val seen = mutableSetOf<String>()
    var mac = ""
    var bridge = ""

    // Inspect net0..net9 and ipconfig0..ipconfig9
    for ((key, value) in config.entries) {
        val strVal = (value as? JsonPrimitive)?.contentOrNull ?: continue
        if (key.startsWith("net") && key.removePrefix("net").all { it.isDigit() }) {
            val segments = strVal.split(",")
            var ifaceName = key
            for (seg in segments) {
                val kv = seg.split("=", limit = 2)
                if (kv.size != 2) continue
                val k = kv[0].trim().lowercase()
                val v = kv[1].trim()
                when (k) {
                    "name" -> ifaceName = v
                    "bridge" -> if (bridge.isBlank()) bridge = v
                    "hwaddr" -> if (mac.isBlank()) mac = v
                    "virtio", "e1000", "rtl8139", "vmxnet3" -> {
                        if (mac.isBlank() && v.contains(":")) mac = v
                    }
                    "ip", "ip6" -> {
                        val addr = v.substringBefore("/").trim()
                        val prefix = v.substringAfter("/", "").toIntOrNull()
                        if (!isFilteredIp(addr) && seen.add(addr)) {
                            val type = if (k == "ip6" || addr.contains(":")) "ipv6" else "ipv4"
                            ips.add(PveGuestIpAddress(addr, type, prefix, ifaceName))
                        }
                    }
                }
            }
        } else if (key.startsWith("ipconfig") && key.removePrefix("ipconfig").all { it.isDigit() }) {
            val segments = strVal.split(",")
            for (seg in segments) {
                val kv = seg.split("=", limit = 2)
                if (kv.size != 2) continue
                val k = kv[0].trim().lowercase()
                val v = kv[1].trim()
                if (k == "ip" || k == "ip6") {
                    val addr = v.substringBefore("/").trim()
                    val prefix = v.substringAfter("/", "").toIntOrNull()
                    if (!isFilteredIp(addr) && seen.add(addr)) {
                        val type = if (k == "ip6" || addr.contains(":")) "ipv6" else "ipv4"
                        ips.add(PveGuestIpAddress(addr, type, prefix, key))
                    }
                }
            }
        }
    }

    val osType = (config["ostype"] as? JsonPrimitive)?.contentOrNull.orEmpty()
    val onBootVal = (config["onboot"] as? JsonPrimitive)?.intOrNull ?: 0
    val description = (config["description"] as? JsonPrimitive)?.contentOrNull.orEmpty().trim()
    val agentRaw = (config["agent"] as? JsonPrimitive)?.contentOrNull
    val hasAgentConfig = if (isLxc) null else {
        agentRaw?.let { it == "1" || it.startsWith("1,") || it.contains("enabled=1") } ?: false
    }

    return PveGuestNetworkInfo(
        ips = ips,
        macAddress = mac,
        bridge = bridge,
        osType = osType,
        onBoot = onBootVal == 1,
        hasGuestAgent = hasAgentConfig,
        description = description
    )
}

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

/** The system of a guest in plain words. Proxmox has one entry for each Windows and the server versions of its time. */
fun pveSystemName(osType: String): String = when (osType) {
    "", "other", "unmanaged" -> ""
    "l26" -> "Linux"
    "l24" -> "Linux 2.4"
    "win11" -> "Windows 11/2022/2025"
    "win10" -> "Windows 10/2016/2019"
    "win8" -> "Windows 8/2012"
    "win7" -> "Windows 7"
    "wvista" -> "Windows Vista"
    "wxp" -> "Windows XP"
    "w2k", "w2k3", "w2k8" -> osType.replace("w2k", "Windows 200").let { if (osType == "w2k") "Windows 2000" else it }
    else -> osType.replaceFirstChar { it.uppercase() }
}
