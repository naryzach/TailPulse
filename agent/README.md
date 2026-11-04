# TailPulse Micro-Agent

An ultra-lightweight, zero-dependency system metrics micro-daemon for TailPulse.

## Features
- **Zero Third-Party Dependencies**: Runs directly on pure Python 3.8+ standard library (pre-installed on macOS and Linux).
- **Sub-15MB RAM Footprint**: Idles at 0.0% CPU and consumes less than 15MB of RAM.
- **Apple Silicon Native**: Reads M-series chip models, physical & logical core count, unified memory (wired/active/compressed), APFS storage pools, and thermal states.
- **REST Endpoints**:
  - `GET /metrics` -> Returns JSON system health metrics
  - `GET /ping` -> Fast latency check

## Quick Start (macOS / Linux)

### 1. Run Directly
```bash
python3 pulse_agent.py
```

### 2. Run as a Background Daemon on macOS (Automatic on Login)
```bash
# Copy launchd plist to user LaunchAgents directory
cp org.tailpulse.agent.plist ~/Library/LaunchAgents/

# Load and start daemon
launchctl load ~/Library/LaunchAgents/org.tailpulse.agent.plist
```

To stop:
```bash
launchctl unload ~/Library/LaunchAgents/org.tailpulse.agent.plist
```

### 3. Run on Linux (systemd service)
```bash
# Copy agent to /usr/local/bin
sudo cp pulse_agent.py /usr/local/bin/pulse_agent
sudo chmod +x /usr/local/bin/pulse_agent

# Create systemd unit
sudo tee /etc/systemd/system/pulse-agent.service <<EOF
[Unit]
Description=TailPulse Micro-Agent
After=network.target

[Service]
ExecStart=/usr/bin/python3 /usr/local/bin/pulse_agent
Restart=always
User=nobody

[Install]
WantedBy=multi-user.target
EOF

sudo systemctl daemon-reload
sudo systemctl enable --now pulse-agent
```
