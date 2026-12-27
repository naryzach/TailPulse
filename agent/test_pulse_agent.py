"""Run with: python3 -m unittest discover agent"""

import json
import os
import socket
import tempfile
import threading
import time
import unittest
import urllib.error
import urllib.request

import pulse_agent as agent

GB = 1024 ** 3


class Parsing(unittest.TestCase):
    def test_linux_cores_are_measured_one_by_one(self):
        before = "cpu  0 0 0 0\ncpu0 100 0 100 800 0 0 0 0 0 0\ncpu1 100 0 100 800 0 0 0 0 0 0\nintr 5"
        after = "cpu  0 0 0 0\ncpu0 200 0 100 800 0 0 0 0 0 0\ncpu1 100 0 100 850 50 0 0 0 0 0\nintr 9"
        samples = iter([agent.parse_proc_stat(before), agent.parse_proc_stat(after)])
        meter = agent.CpuMeter(ticks=lambda: next(samples), sleep=lambda _: None)
        self.assertEqual((50.0, [100.0, 0.0]), meter.read())

    def test_cpu_use_is_taken_since_the_last_question(self):
        samples = iter([[(0, 0)], [(5, 10)], [(5, 30)], [(6, 30)]])
        clock = iter([1.0, 2.0, 3.0, 4.0])
        pauses = []
        meter = agent.CpuMeter(lambda: next(samples), lambda: next(clock), pauses.append)
        self.assertEqual(50.0, meter.read()[0])
        self.assertEqual(0.0, meter.read()[0])
        self.assertEqual([0.3], pauses)

    def test_the_first_sample_of_top_is_not_used(self):
        text = "CPU usage: 3.0% user, 2.0% sys, 95.0% idle\n\nCPU usage: 40.5% user, 10.0% sys, 49.5% idle \n"
        self.assertEqual(50.5, agent.parse_top(text))

    def test_cpu_names(self):
        intel = "processor : 0\nmodel name : Intel(R) N100\nphysical id : 0\ncore id : 0\n\n" \
                "processor : 1\nmodel name : Intel(R) N100\nphysical id : 0\ncore id : 0\n\n" \
                "processor : 2\nmodel name : Intel(R) N100\nphysical id : 0\ncore id : 1\n"
        self.assertEqual(("Intel(R) N100", 2), agent.parse_cpuinfo(intel))
        self.assertEqual(("Raspberry Pi 5", 0), agent.parse_cpuinfo("processor : 0\nBogoMIPS : 108\nModel : Raspberry Pi 5\n"))

    def test_linux_memory(self):
        m = agent.parse_meminfo("MemTotal: 1000 kB\nMemFree: 100 kB\nMemAvailable: 400 kB\nCached: 250 kB\nSwapTotal: 50 kB\nSwapFree: 20 kB\n")
        self.assertEqual((1000, 600, 400, 50, 30), tuple(
            m[k] // 1024 for k in ("ramTotalBytes", "ramUsedBytes", "ramFreeBytes", "swapTotalBytes", "swapUsedBytes")
        ))

    def test_mac_memory(self):
        text = (
            "Mach Virtual Memory Statistics: (page size of 16384 bytes)\n"
            "Pages free:                               10000.\n"
            "Pages active:                             65536.\n"
            "Pages wired down:                         32768.\n"
            '"Translation faults":                 999999999.\n'
            "Pages occupied by compressor:             16384.\n"
        )
        m = agent.parse_vm_stat(text, 16 * GB, "total = 2048.00M  used = 512.00M  free = 1536.00M  (encrypted)")
        self.assertEqual(GB // 2, m["ramWiredBytes"])
        self.assertEqual(GB // 4, m["ramCompressedBytes"])
        self.assertEqual(GB * 7 // 4, m["ramUsedBytes"])
        self.assertEqual((2 * GB, GB // 2), (m["swapTotalBytes"], m["swapUsedBytes"]))

    def test_each_disk_is_listed_once(self):
        mounts = (
            "sysfs /sys sysfs rw 0 0\n"
            "/dev/sda2 / ext4 rw 0 0\n"
            "/dev/sda2 /var/lib/docker/somewhere ext4 rw 0 0\n"
            "/dev/loop3 /snap/core/1 squashfs ro 0 0\n"
            "/dev/sdb1 /mnt/My\\040Disk btrfs rw 0 0\n"
            "tank/media/films /tank/media/films zfs rw 0 0\n"
            "tank /tank zfs rw 0 0\n"
            "nas:/share /mnt/nas nfs4 rw 0 0\n"
        )
        self.assertEqual(
            [("/", "/dev/sda2", "ext4"), ("/mnt/My Disk", "/dev/sdb1", "btrfs"), ("/tank", "tank", "zfs")],
            agent.parse_mounts(mounts),
        )

    def test_the_disk_of_a_container(self):
        self.assertEqual([("/", "overlay", "overlay")], agent.parse_mounts("overlay / overlay rw 0 0\nproc /proc proc rw 0 0\n"))

    def test_mac_disks(self):
        text = (
            "Filesystem     1024-blocks      Used Available Capacity  Mounted on\n"
            "/dev/disk3s1s1   482797652  10000000 200000000     5%    /\n"
            "devfs                  205       205         0   100%    /dev\n"
            "/dev/disk3s6     482797652   1048596 200000000     1%    /System/Volumes/VM\n"
            "/dev/disk3s5     482797652 250000000 200000000    56%    /System/Volumes/Data\n"
            "map auto_home            0         0         0   100%    /System/Volumes/Data/home\n"
            "/dev/disk5s1     976762584 100000000 876762584    11%    /Volumes/Time Machine\n"
        )
        disks = agent.parse_df(text)
        self.assertEqual(["/", "/System/Volumes/Data", "/Volumes/Time Machine"], [d["mountpoint"] for d in disks])
        self.assertEqual(55.6, disks[1]["percent"])

    def test_a_cool_mac_is_not_reported_as_hot(self):
        cool = "Note: No thermal warning level has been recorded\nNote: No performance warning level has been recorded\n"
        self.assertEqual("normal", agent.parse_pmset(cool))
        self.assertEqual("normal", agent.parse_pmset("CPU_Scheduler_Limit \t= 100\nCPU_Speed_Limit \t= 100\n"))
        self.assertEqual("limited", agent.parse_pmset("CPU_Scheduler_Limit \t= 100\nCPU_Speed_Limit \t= 62\n"))

    def test_one_broken_sensor_does_not_hide_the_others(self):
        with tempfile.TemporaryDirectory() as root:
            for i, (kind, value) in enumerate([("broken", "not a number"), ("cpu-thermal", "51234"), ("unplugged", "-274000")]):
                folder = os.path.join(root, "thermal", f"thermal_zone{i}")
                os.makedirs(folder)
                for name, text in (("type", kind), ("temp", value)):
                    with open(os.path.join(folder, name), "w") as f:
                        f.write(text + "\n")
            self.assertEqual([{"label": "cpu-thermal", "tempCelsius": 51.2, "criticalCelsius": 100.0}], agent.linux_sensors(root))

    def test_nvidia_and_extra_sensors(self):
        self.assertEqual(
            [{"label": "NVIDIA GeForce GTX 1660 Ti", "tempCelsius": 42.0, "criticalCelsius": 90.0}],
            agent.parse_nvidia_smi("NVIDIA GeForce GTX 1660 Ti, 42\n"),
        )
        gpus = agent.parse_nvidia_gpus(
            "0, NVIDIA GeForce GTX 1660 Ti, 12, 4096, 6144, 43, 24.11, 120.00, P2, 47\n"
            "1, Tesla T4, 0, 0, 15360, 35, 10.5, 70.0, P8, [N/A]\n"
        )
        self.assertEqual(2, len(gpus))
        self.assertEqual(
            {
                "index": 0, "name": "NVIDIA GeForce GTX 1660 Ti",
                "utilizationPercent": 12.0,
                "memoryUsedBytes": 4096 * 1024 * 1024,
                "memoryTotalBytes": 6144 * 1024 * 1024,
                "tempCelsius": 43.0, "powerWatts": 24.1, "powerLimitWatts": 120.0,
                "pstate": "P2", "fanPercent": 47.0,
            },
            gpus[0],
        )
        self.assertNotIn("fanPercent", gpus[1])
        with tempfile.TemporaryDirectory() as tmp:
            p = os.path.join(tmp, "sensors.json")
            with open(p, "w") as f:
                json.dump([
                    {"label": "SAS9300-16i C0 ROC", "tempCelsius": 53, "criticalCelsius": 90.0},
                    {"label": "bad", "tempCelsius": 0},
                ], f)
            self.assertEqual(
                [{"label": "SAS9300-16i C0 ROC", "tempCelsius": 53.0, "criticalCelsius": 90.0}],
                agent.extra_sensors(p),
            )
            old = time.time() - 600
            os.utime(p, (old, old))
            self.assertEqual([], agent.extra_sensors(p, max_age=300.0))


class ThisComputer(unittest.TestCase):
    """Measures the computer that runs the tests."""

    def check(self):
        agent.measure()
        time.sleep(0.5)
        m = agent.measure()
        json.dumps(m)
        self.assertTrue(m["hostname"] and m["cpuModel"] and m["osVersion"], m)
        self.assertGreater(m["uptimeSeconds"], 0)
        self.assertGreater(m["ramTotalBytes"], m["ramUsedBytes"])
        self.assertGreater(m["ramUsedBytes"], 0)
        self.assertTrue(m["partitions"], m)
        self.assertTrue(all(d["totalBytes"] >= d["usedBytes"] > 0 for d in m["partitions"]), m["partitions"])
        self.assertTrue(0 <= m["cpuUsagePercent"] <= 100)
        return m

    def test_with_what_python_brings(self):
        saved, agent.psutil = agent.psutil, None
        try:
            m = self.check()
            if agent.SYSTEM != "Darwin":
                self.assertEqual(m["cpuLogicalCores"], len(m["coreUsages"]))
        finally:
            agent.psutil = saved

    @unittest.skipUnless(agent.psutil, "psutil is not installed")
    def test_with_psutil(self):
        self.assertEqual(self.check()["cpuLogicalCores"], len(agent.measure()["coreUsages"]))

    def test_cpu_work_is_seen(self):
        stop = time.monotonic() + 1.0
        meter = agent.CpuMeter()
        if agent.SYSTEM == "Darwin" and not agent.psutil:
            self.skipTest("measured by top")
        meter.read()
        while time.monotonic() < stop:
            sum(range(1000))
        usage, cores = meter.read()
        self.assertGreater(usage, 0)
        self.assertGreater(max(cores), 20)


class Answering(unittest.TestCase):
    def setUp(self):
        self.taken = 0

        def take():
            self.taken += 1
            if self.fail:
                raise ValueError("no luck")
            return {"number": self.taken}

        self.fail = False
        self.collector = agent.Collector(take, pause=0.05, patience=0.3, fresh=0.5)
        handler = type("TestHandler", (agent.Handler,), {"collector": self.collector, "timeout": 1})
        self.server = agent.Server(("127.0.0.1", 0), handler)
        threading.Thread(target=self.server.serve_forever, daemon=True).start()

    def tearDown(self):
        self.server.shutdown()
        self.server.server_close()

    def ask(self, path):
        try:
            with urllib.request.urlopen(f"http://127.0.0.1:{self.server.server_port}{path}", timeout=5) as r:
                return r.status, json.load(r), r.headers
        except urllib.error.HTTPError as e:
            return e.code, json.load(e), e.headers

    def test_metrics_and_ping(self):
        self.assertEqual((200, {"number": 1}), self.ask("/metrics")[:2])
        self.assertEqual(200, self.ask("/metrics/?x=1")[0])
        self.assertEqual("ok", self.ask("/ping")[1]["status"])
        self.assertEqual(404, self.ask("/other")[0])

    def test_websites_cannot_read_the_answer(self):
        self.assertIsNone(self.ask("/metrics")[2]["Access-Control-Allow-Origin"])

    def test_a_silent_connection_does_not_block_the_others(self):
        with socket.create_connection(("127.0.0.1", self.server.server_port)):
            start = time.monotonic()
            self.assertEqual(200, self.ask("/metrics")[0])
            self.assertLess(time.monotonic() - start, 0.9)

    def test_a_failure_is_explained_and_the_next_answer_works(self):
        self.fail = True
        self.assertEqual((500, {"error": "ValueError: no luck"}), self.ask("/metrics")[:2])
        self.fail = False
        time.sleep(0.2)
        self.assertEqual(200, self.ask("/metrics")[0])

    def test_nothing_is_measured_when_nobody_asks(self):
        self.ask("/metrics")
        time.sleep(0.8)
        taken = self.taken
        time.sleep(0.3)
        self.assertEqual(taken, self.taken)
        self.assertGreater(self.ask("/metrics")[1]["number"], taken)

    def test_a_second_agent_on_the_same_port_says_so(self):
        os.environ.update(PULSE_BIND="127.0.0.1", PULSE_PORT=str(self.server.server_port))
        try:
            self.assertEqual(1, agent.main([]))
            os.environ["PULSE_PORT"] = "many"
            self.assertEqual(2, agent.main([]))
        finally:
            del os.environ["PULSE_BIND"], os.environ["PULSE_PORT"]


if __name__ == "__main__":
    unittest.main()
