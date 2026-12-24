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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.LaptopMac
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.naryzach.tailpulse.data.ServerNode
import com.naryzach.tailpulse.data.ServerType
import com.naryzach.tailpulse.data.TailscaleDevice
import com.naryzach.tailpulse.ui.components.FormField
import com.naryzach.tailpulse.ui.theme.AccentOrange
import com.naryzach.tailpulse.ui.theme.AccentPurple
import com.naryzach.tailpulse.ui.theme.AccentRed
import com.naryzach.tailpulse.ui.theme.PrimaryBlue
import com.naryzach.tailpulse.ui.theme.SecondaryTeal
import com.naryzach.tailpulse.ui.theme.StatusOffline
import com.naryzach.tailpulse.ui.theme.StatusOnline
import com.naryzach.tailpulse.ui.theme.SurfaceDark
import com.naryzach.tailpulse.ui.theme.SurfaceVariantDark
import com.naryzach.tailpulse.ui.theme.TextPrimary
import com.naryzach.tailpulse.ui.theme.TextSecondary

@Composable
fun TailscaleDiscoveryDialog(
    initialApiKey: String,
    initialTailnet: String,
    discoveredDevices: List<TailscaleDevice>,
    configuredServers: List<ServerNode>,
    isLoading: Boolean,
    errorMessage: String?,
    onDismiss: () -> Unit,
    onDiscover: (apiKey: String, tailnet: String) -> Unit,
    onSelectDeviceToConfigure: (TailscaleDevice) -> Unit
) {
    var apiKey by remember { mutableStateOf(initialApiKey) }
    var tailnet by rememberSaveable { mutableStateOf(initialTailnet) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = SurfaceDark,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(PrimaryBlue.copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Security,
                            contentDescription = null,
                            tint = PrimaryBlue,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "Find on the tailnet",
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                        Text(
                            text = "Asks Tailscale for the list of your devices",
                            fontSize = 11.sp,
                            color = TextSecondary
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                FormField(
                    label = "Tailscale API key",
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    placeholder = "tskey-api-...",
                    hint = "From login.tailscale.com under Settings → Keys",
                    isSecret = true
                )
                Spacer(modifier = Modifier.height(8.dp))
                FormField(
                    label = "Tailnet name (optional)",
                    value = tailnet,
                    onValueChange = { tailnet = it },
                    placeholder = "example.ts.net"
                )

                Spacer(modifier = Modifier.height(14.dp))

                Button(
                    onClick = { onDiscover(apiKey, tailnet) },
                    enabled = !isLoading && apiKey.isNotBlank(),
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue)
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(
                            color = TextPrimary,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Asking Tailscale…")
                    } else {
                        Icon(imageVector = Icons.Default.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Find computers")
                    }
                }

                if (!errorMessage.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = errorMessage,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        color = AccentRed
                    )
                }

                if (discoveredDevices.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "FOUND ON THE TAILNET (${discoveredDevices.size})",
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        color = TextSecondary,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        discoveredDevices.sortedByDescending { it.isOnline }.forEach { device ->
                            DiscoveredDeviceCard(
                                device = device,
                                isConfigured = device.isAmong(configuredServers),
                                onConfigure = { onSelectDeviceToConfigure(device) }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Close", color = TextSecondary)
                    }
                }
            }
        }
    }
}

@Composable
fun DiscoveredDeviceCard(
    device: TailscaleDevice,
    isConfigured: Boolean,
    onConfigure: () -> Unit
) {
    val type = device.inferredServerType
    val typeIcon = when (type) {
        ServerType.PROXMOX -> Icons.Default.Dns
        ServerType.WINDOWS -> Icons.Default.Computer
        ServerType.MACOS -> Icons.Default.LaptopMac
        ServerType.LINUX -> Icons.Default.Computer
        ServerType.GENERIC_HOST -> Icons.Default.Computer
    }
    val typeColor = when (type) {
        ServerType.PROXMOX -> AccentOrange
        ServerType.WINDOWS -> PrimaryBlue
        ServerType.MACOS -> AccentPurple
        ServerType.LINUX -> SecondaryTeal
        ServerType.GENERIC_HOST -> PrimaryBlue
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceVariantDark)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f).padding(end = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(typeColor.copy(alpha = 0.2f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = typeIcon,
                        contentDescription = null,
                        tint = typeColor,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = device.cleanName,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(if (device.isOnline) StatusOnline else StatusOffline)
                        )
                    }
                    Text(
                        text = "${device.tailscaleIpv4} • ${device.os}",
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (isConfigured) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(SecondaryTeal.copy(alpha = 0.15f))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        tint = SecondaryTeal,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Added",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = SecondaryTeal
                    )
                }
            } else {
                OutlinedButton(
                    onClick = onConfigure,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = PrimaryBlue)
                ) {
                    Text(text = "Add", fontSize = 13.sp)
                }
            }
        }
    }
}
