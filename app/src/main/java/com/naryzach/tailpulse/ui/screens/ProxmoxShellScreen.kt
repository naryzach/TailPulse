package com.naryzach.tailpulse.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.naryzach.tailpulse.data.PveAuthTicket
import com.naryzach.tailpulse.data.PveShellTarget
import com.naryzach.tailpulse.data.ServerNode
import com.naryzach.tailpulse.network.ProxmoxService
import com.naryzach.tailpulse.network.ProxmoxShellClient
import com.naryzach.tailpulse.network.ShellConnectionState
import com.naryzach.tailpulse.ui.components.FormField
import com.naryzach.tailpulse.ui.components.copyToClipboard
import com.naryzach.tailpulse.ui.theme.AccentOrange
import com.naryzach.tailpulse.ui.theme.AccentRed
import com.naryzach.tailpulse.ui.theme.AccentYellow
import com.naryzach.tailpulse.ui.theme.BgDark
import com.naryzach.tailpulse.ui.theme.BorderDark
import com.naryzach.tailpulse.ui.theme.PrimaryBlue
import com.naryzach.tailpulse.ui.theme.SecondaryTeal
import com.naryzach.tailpulse.ui.theme.SurfaceDark
import com.naryzach.tailpulse.ui.theme.SurfaceVariantDark
import com.naryzach.tailpulse.ui.theme.TextMuted
import com.naryzach.tailpulse.ui.theme.TextPrimary
import com.naryzach.tailpulse.ui.theme.TextSecondary
import kotlinx.coroutines.launch

