#!/usr/bin/env python3
"""
PulseAgent - tells the TailPulse app how this computer is doing.

One file, nothing to install: Python 3.8+ and its standard library are enough. If psutil is installed it is used, which
adds single CPU cores on a Mac and more temperature sensors.

Numbers that cannot be measured are left out. Nothing is estimated.

Settings (environment variables):
  PULSE_PORT  port to answer on (9190)
  PULSE_BIND  address to answer on (0.0.0.0 = every network). Set it to this computer's Tailscale address to answer
              on the tailnet only.

`python3 pulse_agent.py --once` prints one measurement and ends.
"""

import functools
import glob
import http.server
import json
import os
import platform
import re
import socket
import socketserver
import subprocess
import sys
import threading
import time
from urllib.parse import urlsplit

try:
    import psutil
except ImportError:
    psutil = None

SYSTEM = platform.system()


# --- Helpers ---------------------------------------------------------------------------------------------------------

def attempt(default, function, *args):
    """What the function returns, or the default if this computer cannot tell."""
    try:
        return function(*args)
    except Exception:
        return default


def keep(seconds):
    """Keeps the answer of a function without arguments for a while. For things that hardly change."""
    def wrap(function):
        saved = {}

        @functools.wraps(function)
        def wrapper():
            now = time.monotonic()
            if "at" not in saved or now - saved["at"] >= seconds:
                saved["value"] = function()
                saved["at"] = now
            return saved["value"]
        return wrapper
    return wrap


def run_tool(*command) -> str:
    return subprocess.run(
        command, stdout=subprocess.PIPE, stderr=subprocess.DEVNULL, stdin=subprocess.DEVNULL,
        timeout=5, check=True, universal_newlines=True, env={**os.environ, "LC_ALL": "C"},
    ).stdout


def read_file(path: str) -> str:
    with open(path, "r", encoding="utf-8", errors="replace") as f:
        return f.read()


def percent(part: float, whole: float) -> float:
    return round(min(100.0, max(0.0, part / whole * 100.0)), 1) if whole > 0 else 0.0


# --- CPU -------------------------------------------------------------------------------------------------------------

def parse_proc_stat(text: str) -> list:
    """(busy, total) ticks of every core."""
    cores = []
    for line in text.splitlines():
        parts = line.split()
        if parts and re.fullmatch(r"cpu\d+", parts[0]):
            ticks = [int(p) for p in parts[1:9]]  # the two after that are already part of the first two
            idle = ticks[3] + (ticks[4] if len(ticks) > 4 else 0)
            cores.append((sum(ticks) - idle, sum(ticks)))
    return cores


