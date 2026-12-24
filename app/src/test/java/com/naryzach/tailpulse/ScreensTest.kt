package com.naryzach.tailpulse

import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.ViewGroup
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.naryzach.tailpulse.data.ConnectionMode
import com.naryzach.tailpulse.data.ServerHealthSnapshot
import com.naryzach.tailpulse.data.ServerNode
import com.naryzach.tailpulse.data.ServerRepository
import com.naryzach.tailpulse.data.ServerType
import com.naryzach.tailpulse.data.TailscaleDevice
import com.naryzach.tailpulse.ui.screens.FleetScreen
import com.naryzach.tailpulse.ui.screens.ProxmoxCockpitScreen
import com.naryzach.tailpulse.ui.screens.TailscaleDiscoveryDialog
import com.naryzach.tailpulse.ui.theme.TailPulseTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog
import java.io.File

/**
 * Opens the app with pretend servers on this computer and uses it the way a person would. The tests named "pictures"
 * also save a picture of every screen in `build/screens`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@ConscryptMode(ConscryptMode.Mode.OFF)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-port-notnight-xhdpi")
class ScreensTest {
    @get:Rule
    val rule = createEmptyComposeRule()

    private val context: Application get() = ApplicationProvider.getApplicationContext()
    private var scenario: ActivityScenario<MainActivity>? = null
    private val computers = mutableListOf<AutoCloseable>()
    private lateinit var proxmox: FakeProxmox

    /** All tests here run in one process, in which the app opens its file only once. */
    @Before
    fun startEmpty() = runBlocking {
        FakeKeyStore.install()
        val repository = ServerRepository(context)
        repository.serversFlow.first().forEach { repository.deleteServer(it.id) }
    }

    @After
    fun close() {
        scenario?.close()
        computers.forEach { it.close() }
    }

    private fun agent(id: String, name: String, type: ServerType, port: Int) = ServerNode(
        id = id, name = name, type = type, host = "localhost", port = port, connectionMode = ConnectionMode.PULSE_AGENT
    )

    private fun fill() = runBlocking {
        proxmox = FakeProxmox().also { computers += it }
        val mac = FakeAgent.mac().also { computers += it }
        val linux = FakeAgent.linux().also { computers += it }
        val repository = ServerRepository(context)
        listOf(
            proxmox.node(),
            agent("mac", "Studio", ServerType.MACOS, mac.port),
            agent("linux", "Media box for the living room and the kitchen", ServerType.LINUX, linux.port),
            agent("pc", "Reception PC", ServerType.WINDOWS, closedPort()),
            agent("nas", "Old NAS", ServerType.LINUX, 22).copy(host = "no-such-computer.invalid", connectionMode = ConnectionMode.DIRECT_SSH)
        ).forEach { repository.saveServer(it) }
    }

    private fun launch() {
        scenario = ActivityScenario.launch(Intent(context, MainActivity::class.java))
    }

    private fun waitFor(text: String) = waitUntil("\"$text\" is not shown") { isShown(text) }

    private fun waitUntilGone(text: String) = waitUntil("\"$text\" is still shown") { !isShown(text) }

    private fun isShown(text: String) = rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()

    private fun waitUntil(problem: String, condition: () -> Boolean) {
        try {
            rule.waitUntil(problem, 10_000, condition)
        } catch (e: ComposeTimeoutException) {
            val shown = rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text)).fetchSemanticsNodes()
                .flatMap { it.config[SemanticsProperties.Text] }
            throw AssertionError("$problem. On the screen: $shown", e)
        }
    }

    /**
     * Taps a button that opens a window over the screen, and makes this window as wide as on a real phone.
     *
     * Robolectric measures a window without a fixed width twice for every layout, at two different widths. Compose's
     * text field asks for another layout whenever its width changes, so the test would never get to rest.
     */
    private fun open(button: SemanticsNodeInteraction, text: String) {
        button.assertIsDisplayed()
        widenWindow(text) { button.performClick() }
    }

    private fun widenWindow(text: String, open: () -> Unit) {
        rule.mainClock.autoAdvance = false
        open()
        var frames = 0
        while (ShadowDialog.getLatestDialog()?.isShowing != true) {
            check(frames++ < 100) { "No window with \"$text\" was opened" }
            shadowOf(Looper.getMainLooper()).idle()
            rule.mainClock.advanceTimeByFrame()
        }
        val width = 320 * context.resources.displayMetrics.density
        ShadowDialog.getLatestDialog().window!!.setLayout(width.toInt(), ViewGroup.LayoutParams.WRAP_CONTENT)
        rule.mainClock.autoAdvance = true
        waitFor(text)
    }

    private fun tap(text: String) = rule.onNode(hasText(text) and hasClickAction()).performClick()

    private fun scrollTo(text: String) {
        rule.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(text, substring = true))
    }

    private fun type(field: String, text: String) = rule.onNode(hasSetTextAction() and hasText(field)).performTextReplacement(text)

    private fun back() {
        rule.waitForIdle()
        scenario!!.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        rule.waitForIdle()
    }

    private fun show(content: @Composable () -> Unit) = scenario!!.onActivity { it.setContent { TailPulseTheme { content() } } }

    private val doNotFit = mutableListOf<String>()

    /** Texts that are cut off, or broken in the middle of a word. Ending in an ellipsis is fine, names can be long. */
    private fun textsThatDoNotFit(): List<String> =
        rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true).fetchSemanticsNodes()
            .filter { SemanticsActions.SetText !in it.config }
            .mapNotNull { node ->
                val input = mutableListOf<TextLayoutResult>().also { node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(it) }
                    .firstOrNull()?.layoutInput ?: return@mapNotNull null
                val mayEndInDots = input.overflow == TextOverflow.Ellipsis
                // The layout that Compose hands out here was made for more room than the text got, so it is made again.
                val layout = TextMeasurer(input.fontFamilyResolver, input.density, input.layoutDirection)
                    .measure(
                        input.text, input.style, overflow = input.overflow, maxLines = if (mayEndInDots) input.maxLines else Int.MAX_VALUE,
                        constraints = Constraints(maxWidth = node.size.width + 1)
                    )
                val text = input.text.text
                val broken = (0 until layout.lineCount - 1).map { layout.getLineEnd(it) }.any { end ->
                    // Addresses and the like may be longer than a line.
                    val word = text.take(end).takeLastWhile { !it.isWhitespace() } + text.drop(end).takeWhile { !it.isWhitespace() }
                    end in 1 until text.length && text[end - 1].isLetterOrDigit() && text[end].isLetterOrDigit() && word.length < 24
                }
                text.takeIf { broken || !mayEndInDots && layout.size.height > node.size.height + 2 }
            }

    private fun picture(name: String) {
        rule.waitForIdle()
        doNotFit += textsThatDoNotFit().map { "$name: $it" }
        scenario!!.onActivity { activity ->
            val screen = activity.window.decorView
            val picture = Bitmap.createBitmap(screen.width, screen.height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(picture)
            screen.draw(canvas)
            ShadowDialog.getLatestDialog()?.takeIf { it.isShowing }?.window?.decorView?.let { dialog ->
                canvas.drawColor(0x66000000)
                canvas.translate((screen.width - dialog.width) / 2f, (screen.height - dialog.height) / 2f)
                dialog.draw(canvas)
            }
            val file = File("build/screens/$name.png")
            file.parentFile?.mkdirs()
            file.outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    private fun picturesOfTheFirstStart(look: String) {
        launch()
        waitFor("No servers yet")
        picture("$look-01-empty")
        rule.onNodeWithContentDescription("Setup guide").performClick()
        waitFor("Find your computers")
        picture("$look-02-guide")
        scrollTo("Who can see what")
        picture("$look-03-guide-end")
        back()
        waitFor("No servers yet")
        open(rule.onNodeWithContentDescription("Add server"), "Allow self-signed certificate")
        picture("$look-04-add")
        type("Tailscale IP or name", "my server")
        waitFor("This is not an IP address")
        rule.onNodeWithText("macOS").performScrollTo().performClick()
        waitFor("The agent is a small program")
        picture("$look-05-add-wrong-address")
        rule.onNodeWithText("Cancel").performScrollTo().performClick()
        scenario!!.close()
    }

    private fun picturesOfProxmox(look: String) {
        tap("Proxmox in the basement")
        waitFor("AMD Ryzen 9")
        waitFor("8 updates")
        picture("$look-10-proxmox")
        scrollTo("NETWORK")
        picture("$look-11-proxmox-network")
        tap("Guests (5)")
        waitFor("192.168.1.40")
        picture("$look-12-guests")
        open(rule.onAllNodesWithText("Shut down").onFirst().performScrollTo(), "pulling the plug")
        picture("$look-13-shutdown")
        tap("Cancel")
        scrollTo("old-wiki")
        picture("$look-14-guests-middle")
        scrollTo("debian-12-template")
        picture("$look-15-guests-end")
        tap("Storage")
        waitFor("usb-backup")
        picture("$look-16-storage")
        scrollTo("/dev/sda")
        picture("$look-17-disks")
        tap("Advanced")
        waitFor("RUNNING CONTAINERS (1)")
        picture("$look-18-advanced")
        scrollTo("SERVICES")
        picture("$look-19-services")
        scrollTo("For the Proxmox server")
        picture("$look-20-tasks")
        open(rule.onNodeWithText("Reboot").performScrollTo(), "All its VMs and containers go down")
        picture("$look-21-reboot")
        tap("Cancel")

        scrollTo("Open on pve")
        tap("Open on pve")
        waitFor("Sign in for the terminal")
        picture("$look-22-sign-in")
        type("Password", "secret")
        rule.onNode(hasText("Open the terminal") and hasClickAction()).performScrollTo().performClick()
        waitFor("root@pve")
        proxmox.terminal.write(
            "ls -la /etc/pve\r\ntotal 5\r\ndrwxr-xr-x  2 root www-data    0 Jan  1  1970 \u001b[01;34m.\u001b[0m\r\n-rw-r-----  1 root www-data  451 Mar 10 08:15 authkey.pub\r\nroot@pve:~# ".toByteArray()
        )
        waitFor("Mar 10")
        picture("$look-23-terminal")
        back()
        waitFor("Open on pve") // the same tab as before
        back()
        waitFor("SERVERS")
    }

    private fun pictures(look: String) {
        picturesOfTheFirstStart(look)
        fill()
        launch()
        waitFor("3 of 4 guests running")
        picture("$look-06-home")
        scrollTo("Media box")
        waitFor("86.0")
        picture("$look-07-home-middle")
        scrollTo("Old NAS")
        waitFor("was not found")
        waitFor("does not answer on port")
        picture("$look-08-home-end")

        scrollTo("Proxmox in the basement")
        picturesOfProxmox(look)

        scrollTo("Studio")
        tap("Studio")
        waitFor("Slowed by heat")
        picture("$look-30-mac")
        scrollTo("DISKS")
        picture("$look-31-mac-disks")
        back()
        scrollTo("Media box")
        rule.onNode(hasText("Media box", substring = true) and hasClickAction()).performClick()
        waitFor("Hottest of 3 sensors")
        picture("$look-32-linux")
        scrollTo("TEMPERATURE SENSORS")
        picture("$look-33-linux-end")
        back()
        scrollTo("Reception PC")
        tap("Reception PC")
        waitFor("Start the agent")
        picture("$look-34-no-agent")
        back()
        scrollTo("Old NAS")
        tap("Old NAS")
        waitFor("TailPulse only checks whether port 22")
        picture("$look-35-reachable")
        back()

        picturesOfRareMoments(look)
        assertTrue("These texts do not fit:\n" + doNotFit.joinToString("\n"), doNotFit.isEmpty())
    }

    private fun picturesOfRareMoments(look: String) {
        val node = proxmox.node().copy(host = "pve.example.ts.net")
        fun device(name: String, os: String, ip: String, isOnline: Boolean) =
            TailscaleDevice(id = ip, name = "$name.example.ts.net", hostname = name, os = os, addresses = listOf(ip), connectedToControl = isOnline)
        val devices = listOf(
            device("pve", "linux", "100.64.0.10", true), device("studio-of-the-whole-family", "macOS", "100.64.0.11", true),
            device("label-printer", "windows", "100.64.0.12", false), device("pixel", "android", "100.64.0.13", true),
            device("nas", "linux", "100.64.0.14", true)
        )
        val old = ServerHealthSnapshot(
            serverId = "pve", isOnline = false, metricsAt = System.currentTimeMillis() - 60_000, cpuPercent = 23f, ramPercent = 61f, diskPercent = 88f,
            primaryStorageName = "tank", errorMessage = "No answer from pve.example.ts.net:8006. Check that the computer is on, and that Tailscale is connected on both sides."
        )
        show {
            FleetScreen(
                servers = listOf(node), snapshots = mapOf("pve" to old), discoveredDevices = devices, isRefreshing = false, isLiveMode = false,
                onToggleLiveMode = {}, onRefresh = {}, onSelectServer = {}, onAddServer = {}, onOpenDiscovery = {}, onOpenGuide = {},
                onConfigureDiscoveredDevice = {}, onEditServer = {}
            )
        }
        waitFor("FOUND ON THE TAILNET")
        picture("$look-40-home-offline")

        @Composable
        fun Cockpit(snapshot: ServerHealthSnapshot?) = ProxmoxCockpitScreen(
            server = node, snapshot = snapshot, isLiveMode = true, onToggleLiveMode = {}, onBack = {}, onRefresh = {}, onEdit = {},
            onGuestAction = { _, _ -> }, onNodePowerAction = {}, onOpenShell = {}
        )
        show { Cockpit(null) }
        waitFor("Asking pve.example.ts.net")
        picture("$look-41-proxmox-asking")
        val forbidden = ServerHealthSnapshot("pve", isOnline = true, errorMessage = "Proxmox does not allow this (HTTP 403): Permission check failed (/nodes/pve, Sys.Audit).")
        show { Cockpit(forbidden) }
        waitFor("Privilege Separation")
        picture("$look-42-proxmox-forbidden")

        widenWindow("Find computers") {
            show {
                TailscaleDiscoveryDialog(
                    initialApiKey = "tskey-api-example", initialTailnet = "", discoveredDevices = devices, configuredServers = listOf(node),
                    isLoading = false, errorMessage = null, onDismiss = {}, onDiscover = { _, _ -> }, onSelectDeviceToConfigure = {}
                )
            }
        }
        picture("$look-43-tailnet")
    }

    @Test
    fun picturesOnAPhone() = pictures("phone")

    /** A small phone with the text set to a larger size. */
    @Test
    @Config(qualifiers = "w340dp-h640dp-port-notnight-xhdpi")
    fun picturesOnASmallPhone() {
        RuntimeEnvironment.setFontScale(1.3f)
        pictures("small")
    }

    @Test
    fun addingChangingAndDeletingAServer() {
        val linux = FakeAgent.linux().also { computers += it }
        launch()
        waitFor("No servers yet")
        open(rule.onNodeWithContentDescription("Add server"), "Allow self-signed certificate")
        rule.onNodeWithText("Linux").performScrollTo().performClick()
        type("Tailscale IP or name", "http://localhost:${linux.port}/metrics")
        rule.onNodeWithText("Save").performScrollTo().performClick()
        waitFor("Up 1d 1h") // it has no name of its own, so it is called like its address

        open(rule.onNodeWithContentDescription("Edit localhost"), "Delete server")
        type("Name", "Media box")
        rule.onNodeWithText("Save").performScrollTo().performClick()
        waitFor("Media box")
        scenario!!.recreate() // turning the phone
        waitFor("Media box")
        tap("Media box")
        waitFor("Hottest of 3 sensors")

        open(rule.onNodeWithContentDescription("Edit server"), "Delete server")
        rule.onNodeWithText("Delete server").performScrollTo().performClick()
        waitFor("Delete Media box?")
        tap("Delete")
        waitFor("No servers yet")
    }

    @Test
    fun aMachineIsOnlyStoppedAfterAQuestion() {
        fill()
        launch()
        waitFor("3 of 4 guests running")
        tap("Proxmox in the basement")
        tap("Guests (5)")
        waitFor("home-assistant")
        open(rule.onAllNodesWithText("Shut down").onFirst().performScrollTo(), "pulling the plug")
        assertEquals(emptyList<String>(), proxmox.questions().filter { it.startsWith("POST") })
        rule.onNode(hasText("Shut down") and hasAnyAncestor(isDialog())).performClick()
        waitUntil("Nothing was sent") { proxmox.questions().any { it.startsWith("POST") } }
        assertEquals(listOf("POST /nodes/pve/qemu/101/status/shutdown"), proxmox.questions().filter { it.startsWith("POST") })
        waitUntilGone("pulling the plug")
    }

    @Test
    fun aRememberedPasswordOpensTheTerminalAtOnce() {
        fill()
        launch()
        waitFor("3 of 4 guests running")
        tap("Proxmox in the basement")
        tap("Advanced")
        waitFor("Open on pve")
        tap("Open on pve")
        waitFor("Sign in for the terminal")
        type("Password", "secret")
        rule.onNode(isToggleable()).performScrollTo().performClick()
        rule.onNode(hasText("Open the terminal") and hasClickAction()).performScrollTo().performClick()
        waitFor("root@pve")
        assertEquals("secret", runBlocking { ServerRepository(context).serversFlow.first().first { it.id == "pve" }.pvePassword })
        scenario!!.close()

        launch()
        waitFor("3 of 4 guests running")
        tap("Proxmox in the basement")
        tap("Advanced")
        waitFor("Open on pve")
        tap("Open on pve")
        waitFor("root@pve")
    }
}
