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
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString

enum class ShellConnectionState {
    IDLE,
    AUTHENTICATING,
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

    private val _rawPlainText = MutableStateFlow("")
    val rawPlainText: StateFlow<String> = _rawPlainText.asStateFlow()

    private var webSocket: WebSocket? = null
    private var keepAliveJob: Job? = null
    private var handshakeComplete = false
    private val terminalBuffer = AnsiTerminalBuffer(maxLines = 450)
    private val bufferLock = Any()

    fun connectWithTicket(
        server: ServerNode,
        authTicket: PveAuthTicket,
        target: PveShellTarget,
        cols: Int = 80,
        rows: Int = 28
    ) {
        disconnectInternal(resetOutput = false)
        _errorMessage.value = null
        _state.value = ShellConnectionState.CONNECTING

        scope.launch {
            val proxyRes = proxmoxService.createTermProxy(server, authTicket, target)
            if (proxyRes.isFailure) {
                val err = proxyRes.exceptionOrNull()?.localizedMessage ?: "Failed to create terminal proxy"
                _errorMessage.value = err
                _state.value = ShellConnectionState.ERROR
                return@launch
            }

            val proxy = proxyRes.getOrThrow()
            val wsRequest = proxmoxService.buildTermWebSocketRequest(server, authTicket, target, proxy)
            val wsClient = NetworkClientFactory.getWebSocketClient(server.allowSelfSignedSsl)

            handshakeComplete = false
            val handshakeUser = proxy.user.ifBlank { authTicket.username }
            val handshakePayload = "$handshakeUser:${proxy.ticket}\n"

            webSocket = wsClient.newWebSocket(wsRequest, object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    // Proxmox termproxy requires "user:ticket\n" as first message
                    webSocket.send(handshakePayload)
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    handleIncomingData(webSocket, text, cols, rows)
                }

                override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                    val decoded = bytes.utf8()
                    handleIncomingData(webSocket, decoded, cols, rows)
                }

                override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                    webSocket.close(1000, null)
                    stopKeepAlive()
                    if (_state.value != ShellConnectionState.ERROR) {
                        _state.value = ShellConnectionState.DISCONNECTED
                    }
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    stopKeepAlive()
                    if (_state.value != ShellConnectionState.ERROR) {
                        _state.value = ShellConnectionState.DISCONNECTED
                    }
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    stopKeepAlive()
                    val respInfo = response?.let { " (HTTP ${it.code})" }.orEmpty()
                    _errorMessage.value = "${t.localizedMessage ?: "WebSocket connection failed"}$respInfo"
                    _state.value = ShellConnectionState.ERROR
                }
            })
        }
    }

    private fun handleIncomingData(ws: WebSocket, data: String, cols: Int, rows: Int) {
        if (!handshakeComplete) {
            if (data.startsWith("OK")) {
                handshakeComplete = true
                _state.value = ShellConnectionState.CONNECTED
                // Send terminal dimensions: "1:COLS:ROWS:"
                ws.send("1:$cols:$rows:")
                startKeepAlive(ws)

                val remainder = data.removePrefix("OK")
                if (remainder.isNotEmpty()) {
                    appendToBuffer(remainder)
                }
                return
            } else {
                // Unexpected auth response
                _errorMessage.value = "Proxmox terminal handshake rejected: ${data.take(120)}"
                _state.value = ShellConnectionState.ERROR
                ws.close(1008, "Handshake failed")
                return
            }
        }

        appendToBuffer(data)
    }

    private fun appendToBuffer(chunk: String) {
        synchronized(bufferLock) {
            terminalBuffer.append(chunk)
            _terminalOutput.value = terminalBuffer.toAnnotatedString()
            _rawPlainText.value = terminalBuffer.toPlainText()
        }
    }

    private fun startKeepAlive(ws: WebSocket) {
        stopKeepAlive()
        keepAliveJob = scope.launch {
            while (isActive) {
                delay(25_000L)
                // Proxmox pve-xtermjs keepalive ping frame is literal "2"
                ws.send("2")
            }
        }
    }

    private fun stopKeepAlive() {
        keepAliveJob?.cancel()
        keepAliveJob = null
    }

    fun sendInput(input: String) {
        val ws = webSocket ?: return
        if (!handshakeComplete || _state.value != ShellConnectionState.CONNECTED) return
        val byteLen = input.toByteArray(Charsets.UTF_8).size
        // Proxmox pve-xtermjs stdin frame: "0:<byte_length>:<data>"
        ws.send("0:$byteLen:$input")
    }

    fun sendCommandLine(command: String) {
        sendInput("$command\r")
    }

    fun sendResize(cols: Int, rows: Int) {
        val ws = webSocket ?: return
        if (!handshakeComplete || _state.value != ShellConnectionState.CONNECTED) return
        ws.send("1:$cols:$rows:")
    }

    fun clearScreenBuffer() {
        synchronized(bufferLock) {
            terminalBuffer.clear()
            _terminalOutput.value = AnnotatedString("")
            _rawPlainText.value = ""
        }
    }

    private fun disconnectInternal(resetOutput: Boolean) {
        stopKeepAlive()
        handshakeComplete = false
        webSocket?.close(1000, "Client closed")
        webSocket = null
        if (resetOutput) {
            clearScreenBuffer()
        }
    }

    fun disconnect() {
        disconnectInternal(resetOutput = false)
        _state.value = ShellConnectionState.DISCONNECTED
    }

    fun destroy() {
        disconnectInternal(resetOutput = false)
        scope.cancel()
    }
}

