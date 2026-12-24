package com.naryzach.tailpulse

import com.naryzach.tailpulse.data.HostAddress
import com.naryzach.tailpulse.data.ServerNode
import com.naryzach.tailpulse.data.ServerType
import com.naryzach.tailpulse.data.TailscaleDevice
import com.naryzach.tailpulse.data.address
import com.naryzach.tailpulse.data.addressAndPort
import com.naryzach.tailpulse.data.parseHostAddress
import com.naryzach.tailpulse.data.parsePort
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class HostAddressTest {
    private fun node(host: String, port: Int = 8006) = ServerNode(id = "1", name = "x", type = ServerType.PROXMOX, host = host, port = port)

    @Test
    fun readsWhatPeoplePaste() {
        mapOf(
            "pve" to HostAddress("pve", null),
            "  100.64.0.10 " to HostAddress("100.64.0.10", null),
            "https://pve.example.ts.net:8006/#v1:0:18" to HostAddress("pve.example.ts.net", 8006),
            "http://my_box/" to HostAddress("my_box", null),
            "pve.example.ts.net." to HostAddress("pve.example.ts.net.", null),
            "fd7a:115c:a1e0::1" to HostAddress("fd7a:115c:a1e0::1", null),
            "[fd7a:115c:a1e0::1]:9190" to HostAddress("fd7a:115c:a1e0::1", 9190)
        ).forEach { (typed, expected) -> assertEquals(typed, expected, parseHostAddress(typed)) }
    }

    @Test
    fun refusesWhatCannotBeAnAddress() {
        listOf("", "   ", "my server", "pve:99999", "pve:abc", "https://", "a/b c", "käse", "-pve").forEach {
            if (it == "a/b c") assertEquals("a", parseHostAddress(it)?.host) else assertNull(it, parseHostAddress(it))
        }
        assertNull(parsePort("0"))
        assertNull(parsePort("65536"))
        assertEquals(22, parsePort(" 22 "))
    }

    @Test
    fun oldServersWithAWholeLinkAsHostStillWork() {
        assertEquals("pve.example.ts.net", node("https://pve.example.ts.net/").address)
        assertEquals("pve.example.ts.net:8006", node("https://pve.example.ts.net/").addressAndPort)
        assertEquals("[fd7a::1]:9190", node("fd7a::1", 9190).addressAndPort)
    }

    @Test
    fun knowsWhichDevicesAreAlreadyAdded() {
        val device = TailscaleDevice(name = "studio.example.ts.net", hostname = "studio", addresses = listOf("100.64.0.7", "fd7a::7"), os = "macOS")
        listOf("100.64.0.7", "fd7a::7", "STUDIO", "studio.example.ts.net").forEach { assertTrue(it, device.isAmong(listOf(node(it)))) }
        assertFalse(device.isAmong(listOf(node("100.64.0.70"), node("studio2"))))
        assertFalse(TailscaleDevice().isAmong(listOf(node(""))))
    }

    @Test
    fun aDeviceIsOnlineWhileItIsConnected() {
        val longAgo = Instant.now().minusSeconds(86_400).toString()
        assertTrue(TailscaleDevice(lastSeen = longAgo, connectedToControl = true).isOnline)
        assertFalse(TailscaleDevice(lastSeen = Instant.now().toString(), connectedToControl = false).isOnline)
        assertTrue(TailscaleDevice(lastSeen = Instant.now().minusSeconds(60).toString()).isOnline)
        assertFalse(TailscaleDevice(lastSeen = longAgo).isOnline)
        assertFalse(TailscaleDevice(lastSeen = "nonsense").isOnline)
        assertFalse(TailscaleDevice(os = "iOS").isComputer)
        assertTrue(TailscaleDevice(os = "linux").isComputer)
    }
}
