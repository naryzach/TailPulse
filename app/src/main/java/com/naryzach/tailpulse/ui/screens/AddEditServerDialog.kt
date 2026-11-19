package com.naryzach.tailpulse.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.LaptopMac
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import com.naryzach.tailpulse.data.sanitizeProxmoxToken
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.naryzach.tailpulse.data.AuthType
import com.naryzach.tailpulse.data.ConnectionMode
import com.naryzach.tailpulse.data.ServerNode
import com.naryzach.tailpulse.data.ServerType
import com.naryzach.tailpulse.ui.theme.AccentOrange
import com.naryzach.tailpulse.ui.theme.AccentPurple
import com.naryzach.tailpulse.ui.theme.AccentRed
import com.naryzach.tailpulse.ui.theme.BgDark
import com.naryzach.tailpulse.ui.theme.BorderDark
import com.naryzach.tailpulse.ui.theme.PrimaryBlue
import com.naryzach.tailpulse.ui.theme.SecondaryTeal
import com.naryzach.tailpulse.ui.theme.SurfaceDark
import com.naryzach.tailpulse.ui.theme.SurfaceVariantDark
import com.naryzach.tailpulse.ui.theme.TextMuted
import com.naryzach.tailpulse.ui.theme.TextPrimary
import com.naryzach.tailpulse.ui.theme.TextSecondary
import java.util.UUID

