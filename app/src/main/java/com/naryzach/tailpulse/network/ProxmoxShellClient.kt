package com.naryzach.tailpulse.network

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import com.naryzach.tailpulse.data.PveAuthTicket
import com.naryzach.tailpulse.data.PveShellTarget
import com.naryzach.tailpulse.data.ServerNode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString

enum class ShellConnectionState {
    IDLE,
    CONNECTING,
    CONNECTED,
    DISCONNECTED,
    ERROR
}

class ProxmoxShellClient(
    private val proxmoxService: ProxmoxService = ProxmoxService()
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow(ShellConnectionState.IDLE)
    val state: StateFlow<ShellConnectionState> = _state.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _terminalOutput = MutableStateFlow(AnnotatedString(""))
    val terminalOutput: StateFlow<AnnotatedString> = _terminalOutput.asStateFlow()

    /** Guards everything below. The connection reports from threads of its own. */
    private val lock = Any()
    private val terminalBuffer = AnsiTerminalBuffer(maxLines = 450)
    private var session: Session? = null
    private var publishing: Job? = null
    private var cols = 80
    private var rows = 24

    fun connectWithTicket(server: ServerNode, authTicket: PveAuthTicket, target: PveShellTarget) {
        val session = Session()
        synchronized(lock) {
            this.session?.close()
            this.session = session
            _errorMessage.value = null
            _state.value = ShellConnectionState.CONNECTING
        }
        scope.launch {
            val proxy = proxmoxService.createTermProxy(server, authTicket, target).getOrElse {
                session.end(it.message ?: "Proxmox did not open a terminal.")
                return@launch
            }
            session.open(
                client = NetworkClientFactory.getWebSocketClient(server.allowSelfSignedSsl),
                request = proxmoxService.buildTermWebSocketRequest(server, authTicket, target, proxy),
                greeting = "${proxy.user.ifBlank { authTicket.username }}:${proxy.ticket}\n"
            )
        }
    }

    /** One connection. When the next one is started, what this one still reports no longer counts. */
    private inner class Session : WebSocketListener() {
        private val characters = Utf8Chunks()
        private var socket: WebSocket? = null
        private var keepAlive: Job? = null
        private var greeting = ""
        private var answer = ""
        private var isReady = false

        fun open(client: OkHttpClient, request: Request, greeting: String) = synchronized(lock) {
            if (session === this) {
                this.greeting = greeting
                socket = client.newWebSocket(request, this)
            }
        }

        fun send(frame: String) {
            if (isReady) socket?.send(frame)
        }

        fun close() {
            keepAlive?.cancel()
            isReady = false
            socket?.close(1000, null)
        }

        fun end(error: String?) = synchronized(lock) {
            if (session === this) {
                close()
                session = null
                _errorMessage.value = error
                _state.value = if (error == null) ShellConnectionState.DISCONNECTED else ShellConnectionState.ERROR
            }
        }

        override fun onOpen(webSocket: WebSocket, response: Response) {
            webSocket.send(greeting) // "user:ticket\n" is the first thing that Proxmox wants to hear
        }

        override fun onMessage(webSocket: WebSocket, text: String) = receive(webSocket, text)

        override fun onMessage(webSocket: WebSocket, bytes: ByteString) = receive(webSocket, characters.decode(bytes.toByteArray()))

        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
            webSocket.close(1000, null)
            end(null)
        }

        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) = end(null)

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            val status = response?.let { " (HTTP ${it.code})" }.orEmpty()
            end("The connection to the terminal was lost$status. ${t.localizedMessage.orEmpty()}".trim())
        }

        private fun receive(webSocket: WebSocket, data: String) = synchronized(lock) {
            if (session !== this) return
            if (isReady) return show(data)

            answer += data
            if (answer.length < 2) return
            if (!answer.startsWith("OK")) return end("Proxmox did not open the terminal: ${answer.take(120)}")
            isReady = true
            socket = webSocket
            send(sizeFrame())
            keepAlive = scope.launch {
                while (isActive) {
                    delay(25_000)
                    send("2")
                }
            }
            _state.value = ShellConnectionState.CONNECTED
            show(answer.drop(2))
        }
    }

    private fun sizeFrame() = "1:$cols:$rows:"

    /** Called with the [lock]. Shows the output a few times a second, however fast it comes. */
    private fun show(chunk: String) {
        terminalBuffer.append(chunk)
        if (publishing == null) {
            publishing = scope.launch {
                delay(40)
                synchronized(lock) {
                    publishing = null
                    _terminalOutput.value = terminalBuffer.toAnnotatedString()
                }
            }
        }
    }

    /** Tells the programs in the terminal how much fits on the screen. */
    fun resize(cols: Int, rows: Int) = synchronized(lock) {
        if (cols > 0 && rows > 0 && (cols != this.cols || rows != this.rows)) {
            this.cols = cols
            this.rows = rows
            terminalBuffer.columns = cols
            session?.send(sizeFrame())
        }
    }

    fun sendInput(input: String) = synchronized(lock) {
        session?.send("0:${input.toByteArray().size}:$input")
    }

    fun sendCommandLine(command: String) = sendInput("$command\r")

    fun clearScreenBuffer() = synchronized(lock) {
        terminalBuffer.clear()
        _terminalOutput.value = AnnotatedString("")
    }

    fun disconnect() = synchronized(lock) { session?.end(null) }

    fun destroy() {
        synchronized(lock) {
            session?.close()
            session = null
        }
        scope.cancel()
    }
}

