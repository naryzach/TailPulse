package com.naryzach.tailpulse

import com.naryzach.tailpulse.data.ConnectionMode
import com.naryzach.tailpulse.data.PveServiceItem
import com.naryzach.tailpulse.data.PveShellTarget
import com.naryzach.tailpulse.data.PveAuthTicket
import com.naryzach.tailpulse.data.ServerNode
import com.naryzach.tailpulse.data.ServerState
import com.naryzach.tailpulse.data.ServerType
import com.naryzach.tailpulse.data.agentSnapshot
import com.naryzach.tailpulse.data.state
import com.naryzach.tailpulse.data.withProxmox
import com.naryzach.tailpulse.network.ProxmoxService
import com.naryzach.tailpulse.network.PulseAgentService
import com.naryzach.tailpulse.network.ServerException
import com.naryzach.tailpulse.network.TailscaleService
import com.naryzach.tailpulse.network.ping
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private fun Result<*>.problem(): String = exceptionOrNull()?.message ?: "no problem"

private fun assertContains(part: String, whole: String) = assertTrue("\"$part\" is not in \"$whole\"", part in whole)

class ServicesTest {
    private val proxmox = ProxmoxService()
    private val agent = PulseAgentService()

    private fun computer(port: Int, host: String = "localhost") = ServerNode(
        id = "1", name = "x", type = ServerType.LINUX, host = host, port = port, connectionMode = ConnectionMode.PULSE_AGENT
    )

    // --- Proxmox ---

    @Test
    fun findsTheOnlyNodeWhateverItIsCalled() = runBlocking {
        FakeProxmox("homelab").use { fake ->
            val (status, name) = proxmox.getNodeStatusWithResolvedName(fake.node()).getOrThrow()
            assertEquals("homelab", name)
            assertEquals(16, status.cpuinfo.cpus)
            assertEquals("PVEAPIToken=root@pam!tailpulse=0000-1111", fake.asked.first().headers["Authorization"])
        }
    }

    @Test
    fun inAClusterOnlyTheNodeBehindTheAddressCounts() = runBlocking {
        FakeProxmox("alpha", "beta", "gamma").use { fake ->
            assertEquals("gamma", proxmox.getNodeStatusWithResolvedName(fake.node()).getOrThrow().second)
            assertEquals("alpha", proxmox.getNodeStatusWithResolvedName(fake.node(nodeName = "alpha")).getOrThrow().second)

            fake.answers["/cluster/status"] = { status(403, "Permission check failed (/, Sys.Audit)") }
            val problem = proxmox.getNodeStatusWithResolvedName(fake.node(nodeName = "delta")).problem()
            assertContains("no node named \"delta\"", problem)
            assertContains("alpha, beta, gamma", problem)
        }
    }

    @Test
    fun explainsWhatIsWrongWithTheToken() = runBlocking {
        FakeProxmox().use { fake ->
            fake.answers["/nodes/pve/status"] = { status(401, "invalid token value!") }
            assertContains("invalid token value!", proxmox.getNodeStatusWithResolvedName(fake.node()).problem())
            fake.answers["/nodes/pve/status"] = { status(403, "Permission check failed (/nodes/pve, Sys.Audit)") }
            assertContains("(HTTP 403): Permission check failed (/nodes/pve, Sys.Audit)", proxmox.getNodeStatusWithResolvedName(fake.node()).problem())
            assertEquals("asks no further", 2, fake.asked.size)

            fake.asked.clear()
            val withSpace = fake.node().copy(tokenSecret = "0000\u200B1111")
            assertContains("Copy it again", proxmox.getNodeStatusWithResolvedName(withSpace).problem())
            assertEquals(0, fake.asked.size)
        }
    }

    @Test
    fun aListThatFailsIsNotAnEmptyList() = runBlocking {
        FakeProxmox().use { fake ->
            assertEquals(listOf(101, 102, 104, 105, 9000), proxmox.getGuests(fake.node(), "pve").getOrThrow().map { it.vmid })
            fake.answers["/nodes/pve/lxc"] = { status(500, "got timeout") }
            assertContains("got timeout", proxmox.getGuests(fake.node(), "pve").problem())
        }
    }

    @Test
    fun oneMachineThatCannotBeReadDoesNotHideTheOthers() = runBlocking {
        FakeProxmox().use { fake ->
            fake.answers["/nodes/pve/qemu"] = { data("""[{"vmid":1,"name":"a"},{"vmid":"what?"},{"name":"no id"},{"vmid":2,"cpus":1.5,"newField":[]}]""") }
            fake.answers["/nodes/pve/lxc"] = { data("[]") }
            assertEquals(listOf(1, 2), proxmox.getGuests(fake.node(), "pve").getOrThrow().map { it.vmid })
        }
    }