@Composable
fun AddEditServerDialog(
    initialServer: ServerNode? = null,
    onDismiss: () -> Unit,
    onSave: (ServerNode) -> Unit,
    onDelete: ((ServerNode) -> Unit)? = null
) {
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf(initialServer?.name ?: "") }
    var host by remember { mutableStateOf(initialServer?.host ?: "") }
    var serverType by remember { mutableStateOf(initialServer?.type ?: ServerType.PROXMOX) }
    var connectionMode by remember { mutableStateOf(initialServer?.connectionMode ?: ConnectionMode.PROXMOX_API) }
    var authType by remember { mutableStateOf(initialServer?.authType ?: AuthType.PROXMOX_TOKEN) }

    var portText by remember {
        mutableStateOf(
            initialServer?.port?.toString() ?: when (serverType) {
                ServerType.PROXMOX -> if (connectionMode == ConnectionMode.DIRECT_SSH) "22" else "8006"
                ServerType.WINDOWS -> if (connectionMode == ConnectionMode.DIRECT_SSH) "22" else "9190"
                ServerType.MACOS, ServerType.LINUX -> if (connectionMode == ConnectionMode.DIRECT_SSH) "22" else "9190"
                ServerType.GENERIC_HOST -> "9190"
            }
        )
    }

    // Proxmox REST API fields
    var pveNodeName by remember { mutableStateOf(initialServer?.pveNodeName ?: "pve") }
    var tokenUser by remember { mutableStateOf(initialServer?.tokenUser ?: "root@pam!tailpulse") }
    var tokenSecret by remember { mutableStateOf(initialServer?.tokenSecret ?: "") }
    var pvePassword by remember { mutableStateOf(initialServer?.pvePassword ?: "") }
    var showPvePassword by remember { mutableStateOf(false) }

    // SSH fields
    var sshUser by remember {
        mutableStateOf(
            initialServer?.sshUser?.ifBlank {
                if (serverType == ServerType.PROXMOX) "root" else "user"
            } ?: if (serverType == ServerType.PROXMOX) "root" else "user"
        )
    }
    var sshPortText by remember { mutableStateOf(initialServer?.sshPort?.toString() ?: "22") }
    var sshPrivateKey by remember { mutableStateOf(initialServer?.sshPrivateKey ?: "") }
    var sshPassword by remember { mutableStateOf(initialServer?.sshPassword ?: "") }
    var showPassword by remember { mutableStateOf(false) }

    var allowSelfSignedSsl by remember { mutableStateOf(initialServer?.allowSelfSignedSsl ?: true) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = SurfaceDark,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .padding(22.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                // Dialog Title
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(bottom = 16.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(
                                when (serverType) {
                                    ServerType.PROXMOX -> AccentOrange.copy(alpha = 0.2f)
                                    ServerType.WINDOWS -> PrimaryBlue.copy(alpha = 0.2f)
                                    ServerType.MACOS -> AccentPurple.copy(alpha = 0.2f)
                                    else -> SecondaryTeal.copy(alpha = 0.2f)
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = when (serverType) {
                                ServerType.PROXMOX -> Icons.Default.Dns
                                ServerType.WINDOWS -> Icons.Default.Computer
                                ServerType.MACOS -> Icons.Default.LaptopMac
                                else -> Icons.Default.Terminal
                            },
                            contentDescription = null,
                            tint = when (serverType) {
                                ServerType.PROXMOX -> AccentOrange
                                ServerType.WINDOWS -> PrimaryBlue
                                ServerType.MACOS -> AccentPurple
                                else -> SecondaryTeal
                            },
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = if (initialServer == null) "Configure Node" else "Edit Node",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                        Text(
                            text = if (host.isNotBlank()) host else "Set host and authentication credentials",
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            color = TextSecondary
                        )
                    }
                }

                // 1. Device Type Selector
                Text(
                    text = "TARGET SYSTEM",
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    color = TextSecondary,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(bottom = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = serverType == ServerType.PROXMOX,
                        onClick = {
                            serverType = ServerType.PROXMOX
                            connectionMode = ConnectionMode.PROXMOX_API
                            authType = AuthType.PROXMOX_TOKEN
                            portText = "8006"
                            if (name.isBlank()) name = "Proxmox PVE"
                        },
                        label = { Text("Proxmox VE", fontSize = 12.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = AccentOrange.copy(alpha = 0.25f),
                            selectedLabelColor = AccentOrange
                        )
                    )
                    FilterChip(
                        selected = serverType == ServerType.WINDOWS,
                        onClick = {
                            serverType = ServerType.WINDOWS
                            connectionMode = ConnectionMode.PULSE_AGENT
                            authType = AuthType.NONE
                            portText = "9190"
                            if (name.isBlank()) name = "Windows PC"
                        },
                        label = { Text("Windows", fontSize = 12.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = PrimaryBlue.copy(alpha = 0.25f),
                            selectedLabelColor = PrimaryBlue
                        )
                    )
                    FilterChip(
                        selected = serverType == ServerType.MACOS,
                        onClick = {
                            serverType = ServerType.MACOS
                            connectionMode = ConnectionMode.PULSE_AGENT
                            authType = AuthType.NONE
                            portText = "9190"
                            if (name.isBlank()) name = "Mac Workstation"
                        },
                        label = { Text("macOS", fontSize = 12.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = AccentPurple.copy(alpha = 0.25f),
                            selectedLabelColor = AccentPurple
                        )
                    )
                    FilterChip(
                        selected = serverType == ServerType.LINUX,
                        onClick = {
                            serverType = ServerType.LINUX
                            connectionMode = ConnectionMode.PULSE_AGENT
                            authType = AuthType.NONE
                            portText = "9190"
                            if (name.isBlank()) name = "Linux Host"
                        },
                        label = { Text("Linux", fontSize = 12.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = SecondaryTeal.copy(alpha = 0.25f),
                            selectedLabelColor = SecondaryTeal
                        )
                    )
                }

                // 2. Host and Name
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Display Name") },
                    placeholder = { Text("e.g. Proxmox PVE Node") },
                    singleLine = true,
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
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = host,
                        onValueChange = { host = it },
                        label = { Text("Tailscale IP / Hostname") },
                        placeholder = { Text("100.64.0.124") },
                        singleLine = true,
                        modifier = Modifier.weight(2f),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = PrimaryBlue,
                            unfocusedBorderColor = BorderDark,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary
                        )
                    )
                    OutlinedTextField(
                        value = portText,
                        onValueChange = { portText = it },
                        label = { Text("Port") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = PrimaryBlue,
                            unfocusedBorderColor = BorderDark,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary
                        )
                    )
                }

                Spacer(modifier = Modifier.height(20.dp))

                // 3. Connection & Protocol Selection
                Text(
                    text = "CONNECTION & AUTHENTICATION",
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    color = TextSecondary,
                    modifier = Modifier.padding(bottom = 8.dp)
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (serverType == ServerType.PROXMOX) {
                        FilterChip(
                            selected = connectionMode == ConnectionMode.PROXMOX_API,
                            onClick = {
                                connectionMode = ConnectionMode.PROXMOX_API
                                portText = "8006"
                                authType = AuthType.PROXMOX_TOKEN
                            },
                            label = { Text("PVE API (Port 8006)", fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AccentOrange.copy(alpha = 0.25f),
                                selectedLabelColor = AccentOrange
                            )
                        )
                    } else {
                        FilterChip(
                            selected = connectionMode == ConnectionMode.PULSE_AGENT,
                            onClick = {
                                connectionMode = ConnectionMode.PULSE_AGENT
                                portText = "9190"
                                authType = AuthType.NONE
                            },
                            label = { Text("Micro-Agent (9190)", fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = SecondaryTeal.copy(alpha = 0.25f),
                                selectedLabelColor = SecondaryTeal
                            )
                        )
                    }

                    FilterChip(
                        selected = connectionMode == ConnectionMode.DIRECT_SSH,
                        onClick = {
                            connectionMode = ConnectionMode.DIRECT_SSH
                            portText = "22"
                            if (authType != AuthType.SSH_KEY && authType != AuthType.SSH_PASSWORD) {
                                authType = AuthType.SSH_KEY
                            }
                        },
                        label = { Text("Direct SSH (Port 22)", fontSize = 12.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = PrimaryBlue.copy(alpha = 0.25f),
                            selectedLabelColor = PrimaryBlue
                        )
                    )
                }

                // Conditional Credential Fields based on mode:
                if (connectionMode == ConnectionMode.PROXMOX_API) {
                    // Proxmox REST API Credential Card
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = SurfaceVariantDark)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                text = "Proxmox REST API Token (Zero Installs)",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = AccentOrange,
                                modifier = Modifier.padding(bottom = 10.dp)
                            )

                            OutlinedTextField(
                                value = pveNodeName,
                                onValueChange = { pveNodeName = it },
                                label = { Text("Node Name") },
                                placeholder = { Text("pve") },
                                singleLine = true,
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
                                value = tokenUser,
                                onValueChange = { input ->
                                    if (input.contains("=") || input.contains("PVEAPIToken")) {
                                        val (u, s) = sanitizeProxmoxToken(input, tokenSecret)
                                        tokenUser = u
                                        if (s.isNotBlank()) tokenSecret = s
                                    } else {
                                        tokenUser = input
                                    }
                                },
                                label = { Text("Token ID") },
                                placeholder = { Text("root@pam!tailpulse") },
                                singleLine = true,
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
                                value = tokenSecret,
                                onValueChange = { input ->
                                    if (input.contains("=") || input.contains("PVEAPIToken")) {
                                        val (u, s) = sanitizeProxmoxToken(tokenUser, input)
                                        tokenUser = u
                                        tokenSecret = s
                                    } else {
                                        tokenSecret = input
                                    }
                                },
                                label = { Text("Token Secret (UUID)") },
                                placeholder = { Text("xxxxxxxx-xxxx-xxxx-xxxx-xxxxxxxxxxxx") },
                                singleLine = true,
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
                                value = pvePassword,
                                onValueChange = { pvePassword = it },
                                label = { Text("PAM Password (Optional, for Shell)") },
                                placeholder = { Text("Only needed for interactive Shell") },
                                singleLine = true,
                                visualTransformation = if (showPvePassword) VisualTransformation.None else PasswordVisualTransformation(),
                                trailingIcon = {
                                    IconButton(onClick = { showPvePassword = !showPvePassword }) {
                                        Icon(
                                            imageVector = if (showPvePassword) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                            contentDescription = null,
                                            tint = TextSecondary
                                        )
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = AccentOrange,
                                    unfocusedBorderColor = BorderDark,
                                    focusedTextColor = TextPrimary,
                                    unfocusedTextColor = TextPrimary
                                )
                            )

                            Spacer(modifier = Modifier.height(12.dp))

                            Card(
                                shape = RoundedCornerShape(8.dp),
                                colors = CardDefaults.cardColors(containerColor = BgDark),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Info,
                                        contentDescription = null,
                                        tint = AccentOrange,
                                        modifier = Modifier.size(16.dp).padding(top = 1.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "CRITICAL PROXMOX SETTING:\nWhen creating the API token in Proxmox (Datacenter → Permissions → API Tokens → Add), make sure to UNCHECK the \"Privilege Separation\" checkbox. If left checked, the token has zero permissions and Proxmox returns 'permission check failed'.",
                                        fontSize = 11.sp,
                                        lineHeight = 16.sp,
                                        color = TextSecondary
                                    )
                                }
                            }
                        }
                    }
                } else if (connectionMode == ConnectionMode.DIRECT_SSH) {
                    // Direct SSH Credential Card
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = SurfaceVariantDark)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Key,
                                    contentDescription = null,
                                    tint = PrimaryBlue,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "SSH Authentication for ${if (serverType == ServerType.PROXMOX) "Proxmox Node" else serverType.name}",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = PrimaryBlue
                                )
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            OutlinedTextField(
                                value = sshUser,
                                onValueChange = { sshUser = it },
                                label = { Text("SSH Username") },
                                placeholder = { Text("root") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = PrimaryBlue,
                                    unfocusedBorderColor = BorderDark,
                                    focusedTextColor = TextPrimary,
                                    unfocusedTextColor = TextPrimary
                                )
                            )

                            Spacer(modifier = Modifier.height(10.dp))

                            // SSH Private Key multi-line
                            OutlinedTextField(
                                value = sshPrivateKey,
                                onValueChange = { sshPrivateKey = it },
                                label = { Text("SSH Private Key (OpenSSH / ed25519 / RSA)") },
                                placeholder = { Text("-----BEGIN OPENSSH PRIVATE KEY-----\n...\n-----END OPENSSH PRIVATE KEY-----") },
                                minLines = 3,
                                maxLines = 6,
                                modifier = Modifier.fillMaxWidth(),
                                textStyle = androidx.compose.ui.text.TextStyle(
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.sp,
                                    color = TextPrimary
                                ),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = PrimaryBlue,
                                    unfocusedBorderColor = BorderDark,
                                    focusedTextColor = TextPrimary,
                                    unfocusedTextColor = TextPrimary
                                )
                            )

                            Spacer(modifier = Modifier.height(10.dp))

                            // Optional SSH Password / Passphrase
                            OutlinedTextField(
                                value = sshPassword,
                                onValueChange = { sshPassword = it },
                                label = { Text("SSH Password / Passphrase (Optional)") },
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
                                modifier = Modifier.fillMaxWidth(),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = PrimaryBlue,
                                    unfocusedBorderColor = BorderDark,
                                    focusedTextColor = TextPrimary,
                                    unfocusedTextColor = TextPrimary
                                )
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Self-signed SSL Toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = "Allow Self-Signed SSL", fontSize = 13.sp, color = TextPrimary)
                        Text(
                            text = "Bypasses certificate checks for homelab HTTPS certs",
                            fontSize = 11.sp,
                            color = TextSecondary
                        )
                    }
                    Switch(
                        checked = allowSelfSignedSsl,
                        onCheckedChange = { allowSelfSignedSsl = it },
                        colors = SwitchDefaults.colors(checkedThumbColor = PrimaryBlue)
                    )
                }

                Spacer(modifier = Modifier.height(24.dp))

                // Action Buttons
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = onDismiss) {
                            Text("Cancel", color = TextSecondary)
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = {
                                val parsedPort = portText.toIntOrNull() ?: when (connectionMode) {
                                    ConnectionMode.PROXMOX_API -> 8006
                                    ConnectionMode.DIRECT_SSH -> 22
                                    ConnectionMode.PULSE_AGENT -> 9190
                                }
                                val finalAuth = when (connectionMode) {
                                    ConnectionMode.PROXMOX_API -> AuthType.PROXMOX_TOKEN
                                    ConnectionMode.DIRECT_SSH -> if (sshPrivateKey.isNotBlank()) AuthType.SSH_KEY else AuthType.SSH_PASSWORD
                                    ConnectionMode.PULSE_AGENT -> AuthType.NONE
                                }

                                val (sanitizedUser, sanitizedSecret) = if (connectionMode == ConnectionMode.PROXMOX_API) {
                                    sanitizeProxmoxToken(tokenUser, tokenSecret)
                                } else {
                                    Pair(tokenUser.trim(), tokenSecret.trim())
                                }

                                val finalNode = (initialServer ?: ServerNode(
                                    id = UUID.randomUUID().toString(),
                                    name = name.ifBlank { host },
                                    type = serverType,
                                    host = host,
                                    port = parsedPort
                                )).copy(
                                    name = name.ifBlank { host },
                                    type = serverType,
                                    host = host.trim(),
                                    port = parsedPort,
                                    connectionMode = connectionMode,
                                    authType = finalAuth,
                                    pveNodeName = pveNodeName.trim().ifBlank { "pve" },
                                    tokenUser = sanitizedUser,
                                    tokenSecret = sanitizedSecret,
                                    pvePassword = pvePassword,
                                    sshUser = sshUser.trim().ifBlank { "root" },
                                    sshPort = sshPortText.toIntOrNull() ?: 22,
                                    sshPrivateKey = sshPrivateKey.trim(),
                                    sshPassword = sshPassword.trim(),
                                    allowSelfSignedSsl = allowSelfSignedSsl
                                )
                                onSave(finalNode)
                            },
                            enabled = host.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue)
                        ) {
                            Text(if (initialServer != null) "Save Changes" else "Save Configuration")
                        }
                    }

                    if (initialServer != null && onDelete != null) {
                        TextButton(
                            onClick = { showDeleteConfirm = true },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.textButtonColors(contentColor = AccentRed)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = "Delete Server",
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Delete Server Configuration")
                        }
                    }
                }
            }
        }
    }

    if (showDeleteConfirm && initialServer != null && onDelete != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete Server") },
            text = { Text("Are you sure you want to remove '${initialServer.name}' (${initialServer.host}) from TailPulse?") },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete(initialServer)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AccentRed)
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}
