package com.naryzach.tailpulse.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.naryzach.tailpulse.data.AuthType
import com.naryzach.tailpulse.data.ServerNode
import com.naryzach.tailpulse.data.ServerType
import com.naryzach.tailpulse.ui.theme.AccentOrange
import com.naryzach.tailpulse.ui.theme.BorderDark
import com.naryzach.tailpulse.ui.theme.PrimaryBlue
import com.naryzach.tailpulse.ui.theme.SecondaryTeal
import com.naryzach.tailpulse.ui.theme.SurfaceDark
import com.naryzach.tailpulse.ui.theme.SurfaceVariantDark
import com.naryzach.tailpulse.ui.theme.TextPrimary
import com.naryzach.tailpulse.ui.theme.TextSecondary
import java.util.UUID

@Composable
fun AddEditServerDialog(
    initialServer: ServerNode? = null,
    onDismiss: () -> Unit,
    onSave: (ServerNode) -> Unit
) {
    var name by remember { mutableStateOf(initialServer?.name ?: "") }
    var host by remember { mutableStateOf(initialServer?.host ?: "") }
    var portText by remember { mutableStateOf(initialServer?.port?.toString() ?: "8006") }
    var serverType by remember { mutableStateOf(initialServer?.type ?: ServerType.PROXMOX) }
    var pveNodeName by remember { mutableStateOf(initialServer?.pveNodeName ?: "pve") }
    var tokenUser by remember { mutableStateOf(initialServer?.tokenUser ?: "root@pam!tailpulse") }
    var tokenSecret by remember { mutableStateOf(initialServer?.tokenSecret ?: "") }
    var allowSelfSignedSsl by remember { mutableStateOf(initialServer?.allowSelfSignedSsl ?: true) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = SurfaceDark,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    text = if (initialServer == null) "Add Server / Node" else "Edit Server",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
                Spacer(modifier = Modifier.height(14.dp))

                // Server Type Presets
                Text(text = "Server Type", fontSize = 12.sp, color = TextSecondary)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = serverType == ServerType.PROXMOX,
                        onClick = {
                            serverType = ServerType.PROXMOX
                            if (portText == "9190") portText = "8006"
                            if (name.isBlank()) name = "Proxmox PVE"
                        },
                        label = { Text("Proxmox", fontSize = 12.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = AccentOrange.copy(alpha = 0.25f),
                            selectedLabelColor = AccentOrange
                        )
                    )
                    FilterChip(
                        selected = serverType == ServerType.MACOS_PULSE,
                        onClick = {
                            serverType = ServerType.MACOS_PULSE
                            if (portText == "8006") portText = "9190"
                            if (name.isBlank()) name = "Mac Workstation"
                        },
                        label = { Text("Mac", fontSize = 12.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = PrimaryBlue.copy(alpha = 0.25f),
                            selectedLabelColor = PrimaryBlue
                        )
                    )
                    FilterChip(
                        selected = serverType == ServerType.LINUX_PULSE,
                        onClick = {
                            serverType = ServerType.LINUX_PULSE
                            if (portText == "8006") portText = "9190"
                            if (name.isBlank()) name = "Linux Host"
                        },
                        label = { Text("Linux", fontSize = 12.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = SecondaryTeal.copy(alpha = 0.25f),
                            selectedLabelColor = SecondaryTeal
                        )
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Server Name") },
                    placeholder = { Text("e.g. Proxmox PVE") },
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

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = host,
                        onValueChange = { host = it },
                        label = { Text("Tailscale IP / Host") },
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

                if (serverType == ServerType.PROXMOX) {
                    Spacer(modifier = Modifier.height(10.dp))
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
                        onValueChange = { tokenUser = it },
                        label = { Text("API Token ID") },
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
                        onValueChange = { tokenSecret = it },
                        label = { Text("API Token Secret (UUID)") },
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
                }

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = "Allow Self-Signed SSL", fontSize = 13.sp, color = TextPrimary)
                        Text(text = "Recommended for homelab Proxmox certs", fontSize = 11.sp, color = TextSecondary)
                    }
                    Switch(
                        checked = allowSelfSignedSsl,
                        onCheckedChange = { allowSelfSignedSsl = it },
                        colors = SwitchDefaults.colors(checkedThumbColor = PrimaryBlue)
                    )
                }

                Spacer(modifier = Modifier.height(20.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Cancel", color = TextSecondary)
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            val port = portText.toIntOrNull() ?: if (serverType == ServerType.PROXMOX) 8006 else 9190
                            val finalNode = (initialServer ?: ServerNode(
                                id = UUID.randomUUID().toString(),
                                name = name.ifBlank { host },
                                type = serverType,
                                host = host,
                                port = port
                            )).copy(
                                name = name.ifBlank { host },
                                type = serverType,
                                host = host,
                                port = port,
                                pveNodeName = pveNodeName.ifBlank { "pve" },
                                authType = if (serverType == ServerType.PROXMOX) AuthType.PROXMOX_TOKEN else AuthType.NONE,
                                tokenUser = tokenUser,
                                tokenSecret = tokenSecret,
                                allowSelfSignedSsl = allowSelfSignedSsl
                            )
                            onSave(finalNode)
                        },
                        enabled = host.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue)
                    ) {
                        Text("Save Server")
                    }
                }
            }
        }
    }
}