def windows_core_ticks() -> list:
    """(busy, total) ticks of every core, from the same call that the Task Manager uses."""
    import ctypes

    class Times(ctypes.Structure):
        _fields_ = [
            ("idle", ctypes.c_longlong), ("kernel", ctypes.c_longlong), ("user", ctypes.c_longlong),
            ("dpc", ctypes.c_longlong), ("interrupt", ctypes.c_longlong), ("interrupts", ctypes.c_ulong),
        ]

    table = (Times * 1024)()
    size = ctypes.c_ulong()
    status = ctypes.windll.ntdll.NtQuerySystemInformation(8, table, ctypes.sizeof(table), ctypes.byref(size))
    if status != 0:
        raise OSError(f"NtQuerySystemInformation: {status:#x}")
    # The kernel time includes the idle time.
    return [(t.kernel + t.user - t.idle, t.kernel + t.user) for t in table[:size.value // ctypes.sizeof(Times)]]


def core_ticks() -> list:
    if SYSTEM == "Linux":
        return parse_proc_stat(read_file("/proc/stat"))
    if SYSTEM == "Windows":
        return windows_core_ticks()
    if psutil:
        result = []
        for t in psutil.cpu_times(percpu=True):
            total = sum(t)
            result.append((total - t.idle, total))
        return result
    raise NotImplementedError


def parse_top(text: str) -> float:
    """The CPU use from the last sample of the Mac's `top`. Its first sample covers the time since the Mac started."""
    samples = re.findall(r"CPU usage:.*?([\d.]+)%\s*idle", text)
    return round(100.0 - float(samples[-1]), 1)


class CpuMeter:
    """CPU use since the last time it was asked."""

    def __init__(self, ticks=core_ticks, clock=time.monotonic, sleep=time.sleep):
        self._ticks, self._clock, self._sleep = ticks, clock, sleep
        self._last = None
        self._last_at = 0.0

    def read(self) -> tuple:
        """(whole computer, [every core]) in percent."""
        if self._last is None or self._clock() - self._last_at > 10:
            self._last = self._ticks()
            self._sleep(0.3)
        now = self._ticks()
        before, self._last, self._last_at = self._last, now, self._clock()
        if len(before) != len(now):  # a core was switched on or off
            before = [(0, 0)] * len(now)
        busy = [b - a for (a, _), (b, _) in zip(before, now)]
        total = [b - a for (_, a), (_, b) in zip(before, now)]
        return percent(sum(busy), sum(total)), [percent(b, t) for b, t in zip(busy, total)]


cpu_meter = CpuMeter()


def cpu_usage() -> tuple:
    if SYSTEM == "Darwin" and not psutil:
        return parse_top(run_tool("top", "-l", "2", "-n", "0", "-s", "1")), []
    return cpu_meter.read()


def parse_cpuinfo(text: str) -> tuple:
    """(model, physical cores or 0 if unknown)"""
    fields = [tuple(part.strip() for part in line.split(":", 1)) for line in text.splitlines() if ":" in line]
    names = dict(reversed(fields))  # the first one wins
    cores, package = set(), None
    for key, value in fields:
        if key == "physical id":
            package = value
        elif key == "core id":
            cores.add((package, value))
    return names.get("model name") or names.get("Model") or names.get("Hardware") or "", len(cores)


@keep(3600)
def cpu_info() -> tuple:
    if SYSTEM == "Darwin":
        return run_tool("sysctl", "-n", "machdep.cpu.brand_string").strip(), int(run_tool("sysctl", "-n", "hw.physicalcpu"))
    if SYSTEM == "Windows":
        import winreg
        with winreg.OpenKey(winreg.HKEY_LOCAL_MACHINE, r"HARDWARE\DESCRIPTION\System\CentralProcessor\0") as key:
            return winreg.QueryValueEx(key, "ProcessorNameString")[0].strip(), 0
    return parse_cpuinfo(read_file("/proc/cpuinfo"))


# --- Memory ----------------------------------------------------------------------------------------------------------

def memory(total=0, available=0, cached=0, wired=0, compressed=0, swap_total=0, swap_used=0) -> dict:
    return {
        "ramTotalBytes": total, "ramUsedBytes": max(0, total - available), "ramFreeBytes": available,
        "ramCachedBytes": cached, "ramWiredBytes": wired, "ramCompressedBytes": compressed,
        "swapTotalBytes": swap_total, "swapUsedBytes": swap_used,
    }


def parse_meminfo(text: str) -> dict:
    kb = {m.group(1): int(m.group(2)) * 1024 for m in re.finditer(r"^(\w+):\s+(\d+) kB", text, re.M)}
    return memory(
        total=kb["MemTotal"], available=kb.get("MemAvailable", kb.get("MemFree", 0)), cached=kb.get("Cached", 0),
        swap_total=kb.get("SwapTotal", 0), swap_used=kb.get("SwapTotal", 0) - kb.get("SwapFree", 0),
    )


def parse_vm_stat(text: str, total: int, swap: str = "") -> dict:
    page = int(re.search(r"page size of (\d+) bytes", text).group(1))
    pages = {m.group(1): int(m.group(2)) * page for m in re.finditer(r'^"?([^":]+)"?:\s+(\d+)\.?$', text, re.M)}
    wired, compressed = pages["Pages wired down"], pages.get("Pages occupied by compressor", 0)
    used = wired + compressed + pages["Pages active"]
    unit = {"K": 1024, "M": 1024 ** 2, "G": 1024 ** 3}
    swap_bytes = {m.group(1): int(float(m.group(2)) * unit[m.group(3)]) for m in re.finditer(r"(\w+) = ([\d.]+)([KMG])", swap)}
    return memory(
        total=total, available=max(0, total - used), wired=wired, compressed=compressed,
        swap_total=swap_bytes.get("total", 0), swap_used=swap_bytes.get("used", 0),
    )


def windows_memory() -> dict:
    import ctypes

    class Status(ctypes.Structure):
        _fields_ = [("length", ctypes.c_ulong), ("load", ctypes.c_ulong)] + [
            (name, ctypes.c_ulonglong) for name in
            ("total", "available", "total_page", "available_page", "total_virtual", "available_virtual", "extended")
        ]

    status = Status()
    status.length = ctypes.sizeof(Status)
    if not ctypes.windll.kernel32.GlobalMemoryStatusEx(ctypes.byref(status)):
        raise ctypes.WinError()
    return memory(total=status.total, available=status.available)


def read_memory() -> dict:
    if SYSTEM == "Darwin":
        total = int(run_tool("sysctl", "-n", "hw.memsize"))
        return parse_vm_stat(run_tool("vm_stat"), total, attempt("", run_tool, "sysctl", "-n", "vm.swapusage"))
    if SYSTEM == "Windows":
        return windows_memory()
    return parse_meminfo(read_file("/proc/meminfo"))


# --- Disks -----------------------------------------------------------------------------------------------------------

def disk(mountpoint: str, device: str, fstype: str, total: int, used: int, free: int) -> dict:
    return {
        "mountpoint": mountpoint, "device": device, "fstype": fstype,
        "totalBytes": total, "usedBytes": used, "freeBytes": free,
        # Like df: space that is kept back for the system does not count as free.
        "percent": percent(used, used + free),
    }


def parse_mounts(text: str) -> list:
    """(mountpoint, device, type) of the real disks. A disk that is mounted several times is listed once."""
    found = {}
    for line in text.splitlines():
        device, mountpoint, fstype = line.split()[:3]
        mountpoint = re.sub(r"\\(\d{3})", lambda m: chr(int(m.group(1), 8)), mountpoint)
        if fstype == "zfs":
            key = device.split("/")[0]  # all parts of a pool share its space
        elif device.startswith("/dev/") and not device.startswith("/dev/loop") and fstype != "squashfs":
            key = device
        elif mountpoint == "/":
            key = device  # a container
        else:
            continue
        if key not in found or len(mountpoint) < len(found[key][0]):
            found[key] = (mountpoint, device, fstype)
    return list(found.values())


def linux_disks() -> list:
    result = []
    for mountpoint, device, fstype in parse_mounts(read_file("/proc/mounts")):
        s = attempt(None, os.statvfs, mountpoint)
        if s and s.f_blocks:
            result.append(disk(
                mountpoint, device, fstype,
                s.f_blocks * s.f_frsize, (s.f_blocks - s.f_bfree) * s.f_frsize, s.f_bavail * s.f_frsize,
            ))
    return result


def parse_df(text: str) -> list:
    """The Mac's own volumes and plugged in disks, from `df -kP`."""
    result = []
    for line in text.splitlines()[1:]:
        parts = line.split(None, 5)
        if len(parts) == 6 and parts[0].startswith("/dev/"):
            mountpoint = parts[5]
            if mountpoint in ("/", "/System/Volumes/Data") or mountpoint.startswith("/Volumes/"):
                total, used, free = (int(p) * 1024 for p in parts[1:4])
                fstype = "" if mountpoint.startswith("/Volumes/") else "apfs"
                result.append(disk(mountpoint, parts[0], fstype, total, used, free))
    return result


def windows_disks() -> list:
    import ctypes
    import shutil
    kernel = ctypes.windll.kernel32
    result = []
    for i in range(26):
        root = f"{chr(65 + i)}:\\"
        if not kernel.GetLogicalDrives() >> i & 1 or kernel.GetDriveTypeW(root) != 3:  # only disks that are built in
            continue
        usage = attempt(None, shutil.disk_usage, root)
        if usage and usage.total:
            name = ctypes.create_unicode_buffer(64)
            kernel.GetVolumeInformationW(root, None, 0, None, None, None, name, len(name))
            result.append(disk(root[:2], root[:2], name.value, usage.total, usage.used, usage.free))
    return result


@keep(15)
def read_disks() -> list:
    if SYSTEM == "Darwin":
        found = parse_df(run_tool("df", "-kP"))
    elif SYSTEM == "Windows":
        found = windows_disks()
    else:
        found = linux_disks()
    return sorted(found, key=lambda d: (-d["totalBytes"], d["mountpoint"]))


# --- Temperatures ----------------------------------------------------------------------------------------------------

def sensor(label: str, celsius: float, critical=None):
    """A reading, or nothing if the sensor is not connected or not a temperature."""
    if not -30 < celsius < 150 or celsius == 0:
        return None
    return {
        "label": label, "tempCelsius": round(celsius, 1),
        "criticalCelsius": critical if critical and critical > 0 else 100.0,
    }


def linux_sensors(root: str = "/sys/class") -> list:
    def zone(path):
        return sensor(read_file(f"{path}/type").strip(), int(read_file(f"{path}/temp")) / 1000.0)

    def chip(path):
        name = read_file(os.path.join(os.path.dirname(path), "name")).strip()
        label = attempt("", read_file, path.replace("_input", "_label")).strip()
        critical = attempt(None, lambda: int(read_file(path.replace("_input", "_crit"))) / 1000.0)
        return sensor(f"{name} {label}".strip(), int(read_file(path)) / 1000.0, critical)

    # One sensor that cannot be read does not hide the others.
    found = [attempt(None, chip, p) for p in sorted(glob.glob(f"{root}/hwmon/hwmon*/temp*_input"))]
    if not any(found):
        found = [attempt(None, zone, p) for p in sorted(glob.glob(f"{root}/thermal/thermal_zone*"))]
    return [s for s in found if s]


def _opt_float(value: str):
    try:
        return float(value.strip())
    except (ValueError, AttributeError):
        return None


def parse_nvidia_gpus(text: str) -> list:
    found = []
    for line in text.splitlines():
        parts = [p.strip() for p in line.split(",")]
        if len(parts) < 6:
            continue
        idx = attempt(None, int, parts[0])
        name = parts[1]
        if idx is None or not name:
            continue
        util = _opt_float(parts[2]) or 0.0
        mem_used_mib = _opt_float(parts[3]) or 0.0
        mem_total_mib = _opt_float(parts[4]) or 0.0
        temp = _opt_float(parts[5])
        power = _opt_float(parts[6]) if len(parts) > 6 else None
        power_limit = _opt_float(parts[7]) if len(parts) > 7 else None
        pstate = parts[8] if len(parts) > 8 and parts[8] not in ("", "N/A", "[N/A]", "[Not Supported]") else ""
        fan = _opt_float(parts[9]) if len(parts) > 9 else None
        entry = {
            "index": idx,
            "name": name,
            "utilizationPercent": round(util, 1),
            "memoryUsedBytes": int(mem_used_mib * 1024 * 1024),
            "memoryTotalBytes": int(mem_total_mib * 1024 * 1024),
            "tempCelsius": round(temp, 1) if temp is not None else 0.0,
            "powerWatts": round(power, 1) if power is not None else 0.0,
            "powerLimitWatts": round(power_limit, 1) if power_limit is not None else 0.0,
            "pstate": pstate,
        }
        if fan is not None:
            entry["fanPercent"] = round(fan, 1)
        found.append(entry)
    return found


@keep(3)
def read_gpus() -> list:
    if SYSTEM not in ("Linux", "Windows"):
        return []
    out = attempt(
        "", run_tool, "nvidia-smi",
        "--query-gpu=index,name,utilization.gpu,memory.used,memory.total,temperature.gpu,power.draw,power.limit,pstate,fan.speed",
        "--format=csv,noheader,nounits",
    )
    return parse_nvidia_gpus(out) if out else []


def parse_nvidia_smi(text: str) -> list:
    found = []
    for line in text.splitlines():
        parts = [p.strip() for p in line.split(",")]
        if len(parts) >= 2:
            found.append(attempt(None, lambda n=parts[0], t=parts[1]: sensor(n, float(t), 90.0)))
    return [s for s in found if s]


def nvidia_sensors() -> list:
    gpus = attempt([], read_gpus)
    found = [sensor(g["name"], g["tempCelsius"], 90.0) for g in gpus if g.get("tempCelsius")]
    return [s for s in found if s]


def extra_sensors(path: str = "", max_age: float = 300.0) -> list:
    """Optional sensors written by a privileged helper (e.g. HBA ROC temps from storcli64)."""
    target = path or os.environ.get("PULSE_EXTRA_SENSORS", "/run/pulse-sensors.json")
    if not target or not os.path.isfile(target):
        return []
    if max_age > 0 and time.time() - os.path.getmtime(target) > max_age:
        return []
    raw = json.loads(read_file(target))
    if not isinstance(raw, list):
        return []
    found = []
    for item in raw:
        if isinstance(item, dict) and "label" in item and "tempCelsius" in item:
            found.append(attempt(None, lambda i=item: sensor(str(i["label"]), float(i["tempCelsius"]), i.get("criticalCelsius"))))
    return [s for s in found if s]


def psutil_sensors() -> list:
    if not hasattr(psutil, "sensors_temperatures"):
        return []
    found = [
        sensor(f"{chip} {entry.label or ''}".strip(), entry.current, entry.critical)
        for chip, entries in psutil.sensors_temperatures().items() for entry in entries
    ]
    return [s for s in found if s]


@keep(3)
def read_temperatures() -> list:
    base = (attempt([], psutil_sensors) if psutil else []) or (linux_sensors() if SYSTEM == "Linux" else [])
    return base + attempt([], nvidia_sensors) + attempt([], extra_sensors)


def parse_pmset(text: str) -> str:
    """Whether the Mac is slowing down because it is hot: "normal" or "limited". It does not tell its temperature."""
    limits = [int(n) for n in re.findall(r"CPU_Speed_Limit\s*=\s*(\d+)", text)]
    warnings = [int(n) for n in re.findall(r"warning level\s*=\s*(\d+)", text, re.I)]
    return "limited" if any(n < 100 for n in limits) or any(n > 0 for n in warnings) else "normal"


@keep(15)
def thermal_state() -> str:
    return parse_pmset(run_tool("pmset", "-g", "therm")) if SYSTEM == "Darwin" else ""


# --- The computer ----------------------------------------------------------------------------------------------------

def uptime() -> int:
    if SYSTEM == "Darwin":
        return int(time.time()) - int(re.search(r"sec = (\d+)", run_tool("sysctl", "-n", "kern.boottime")).group(1))
    if SYSTEM == "Windows":
        import ctypes
        ctypes.windll.kernel32.GetTickCount64.restype = ctypes.c_ulonglong
        return int(ctypes.windll.kernel32.GetTickCount64() // 1000)
    return int(float(read_file("/proc/uptime").split()[0]))


@keep(3600)
def os_version() -> str:
    if SYSTEM == "Darwin":
        return platform.mac_ver()[0]
    if SYSTEM == "Linux":
        match = re.search(r'^PRETTY_NAME="?([^"\n]+)', attempt("", read_file, "/etc/os-release"), re.M)
        if match:
            return match.group(1)
    return platform.release()


def measure() -> dict:
    usage, cores = attempt((0.0, []), cpu_usage)
    model, physical = attempt(("", 0), cpu_info)
    logical = os.cpu_count() or 1
    return {
        "hostname": platform.node(),
        "os": "macOS" if SYSTEM == "Darwin" else SYSTEM,
        "osVersion": attempt("", os_version),
        "kernel": platform.release(),
        "uptimeSeconds": attempt(0, uptime),
        "cpuModel": model or platform.machine(),
        "cpuPhysicalCores": physical or logical,
        "cpuLogicalCores": logical,
        "cpuUsagePercent": usage,
        "coreUsages": cores,
        "loadAverage": [round(x, 2) for x in attempt((), lambda: os.getloadavg())],
        **attempt(memory(), read_memory),
        "temperatures": attempt([], read_temperatures),
        "gpus": attempt([], read_gpus),
        "thermalState": attempt("", thermal_state),
        "partitions": attempt([], read_disks),
    }


# --- Answering -------------------------------------------------------------------------------------------------------

class Collector:
    """
    Measures in the background, but only while someone is asking. Answers come at once, so the app sees the real speed of
    the connection, and several viewers cost no more than one.
    """

    def __init__(self, take=measure, pause=1.0, patience=30.0, fresh=5.0):
        self._take, self._pause, self._patience, self._fresh = take, pause, patience, fresh
        self._changed = threading.Condition()
        self._running = False
        self._wanted_until = 0.0
        self._count = 0
        self._latest = None
        self._latest_at = 0.0
        self._error = None

    def get(self, timeout: float = 6.0) -> dict:
        with self._changed:
            now = time.monotonic()
            self._wanted_until = now + self._patience
            count = self._count
            self._start()
            if self._latest is None or now - self._latest_at > self._fresh:
                self._changed.wait_for(lambda: self._count != count, timeout)
                if self._count == count:
                    raise TimeoutError("Measuring takes too long")
                if self._error:
                    raise self._error
            return self._latest

    def _start(self):
        if not self._running:
            self._running = True
            threading.Thread(target=self._run, daemon=True, name="collector").start()

    def _run(self):
        while True:
            result, error = None, None
            try:
                result = self._take()
            except Exception as e:
                error = e
            with self._changed:
                self._error = error
                if error is None:
                    self._latest, self._latest_at = result, time.monotonic()
                self._count += 1
                self._changed.notify_all()
                if time.monotonic() > self._wanted_until:
                    self._running = False
                    return
            time.sleep(self._pause)


class Handler(http.server.BaseHTTPRequestHandler):
    server_version = "PulseAgent"
    sys_version = ""
    timeout = 10  # a connection that says nothing is closed
    collector = Collector()

    def log_message(self, format, *args):
        pass

    def do_GET(self):
        path = urlsplit(self.path).path.rstrip("/")
        try:
            if path == "/metrics":
                self._answer(200, self.collector.get())
            elif path == "/ping":
                self._answer(200, {"status": "ok", "timestamp": int(time.time() * 1000)})
            else:
                self._answer(404, {"error": "Ask for /metrics or /ping"})
        except (ConnectionError, socket.timeout):
            pass  # the app was closed
        except Exception as e:
            attempt(None, self._answer, 500, {"error": f"{type(e).__name__}: {e}"})

    def _answer(self, code: int, data: dict):
        payload = json.dumps(data).encode("utf-8")
        self.send_response(code)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(payload)))
        self.end_headers()
        self.wfile.write(payload)


class Server(http.server.ThreadingHTTPServer):
    daemon_threads = True
    # On Windows this would let a second agent start on the same port, and both would answer at random.
    allow_reuse_address = SYSTEM != "Windows"

    def server_bind(self):
        # Without HTTPServer's lookup of the computer's own name, which can take seconds if no name server answers.
        socketserver.TCPServer.server_bind(self)
        self.server_name, self.server_port = self.server_address[:2]

    def handle_error(self, request, client_address):
        pass  # one broken connection is no reason to fill the log


def main(arguments: list) -> int:
    if arguments == ["--once"]:
        print(json.dumps(measure(), indent=2))
        return 0
    if arguments:
        print(__doc__.strip(), file=sys.stderr)
        return 2
    address, port = os.environ.get("PULSE_BIND", "0.0.0.0"), os.environ.get("PULSE_PORT", "9190")
    try:
        server = Server((address, int(port)), Handler)
    except (ValueError, OverflowError):
        print(f"PULSE_PORT is not a port: {port}", file=sys.stderr)
        return 2
    except OSError as e:
        print(f"Cannot answer on {address}:{port}. Is the agent already running? ({e})", file=sys.stderr)
        return 1
    print(f"PulseAgent answers on http://{address}:{port}/metrics ({'with' if psutil else 'without'} psutil)", flush=True)
    with server:
        try:
            server.serve_forever()
        except KeyboardInterrupt:
            pass
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
