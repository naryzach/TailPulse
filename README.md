# TailPulse ⚡

A native Android application designed to monitor Proxmox VE servers, Mac workstations, and Linux nodes across your Tailscale mesh network ("tailnet") with **minimal to zero installation**.

Built with Jetpack Compose, Material 3, and Kotlin Coroutines.

---

## Highlights

- **Proxmox VE Cockpit**:
  - Direct connection to Proxmox VE native REST API (port 8006).
  - **Zero installation on Proxmox**: Uses Proxmox's built-in API tokens.
  - Node overview: Total CPU load, 1/5/15m load averages, RAM allocation, Swap, RootFS storage, Kernel & PVE version, Uptime.
  - **Cockpit-Level Guest Management**: Full list of all QEMU VMs and LXC Containers with live vCPU utilization, memory allocation, root disk, and quick actions (Start, Shutdown, Reboot, Stop).
  - Storage pool allocation breakdown (`local`, `local-zfs`, `lvm-thin`, etc.).
  - Support for homelab self-signed SSL certificates.

- **Mac Workstation & Server Monitoring**:
  - Native Apple Silicon (M-series) and Intel support.
  - CPU model and core breakdown (e.g. 10 cores on Apple M4).
  - Per-core real-time utilization grid.
  - macOS Unified Memory architecture breakdown: Wired (kernel), Active, Compressed, and Free RAM.
  - APFS container and storage volume utilization.
  - Thermal pressure status and SoC temperatures.

- **Tailnet Fleet Overview ("Any Other Computer That's Online")**:
  - Live grid/list of all nodes on your Tailscale network.
  - Real-time online/offline status indicators with ping latency (ms).
  - Summary cards showing CPU %, RAM %, and storage for every host.
  - Quick server switcher and search.

- **Minimalist Installation Philosophy**:
  - **Proxmox**: **0 installs** (Built-in HTTPS REST API + API Token).
  - **Mac (Option A)**: **0 installs** (Built-in macOS Remote Login / SSH).
  - **Mac / Linux (Option B)**: **Micro-Agent (`pulse_agent.py`)** — A single-file, zero-dependency Python script using pure Python standard library (< 15MB RAM, 0.0% idle CPU).

---

## Minimal Setup Guide

### 1. Proxmox VE (Zero Installs)

Proxmox natively runs an enterprise-grade REST API server on port 8006.

1. Open your Proxmox Web GUI (`https://<proxmox-tailscale-ip>:8006`).
2. Go to **Datacenter** → **Permissions** → **API Tokens**.
3. Click **Add**:
   - **User**: `root@pam` (or your dedicated user)
   - **Token ID**: `tailpulse`
   - Uncheck **Privilege Separation** (or assign `PVEAuditor` role)
4. Copy the generated **Token Secret (UUID)**.
5. In the TailPulse Android app:
   - Add Server → Select **Proxmox**
   - Host: Proxmox Tailscale IP (e.g., `100.64.0.124` or `pve.your-tailnet.ts.net`)
   - Port: `8006`
   - Node Name: `pve`
   - Token ID: `root@pam!tailpulse`
   - Token Secret: *(Paste UUID)*
   - Enable *Allow Self-Signed SSL*

### 2. Mac (Ultra-Lightweight Micro-Agent)

To stream Apple Silicon SoC thermals, per-core utilization, APFS storage, and memory pressure:

```bash
# Run standalone
python3 agent/pulse_agent.py
```

To run as an automatic background daemon on macOS:
```bash
cp agent/org.tailpulse.agent.plist ~/Library/LaunchAgents/
launchctl load ~/Library/LaunchAgents/org.tailpulse.agent.plist
```

### 3. Linux Nodes (Docker, Raspberry Pi, Debian)

Run the same single-file Python agent or install it as a systemd service:

```bash
sudo cp agent/pulse_agent.py /usr/local/bin/pulse_agent
sudo python3 /usr/local/bin/pulse_agent
```

---

## Architecture & Tech Stack

- **UI Framework**: Android Jetpack Compose with Material 3 (Dark OLED Slate theme).
- **Architecture**: MVVM with Kotlin Flow & StateFlow.
- **Networking**: OkHttp 4.12.0 with custom trust manager for homelab SSL certificates.
- **Data Serialization**: Kotlinx Serialization JSON.
- **Local Persistence**: Jetpack DataStore Preferences for encrypted host credentials.
- **Build System**: Gradle 9.6.0 + Android Gradle Plugin 9.4.1 targeting Android 16 (API 36).
