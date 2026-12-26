package com.naryzach.tailpulse

import android.os.Looper
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.viewModelScope
import androidx.test.core.app.ApplicationProvider
import com.naryzach.tailpulse.data.ConnectionMode
import com.naryzach.tailpulse.data.PveAuthTicket
import com.naryzach.tailpulse.data.ServerNode
import com.naryzach.tailpulse.data.ServerRepository
import com.naryzach.tailpulse.data.ServerState
import com.naryzach.tailpulse.data.ServerType
import com.naryzach.tailpulse.data.state
import com.naryzach.tailpulse.ui.viewmodel.FleetViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import java.io.File
import java.time.Duration
import java.util.concurrent.TimeUnit

/** Time stands still in these tests, except when [pass] is called. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@ConscryptMode(ConscryptMode.Mode.OFF)
class FleetViewModelTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val visible = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private val servers = mutableListOf<AutoCloseable>()
    private lateinit var model: FleetViewModel
    private val messages = mutableListOf<String>()

    @Before
    fun start() {
        val store = PreferenceDataStoreFactory.create(scope = scope) { File(folder.root, "test.preferences_pb") }
        model = FleetViewModel(ApplicationProvider.getApplicationContext(), ServerRepository(store, MirrorCipher()))
        visible.launch { model.messages.collect { messages += it } }
        visible.launch { model.poll() }
    }

    @After
    fun close() {
        visible.cancel()
        model.viewModelScope.cancel()
        servers.forEach { it.close() }
        scope.cancel()
    }

    private fun <T : AutoCloseable> T.alsoClose(): T = also { servers += it }

    private fun waitUntil(what: String, condition: () -> Boolean) {
        repeat(1000) {
            shadowOf(Looper.getMainLooper()).idle()
            if (condition()) return
            Thread.sleep(10)
        }
        throw AssertionError("$what. ${model.servers.value}, ${model.snapshots.value}, $messages")
    }

    private fun pass(seconds: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(seconds))

    /** Lets the time pass, but slowly enough for the answers, which come in real time. */
    private fun passUntil(what: String, condition: () -> Boolean) {
        repeat(50) {
            pass(1)
            repeat(20) {
                shadowOf(Looper.getMainLooper()).idle()
                if (condition()) return
                Thread.sleep(10)
            }
        }
        throw AssertionError("$what. ${model.snapshots.value}")
    }

    private fun save(server: ServerNode) {
        model.saveServer(server)
        waitUntil("${server.id} is not saved") { model.servers.value.orEmpty().any { it == server } }
    }

    private fun snapshot(id: String) = model.snapshots.value[id]

    private fun computer(id: String, port: Int) = ServerNode(
        id = id, name = id, type = ServerType.LINUX, host = "localhost", port = port, connectionMode = ConnectionMode.PULSE_AGENT
    )

    @Test
    fun aServerThatDoesNotAnswerDoesNotHoldUpTheOthers() {
        val silent = FakeAgent { MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE) }.alsoClose()
        val quick = FakeAgent.linux().alsoClose()
        save(computer("silent", silent.port))
        waitUntil("silent is not asked") { silent.requestCount == 1 }
        save(computer("quick", quick.port))
        waitUntil("quick has no numbers") { snapshot("quick").state == ServerState.ONLINE }
        assertEquals(ServerState.CHECKING, snapshot("silent").state)

        repeat(3) { round ->
            passUntil("quick is not asked again") { quick.requestCount >= round + 2 }
        }
        assertEquals("one question at a time", 1, silent.requestCount)
    }

    @Test
    fun oldNumbersStayWithTheirTime() {
        val agent = FakeAgent.linux().alsoClose()
        save(computer("a", agent.port))
        waitUntil("There are no numbers") { snapshot("a").state == ServerState.ONLINE }
        val before = snapshot("a")!!
        assertNotNull(before.metricsAt)

        agent.answer = { MockResponse().setResponseCode(500) }
        passUntil("The problem is not noticed") { snapshot("a").state == ServerState.NO_DATA }
        val after = snapshot("a")!!
        assertEquals(before.metricsAt, after.metricsAt)
        assertEquals(before.cpuPercent, after.cpuPercent, 0f)
        assertTrue(after.errorMessage, "HTTP 500" in after.errorMessage.orEmpty())

        agent.answer = { MockResponse().setBody("""{"hostname":"back"}""") }
        passUntil("It does not come back") { snapshot("a").state == ServerState.ONLINE }
        assertEquals("back", snapshot("a")?.rawPulseMetrics?.hostname)
    }

    @Test
    fun asksLessOftenWhileNothingAnswers() {
        val agent = FakeAgent { MockResponse().setResponseCode(500) }.alsoClose()
        save(computer("a", agent.port))
        waitUntil("There is no answer") { snapshot("a") != null }

        fun requestsAfter(seconds: Int): Int {
            val before = agent.requestCount
            repeat(seconds) {
                pass(1)
                // Time for the answer, which comes in real time
                repeat(6) {
                    shadowOf(Looper.getMainLooper()).idle()
                    Thread.sleep(10)
                }
            }
            return agent.requestCount - before
        }
        assertEquals(0, requestsAfter(1))
        val inTheFirstMinute = requestsAfter(60)
        assertTrue("$inTheFirstMinute questions", inTheFirstMinute in 4..6) // after 2, 6, 14, 30 and 60 seconds
    }

    @Test
    fun aDeletedServerDoesNotComeBack() {
        val agent = FakeAgent { MockResponse().setBody("{}").setHeadersDelay(500, TimeUnit.MILLISECONDS) }.alsoClose()
        save(computer("a", agent.port))
        waitUntil("It is not asked") { agent.requestCount == 1 }
        model.deleteServer("a")
        waitUntil("It is not deleted") { model.servers.value?.isEmpty() == true }
        repeat(80) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(10)
        }
        assertTrue(model.snapshots.value.isEmpty())
    }

    @Test
    fun aChangedAddressForgetsTheNumbersOfTheOldOne() {
        val agent = FakeAgent.linux().alsoClose()
        save(computer("a", agent.port))
        waitUntil("There are no numbers") { snapshot("a").state == ServerState.ONLINE }
        model.cachePveTicket("a", PveAuthTicket(ticket = "x"))

        save(computer("a", agent.port).copy(name = "Renamed"))
        assertNotNull(model.getCachedPveTicket("a"))
        save(computer("a", closedPort()))
        assertNull(model.getCachedPveTicket("a"))
        waitUntil("The new address is not tried") { snapshot("a").state == ServerState.NO_DATA }
        assertNull(snapshot("a")?.rawPulseMetrics)
    }

    @Test
    fun detailsAreOnlyFetchedForTheServerThatIsOpen() {
        val proxmox = FakeProxmox().alsoClose()
        save(proxmox.node())
        waitUntil("There are no numbers") { snapshot("pve").state == ServerState.ONLINE }
        assertEquals(5, snapshot("pve")?.pveGuests?.size)
        assertFalse(proxmox.questions().any { "/config" in it || "/services" in it })

        model.selectServer("pve")
        waitUntil("There are no details") { snapshot("pve")?.pveServices?.isNotEmpty() == true }
        val details = snapshot("pve")!!
        assertEquals("192.168.1.53", details.pveGuestNetworkInfo["lxc_104"]?.ipv4Addresses?.single()?.address)
        assertEquals(false, details.pveGuestNetworkInfo["qemu_102"]?.hasGuestAgent)

        proxmox.asked.clear()
        repeat(3) {
            passUntil("It is not asked again") { proxmox.questions().count { "/status" in it } > it }
        }
        assertFalse("the details are asked for less often", proxmox.questions().any { "/services" in it })
        assertEquals(details.pveServices, snapshot("pve")?.pveServices)
    }

    @Test
    fun startsAndStopsWhatIsOnTheScreen() {
        val proxmox = FakeProxmox("homelab").alsoClose()
        save(proxmox.node())
        waitUntil("There are no numbers") { snapshot("pve").state == ServerState.ONLINE }
        val pihole = snapshot("pve")!!.pveGuests.first { it.name == "pihole" }

        model.triggerGuestAction(proxmox.node(), pihole, "shutdown")
        waitUntil("There is no message") { messages.size == 1 }
        assertTrue("POST /nodes/homelab/lxc/104/status/shutdown" in proxmox.questions())
        assertEquals("Shutdown pihole: sent to Proxmox", messages.single())

        proxmox.answers["/nodes/homelab/status"] = { status(403, "Permission check failed (/nodes/homelab, Sys.PowerMgmt)") }
        model.triggerNodePowerAction(proxmox.node(), "reboot")
        waitUntil("There is no second message") { messages.size == 2 }
        assertEquals("command=reboot", proxmox.asked.last { it.what == "POST /nodes/homelab/status" }.body)
        assertTrue(messages.last(), "failed" in messages.last() && "Sys.PowerMgmt" in messages.last())
    }

    @Test
    fun checksAPortWithoutAskingForNumbers() {
        val agent = FakeAgent.linux().alsoClose()
        save(computer("a", agent.port).copy(connectionMode = ConnectionMode.DIRECT_SSH))
        save(computer("b", closedPort()).copy(connectionMode = ConnectionMode.DIRECT_SSH))
        waitUntil("The open port is not found") { snapshot("a").state == ServerState.ONLINE }
        waitUntil("The closed port is not found") { snapshot("b").state == ServerState.NO_DATA }
        assertNull(snapshot("a")?.metricsAt)
    }
}