    @Test
    fun signsInWithTwoSteps() = runBlocking {
        FakeProxmox().use { fake ->
            assertEquals("csrf", proxmox.createAuthTicket(fake.node(), "root", "secret & more").getOrThrow().csrfToken)
            assertEquals("username=root%40pam&password=secret%20%26%20more", fake.asked.last().body.replace("+", "%20"))

            fake.answers["/access/ticket"] = {
                if ("tfa-challenge" in fake.asked.last().body) data("""{"username":"root@pam","ticket":"PVE:full","CSRFPreventionToken":"csrf2"}""")
                else data("""{"username":"root@pam","ticket":"PVE:!tfa!challenge","NeedTFA":1}""")
            }
            assertContains("authenticator", proxmox.createAuthTicket(fake.node(), "root@pam", "secret").problem())
            assertEquals("PVE:full", proxmox.createAuthTicket(fake.node(), "root@pam", "secret", "123 456").getOrThrow().ticket)
            assertContains("password=totp%3A123456", fake.asked.last().body)

            fake.answers["/access/ticket"] = { status(401, "authentication failure") }
            assertContains("did not accept this username and password", proxmox.createAuthTicket(fake.node(), "root@pam", "no").problem())
        }
    }

    @Test
    fun explainsWhyAVmHasNoTerminal() = runBlocking {
        FakeProxmox().use { fake ->
            fake.answers["/nodes/pve/qemu/101/termproxy"] = { status(500, "unable to find a serial interface") }
            val ticket = PveAuthTicket(ticket = "PVE:1", csrfToken = "csrf")
            assertContains("serial console", proxmox.createTermProxy(fake.node(), ticket, PveShellTarget.QemuVm("pve", 101, "ha")).problem())
            fake.answers["/nodes/pve/termproxy"] = { status(401, "No ticket") }
            assertContains("Sign in again", proxmox.createTermProxy(fake.node(), ticket, PveShellTarget.HostNode("pve")).problem())
        }
    }

    @Test
    fun aCertificateIsCheckedIfTheUserWantsIt() = runBlocking {
        FakeProxmox().use { fake ->
            val problem = proxmox.getNodeStatusWithResolvedName(fake.node().copy(allowSelfSignedSsl = false)).problem()
            assertContains("certificate", problem)
            assertContains("not trusted", problem)
        }
    }

    @Test
    fun servicesThatAreMeantToStandStillAreNoProblem() {
        assertTrue(PveServiceItem("pveproxy", state = "dead", unitState = "enabled").isProblem)
        assertTrue(PveServiceItem("ksmtuned", state = "failed", unitState = "disabled").isProblem)
        listOf(
            PveServiceItem("pveproxy", state = "running", unitState = "enabled"),
            PveServiceItem("corosync", state = "dead", unitState = "enabled"),
            PveServiceItem("postfix", state = "exited", unitState = "enabled"),
            PveServiceItem("spiceproxy", state = "dead", unitState = "disabled")
        ).forEach { assertTrue(it.service, !it.isProblem) }
    }

    // --- The agent ---

    @Test
    fun readsTheNumbersOfAnAgent() = runBlocking {
        FakeAgent.mac().use { fake ->
            val (metrics, pingMs) = agent.fetchMetrics(computer(fake.port)).getOrThrow()
            val snapshot = agentSnapshot("1", metrics, pingMs, now = 5)
            assertEquals(ServerState.ONLINE, snapshot.state)
            assertEquals("Macintosh HD", snapshot.primaryStorageName)
            assertEquals(69.7f, snapshot.diskPercent, 0.01f)
            assertEquals(62.5f, snapshot.ramPercent, 0.01f)
            assertEquals(5L, snapshot.metricsAt)
            assertNull(snapshot.maxTempCelsius)
        }
        FakeAgent.linux().use { fake ->
            val snapshot = agentSnapshot("1", agent.fetchMetrics(computer(fake.port)).getOrThrow().first, 1)
            assertEquals(86.0f, snapshot.maxTempCelsius!!, 0.01f)
        }
    }

    @Test
    fun tellsAComputerThatIsOnFromOneThatIsNot() = runBlocking {
        val port = closedPort()
        assertContains("localhost is on, but the TailPulse agent does not answer on port $port", agent.fetchMetrics(computer(port)).problem())
        assertNotNull(ping("localhost", listOf(port)))
        assertContains("not found", agent.fetchMetrics(computer(port, host = "no-such-computer.invalid")).problem())
        assertNull(ping("no-such-computer.invalid", listOf(port)))
        assertContains("not a valid address", agent.fetchMetrics(computer(port, host = "my server")).problem())
    }