private val TerminalCanvasBg = Color(0xFF070B12)
private val TerminalTextDefault = Color(0xFFE2E8F0)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProxmoxShellScreen(
    server: ServerNode,
    target: PveShellTarget,
    proxmoxService: ProxmoxService,
    cachedTicket: PveAuthTicket?,
    onTicketAcquired: (PveAuthTicket) -> Unit,
    onClearCachedTicket: () -> Unit,
    onSavePassword: (String) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    val shellClient = remember(server.id, target) { ProxmoxShellClient(proxmoxService) }
    val connectionState by shellClient.state.collectAsState()
    val shellError by shellClient.errorMessage.collectAsState()
    val terminalOutput by shellClient.terminalOutput.collectAsState()

    val defaultUsername = remember(server.tokenUser) {
        val base = server.tokenUser.substringBefore("!").trim()
        when {
            base.contains("@") -> base
            base.isNotBlank() -> "$base@pam"
            else -> "root@pam"
        }
    }

    var username by remember { mutableStateOf(defaultUsername) }
    var password by remember { mutableStateOf(server.pvePassword) }
    var otpCode by remember { mutableStateOf("") }
    var rememberPassword by remember { mutableStateOf(server.pvePassword.isNotBlank()) }
    var isAuthenticating by remember { mutableStateOf(false) }
    var authError by remember { mutableStateOf<String?>(null) }
    var needsLogin by remember { mutableStateOf(cachedTicket == null && server.pvePassword.isBlank()) }
    var activeTicket by remember { mutableStateOf(cachedTicket) }

    var commandInput by remember { mutableStateOf("") }
    var terminalFontSize by remember { mutableFloatStateOf(12f) }
    val terminalScrollState = rememberScrollState()
    var followsOutput by remember { mutableStateOf(true) }
    val isRememberable = username.trim() == defaultUsername // The password is saved for this user.

    fun startLoginAndConnect(user: String, pass: String, otp: String?, persistPass: Boolean) {
        coroutineScope.launch {
            isAuthenticating = true
            authError = null
            val res = proxmoxService.createAuthTicket(server, user, pass, otp)
            isAuthenticating = false
            if (res.isSuccess) {
                val ticket = res.getOrThrow()
                activeTicket = ticket
                onTicketAcquired(ticket)
                val saved = if (persistPass && user.trim() == defaultUsername) pass else ""
                if (saved != server.pvePassword) {
                    onSavePassword(saved)
                }
                needsLogin = false
                shellClient.connectWithTicket(server, ticket, target)
            } else {
                authError = res.exceptionOrNull()?.message ?: "The sign-in failed."
                needsLogin = true
            }
        }
    }

    // Auto-connect if we have a cached ticket or saved password
    LaunchedEffect(server.id, target) {
        val existingTicket = cachedTicket
        if (existingTicket != null) {
            activeTicket = existingTicket
            needsLogin = false
            shellClient.connectWithTicket(server, existingTicket, target)
        } else if (server.pvePassword.isNotBlank()) {
            startLoginAndConnect(defaultUsername, server.pvePassword, null, persistPass = true)
        }
    }

    // New output stays in view, unless the user has scrolled up to read.
    LaunchedEffect(terminalScrollState) {
        launch {
            terminalScrollState.interactionSource.interactions.collect { if (it is DragInteraction.Start) followsOutput = false }
        }
        launch {
            snapshotFlow { !terminalScrollState.isScrollInProgress && terminalScrollState.value >= terminalScrollState.maxValue - 24 }
                .collect { isAtEnd -> if (isAtEnd) followsOutput = true }
        }
        snapshotFlow { terminalScrollState.maxValue }.collect { if (followsOutput) terminalScrollState.scrollTo(it) }
    }

    fun send(command: String) {
        followsOutput = true
        shellClient.sendCommandLine(command)
    }

    // Cleanly close WebSocket when leaving screen
    DisposableEffect(shellClient) {
        onDispose {
            shellClient.destroy()
        }
    }

    val statusColor = when (connectionState) {
        ShellConnectionState.CONNECTED -> SecondaryTeal
        ShellConnectionState.CONNECTING -> AccentYellow
        ShellConnectionState.ERROR -> AccentRed
        else -> TextMuted
    }
    val statusLabel = when {
        isAuthenticating -> "SIGNING IN"
        needsLogin -> "SIGN-IN NEEDED"
        connectionState == ShellConnectionState.CONNECTED -> "CONNECTED"
        connectionState == ShellConnectionState.CONNECTING -> "CONNECTING"
        connectionState == ShellConnectionState.DISCONNECTED -> "DISCONNECTED"
        connectionState == ShellConnectionState.ERROR -> "ERROR"
        else -> "READY"
    }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = target.displayTitle,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(statusColor)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = statusLabel,
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                                color = statusColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = {
                        shellClient.disconnect()
                        onBack()
                    }) {
                        Icon(
                            imageVector = Icons.Default.ArrowBack,
                            contentDescription = "Back",
                            tint = TextPrimary
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            terminalFontSize = when (terminalFontSize) {
                                10.5f -> 12f
                                12f -> 14f
                                else -> 10.5f
                            }
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Default.TextFields,
                            contentDescription = "Text size",
                            tint = TextSecondary,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    IconButton(
                        onClick = {
                            if (terminalOutput.text.isNotBlank()) copyToClipboard(context, terminalOutput.text)
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Default.ContentCopy,
                            contentDescription = "Copy output",
                            tint = TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = {
                            val ticket = activeTicket
                            if (ticket != null) {
                                shellClient.connectWithTicket(server, ticket, target)
                            } else {
                                needsLogin = true
                            }
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Reconnect",
                            tint = PrimaryBlue,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = BgDark)
            )
        },
        containerColor = TerminalCanvasBg
    ) { padding ->
        if (needsLogin) {
            // Proxmox PAM / Ticket Login Prompt
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .consumeWindowInsets(padding)
                    .imePadding()
                    .background(BgDark)
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                contentAlignment = Alignment.TopCenter
            ) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = SurfaceDark)
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(AccentOrange.copy(alpha = 0.2f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Terminal,
                                    contentDescription = null,
                                    tint = AccentOrange,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = "Sign in for the terminal",
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TextPrimary
                                )
                                Text(
                                    text = target.displaySubtitle,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = TextSecondary
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Text(
                            text = "Proxmox opens a terminal only for a user with a password, not for an API token.",
                            fontSize = 12.sp,
                            lineHeight = 18.sp,
                            color = TextSecondary
                        )

                        if (authError != null) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(AccentRed.copy(alpha = 0.15f))
                                    .padding(10.dp)
                            ) {
                                Text(
                                    text = authError ?: "",
                                    fontSize = 12.sp,
                                    color = AccentRed
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        fun signIn() {
                            if (username.isNotBlank() && password.isNotBlank() && !isAuthenticating) {
                                startLoginAndConnect(username, password, otpCode, rememberPassword)
                            }
                        }
                        FormField(
                            label = "User",
                            value = username,
                            onValueChange = { username = it },
                            placeholder = "root@pam",
                            accent = AccentOrange
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        FormField(
                            label = "Password",
                            value = password,
                            onValueChange = { password = it },
                            accent = AccentOrange,
                            isSecret = true
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        FormField(
                            label = "Code (optional)",
                            value = otpCode,
                            onValueChange = { otpCode = it },
                            hint = "Only for two-step sign-in",
                            accent = AccentOrange,
                            keyboardType = KeyboardType.Number,
                            onDone = ::signIn
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(text = "Remember the password", fontSize = 13.sp, color = TextPrimary)
                                Text(
                                    text = if (isRememberable) "Encrypted on this phone" else "Only for $defaultUsername",
                                    fontSize = 11.sp,
                                    color = TextMuted
                                )
                            }
                            Switch(
                                checked = rememberPassword && isRememberable,
                                onCheckedChange = { rememberPassword = it },
                                enabled = isRememberable,
                                colors = SwitchDefaults.colors(checkedTrackColor = AccentOrange)
                            )
                        }

                        Spacer(modifier = Modifier.height(18.dp))

                        Button(
                            onClick = ::signIn,
                            enabled = username.isNotBlank() && password.isNotBlank() && !isAuthenticating,
                            colors = ButtonDefaults.buttonColors(containerColor = AccentOrange),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(vertical = 12.dp)
                        ) {
                            if (isAuthenticating) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = TextPrimary,
                                    strokeWidth = 2.dp
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Signing in…", fontWeight = FontWeight.SemiBold)
                            } else {
                                Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Open the terminal", fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        } else {
            // Interactive Terminal Canvas + Controls
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .consumeWindowInsets(padding)
                    .imePadding()
            ) {
                // Error / Re-Auth banner if something failed
                if (connectionState == ShellConnectionState.ERROR || connectionState == ShellConnectionState.DISCONNECTED) {
                    val color = if (connectionState == ShellConnectionState.ERROR) AccentRed else AccentYellow
                    Surface(
                        color = color.copy(alpha = 0.16f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                            Text(
                                text = shellError ?: "The terminal was closed.",
                                fontSize = 12.sp,
                                lineHeight = 17.sp,
                                color = color
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        val ticket = activeTicket
                                        if (ticket != null) {
                                            shellClient.connectWithTicket(server, ticket, target)
                                        } else {
                                            needsLogin = true
                                        }
                                    },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                                ) {
                                    Text("Reconnect", fontSize = 11.sp, color = TextPrimary)
                                }
                                OutlinedButton(
                                    onClick = {
                                        onClearCachedTicket()
                                        activeTicket = null
                                        needsLogin = true
                                    },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                                ) {
                                    Text("Sign in again", fontSize = 11.sp, color = AccentOrange)
                                }
                            }
                        }
                    }
                }

                val terminalStyle = TextStyle(
                    fontFamily = FontFamily.Monospace,
                    fontSize = terminalFontSize.sp,
                    lineHeight = (terminalFontSize * 1.35f).sp,
                    color = TerminalTextDefault
                )
                val tenCharacters = rememberTextMeasurer().measure("0".repeat(10), terminalStyle).size
                BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth().background(TerminalCanvasBg)) {
                    val space = with(LocalDensity.current) { (maxWidth - 20.dp).toPx() to (maxHeight - 16.dp).toPx() }
                    val columns = (space.first * 10 / tenCharacters.width).toInt()
                    val rows = (space.second / tenCharacters.height).toInt()
                    LaunchedEffect(columns, rows) { shellClient.resize(columns, rows) }

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(terminalScrollState)
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        if (terminalOutput.text.isEmpty() && (connectionState == ShellConnectionState.CONNECTING || isAuthenticating)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(8.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    color = SecondaryTeal,
                                    strokeWidth = 2.dp
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = "Opening the terminal…",
                                    fontSize = 12.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = SecondaryTeal
                                )
                            }
                        } else {
                            SelectionContainer {
                                Text(
                                    text = terminalOutput,
                                    style = terminalStyle,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(SurfaceDark)
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ShellQuickKeyChip("Ctrl+C", AccentRed) { shellClient.sendInput("\u0003") }
                    ShellQuickKeyChip("Tab", PrimaryBlue) { shellClient.sendInput("\t") }
                    ShellQuickKeyChip("Esc", TextPrimary) { shellClient.sendInput("\u001b") }
                    ShellQuickKeyChip("↑", TextPrimary) { shellClient.sendInput("\u001b[A") }
                    ShellQuickKeyChip("↓", TextPrimary) { shellClient.sendInput("\u001b[B") }
                    ShellQuickKeyChip("←", TextPrimary) { shellClient.sendInput("\u001b[D") }
                    ShellQuickKeyChip("→", TextPrimary) { shellClient.sendInput("\u001b[C") }
                    ShellQuickKeyChip("Ctrl+L", SecondaryTeal) { shellClient.sendInput("\u000c") }
                    ShellQuickKeyChip("Ctrl+D", AccentOrange) { shellClient.sendInput("\u0004") }
                    ShellQuickKeyChip("Clear", TextSecondary) { shellClient.clearScreenBuffer() }
                }

                // Command Input Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(BgDark)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = commandInput,
                        onValueChange = { commandInput = it },
                        placeholder = {
                            Text(
                                text = if (connectionState == ShellConnectionState.CONNECTED) "Command" else "Not connected",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 13.sp,
                                color = TextMuted
                            )
                        },
                        singleLine = true,
                        enabled = connectionState == ShellConnectionState.CONNECTED,
                        textStyle = TextStyle(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 13.sp,
                            color = TextPrimary
                        ),
                        keyboardOptions = KeyboardOptions(
                            imeAction = ImeAction.Send,
                            autoCorrectEnabled = false
                        ),
                        keyboardActions = KeyboardActions(
                            onSend = {
                                send(commandInput)
                                commandInput = ""
                            }
                        ),
                        modifier = Modifier.weight(1f),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = SecondaryTeal,
                            unfocusedBorderColor = BorderDark,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                            focusedContainerColor = SurfaceDark,
                            unfocusedContainerColor = SurfaceDark
                        )
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            send(commandInput)
                            commandInput = ""
                        },
                        enabled = connectionState == ShellConnectionState.CONNECTED,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = SecondaryTeal),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Send,
                            contentDescription = "Send",
                            modifier = Modifier.size(18.dp),
                            tint = Color(0xFF04130D)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ShellQuickKeyChip(
    label: String,
    tint: Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(SurfaceVariantDark)
            .clickable(onClick = onClick)
            .defaultMinSize(minWidth = 44.dp, minHeight = 40.dp)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.SemiBold,
            color = tint
        )
    }
}
