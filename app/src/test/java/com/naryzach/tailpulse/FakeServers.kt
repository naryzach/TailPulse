package com.naryzach.tailpulse

import com.naryzach.tailpulse.data.ConnectionMode
import com.naryzach.tailpulse.data.ServerNode
import com.naryzach.tailpulse.data.ServerType
import okhttp3.Headers
import okhttp3.Protocol
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import okio.ByteString.Companion.toByteString
import java.net.ServerSocket
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

class Asked(val what: String, val body: String, val headers: Headers)

fun status(code: Int, reason: String): MockResponse = MockResponse().setStatus("HTTP/1.1 $code $reason")

fun data(json: String): MockResponse = MockResponse().setBody("""{"data":$json}""")

/** A Proxmox server on this computer that answers like a real one, with made-up machines. */
class FakeProxmox(private vararg val nodes: String = arrayOf("pve")) : AutoCloseable {
    /** Answers that differ from the usual ones, by path and without the "/api2/json". */
    val answers = ConcurrentHashMap<String, () -> MockResponse>()
    val asked = CopyOnWriteArrayList<Asked>()
    val terminal = FakeTerminal()

    private val certificate = HeldCertificate.Builder().commonName("pve").addSubjectAlternativeName("localhost").build()
    private val web = MockWebServer().apply {
        useHttps(HandshakeCertificates.Builder().heldCertificate(certificate).build().sslSocketFactory(), false)
        protocols = listOf(Protocol.HTTP_1_1) // like the real one, which explains errors in the status line
        dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty().removePrefix("/api2/json")
                asked += Asked("${request.method} $path", request.body.readUtf8(), request.headers)
                return answers[path.substringBefore('?')]?.invoke() ?: answer(path.substringBefore('?'))
            }
        }
        start()
    }

    fun node(id: String = "pve", nodeName: String = "pve", password: String = "") = ServerNode(
        id = id, name = "Proxmox in the basement", type = ServerType.PROXMOX, host = "localhost", port = web.port,
        connectionMode = ConnectionMode.PROXMOX_API, pveNodeName = nodeName, tokenUser = "root@pam!tailpulse",
        tokenSecret = "0000-1111", pvePassword = password
    )

    fun questions(): List<String> = asked.map { it.what }

    private fun answer(path: String): MockResponse {
        if (path == "/nodes") return data(nodes.joinToString(",", "[", "]") { """{"node":"$it","status":"online"}""" })
        if (path == "/cluster/status") {
            // The last one is the one that answers here
            val list = nodes.map { """{"type":"node","name":"$it","id":"node/$it","online":1,"local":${if (it == nodes.last()) 1 else 0}}""" }
            val cluster = """{"type":"cluster","name":"lab","id":"cluster","nodes":${nodes.size},"quorate":1}"""
            return data((if (nodes.size > 1) list + cluster else list).joinToString(",", "[", "]"))
        }
        if (path == "/access/ticket") return data("""{"username":"root@pam","ticket":"PVE:root@pam:1","CSRFPreventionToken":"csrf"}""")
        val node = path.removePrefix("/nodes/").substringBefore('/')
        if (node !in nodes) return status(500, "hostname lookup '$node' failed - failed to get address info: $node: Name or service not known")
        val now = System.currentTimeMillis() / 1000
        return when (val what = path.removePrefix("/nodes/$node")) {
            "/status" -> data(NODE_STATUS)
            "/qemu" -> data(VMS)
            "/lxc" -> data(CONTAINERS)
            "/storage" -> data(STORAGE)
            "/network" -> data(NETWORK)
            "/disks/list" -> data(DISKS)
            "/services" -> data(SERVICES)
            "/apt/update" -> data(UPDATES)
            "/tasks" -> data(
                """[{"type":"vzdump","id":"","user":"root@pam","status":"OK","starttime":${now - 5 * 3600},"endtime":${now - 4 * 3600}},
                {"type":"aptupdate","id":"","user":"root@pam","status":"command 'apt-get update' failed: exit code 100","starttime":${now - 90000},"endtime":${now - 89990}},
                {"type":"vzdump","id":"104","user":"backup@pve","status":"WARNINGS: 2","starttime":${now - 200000},"endtime":${now - 199000}},
                {"type":"qmstart","id":"101","user":"root@pam","starttime":${now - 20}}]"""
            )
            "/termproxy" -> data("""{"port":5900,"ticket":"PVEVNC:abc/+=","user":"root@pam","upid":"UPID:1"}""")
            "/vncwebsocket" -> MockResponse().withWebSocketUpgrade(terminal)
            "/lxc/104/config" -> data("""{"net0":"name=eth0,bridge=vmbr0,hwaddr=BC:24:11:11:22:33,ip=dhcp","ostype":"debian","onboot":1}""")
            "/lxc/104/interfaces" -> data("""[{"name":"lo","inet":"127.0.0.1/8"},{"name":"eth0","hwaddr":"bc:24:11:11:22:33","inet":"192.168.1.53/24"}]""")
            "/qemu/101/config" -> data("""{"net0":"virtio=AA:BB:CC:DD:EE:FF,bridge=vmbr0","ostype":"l26","agent":"1","onboot":1}""")
            "/qemu/101/agent/network-get-interfaces" -> data(
                """{"result":[{"name":"ens18","hardware-address":"aa:bb:cc:dd:ee:ff","ip-addresses":[
                {"ip-address":"192.168.1.40","ip-address-type":"ipv4","prefix":24},
                {"ip-address":"fd7a:115c:a1e0:ab12:4843:cd96:6258:b240","ip-address-type":"ipv6","prefix":128}]}]}"""
            )
            "/qemu/102/agent/network-get-interfaces" -> status(500, "QEMU guest agent is not running")
            else -> if (what.endsWith("/config")) data("""{"ostype":"win11"}""") else data("null")
        }
    }

    override fun close() = web.shutdown()

    private companion object {
        const val NODE_STATUS = """{"uptime":1893600,"cpu":0.2345,"wait":0.0123,
            "memory":{"total":67430219776,"used":41204350976,"free":26225868800},"swap":{"total":8589930496,"used":268435456,"free":8321495040},
            "rootfs":{"total":100861726720,"used":21474836480,"free":79386890240,"avail":74214359040},
            "cpuinfo":{"model":"AMD Ryzen 9 7940HS w/ Radeon 780M Graphics","cpus":16,"sockets":1,"cores":8,"mhz":"3992.499"},
            "kversion":"Linux 6.8.12-4-pve #1 SMP PREEMPT_DYNAMIC PMX 6.8.12-4","pveversion":"pve-manager/8.3.0/c1689ccb1065a83b","loadavg":["1.92","1.75","1.60"]}"""
        const val VMS = """[{"vmid":101,"name":"home-assistant","status":"running","cpu":0.043,"cpus":2,"mem":3221225472,"maxmem":4294967296,"disk":0,
            "maxdisk":34359738368,"uptime":1890000,"netin":5368709120,"netout":2147483648,"diskread":1073741824,"diskwrite":7516192768,"tags":"home;always-on"},
            {"vmid":102,"name":"windows-11-for-the-label-printer-in-the-workshop","status":"running","cpu":0.71,"cpus":4,"mem":15032385536,"maxmem":17179869184,"disk":0,"maxdisk":137438953472,"uptime":7200},
            {"vmid":9000,"name":"debian-12-template","status":"stopped","cpus":2,"maxmem":2147483648,"maxdisk":8589934592,"template":1}]"""
        const val CONTAINERS = """[{"vmid":"104","name":"pihole","status":"running","cpu":0.002,"cpus":0.5,"mem":88080384,"maxmem":536870912,"disk":1503238553,"maxdisk":4294967296,"uptime":1893000},
            {"vmid":"105","name":"old-wiki","status":"stopped","cpus":1,"mem":0,"maxmem":1073741824,"disk":0,"maxdisk":8589934592}]"""
        const val STORAGE = """[{"storage":"tank","type":"zfspool","content":"images,rootdir","active":1,"enabled":1,"used":3298534883328,"avail":2199023255552,"total":5497558138880},
            {"storage":"local","type":"dir","content":"iso,vztmpl,backup,snippets,import,images,rootdir","active":1,"enabled":1,"used":21474836480,"avail":74214359040,"total":100861726720},
            {"storage":"old-nas","type":"nfs","content":"backup","active":0,"enabled":0,"used":0,"avail":0,"total":0},
            {"storage":"usb-backup","type":"dir","content":"backup","active":0,"enabled":1,"used":0,"avail":0,"total":0}]"""
        const val NETWORK = """[{"iface":"vmbr0","type":"bridge","active":1,"address":"192.168.1.10","cidr":"192.168.1.10/24","gateway":"192.168.1.1","bridge_ports":"enp3s0","autostart":1},
            {"iface":"enp3s0","type":"eth","active":1},{"iface":"wlp4s0","type":"eth"}]"""
        const val DISKS = """[{"devpath":"/dev/nvme0n1","model":"Samsung SSD 990 PRO 2TB","serial":"S7KHNJ0X123456","size":2000398934016,"type":"nvme","health":"PASSED","wearout":97,"used":"LVM","rpm":0},
            {"devpath":"/dev/sda","model":"WDC WD60EFPX-68C5ZN0","serial":"WD-WX12D3456789","size":6001175126016,"type":"hdd","health":"FAILED!","wearout":"N/A","used":"ZFS","rpm":5400}]"""
        const val SERVICES = """[{"service":"pveproxy","name":"pveproxy","desc":"PVE API Proxy Server","state":"running","unit-state":"enabled"},
            {"service":"corosync","name":"corosync","desc":"Corosync Cluster Engine","state":"dead","unit-state":"enabled"},
            {"service":"postfix","name":"postfix","desc":"Postfix Mail Transport Agent","state":"exited","unit-state":"enabled"},
            {"service":"ksmtuned","name":"ksmtuned","desc":"Kernel Samepage Merging (KSM) Tuning Daemon","state":"failed","unit-state":"enabled"},
            {"service":"syslog","name":"syslog","desc":"syslog.service","state":"dead","unit-state":"not-found"},
            {"service":"spiceproxy","name":"spiceproxy","desc":"PVE SPICE Proxy Server","state":"dead","unit-state":"disabled"}]"""
        const val UPDATES = """[{"Package":"proxmox-kernel-6.8","Title":"Latest Proxmox Kernel Image","OldVersion":"6.8.12-4","Version":"6.8.12-5"},
            {"Package":"pve-manager","OldVersion":"8.3.0","Version":"8.3.2"},{"Package":"libssl3","OldVersion":"3.0.15-1~deb12u1","Version":"3.0.16-1~deb12u1"},
            {"Package":"curl","Version":"7.88.1-10+deb12u12"},{"Package":"openssh-server","Version":"1:9.2p1-2+deb12u5"},{"Package":"base-files","Version":"12.4+deb12u10"},
            {"Package":"tzdata","Version":"2026c-0+deb12u1"},{"Package":"vim-common","Version":"2:9.0.1378-2+deb12u2"}]"""
    }
}