/** Reads text that arrives in pieces, which can end in the middle of a character. */
internal class Utf8Chunks {
    private var rest = ByteArray(0)

    fun decode(bytes: ByteArray): String {
        val all = rest + bytes
        var lead = all.size - 1
        while (lead > 0 && lead > all.size - 4 && all[lead].toInt() and 0xC0 == 0x80) lead--
        val length = when (if (lead < 0) 0 else all[lead].toInt() and 0xFF) {
            in 0xF0..0xF7 -> 4
            in 0xE0..0xEF -> 3
            in 0xC0..0xDF -> 2
            else -> 1
        }
        val end = if (length > 1 && lead + length > all.size) lead else all.size
        rest = all.copyOfRange(end, all.size)
        return String(all, 0, end, Charsets.UTF_8)
    }
}

/**
 * Lightweight ANSI/VT100 terminal output parser & line buffer for rendering Proxmox PTY streams
 * cleanly inside Jetpack Compose. Supports SGR colors, bold, CR/LF, backspace, OSC stripping,
 * and erase-display/erase-line control sequences. Lines are broken after [columns] characters like in a real terminal,
 * because the programs count on that when they move the cursor.
 */
class AnsiTerminalBuffer(private val maxLines: Int = 450, var columns: Int = 80) {

    private data class StyledChar(
        val ch: Char,
        val fgColor: Color?,
        val bold: Boolean
    )

    private val lines = ArrayDeque<MutableList<StyledChar>>()
    private var currentLine = mutableListOf<StyledChar>()
    private var cursorCol = 0
    private var isAtTop = false // the cursor was just sent to the first line

    private var currentFg: Color? = null
    private var currentBold: Boolean = false

    // Escape parser state
    private enum class ParseState { NORMAL, ESC, CSI, OSC, OSC_ESC }
    private var parseState = ParseState.NORMAL
    private val seqBuffer = StringBuilder()

    fun clear() {
        lines.clear()
        currentLine = mutableListOf()
        cursorCol = 0
        isAtTop = false
        parseState = ParseState.NORMAL
        seqBuffer.clear()
    }

    fun append(text: String) {
        for (ch in text) {
            when (parseState) {
                ParseState.NORMAL -> processNormalChar(ch)
                ParseState.ESC -> processEscChar(ch)
                ParseState.CSI -> processCsiChar(ch)
                ParseState.OSC -> processOscChar(ch)
                ParseState.OSC_ESC -> {
                    // Expecting '\' to close ST (\x1b\\)
                    parseState = ParseState.NORMAL
                }
            }
        }
    }