/**
 * Lightweight ANSI/VT100 terminal output parser & line buffer for rendering Proxmox PTY streams
 * cleanly inside Jetpack Compose. Supports SGR colors, bold, CR/LF, backspace, OSC stripping,
 * and erase-display/erase-line control sequences.
 */
class AnsiTerminalBuffer(private val maxLines: Int = 450) {

    private data class StyledChar(
        val ch: Char,
        val fgColor: Color?,
        val bold: Boolean
    )

    private val lines = ArrayDeque<MutableList<StyledChar>>()
    private var currentLine = mutableListOf<StyledChar>()
    private var cursorCol = 0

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
            '\n' -> {
                lines.addLast(currentLine)
                if (lines.size > maxLines) {
                    lines.removeFirst()
                }
                currentLine = mutableListOf()
                cursorCol = 0
            }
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

    private fun putChar(ch: Char) {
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
                if (mode == 2 || mode == 3) {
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
            'G' -> {
                val col = (params.toIntOrNull() ?: 1) - 1
                cursorCol = col.coerceAtLeast(0)
            }
            'C' -> {
                val n = params.toIntOrNull() ?: 1
                cursorCol += n
            }
            'D' -> {
                val n = params.toIntOrNull() ?: 1
                cursorCol = (cursorCol - n).coerceAtLeast(0)
            }
            'P' -> {
                val n = params.toIntOrNull() ?: 1
                repeat(n) {
                    if (cursorCol < currentLine.size) {
                        currentLine.removeAt(cursorCol)
                    }
                }
            }
        }
    }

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
                30 -> currentFg = Color(0xFF64748B) // black/muted gray for dark bg
                31 -> currentFg = Color(0xFFF87171) // red
                32 -> currentFg = Color(0xFF34D399) // green
                33 -> currentFg = Color(0xFFFBBF24) // yellow
                34 -> currentFg = Color(0xFF60A5FA) // blue
                35 -> currentFg = Color(0xFFC084FC) // magenta
                36 -> currentFg = Color(0xFF22D3EE) // cyan
                37 -> currentFg = Color(0xFFE2E8F0) // white
                39 -> currentFg = null              // default fg
                90 -> currentFg = Color(0xFF94A3B8) // bright black
                91 -> currentFg = Color(0xFFFCA5A5) // bright red
                92 -> currentFg = Color(0xFF6EE7B7) // bright green
                93 -> currentFg = Color(0xFFFDE047) // bright yellow
                94 -> currentFg = Color(0xFF93C5FD) // bright blue
                95 -> currentFg = Color(0xFFD8B4FE) // bright magenta
                96 -> currentFg = Color(0xFF67E8F9) // bright cyan
                97 -> currentFg = Color(0xFFFFFFFF) // bright white
                38 -> {
                    // 256-color or truecolor foreground: skip extra params gracefully
                    if (i + 2 < codes.size && codes[i + 1] == 5) {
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
}
