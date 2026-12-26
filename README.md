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
  - Storage pools, disks with their health, services, tasks, updates, and a terminal.
  - Support for homelab self-signed SSL certificates.

- **Mac, Linux and Windows**:
  - CPU model, load and number of cores. Per-core use on Linux and Windows, and on a Mac after `pip install psutil`.
  - Memory, on a Mac split into wired and compressed, and swap.
  - Disks and volumes.
  - Temperatures on Linux. A Mac only tells whether it is slowed down by heat. Windows tells neither.

- **Tailnet Fleet Overview ("Any Other Computer That's Online")**:
  - Live grid/list of all nodes on your Tailscale network.
  - Real-time online/offline status indicators with ping latency (ms).
  - Summary cards showing CPU %, RAM %, and storage for every host.

- **Minimalist Installation Philosophy**:
  - **Proxmox**: **0 installs** (Built-in HTTPS REST API + API Token).
  - **Mac / Linux / Windows**: **Micro-Agent (`pulse_agent.py`)**, a single Python file without dependencies.
  - **Anything else**: TailPulse can check whether a port answers, for example 22 (SSH). It shows no numbers then.

---

## Minimal Setup Guide

### 1. Proxmox VE (Zero Installs)

Proxmox natively runs an enterprise-grade REST API server on port 8006.

1. Open your Proxmox Web GUI (`https://<proxmox-tailscale-ip>:8006`).
2. Go to **Datacenter** → **Permissions** → **API Tokens**.
3. Click **Add**:
   - **User**: `root@pam` (or your dedicated user)
   - **Token ID**: `tailpulse`
   - Uncheck **Privilege Separation** (or give the token a role of its own: `PVEAuditor` to look, `Administrator` to start and stop as well)
4. Copy the generated **Token Secret (UUID)**.
5. In the TailPulse Android app:
   - Add Server → Select **Proxmox**
   - Host: Proxmox Tailscale IP (e.g., `100.64.0.10` or `pve.example.ts.net`)
   - Port: `8006`
   - Node Name: `pve`
   - Token ID: `root@pam!tailpulse`
   - Token Secret: *(Paste UUID)*
   - Enable *Allow Self-Signed SSL*

### 2. Mac, Linux and Windows (Micro-Agent)

```bash
python3 agent/pulse_agent.py
```

The [README of the agent](agent/README.md) explains how to start it together with the computer (launchd, systemd or the
Task Scheduler), and how to let only your tailnet reach it. The agent has no password.

---

## Architecture & Tech Stack

- **UI Framework**: Android Jetpack Compose with Material 3 (Dark OLED Slate theme).
- **Architecture**: MVVM with Kotlin Flow & StateFlow.
- **Networking**: OkHttp 4.12.0 with custom trust manager for homelab SSL certificates.
- **Data Serialization**: Kotlinx Serialization JSON.
- **Local Persistence**: Jetpack DataStore Preferences. Tokens and passwords are encrypted with a key in the Android Keystore.
- **Build System**: Gradle 9.6.0 + Android Gradle Plugin 9.4.1 targeting Android 16 (API 36).
