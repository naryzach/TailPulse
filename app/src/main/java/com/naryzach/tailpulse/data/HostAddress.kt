package com.naryzach.tailpulse.data

/** A server's address without anything around it, and the port if one was given with it. */
data class HostAddress(val host: String, val port: Int?)

private val HOST_NAME = Regex("[A-Za-z0-9_]([A-Za-z0-9._-]*[A-Za-z0-9_.])?")
private val IPV6 = Regex("[0-9A-Fa-f:.]+")

/**
 * Reads what someone typed or pasted: "pve", "https://pve.example.ts.net:8006/#v1", "fd7a::1" or "[fd7a::1]:9190".
 * Null if it cannot be an address.
 */
fun parseHostAddress(typed: String): HostAddress? {
    val rest = typed.trim().substringAfter("://").substringBefore('/').substringBefore('?').substringBefore('#')
    val isIpv6 = rest.startsWith("[") || rest.count { it == ':' } > 1
    val host = if (isIpv6) rest.removePrefix("[").substringBefore(']') else rest.substringBefore(':')
    val portText = if (isIpv6) rest.substringAfter(']', "").removePrefix(":") else rest.substringAfter(':', "")
    if (!(if (isIpv6) IPV6 else HOST_NAME).matches(host)) return null
    if (portText.isEmpty()) return HostAddress(host, null)
    return HostAddress(host, parsePort(portText) ?: return null)
}

fun parsePort(typed: String): Int? = typed.trim().toIntOrNull()?.takeIf { it in 1..65535 }

/** The address to connect to. Servers saved by older versions can have more than that in [ServerNode.host]. */
val ServerNode.address: String get() = parseHostAddress(host)?.host ?: host.trim()

val ServerNode.addressAndPort: String get() = (if (':' in address) "[$address]" else address) + ":$port"
