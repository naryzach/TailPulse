package com.naryzach.tailpulse

import com.naryzach.tailpulse.data.PveAuthTicket
import com.naryzach.tailpulse.data.PveShellTarget
import com.naryzach.tailpulse.network.AnsiTerminalBuffer
import com.naryzach.tailpulse.network.ProxmoxShellClient
import com.naryzach.tailpulse.network.ShellConnectionState
import com.naryzach.tailpulse.network.Utf8Chunks
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TerminalTest {
    private val fake = FakeProxmox()
    private val client = ProxmoxShellClient()
    private val ticket = PveAuthTicket(username = "root@pam", ticket = "PVE:1", csrfToken = "csrf")
    private val terminal get() = fake.terminal
    private val shown get() = client.terminalOutput.value.text

    @After
    fun close() {
        client.destroy()
        fake.close()
    }

    private fun waitUntil(what: String, condition: () -> Boolean) {
        repeat(500) {
            if (condition()) return
            Thread.sleep(10)
        }
        throw AssertionError("$what. State ${client.state.value}, error ${client.errorMessage.value}, sent ${terminal.received}, shown \"$shown\"")
    }

    private fun connect() {
        client.connectWithTicket(fake.node(), ticket, PveShellTarget.HostNode("pve"))
        waitUntil("The terminal does not open") { client.state.value == ShellConnectionState.CONNECTED && "root@pve" in shown }
    }

    // --- The connection ---

    @Test
    fun talksLikeTheTerminalOfProxmox() {
        client.resize(52, 40)
        connect()
        client.sendCommandLine("echo é")
        client.resize(100, 20)
        waitUntil("Not everything was sent") { terminal.received.size >= 4 }
        assertEquals(listOf("root@pam:PVEVNC:abc/+=\n", "1:52:40:", "0:8:echo é\r", "1:100:20:"), terminal.received.toList())
        assertTrue(fake.questions().toString(), "GET /nodes/pve/vncwebsocket?port=5900&vncticket=PVEVNC%3Aabc%2F%2B%3D" in fake.questions())
        assertEquals("PVEAuthCookie=PVE:1", fake.asked.last().headers["Cookie"])
    }

    @Test
    fun aCharacterMayArriveInTwoPieces() {
        connect()
        "ä€😀!".toByteArray().forEach { terminal.write(byteArrayOf(it)) }
        waitUntil("The text is not shown") { shown.endsWith("ä€😀!") }
    }

    @Test
    fun aNewConnectionIsNotDisturbedByTheOldOne() {
        connect()
        connect()
        waitUntil("There is no second connection") { terminal.sockets.size == 2 }
        Thread.sleep(300) // The end of the first one is reported from another thread.
        assertEquals(ShellConnectionState.CONNECTED, client.state.value)
        terminal.write("still here".toByteArray())
        waitUntil("The new connection is dead") { shown.endsWith("still here") }
    }

    @Test
    fun saysWhenTheTerminalIsClosed() {
        connect()
        terminal.sockets.last().close(1000, null)
        waitUntil("The end is not noticed") { client.state.value == ShellConnectionState.DISCONNECTED }
        connect()
        fake.close()
        waitUntil("The lost connection is not noticed") { client.state.value == ShellConnectionState.ERROR }
        assertTrue(client.errorMessage.value.orEmpty(), "lost" in client.errorMessage.value.orEmpty())
    }

    @Test
    fun saysWhyProxmoxDoesNotOpenATerminal() {
        fake.answers["/nodes/pve/termproxy"] = { status(403, "Permission check failed (/nodes/pve, Sys.Console)") }
        client.connectWithTicket(fake.node(), ticket, PveShellTarget.HostNode("pve"))
        waitUntil("There is no error") { client.state.value == ShellConnectionState.ERROR }
        assertTrue("Sys.Console" in client.errorMessage.value.orEmpty())

        fake.answers.clear()
        terminal.greeting = "authentication failure".toByteArray()
        client.connectWithTicket(fake.node(), ticket, PveShellTarget.HostNode("pve"))
        waitUntil("The refusal is not noticed") { "authentication failure" in client.errorMessage.value.orEmpty() }
    }

    @Test
    fun aLotOfOutputIsShownToTheEnd() {
        connect()
        repeat(3000) { terminal.write("line $it\r\n".toByteArray()) }
        waitUntil("The last line is missing") { "line 2999\n" in shown }
        assertTrue(shown.lines().size in 400..460)
    }

    // --- What is drawn ---

    private fun drawn(output: String, columns: Int = 80) = AnsiTerminalBuffer(columns = columns).apply { append(output) }.toPlainText()

    @Test
    fun breaksLinesAtTheEdge() {
        assertEquals("abcde\nfgh", drawn("abcdefgh", columns = 5))
        assertEquals("abcde\nf", drawn("abcde\r\nf", columns = 5))
        assertEquals("12345\nxb", drawn("12345ab\rx", columns = 5))
    }

    @Test
    fun movesTheCursor() {
        assertEquals("aXc", drawn("abc\u001b[2DX"))
        assertEquals("a  X", drawn("a\u001b[4GX"))
        assertEquals("aXbc", drawn("abc\u001b[2D\u001b[@X"))
        assertEquals("ac", drawn("abc\u001b[2D\u001b[P"))
        assertEquals("ab", drawn("abcd\u001b[2D\u001b[K"))
        // Programs ask for the edge this way to find out how wide the screen is.
        assertEquals("a   X", drawn("a\u001b[999999999CX", columns = 5))
        assertEquals("a", drawn("a\u001b[99999999999999D\u001b[999999999P\r\u001b[Ka"))
    }

    @Test
    fun clearsTheScreen() {
        assertEquals("new", drawn("old\r\nolder\u001b[2Jnew"))
        assertEquals("top", drawn("old\r\nolder\u001b[H\u001b[Jtop"))
        assertEquals("old\nab", drawn("old\r\nab\u001b[J"))
    }

    @Test
    fun leavesOutWhatIsNoText() {
        assertEquals("prompt", drawn("\u001b]0;title\u0007\u001b(B\u001b[?2004h\u001b[38;5;208mprompt\u001b[0m\u0007"))
        assertEquals("red", drawn("\u001b[38;2;255;0;0;1mred\u001b[;m"))
    }

    @Test
    fun putsCharactersTogether() {
        val chunks = Utf8Chunks()
        val text = "aß€😀z"
        assertEquals(text, text.toByteArray().map { chunks.decode(byteArrayOf(it)) }.joinToString(""))
        assertEquals("", chunks.decode(ByteArray(0)))
        assertEquals("plain", chunks.decode("plain".toByteArray()))
    }
}