/** The other end of the terminal: says OK to whoever greets it, and then writes [greeting]. */
class FakeTerminal : WebSocketListener() {
    val received = CopyOnWriteArrayList<String>()
    val sockets = CopyOnWriteArrayList<WebSocket>()
    @Volatile var greeting = "OK".toByteArray() + "Linux pve 6.8.12-4-pve\r\n\u001b[1;32mroot@pve\u001b[0m:~# ".toByteArray()

    override fun onMessage(webSocket: WebSocket, text: String) {
        if (webSocket !in sockets) {
            sockets += webSocket
            write(greeting)
        }
        received += text
    }

    override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
        webSocket.close(1000, null)
    }

    fun write(bytes: ByteArray) {
        sockets.last().send(bytes.toByteString())
    }
}

/** The agent of a computer, on this computer. */
class FakeAgent(@Volatile var answer: () -> MockResponse) : AutoCloseable {
    private val web = MockWebServer().apply {
        dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = answer()
        }
        start()
    }
    val port: Int get() = web.port
    val requestCount: Int get() = web.requestCount

    override fun close() = web.shutdown()

    companion object {
        fun mac() = FakeAgent { MockResponse().setBody(MAC) }
        fun linux() = FakeAgent { MockResponse().setBody(LINUX) }

        private const val MAC = """{"hostname":"studio.local","os":"macOS","osVersion":"macOS 26.1","uptimeSeconds":432000,"cpuModel":"Apple M4 Max",
            "cpuPhysicalCores":16,"cpuLogicalCores":16,"cpuUsagePercent":18.4,"coreUsages":[],"loadAverage":[3.12,2.80,2.41],
            "ramTotalBytes":68719476736,"ramUsedBytes":42949672960,"ramFreeBytes":25769803776,"ramWiredBytes":6442450944,"ramCompressedBytes":4294967296,
            "swapTotalBytes":0,"swapUsedBytes":0,"temperatures":[],"thermalState":"limited","partitions":[
            {"mountpoint":"/","device":"/dev/disk3s1s1","fstype":"apfs","totalBytes":994662584320,"usedBytes":11000000000,"freeBytes":301000000000,"percent":3.5},
            {"mountpoint":"/System/Volumes/Data","device":"/dev/disk3s5","fstype":"apfs","totalBytes":994662584320,"usedBytes":693662584320,"freeBytes":301000000000,"percent":69.7}],
            "somethingNew":{"a":1}}"""
        private const val LINUX = """{"hostname":"media-box","os":"Linux","osVersion":"Ubuntu 24.04.1 LTS","uptimeSeconds":90000,"cpuModel":"Intel(R) Core(TM) i7-8700 CPU @ 3.20GHz",
            "cpuPhysicalCores":6,"cpuLogicalCores":12,"cpuUsagePercent":91.2,"coreUsages":[99.0,88.5,70.2,64.9,100.0,12.0,3.4,0.0,55.0,66.0,77.0],"loadAverage":[11.2,9.5,6.1],
            "ramTotalBytes":33554432000,"ramUsedBytes":12884901888,"ramFreeBytes":20669530112,"swapTotalBytes":2147483648,"swapUsedBytes":536870912,
            "temperatures":[{"label":"coretemp Package id 0","tempCelsius":86.0,"criticalCelsius":100.0},{"label":"nvme Composite","tempCelsius":45.9,"criticalCelsius":84.8},
            {"label":"acpitz temp1","tempCelsius":27.8,"criticalCelsius":119.0}],"partitions":[
            {"mountpoint":"/","device":"/dev/nvme0n1p2","fstype":"ext4","totalBytes":502392610816,"usedBytes":120392610816,"freeBytes":356000000000,"percent":25.3},
            {"mountpoint":"/srv/media/films-and-series-from-the-old-server","device":"/dev/sdb1","fstype":"ext4","totalBytes":15872000000000,"usedBytes":14872000000000,"freeBytes":200000000000,"percent":98.7}]}"""
    }
}

/** A port on which nobody listens. */
fun closedPort(): Int = ServerSocket(0).use { it.localPort }
