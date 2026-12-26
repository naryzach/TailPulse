package com.naryzach.tailpulse

import com.naryzach.tailpulse.data.PveDiskItem
import com.naryzach.tailpulse.data.PveLxcInterfaceItem
import com.naryzach.tailpulse.data.PveQemuAgentInterface
import com.naryzach.tailpulse.data.PveRawIpEntry
import com.naryzach.tailpulse.data.PveTermProxyResponse
import com.naryzach.tailpulse.data.formatByteSize
import com.naryzach.tailpulse.data.formatStorageUsagePair
import com.naryzach.tailpulse.data.formatUptimeShort
import com.naryzach.tailpulse.data.parseGuestConfigMetadata
import com.naryzach.tailpulse.data.parseLxcInterfacesToIps
import com.naryzach.tailpulse.data.parseQemuAgentInterfacesToIps
import com.naryzach.tailpulse.data.pveSystemName
import com.naryzach.tailpulse.network.AnsiTerminalBuffer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProxmoxEnhancementsTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun parseLxcInterfaces_extractsIpv4AndFiltersLoopbackAndLinkLocal() {
        val interfaces = listOf(
            PveLxcInterfaceItem(
                name = "lo",
                inet = "127.0.0.1/8",
                inet6 = "::1/128"
            ),
            PveLxcInterfaceItem(
                name = "eth0",
                hwaddr = "BC:24:11:AA:BB:CC",
                inet = "192.168.1.20/24",
                inet6 = "fe80::be24:11ff:feaa:bbcc/64",
                ipAddresses = listOf(
                    PveRawIpEntry("192.168.1.20", "ipv4", 24),
                    PveRawIpEntry("100.64.0.10", "ipv4", 32)
                )
            )
        )

        val (ips, mac) = parseLxcInterfacesToIps(interfaces)
        assertEquals("BC:24:11:AA:BB:CC", mac)
        assertEquals(2, ips.size)
        assertEquals("192.168.1.20", ips[0].address)
        assertEquals(24, ips[0].prefix)
        assertEquals("eth0", ips[0].interfaceName)
        assertEquals("100.64.0.10", ips[1].address)
    }

    @Test
    fun parseQemuAgentInterfaces_extractsLiveIps() {
        val interfaces = listOf(
            PveQemuAgentInterface(
                name = "lo",
                ipAddresses = listOf(PveRawIpEntry("127.0.0.1", "ipv4", 8))
            ),
            PveQemuAgentInterface(
                name = "ens18",
                hardwareAddress = "52:54:00:12:34:56",
                ipAddresses = listOf(
                    PveRawIpEntry("10.0.0.42", "ipv4", 24),
                    PveRawIpEntry("fe80::5054:ff:fe12:3456", "ipv6", 64),
                    PveRawIpEntry("fd7a:115c:a1e0::12", "ipv6", 128)
                )
            )
        )

        val (ips, mac) = parseQemuAgentInterfacesToIps(interfaces)
        assertEquals("52:54:00:12:34:56", mac)
        assertEquals(2, ips.size)
        assertEquals("10.0.0.42", ips[0].address)
        assertEquals("ipv4", ips[0].type)
        assertEquals("fd7a:115c:a1e0::12", ips[1].address)
        assertEquals("ipv6", ips[1].type)
    }

    @Test
    fun parseGuestConfigMetadata_parsesStaticLxcAndQemuCloudInit() {
        val lxcConfig = JsonObject(
            mapOf(
                "net0" to JsonPrimitive("name=eth0,bridge=vmbr0,hwaddr=BC:24:11:11:22:33,ip=192.168.10.25/24,gw=192.168.10.1"),
                "ostype" to JsonPrimitive("debian"),
                "onboot" to JsonPrimitive(1)
            )
        )
        val lxcMeta = parseGuestConfigMetadata(lxcConfig, isLxc = true)
        assertEquals("vmbr0", lxcMeta.bridge)
        assertEquals("BC:24:11:11:22:33", lxcMeta.macAddress)
        assertEquals("debian", lxcMeta.osType)
        assertTrue(lxcMeta.onBoot)
        assertEquals(1, lxcMeta.ips.size)
        assertEquals("192.168.10.25", lxcMeta.ips[0].address)
        assertEquals(24, lxcMeta.ips[0].prefix)

        val vmConfig = JsonObject(
            mapOf(
                "net0" to JsonPrimitive("virtio=AA:BB:CC:DD:EE:FF,bridge=vmbr1"),
                "ipconfig0" to JsonPrimitive("ip=10.10.5.100/24,gw=10.10.5.1"),
                "ostype" to JsonPrimitive("l26"),
                "agent" to JsonPrimitive("1,fstrim_cloned_disks=1"),
                "onboot" to JsonPrimitive(0)
            )
        )
        val vmMeta = parseGuestConfigMetadata(vmConfig, isLxc = false)
        assertEquals("vmbr1", vmMeta.bridge)
        assertEquals("AA:BB:CC:DD:EE:FF", vmMeta.macAddress)
        assertTrue(vmMeta.hasGuestAgent == true)
        assertFalse(vmMeta.onBoot)
        assertEquals(1, vmMeta.ips.size)
        assertEquals("10.10.5.100", vmMeta.ips[0].address)
    }

    @Test
    fun ansiTerminalBuffer_handlesColorsOscBackspaceAndClear() {
        val buf = AnsiTerminalBuffer()
        buf.append("\u001b]0;root@pve: ~\u0007\u001b[1;32mroot@pve\u001b[0m:~# ls\r\n")
        buf.append("file1  file2\r\n")
        assertEquals("root@pve:~# ls\nfile1  file2\n", buf.toPlainText())

        // Test backspace overwrite
        buf.append("abc\bd")
        assertTrue(buf.toPlainText().endsWith("abd"))

        // Test clear screen CSI 2J
        buf.append("\u001b[2Jclean")
        assertEquals("clean", buf.toPlainText())
    }

    @Test
    fun diskAndTermProxyJsonFlexibility() {
        val diskNum = json.decodeFromString<PveDiskItem>("""{"devpath":"/dev/nvme0n1","wearout":98,"health":"PASSED"}""")
        assertEquals(98, diskNum.lifeLeftPercent)

        val diskNa = json.decodeFromString<PveDiskItem>("""{"devpath":"/dev/sda","wearout":"N/A","health":"PASSED"}""")
        assertNull(diskNa.lifeLeftPercent)

        val proxyInt = json.decodeFromString<PveTermProxyResponse>("""{"port":5901,"ticket":"PVEVNC:abc","user":"root@pam"}""")
        assertEquals("5901", proxyInt.portString)

        val proxyStr = json.decodeFromString<PveTermProxyResponse>("""{"port":"5902","ticket":"PVEVNC:def","user":"root@pam"}""")
        assertEquals("5902", proxyStr.portString)
    }

    @Test
    fun storageAndUptimeFormatting() {
        val gib = 1024L * 1024L * 1024L
        assertEquals("120.0 / 500.0 GB", formatStorageUsagePair(120L * gib, 500L * gib))
        assertEquals("1.50 / 4.00 TB", formatStorageUsagePair(1536L * gib, 4096L * gib))
        assertEquals("2.00 TB", formatByteSize(2048L * gib))
        assertEquals("3d 5h", formatUptimeShort(3 * 86400L + 5 * 3600L + 120L))
        assertEquals("45m", formatUptimeShort(45 * 60L))
    }

    @Test
    fun testSystemNames() {
        val names = listOf("l26", "win11", "w2k", "w2k8", "debian", "unmanaged", "").map(::pveSystemName)
        assertEquals(listOf("Linux", "Windows 11/2022/2025", "Windows 2000", "Windows 2008", "Debian", "", ""), names)
    }
}