    private fun processNormalChar(ch: Char) {
        when (ch) {
            '\u001b' -> {
                parseState = ParseState.ESC
                seqBuffer.clear()
            }
            '\r' -> {
                cursorCol = 0
            }
            '\n' -> startLine()
            '\b' -> {
                if (cursorCol > 0) cursorCol--
            }
            '\t' -> {
                val spaces = 4 - (cursorCol % 4)
                repeat(spaces) { putChar(' ') }
            }
            '\u0007', '\u0000' -> {
                // Bell / NUL - ignore
            }
            else -> {
                if (ch.code >= 0x20) {
                    putChar(ch)
                }
            }
        }
    }

    private fun startLine() {
        lines.addLast(currentLine)
        if (lines.size > maxLines) {
            lines.removeFirst()
        }
        currentLine = mutableListOf()
        cursorCol = 0
        isAtTop = false
    }

    private fun putChar(ch: Char) {
        isAtTop = false
        if (cursorCol >= columns) startLine()
        val sc = StyledChar(ch, currentFg, currentBold)
        if (cursorCol < currentLine.size) {
            currentLine[cursorCol] = sc
        } else {
            while (currentLine.size < cursorCol) {
                currentLine.add(StyledChar(' ', null, false))
            }
            currentLine.add(sc)
        }
        cursorCol++
    }

    private fun processEscChar(ch: Char) {
        when (ch) {
            '[' -> {
                parseState = ParseState.CSI
                seqBuffer.clear()
            }
            ']' -> {
                parseState = ParseState.OSC
                seqBuffer.clear()
            }
            '(', ')' -> {
                // Charset designation (e.g., ESC ( B) - consume cleanly
                parseState = ParseState.OSC_ESC
            }
            else -> {
                parseState = ParseState.NORMAL
            }
        }
    }

    private fun processOscChar(ch: Char) {
        when (ch) {
            '\u0007' -> parseState = ParseState.NORMAL
            '\u001b' -> parseState = ParseState.OSC_ESC
            else -> {
                if (seqBuffer.length > 512) {
                    parseState = ParseState.NORMAL
                } else {
                    seqBuffer.append(ch)
                }
            }
        }
    }

    private fun processCsiChar(ch: Char) {
        if (ch.code in 0x40..0x7E) {
            handleCsiCommand(seqBuffer.toString(), ch)
            parseState = ParseState.NORMAL
            seqBuffer.clear()
        } else {
            if (seqBuffer.length < 64) {
                seqBuffer.append(ch)
            } else {
                parseState = ParseState.NORMAL
                seqBuffer.clear()
            }
        }
    }

    private fun handleCsiCommand(params: String, finalChar: Char) {
        when (finalChar) {
            'm' -> applySgr(params)
            'J' -> {
                val mode = params.toIntOrNull() ?: 0
                if (mode == 2 || mode == 3 || mode == 0 && isAtTop) {
                    lines.clear()
                    currentLine = mutableListOf()
                    cursorCol = 0
                }
            }
            'K' -> {
                val mode = params.toIntOrNull() ?: 0
                when (mode) {
                    0 -> {
                        if (cursorCol < currentLine.size) {
                            while (currentLine.size > cursorCol) {
                                currentLine.removeAt(currentLine.lastIndex)
                            }
                        }
                    }
                    2 -> {
                        currentLine.clear()
                        cursorCol = 0
                    }
                }
            }
            'H', 'f' -> {
                val (row, col) = (params.split(";") + "").map { it.toIntOrNull() ?: 1 }
                isAtTop = row <= 1
                moveTo(col - 1)
            }
            'G' -> moveTo((params.toIntOrNull() ?: 1) - 1)
            'C' -> moveTo(cursorCol + count(params))
            'D' -> {
                moveTo(cursorCol - count(params))
            }
            'P' -> repeat(count(params)) {
                if (cursorCol < currentLine.size) {
                    currentLine.removeAt(cursorCol)
                }
            }
            '@' -> if (cursorCol < currentLine.size) {
                repeat(count(params)) { currentLine.add(cursorCol, StyledChar(' ', null, false)) }
                while (currentLine.size > columns) currentLine.removeAt(currentLine.lastIndex)
            }
        }
    }