    @Test
    fun saysWhenSomethingElseAnswers() = runBlocking {
        FakeAgent { MockResponse().setBody("<html>Welcome to nginx</html>") }.use {
            assertContains("not like the TailPulse agent", agent.fetchMetrics(computer(it.port)).problem())
        }
        FakeAgent { MockResponse().setResponseCode(500) }.use {
            val problem = agent.fetchMetrics(computer(it.port)).exceptionOrNull() as ServerException
            assertEquals(500, problem.code)
        }
        FakeProxmox().use { fake ->
            fake.answers["/nodes/pve/status"] = { MockResponse().setBody("<html>Login</html>") }
            assertContains("not like a Proxmox server", proxmox.getNodeStatusWithResolvedName(fake.node()).problem())
        }
    }

    @Test
    fun machinesStayOnTheScreenWhenOneAnswerIsMissing() = runBlocking {
        FakeProxmox().use { fake ->
            val node = fake.node()
            val (status, name) = proxmox.getNodeStatusWithResolvedName(node).getOrThrow()
            val full = null.withProxmox("pve", status, name, proxmox.getGuests(node, name).getOrThrow(), proxmox.getStoragePools(node, name).getOrThrow(), 3)
            assertEquals(3 to 4, full.guestCountRunning to full.guestCountTotal)
            assertEquals("tank", full.primaryStorageName)
            val partly = full.withProxmox("pve", status, name, null, null, 4)
            assertEquals(5, partly.pveGuests.size)
            assertEquals("tank", partly.primaryStorageName)
        }
    }

    @Test
    fun parsesGpuMetricsAndMergesOptionalProxmoxSidecar() = runBlocking {
        FakeAgent {
            MockResponse().setBody(
                """{"hostname":"pve","os":"Linux","temperatures":[{"label":"SAS9300-16i C0 ROC","tempCelsius":52.0,"criticalCelsius":90.0}],"gpus":[{"index":0,"name":"NVIDIA GeForce GTX 1660 Ti","utilizationPercent":12.5,"memoryUsedBytes":4249878528,"memoryTotalBytes":6442450944,"tempCelsius":43.0,"powerWatts":24.1,"powerLimitWatts":120.0,"pstate":"P2","fanPercent":47.0}]}"""
            )
        }.use { fakeAgent ->
            val metrics = agent.fetchOptionalMetrics("localhost", fakeAgent.port)
            assertNotNull(metrics)
            assertEquals(1, metrics!!.gpus.size)
            assertEquals("NVIDIA GeForce GTX 1660 Ti", metrics.gpus.single().name)
            assertEquals(47.0f, metrics.gpus.single().fanPercent)
            assertEquals("P2", metrics.gpus.single().pstate)

            FakeProxmox().use { fakePve ->
                val node = fakePve.node()
                val (status, name) = proxmox.getNodeStatusWithResolvedName(node).getOrThrow()
                val snap = null.withProxmox("pve", status, name, null, null, 3, pulseMetrics = metrics)
                assertEquals(52.0f, snap.maxTempCelsius)
                assertEquals(1, snap.rawPulseMetrics?.gpus?.size)
            }
        }
    }

    // --- Tailscale ---

    private fun tailscale(vararg answers: MockResponse, test: suspend (TailscaleService, MockWebServer) -> Unit) = runBlocking {
        MockWebServer().use { web ->
            answers.forEach { web.enqueue(it) }
            web.start()
            test(TailscaleService(web.url("/api/v2/")), web)
        }
    }

    @Test
    fun listsTheDevicesEvenWithAMistypedTailnetName() = tailscale(
        MockResponse().setResponseCode(404),
        MockResponse().setBody("""{"devices":[{"hostname":"studio","os":"macOS","addresses":["100.64.0.7"],"connectedToControl":true,"tags":["tag:x"]}]}""")
    ) { service, web ->
        val devices = service.fetchTailnetDevices(" \"tskey-api-1\" ", "exmaple.ts.net").getOrThrow()
        assertEquals("100.64.0.7", devices.single().tailscaleIpv4)
        val request = web.takeRequest()
        assertEquals("/api/v2/tailnet/exmaple.ts.net/devices", request.path)
        assertEquals("Bearer tskey-api-1", request.getHeader("Authorization"))
        assertEquals("/api/v2/tailnet/-/devices", web.takeRequest().path)
    }

    @Test
    fun explainsWhatIsWrongWithTheApiKey() = tailscale(
        MockResponse().setResponseCode(401),
        MockResponse().setBody("<html>")
    ) { service, web ->
        assertContains("may have expired", service.fetchTailnetDevices("tskey-api-1", "").problem())
        assertContains("could not be read", service.fetchTailnetDevices("tskey-api-1", "").problem())
        assertContains("Copy it again", service.fetchTailnetDevices("tskey api 1", "").problem())
        assertEquals(2, web.requestCount)
    }
}
