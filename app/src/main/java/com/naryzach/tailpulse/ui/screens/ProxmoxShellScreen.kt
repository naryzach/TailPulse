package com.naryzach.tailpulse.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.naryzach.tailpulse.data.PveAuthTicket
import com.naryzach.tailpulse.data.PveShellTarget
import com.naryzach.tailpulse.data.ServerNode
import com.naryzach.tailpulse.network.ProxmoxService
import com.naryzach.tailpulse.network.ProxmoxShellClient
import com.naryzach.tailpulse.network.ShellConnectionState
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
    val rawPlainText by shellClient.rawPlainText.collectAsState()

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
    var showPassword by remember { mutableStateOf(false) }
    var rememberPassword by remember { mutableStateOf(server.pvePassword.isNotBlank()) }
    var isAuthenticating by remember { mutableStateOf(false) }
    var authError by remember { mutableStateOf<String?>(null) }
    var needsLogin by remember { mutableStateOf(cachedTicket == null && server.pvePassword.isBlank()) }
    var activeTicket by remember { mutableStateOf(cachedTicket) }

    var commandInput by remember { mutableStateOf("") }
    var terminalFontSize by remember { mutableFloatStateOf(12f) }
    val terminalScrollState = rememberScrollState()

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
                if (persistPass && pass.isNotBlank()) {
                    onSavePassword(pass)
                }
                needsLogin = false
                shellClient.connectWithTicket(server, ticket, target)
            } else {
                authError = res.exceptionOrNull()?.localizedMessage ?: "Authentication failed"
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
            startLoginAndConnect(defaultUsername, server.pvePassword, null, persistPass = false)
        }
    }

    // Auto-scroll to bottom when new terminal output arrives
    LaunchedEffect(terminalOutput.text.length) {
        terminalScrollState.animateScrollTo(terminalScrollState.maxValue)
    }

    // Cleanly close WebSocket when leaving screen
    DisposableEffect(shellClient) {
        onDispose {
            shellClient.destroy()
        }
    }

    val statusColor = when (connectionState) {
        ShellConnectionState.CONNECTED -> SecondaryTeal
        ShellConnectionState.CONNECTING, ShellConnectionState.AUTHENTICATING -> AccentYellow
        ShellConnectionState.ERROR -> AccentRed
        else -> TextMuted
    }
    val statusLabel = when {
        isAuthenticating -> "AUTHENTICATING..."
        needsLogin -> "SIGN IN REQUIRED"
        connectionState == ShellConnectionState.CONNECTED -> "CONNECTED"
        connectionState == ShellConnectionState.CONNECTING -> "CONNECTING..."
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
                                text = "$statusLabel • ${server.host}",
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
                        },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.TextFields,
                            contentDescription = "Cycle Font Size",
                            tint = TextSecondary,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    IconButton(
                        onClick = {
                            if (rawPlainText.isNotBlank()) {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                clipboard.setPrimaryClip(ClipData.newPlainText("Proxmox Shell Output", rawPlainText))
                                Toast.makeText(context, "Terminal output copied", Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ContentCopy,
                            contentDescription = "Copy Output",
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
                        },
                        modifier = Modifier.size(36.dp)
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
                    .background(BgDark)
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp)
                    .imePadding(),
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
                                    text = "Proxmox Shell Sign-In",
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
                            text = "Proxmox VE requires a PAM user ticket (API tokens are blocked from termproxy by Proxmox). Connects natively over HTTPS port ${server.port} — no SSH port required.",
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

                        OutlinedTextField(
                            value = username,
                            onValueChange = { username = it },
                            label = { Text("Proxmox Username") },
                            placeholder = { Text("root@pam") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = AccentOrange,
                                unfocusedBorderColor = BorderDark,
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary
                            )
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it },
                            label = { Text("Password") },
                            singleLine = true,
                            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(onClick = { showPassword = !showPassword }) {
                                    Icon(
                                        imageVector = if (showPassword) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                        contentDescription = null,
                                        tint = TextSecondary
                                    )
                                }
                            },
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Password,
                                imeAction = ImeAction.Done
                            ),
                            keyboardActions = KeyboardActions(
                                onDone = {
                                    if (password.isNotBlank() && !isAuthenticating) {
                                        startLoginAndConnect(username, password, otpCode.ifBlank { null }, rememberPassword)
                                    }
                                }
                            ),
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = AccentOrange,
                                unfocusedBorderColor = BorderDark,
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary
                            )
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        OutlinedTextField(
                            value = otpCode,
                            onValueChange = { otpCode = it },
                            label = { Text("2FA / OTP Code (Optional)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = PrimaryBlue,
                                unfocusedBorderColor = BorderDark,
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary
                            )
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(text = "Remember password for shell", fontSize = 13.sp, color = TextPrimary)
                                Text(
                                    text = "Stored locally for one-tap terminal access",
                                    fontSize = 11.sp,
                                    color = TextMuted
                                )
                            }
                            Switch(
                                checked = rememberPassword,
                                onCheckedChange = { rememberPassword = it },
                                colors = SwitchDefaults.colors(checkedThumbColor = AccentOrange)
                            )
                        }

                        Spacer(modifier = Modifier.height(18.dp))

                        Button(
                            onClick = {
                                startLoginAndConnect(username, password, otpCode.ifBlank { null }, rememberPassword)
                            },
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
                                Text("Authenticating...", fontWeight = FontWeight.SemiBold)
                            } else {
                                Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Open Interactive Shell", fontWeight = FontWeight.SemiBold)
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
                    .imePadding()
                    .navigationBarsPadding()
            ) {
                // Error / Re-Auth banner if something failed
                if (connectionState == ShellConnectionState.ERROR && shellError != null) {
                    Surface(
                        color = AccentRed.copy(alpha = 0.16f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                            Text(
                                text = shellError ?: "Shell error",
                                fontSize = 12.sp,
                                fontFamily = FontFamily.Monospace,
                                color = AccentRed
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
                                    Text("Retry", fontSize = 11.sp, color = TextPrimary)
                                }
                                OutlinedButton(
                                    onClick = {
                                        onClearCachedTicket()
                                        activeTicket = null
                                        needsLogin = true
                                    },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                                ) {
                                    Text("Re-Sign In", fontSize = 11.sp, color = AccentOrange)
                                }
                            }
                        }
                    }
                }

                // Scrollable Terminal Output Area
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(TerminalCanvasBg)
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
                                text = "Opening Proxmox terminal session on ${target.displayTitle}...",
                                fontSize = 12.sp,
                                fontFamily = FontFamily.Monospace,
                                color = SecondaryTeal
                            )
                        }
                    } else {
                        SelectionContainer {
                            Text(
                                text = terminalOutput,
                                style = TextStyle(
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = terminalFontSize.sp,
                                    lineHeight = (terminalFontSize * 1.35f).sp,
                                    color = TerminalTextDefault
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                // Quick-Key Toolbar (Mobile Terminal Ergonomics)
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
                                text = if (connectionState == ShellConnectionState.CONNECTED) "Enter command..." else "Not connected",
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
                                shellClient.sendCommandLine(commandInput)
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
                            shellClient.sendCommandLine(commandInput)
                            commandInput = ""
                        },
                        enabled = connectionState == ShellConnectionState.CONNECTED,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = SecondaryTeal),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Send,
                            contentDescription = "Send Command",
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
            .padding(horizontal = 10.dp, vertical = 6.dp),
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
