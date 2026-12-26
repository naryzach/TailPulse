package com.naryzach.tailpulse.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LaptopMac
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.naryzach.tailpulse.data.AuthType
import com.naryzach.tailpulse.data.ConnectionMode
import com.naryzach.tailpulse.data.ServerNode
import com.naryzach.tailpulse.data.ServerType
import com.naryzach.tailpulse.data.address
import com.naryzach.tailpulse.data.parseHostAddress
import com.naryzach.tailpulse.data.parsePort
import com.naryzach.tailpulse.data.sanitizeProxmoxToken
import com.naryzach.tailpulse.ui.AgentSetup
import com.naryzach.tailpulse.ui.components.FormField
import com.naryzach.tailpulse.ui.theme.AccentOrange
import com.naryzach.tailpulse.ui.theme.AccentPurple
import com.naryzach.tailpulse.ui.theme.AccentRed
import com.naryzach.tailpulse.ui.theme.AccentYellow
import com.naryzach.tailpulse.ui.theme.BgDark
import com.naryzach.tailpulse.ui.theme.PrimaryBlue
import com.naryzach.tailpulse.ui.theme.SecondaryTeal
import com.naryzach.tailpulse.ui.theme.SurfaceDark
import com.naryzach.tailpulse.ui.theme.SurfaceVariantDark
import com.naryzach.tailpulse.ui.theme.TextPrimary
import com.naryzach.tailpulse.ui.theme.TextSecondary

private val ConnectionMode.defaultPort: Int
    get() = when (this) {
        ConnectionMode.PROXMOX_API -> 8006
        ConnectionMode.DIRECT_SSH -> 22
        ConnectionMode.PULSE_AGENT -> AgentSetup.DEFAULT_PORT
    }

