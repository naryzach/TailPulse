package com.naryzach.tailpulse.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.LaptopMac
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.naryzach.tailpulse.ui.AgentSetup
import com.naryzach.tailpulse.ui.components.CommandBox
import com.naryzach.tailpulse.ui.theme.AccentOrange
import com.naryzach.tailpulse.ui.theme.AccentPurple
import com.naryzach.tailpulse.ui.theme.AccentYellow
import com.naryzach.tailpulse.ui.theme.BgDark
import com.naryzach.tailpulse.ui.theme.PrimaryBlue
import com.naryzach.tailpulse.ui.theme.SurfaceDark
import com.naryzach.tailpulse.ui.theme.TextPrimary
import com.naryzach.tailpulse.ui.theme.TextSecondary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SetupGuideScreen(onBack: () -> Unit) {
    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text(text = "Setup guide", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = TextPrimary) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(imageVector = Icons.Default.ArrowBack, contentDescription = "Back", tint = TextPrimary)
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = BgDark)
            )
        },
        containerColor = BgDark
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                GuideCard("Find your computers", Icons.Default.Security, PrimaryBlue) {
                    Explanation(
                        "Tap \"Tailnet\" on the first screen and enter an API key from login.tailscale.com (Settings → Keys). " +
                                "TailPulse then lists your devices, and you choose which ones to add.\n\n" +
                                "This is optional. You can also add a server with its Tailscale IP or its name."
                    )
                }
            }
            item {
                GuideCard("Proxmox VE", Icons.Default.Dns, AccentOrange) {
                    Explanation(
                        "Nothing has to be installed. TailPulse uses an API token:\n\n" +
                                "1. Open the web page of Proxmox (port 8006).\n" +
                                "2. Go to Datacenter → Permissions → API Tokens → Add.\n" +
                                "3. User: root@pam, Token ID: tailpulse.\n" +
                                "4. Turn off \"Privilege Separation\". With it, the token may not read anything.\n" +
                                "5. Copy the secret into TailPulse. Proxmox shows it only once.\n\n" +
                                "To give an existing token its rights, run this in the shell of Proxmox:"
                    )
                    CommandBox("pveum acl modify / -token 'root@pam!tailpulse' -role Administrator")
                    Explanation("The terminal needs the password of a Proxmox user as well, because Proxmox does not open one for a token.")
                }
            }
            item {
                GuideCard("Mac and Linux", Icons.Default.LaptopMac, AccentPurple) {
                    Explanation("The agent is a single file for Python 3.8 or newer. It needs no packages. Get it and start it:")
                    CommandBox(AgentSetup.runOnUnix())
                    Explanation(
                        "The README next to the agent explains how to start it together with the computer.\n\n" +
                                "A Mac does not tell its temperatures, only whether it slows down because of heat. " +
                                "It shows its single CPU cores after \"pip install psutil\"."
                    )
                }
            }
            item {
                GuideCard("Windows", Icons.Default.Computer, PrimaryBlue) {
                    Explanation("Allow the port of the agent once, in PowerShell as administrator:")
                    CommandBox(AgentSetup.allowOnWindows())
                    Explanation("Then get the agent and start it:")
                    CommandBox(AgentSetup.runOnWindows())
                    Explanation("To run it without a window, start it with pythonw, for example from the Task Scheduler at logon. Windows does not tell its temperatures.")
                }
            }
            item {
                GuideCard("Who can see what", Icons.Default.Lock, AccentYellow) {
                    Explanation(
                        "The agent has no password. Every computer that reaches its port can read these numbers, but no files. " +
                                "To let only your tailnet in, start it with PULSE_BIND set to the Tailscale IP of the computer.\n\n" +
                                "Tokens and passwords are encrypted with a key that never leaves this phone. On a new phone you enter them again."
                    )
                }
            }
        }
    }
}

@Composable
private fun GuideCard(title: String, icon: ImageVector, color: Color, content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceDark)
    ) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier.size(38.dp).clip(RoundedCornerShape(8.dp)).background(color.copy(alpha = 0.2f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(imageVector = icon, contentDescription = null, tint = color)
                }
                Spacer(modifier = Modifier.width(12.dp))
                Text(text = title, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
            }
            content()
        }
    }
}

@Composable
private fun Explanation(text: String) {
    Text(text = text, fontSize = 13.sp, lineHeight = 20.sp, color = TextSecondary)
}
