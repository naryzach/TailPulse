# TailPulse Micro-Agent

A single Python file that tells the TailPulse app how a computer is doing. It needs Python 3.8 or newer and nothing else.

- `GET /metrics`: CPU, memory, disks, temperatures and uptime as JSON
- `GET /ping`: a short answer to check the connection

It measures only while the app is asking, so it uses no CPU time otherwise. Numbers that a computer does not give away
are left out:

| | CPU | Single cores | Memory | Disks | Temperatures |
|---|---|---|---|---|---|
| Linux | yes | yes | yes | all real disks | if the computer has sensors |
| Windows | yes | yes | yes | built in disks | no |
| macOS | yes | with `pip install psutil` | yes, with wired and compressed | yes | only whether it slows down because of heat |

`python3 pulse_agent.py --once` prints one measurement and ends.

## Who can read it

There is no password. By default the agent answers on every network the computer is connected to, so anyone on the same
Wi-Fi can read the numbers above (not files or programs). To answer on the tailnet only, set `PULSE_BIND` to the
computer's Tailscale address (`tailscale ip -4`). The port can be changed with `PULSE_PORT`.

## Start it once

```bash
python3 pulse_agent.py
```

## macOS: start it at every login

```bash
cd agent
sed "s|PATH_TO_AGENT|$PWD|" org.tailpulse.agent.plist > ~/Library/LaunchAgents/org.tailpulse.agent.plist
launchctl load ~/Library/LaunchAgents/org.tailpulse.agent.plist
```

To stop it:

```bash
launchctl unload ~/Library/LaunchAgents/org.tailpulse.agent.plist
```

## Linux: run it as a service

```bash
sudo cp agent/pulse_agent.py /usr/local/bin/
sudo cp agent/tailpulse-agent.service /etc/systemd/system/
sudo systemctl daemon-reload
sudo systemctl enable --now tailpulse-agent
```

## Windows

Allow the port once, in PowerShell as administrator:

```powershell
New-NetFirewallRule -DisplayName "TailPulse Agent" -Direction Inbound -LocalPort 9190 -Protocol TCP -Action Allow
```

Then start `pythonw pulse_agent.py`, for example from the Task Scheduler at logon.

## Tests

```bash
python3 -m unittest discover agent
```