/**
 * Adds a server, or changes the saved [server]. A new one can start with a [suggestion].
 *
 * What was typed survives when Android closes the app in the background, for example while a token is copied from
 * another app. Passwords and tokens are not kept that way: a saved server then starts with its saved ones again.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddEditServerDialog(
    server: ServerNode?,
    suggestion: ServerNode?,
    otherServers: List<ServerNode>,
    onDismiss: () -> Unit,
    onSave: (ServerNode) -> Unit,
    onDelete: (ServerNode) -> Unit
) {
    val initial = server ?: suggestion ?: ServerNode(id = "", name = "", type = ServerType.PROXMOX, host = "")

    var name by rememberSaveable { mutableStateOf(initial.name) }
    var host by rememberSaveable { mutableStateOf(initial.host) }
    var type by rememberSaveable { mutableStateOf(initial.type) }
    var mode by rememberSaveable { mutableStateOf(initial.connectionMode) }
    var port by rememberSaveable { mutableStateOf(initial.port.toString()) }
    var nodeName by rememberSaveable { mutableStateOf(initial.pveNodeName) }
    var tokenUser by rememberSaveable { mutableStateOf(initial.tokenUser) }
    var tokenSecret by remember { mutableStateOf(initial.tokenSecret) }
    var password by remember { mutableStateOf(initial.pvePassword) }
    var allowSelfSigned by rememberSaveable { mutableStateOf(initial.allowSelfSignedSsl) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val parsedHost = parseHostAddress(host)
    // An address such as pve:8007 brings its port along.
    val parsedPort = parsedHost?.port ?: parsePort(port)
    val twin = otherServers.find { it.address.equals(parsedHost?.host, ignoreCase = true) && it.port == parsedPort }

    fun connectBy(newMode: ConnectionMode) {
        if (mode != newMode) {
            mode = newMode
            port = newMode.defaultPort.toString()
        }
    }

    fun save() {
        val address = parsedHost ?: return
        val isProxmoxApi = mode == ConnectionMode.PROXMOX_API
        val (user, secret) = if (isProxmoxApi) sanitizeProxmoxToken(tokenUser, tokenSecret) else tokenUser to tokenSecret
        onSave(
            initial.copy(
                name = name.trim().ifBlank { address.host },
                type = type,
                host = address.host,
                port = parsedPort ?: return,
                connectionMode = mode,
                authType = if (isProxmoxApi) AuthType.PROXMOX_TOKEN else AuthType.NONE,
                pveNodeName = nodeName.trim().ifBlank { "pve" },
                tokenUser = user,
                tokenSecret = secret,
                pvePassword = password,
                sshPrivateKey = "",
                sshPassword = "",
                allowSelfSignedSsl = allowSelfSigned
            )
        )
    }

    val (typeIcon, typeColor) = when (type) {
        ServerType.PROXMOX -> Icons.Default.Dns to AccentOrange
        ServerType.WINDOWS -> Icons.Default.Computer to PrimaryBlue
        ServerType.MACOS -> Icons.Default.LaptopMac to AccentPurple
        else -> Icons.Default.Terminal to SecondaryTeal
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(20.dp), color = SurfaceDark, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()).padding(22.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 16.dp)) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(typeColor.copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(imageVector = typeIcon, contentDescription = null, tint = typeColor, modifier = Modifier.size(20.dp))
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = if (server == null) "Add server" else "Edit server",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                }

                Label("SYSTEM")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)
                ) {
                    @Composable
                    fun TypeChip(chipType: ServerType, label: String, color: Color) = Chip(label, type == chipType, color) {
                        type = chipType
                        if (chipType == ServerType.PROXMOX) {
                            connectBy(ConnectionMode.PROXMOX_API)
                        } else if (mode == ConnectionMode.PROXMOX_API) {
                            connectBy(ConnectionMode.PULSE_AGENT)
                        }
                    }
                    TypeChip(ServerType.PROXMOX, "Proxmox VE", AccentOrange)
                    TypeChip(ServerType.WINDOWS, "Windows", PrimaryBlue)
                    TypeChip(ServerType.MACOS, "macOS", AccentPurple)
                    TypeChip(ServerType.LINUX, "Linux", SecondaryTeal)
                }

                FormField(label = "Name", value = name, onValueChange = { name = it }, placeholder = "My server")
                Spacer(modifier = Modifier.height(8.dp))
                FormField(
                    label = "Tailscale IP or name",
                    value = host,
                    onValueChange = { host = it },
                    placeholder = "100.64.0.10",
                    error = if (host.isNotBlank() && parsedHost == null) "This is not an IP address or a computer name." else null,
                    hint = twin?.let { "\"${it.name}\" has the same address." },
                    keyboardType = KeyboardType.Uri
                )
                Spacer(modifier = Modifier.height(8.dp))
                FormField(
                    label = "Port",
                    value = parsedHost?.port?.toString() ?: port,
                    onValueChange = {
                        host = parsedHost?.takeIf { address -> address.port != null }?.host ?: host
                        port = it
                    },
                    error = if (parsedPort == null) "A number from 1 to 65535" else null,
                    keyboardType = KeyboardType.Number
                )

                Spacer(modifier = Modifier.height(16.dp))
                Label("CONNECTION")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
                ) {
                    if (type == ServerType.PROXMOX) {
                        Chip("Proxmox API", mode == ConnectionMode.PROXMOX_API, AccentOrange) { connectBy(ConnectionMode.PROXMOX_API) }
                    } else {
                        Chip("TailPulse agent", mode == ConnectionMode.PULSE_AGENT, SecondaryTeal) { connectBy(ConnectionMode.PULSE_AGENT) }
                    }
                    Chip("Reachable or not", mode == ConnectionMode.DIRECT_SSH, PrimaryBlue) { connectBy(ConnectionMode.DIRECT_SSH) }
                }

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = SurfaceVariantDark)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        when (mode) {
                            ConnectionMode.PROXMOX_API -> {
                                FormField(
                                    label = "Node name",
                                    value = nodeName,
                                    onValueChange = { nodeName = it },
                                    placeholder = "pve",
                                    accent = AccentOrange
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                FormField(
                                    label = "Token ID",
                                    value = tokenUser,
                                    onValueChange = { input ->
                                        if ("=" in input) {
                                            val (user, secret) = sanitizeProxmoxToken(input, tokenSecret)
                                            tokenUser = user
                                            if (secret.isNotBlank()) tokenSecret = secret
                                        } else {
                                            tokenUser = input
                                        }
                                    },
                                    placeholder = "root@pam!tailpulse",
                                    accent = AccentOrange
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                FormField(
                                    label = "Token secret",
                                    value = tokenSecret,
                                    onValueChange = { input ->
                                        if ("=" in input) {
                                            val (user, secret) = sanitizeProxmoxToken(tokenUser, input)
                                            tokenUser = user
                                            tokenSecret = secret
                                        } else {
                                            tokenSecret = input
                                        }
                                    },
                                    accent = AccentOrange,
                                    isSecret = true
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                FormField(
                                    label = "Password (optional)",
                                    value = password,
                                    onValueChange = { password = it },
                                    hint = "Only for the terminal. It does not work with a token.",
                                    accent = AccentOrange,
                                    isSecret = true
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Note(
                                    "In Proxmox, create the token under Datacenter → Permissions → API Tokens, and turn off " +
                                            "\"Privilege Separation\". With it, the token may not read anything."
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                        Text(text = "Allow self-signed certificate", fontSize = 13.sp, color = TextPrimary)
                                        Text(
                                            text = "Proxmox has one unless you replaced it.",
                                            fontSize = 11.sp,
                                            lineHeight = 15.sp,
                                            color = TextSecondary
                                        )
                                    }
                                    Switch(
                                        checked = allowSelfSigned,
                                        onCheckedChange = { allowSelfSigned = it },
                                        colors = SwitchDefaults.colors(checkedTrackColor = AccentOrange)
                                    )
                                }
                            }

                            ConnectionMode.PULSE_AGENT -> Note(
                                "The agent is a small program on the other computer. After saving, open the server to see how to start it."
                            )

                            ConnectionMode.DIRECT_SSH -> {
                                Note("Checks whether the computer answers on the port above. 22 is SSH. There are no CPU, memory or disk numbers.")
                                if (initial.sshPrivateKey.isNotEmpty() || initial.sshPassword.isNotEmpty()) {
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Text(
                                        text = "An older version stored an SSH key or password here, but never used it. It is removed when you save.",
                                        fontSize = 12.sp,
                                        lineHeight = 17.sp,
                                        color = AccentYellow
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))
                Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                    TextButton(onClick = onDismiss) { Text("Cancel", color = TextSecondary) }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = ::save,
                        enabled = parsedHost != null && parsedPort != null,
                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue)
                    ) {
                        Text("Save")
                    }
                }
                if (server != null) {
                    TextButton(
                        onClick = { showDeleteConfirm = true },
                        colors = ButtonDefaults.textButtonColors(contentColor = AccentRed),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(imageVector = Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Delete server")
                    }
                }
            }
        }
    }

    if (showDeleteConfirm && server != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete ${server.name}?") },
            text = { Text("TailPulse forgets its address and its passwords. Nothing changes on the server itself.") },
            confirmButton = {
                Button(onClick = { onDelete(server) }, colors = ButtonDefaults.buttonColors(containerColor = AccentRed)) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun Label(text: String) {
    Text(
        text = text,
        fontSize = 11.sp,
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Bold,
        color = TextSecondary,
        modifier = Modifier.padding(bottom = 4.dp)
    )
}

@Composable
private fun Chip(label: String, isSelected: Boolean, color: Color, onClick: () -> Unit) {
    FilterChip(
        selected = isSelected,
        onClick = onClick,
        label = { Text(label, fontSize = 12.sp) },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = color.copy(alpha = 0.25f),
            selectedLabelColor = color
        )
    )
}

@Composable
private fun Note(text: String) {
    Row(
        verticalAlignment = Alignment.Top,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(BgDark)
            .padding(10.dp)
    ) {
        Icon(imageVector = Icons.Default.Info, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Text(text = text, fontSize = 12.sp, lineHeight = 17.sp, color = TextSecondary)
    }
}
