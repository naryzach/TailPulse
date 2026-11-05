package com.naryzach.tailpulse.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.LaptopMac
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.naryzach.tailpulse.ui.theme.AccentOrange
import com.naryzach.tailpulse.ui.theme.AccentPurple
import com.naryzach.tailpulse.ui.theme.BgDark
import com.naryzach.tailpulse.ui.theme.PrimaryBlue
import com.naryzach.tailpulse.ui.theme.SecondaryTeal
import com.naryzach.tailpulse.ui.theme.SurfaceDark
import com.naryzach.tailpulse.ui.theme.SurfaceVariantDark
import com.naryzach.tailpulse.ui.theme.TextMuted
import com.naryzach.tailpulse.ui.theme.TextPrimary
import com.naryzach.tailpulse.ui.theme.TextSecondary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SetupGuideScreen(onBack: () -> Unit) {
    val context = LocalContext.current

    fun copyToClipboard(label: String, text: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = ClipData.newPlainText(label, text)
        clipboard.setPrimaryClip(clip)
        Toast.makeText(context, "Copied to clipboard", Toast.LENGTH_SHORT).show()
    }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text(
                        text = "Setup & Architecture Guide",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                },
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
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Tailscale Auto-Discovery Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = SurfaceDark)
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(PrimaryBlue.copy(alpha = 0.2f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(imageVector = Icons.Default.Security, contentDescription = null, tint = PrimaryBlue)
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = "1. Auto-Discovering on Tailnet",
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TextPrimary
                                )
                                Text(
                                    text = "Zero hardcoded computers — discover fleet dynamically",
                                    fontSize = 12.sp,
                                    color = TextSecondary
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Text(
                            text = "TailPulse does not hardcode any machine names or IPs. Tap the Shield / Auto-Scan icon at the top of the Fleet screen:\n\n" +
                                    "• Enter your Tailnet name (e.g. yourname.ts.net)\n" +
                                    "• Enter a Tailscale API Key (from login.tailscale.com/admin/settings/keys)\n" +
                                    "• TailPulse automatically discovers every device online on your Tailnet with its Tailscale IP and operating system.\n\n" +
                                    "Because Tailscale does not have access to your server credentials, newly discovered nodes appear with an 'Add Keys' button to let you link your SSH key or API token.",
                            fontSize = 13.sp,
                            lineHeight = 21.sp,
                            color = TextSecondary
                        )
                    }
                }
            }

            // Proxmox Zero-Install & SSH Credentials Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = SurfaceDark)
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(AccentOrange.copy(alpha = 0.2f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(imageVector = Icons.Default.Dns, contentDescription = null, tint = AccentOrange)
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = "2. Proxmox VE: Two Auth Options",
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TextPrimary
                                )
                                Text(
                                    text = "Built-in REST API or Direct SSH Key",
                                    fontSize = 12.sp,
                                    color = TextSecondary
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Text(
                            text = "You can authenticate to Proxmox VE using either:\n\n" +
                                    "Option A: Native REST API (Zero software to install)\n" +
                                    "1. Open Proxmox Web GUI (https://<proxmox-ip>:8006)\n" +
                                    "2. Go to Datacenter → Permissions → API Tokens → Add\n" +
                                    "3. User: 'root@pam', Token ID: 'tailpulse'\n" +
                                    "4. CRITICAL: UNCHECK the \"Privilege Separation\" checkbox!\n" +
                                    "   (If left checked, the token has zero permissions and Proxmox will reject requests with 'permission check failed').\n" +
                                    "5. Click Add and paste the Token Secret UUID into TailPulse.\n\n" +
                                    "Quick CLI Fix for Existing Token:\n" +
                                    "Run in Proxmox Shell:\n" +
                                    "pveum acl modify / -token 'root@pam!tailpulse' -role Administrator\n\n" +
                                    "Option B: Direct SSH Key / Password\n" +
                                    "1. When configuring the node, choose 'Direct SSH (Port 22)'\n" +
                                    "2. Paste your SSH private key (ed25519 or RSA) and set User 'root'\n" +
                                    "3. TailPulse connects directly over Tailscale without web tokens.",
                            fontSize = 13.sp,
                            lineHeight = 21.sp,
                            color = TextSecondary
                        )
                    }
                }
            }

            // Mac Setup Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = SurfaceDark)
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(AccentPurple.copy(alpha = 0.2f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(imageVector = Icons.Default.LaptopMac, contentDescription = null, tint = AccentPurple)
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = "3. Mac & Linux Workstations",
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TextPrimary
                                )
                                Text(
                                    text = "Direct SSH or Zero-Dependency Micro-Agent",
                                    fontSize = 12.sp,
                                    color = TextSecondary
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Text(
                            text = "Option A: Direct SSH (Built-in to macOS)\n" +
                                    "Enable 'System Settings → General → Sharing → Remote Login'. Paste your Mac's SSH private key into TailPulse.\n\n" +
                                    "Option B: Micro-Agent (For Apple Silicon temperatures & unified memory breakdown)\n" +
                                    "Run the single-file Python script (pure Python standard library, < 15MB RAM):",
                            fontSize = 13.sp,
                            lineHeight = 21.sp,
                            color = TextSecondary
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        val macRunCmd = "python3 agent/pulse_agent.py"
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(SurfaceVariantDark)
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = macRunCmd,
                                    fontSize = 12.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = SecondaryTeal
                                )
                                IconButton(
                                    onClick = { copyToClipboard("Run Command", macRunCmd) },
                                    modifier = Modifier.size(24.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.ContentCopy,
                                        contentDescription = "Copy",
                                        tint = TextSecondary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "• macOS launchd daemon: Copy 'org.tailpulse.agent.plist' to ~/Library/LaunchAgents/ and load with launchctl.\n" +
                                    "• Linux systemd service: Copy 'tailpulse-agent.service' to /etc/systemd/system/ and enable with systemctl.",
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                            color = TextMuted
                        )
                    }
                }
            }

            // Windows PC Setup Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = SurfaceDark)
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(PrimaryBlue.copy(alpha = 0.2f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(imageVector = Icons.Default.Computer, contentDescription = null, tint = PrimaryBlue)
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = "4. Windows PC Setup Guide",
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TextPrimary
                                )
                                Text(
                                    text = "Firewall Rule & PowerShell Setup",
                                    fontSize = 12.sp,
                                    color = TextSecondary
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Text(
                            text = "Windows blocks incoming ports over Tailscale by default. To monitor CPU, RAM, and disks from TailPulse:\n\n" +
                                    "Step 1: Allow Port 9190 in Windows Firewall\n" +
                                    "Open PowerShell as Administrator and run:",
                            fontSize = 13.sp,
                            lineHeight = 20.sp,
                            color = TextSecondary
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        val winFwCmd = "New-NetFirewallRule -DisplayName \"TailPulse Agent\" -Direction Inbound -LocalPort 9190 -Protocol TCP -Action Allow"
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(SurfaceVariantDark)
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = winFwCmd,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = SecondaryTeal,
                                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                                )
                                IconButton(
                                    onClick = { copyToClipboard("Firewall Rule", winFwCmd) },
                                    modifier = Modifier.size(24.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.ContentCopy,
                                        contentDescription = "Copy",
                                        tint = TextSecondary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Text(
                            text = "Step 2: Download & Run the Micro-Agent\n" +
                                    "Run in PowerShell (pure Python standard library, zero dependencies needed):",
                            fontSize = 13.sp,
                            lineHeight = 20.sp,
                            color = TextSecondary
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        val winDlCmd = "irm https://raw.githubusercontent.com/naryzach/TailPulse/main/agent/pulse_agent.py -OutFile pulse_agent.py; python pulse_agent.py"
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(SurfaceVariantDark)
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = winDlCmd,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = AccentOrange,
                                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                                )
                                IconButton(
                                    onClick = { copyToClipboard("Download & Run", winDlCmd) },
                                    modifier = Modifier.size(24.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.ContentCopy,
                                        contentDescription = "Copy",
                                        tint = TextSecondary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "• To run silently in the background: use 'pythonw pulse_agent.py' or create a basic task in Windows Task Scheduler at logon.\n" +
                                    "• For per-core CPU breakdown and GPU/motherboard thermals on Windows: optionally install 'pip install psutil'.",
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                            color = TextMuted
                        )
                    }
                }
            }
        }
    }
}