    /** Programs send numbers far beyond the edge to get to the edge. */
    private fun moveTo(col: Int) {
        cursorCol = col.coerceIn(0, columns - 1)
    }

    private fun count(params: String): Int = (params.toIntOrNull() ?: 1).coerceIn(1, columns)

    private fun applySgr(params: String) {
        if (params.isBlank()) {
            currentFg = null
            currentBold = false
            return
        }
        val codes = params.split(";").mapNotNull { it.toIntOrNull() }
        if (codes.isEmpty()) {
            currentFg = null
            currentBold = false
            return
        }

        var i = 0
        while (i < codes.size) {
            when (val code = codes[i]) {
                0 -> {
                    currentFg = null
                    currentBold = false
                }
                1 -> currentBold = true
                22 -> currentBold = false
                in 30..37 -> currentFg = COLORS[code - 30]
                39 -> currentFg = null
                in 90..97 -> currentFg = COLORS[code - 90 + 8]
                38 -> {
                    if (i + 2 < codes.size && codes[i + 1] == 5) {
                        currentFg = numberedColor(codes[i + 2])
                        i += 2
                    } else if (i + 4 < codes.size && codes[i + 1] == 2) {
                        currentFg = Color(
                            red = codes[i + 2].coerceIn(0, 255),
                            green = codes[i + 3].coerceIn(0, 255),
                            blue = codes[i + 4].coerceIn(0, 255)
                        )
                        i += 4
                    }
                }
                48 -> {
                    if (i + 2 < codes.size && codes[i + 1] == 5) {
                        i += 2
                    } else if (i + 4 < codes.size && codes[i + 1] == 2) {
                        i += 4
                    }
                }
            }
            i++
        }
    }

    /** The palette of 256 colors: the basic ones, a cube of 6 x 6 x 6 and shades of gray. */
    private fun numberedColor(number: Int): Color? = when (number) {
        in 0..15 -> COLORS[number]
        in 16..231 -> {
            fun level(step: Int) = if (step == 0) 0 else 55 + 40 * step
            val n = number - 16
            Color(level(n / 36), level(n / 6 % 6), level(n % 6))
        }
        in 232..255 -> (8 + 10 * (number - 232)).let { Color(it, it, it) }
        else -> null
    }

    fun toPlainText(): String {
        val sb = StringBuilder()
        for (line in lines) {
            for (sc in line) sb.append(sc.ch)
            sb.append('\n')
        }
        for (sc in currentLine) sb.append(sc.ch)
        return sb.toString()
    }

    fun toAnnotatedString(): AnnotatedString = buildAnnotatedString {
        fun appendLine(line: List<StyledChar>, addNewline: Boolean) {
            var runStart = 0
            while (runStart < line.size) {
                val fg = line[runStart].fgColor
                val bold = line[runStart].bold
                var runEnd = runStart + 1
                while (runEnd < line.size && line[runEnd].fgColor == fg && line[runEnd].bold == bold) {
                    runEnd++
                }
                val segment = buildString(runEnd - runStart) {
                    for (idx in runStart until runEnd) append(line[idx].ch)
                }
                if (fg != null || bold) {
                    withStyle(
                        SpanStyle(
                            color = fg ?: Color.Unspecified,
                            fontWeight = if (bold) FontWeight.Bold else null
                        )
                    ) {
                        append(segment)
                    }
                } else {
                    append(segment)
                }
                runStart = runEnd
            }
            if (addNewline) append('\n')
        }

        for (line in lines) {
            appendLine(line, addNewline = true)
        }
        appendLine(currentLine, addNewline = false)
    }

    private companion object {
        /** Black to white, then the bright ones. Black is gray, to be seen on the dark background. */
        val COLORS = listOf(
            0xFF64748B, 0xFFF87171, 0xFF34D399, 0xFFFBBF24, 0xFF60A5FA, 0xFFC084FC, 0xFF22D3EE, 0xFFE2E8F0,
            0xFF94A3B8, 0xFFFCA5A5, 0xFF6EE7B7, 0xFFFDE047, 0xFF93C5FD, 0xFFD8B4FE, 0xFF67E8F9, 0xFFFFFFFF
        ).map { Color(it) }
    }
}
