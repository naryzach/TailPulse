package com.naryzach.tailpulse.data

fun percentOf(part: Long, whole: Long): Float =
    if (whole > 0) (part.toFloat() / whole.toFloat() * 100f).coerceIn(0f, 100f) else 0f

/** What the agent on a computer measured. */
fun agentSnapshot(serverId: String, metrics: PulseMetrics, pingMs: Long, now: Long = System.currentTimeMillis()): ServerHealthSnapshot {
    val disk = mainPartition(metrics.partitions)
    return ServerHealthSnapshot(
        serverId = serverId,
        isOnline = true,
        pingMs = pingMs,
        metricsAt = now,
        cpuPercent = metrics.cpuUsagePercent,
        ramPercent = percentOf(metrics.ramUsedBytes, metrics.ramTotalBytes),
        ramUsedBytes = metrics.ramUsedBytes,
        ramTotalBytes = metrics.ramTotalBytes,
        diskPercent = disk?.let { if (it.percent > 0f) it.percent else percentOf(it.usedBytes, it.totalBytes) } ?: 0f,
        primaryStorageName = when (disk?.mountpoint) {
            null -> ""
            "/System/Volumes/Data" -> "Macintosh HD"
            "/" -> "Root (/)"
            else -> disk.mountpoint
        },
        primaryStorageUsedBytes = disk?.usedBytes ?: 0,
        primaryStorageTotalBytes = disk?.totalBytes ?: 0,
        primaryStorageFreeBytes = disk?.freeBytes ?: 0,
        maxTempCelsius = metrics.temperatures.maxOfOrNull { it.tempCelsius },
        rawPulseMetrics = metrics
    )
}

private fun mainPartition(partitions: List<StoragePartition>): StoragePartition? =
    // On a Mac this holds everything the user has. "/" is only the sealed system.
    partitions.find { it.mountpoint == "/System/Volumes/Data" && it.totalBytes > 0 }
        ?: partitions.sortedBy { it.mountpoint }.maxByOrNull { it.totalBytes }

/**
 * What Proxmox measured. The details that are asked for less often stay, and so do the [guests] and the [storage] if they
 * are null because Proxmox did not send them this time.
 */
fun ServerHealthSnapshot?.withProxmox(
    serverId: String,
    status: PveNodeStatus,
    nodeName: String,
    guests: List<PveGuestItem>?,
    storage: List<PveStorageItem>?,
    pingMs: Long,
    now: Long = System.currentTimeMillis(),
    pulseMetrics: PulseMetrics? = null
): ServerHealthSnapshot {
    val previous = this ?: ServerHealthSnapshot(serverId, isOnline = true)
    val allGuests = guests ?: previous.pveGuests
    val pools = storage ?: previous.pveStorage
    val main = pools.filter { it.total > 0 }.maxWithOrNull(compareBy({ it.active }, { it.total }))
    val rootfs = status.rootfs
    val mergedPulse = pulseMetrics ?: previous.rawPulseMetrics
    val maxTemp = mergedPulse?.temperatures?.maxOfOrNull { it.tempCelsius }
        ?: mergedPulse?.gpus?.filter { it.tempCelsius > 0f }?.maxOfOrNull { it.tempCelsius }
        ?: previous.maxTempCelsius
    return previous.copy(
        isOnline = true,
        pingMs = pingMs,
        metricsAt = now,
        errorMessage = null,
        cpuPercent = (status.cpu * 100).toFloat().coerceIn(0f, 100f),
        ramPercent = percentOf(status.memory.used, status.memory.total),
        ramUsedBytes = status.memory.used,
        ramTotalBytes = status.memory.total,
        diskPercent = if (main != null) percentOf(main.used, main.total) else percentOf(rootfs.used, rootfs.total),
        primaryStorageName = main?.storage ?: "Root (/)",
        primaryStorageUsedBytes = main?.used ?: rootfs.used,
        primaryStorageTotalBytes = main?.total ?: rootfs.total,
        primaryStorageFreeBytes = main?.avail ?: rootfs.avail,
        maxTempCelsius = maxTemp,
        guestCountRunning = allGuests.count { it.status.equals("running", ignoreCase = true) },
        guestCountTotal = allGuests.count { it.template == 0 },
        rawPulseMetrics = mergedPulse,
        rawPveStatus = status,
        resolvedPveNodeName = nodeName,
        pveGuests = allGuests,
        pveStorage = pools
    )
}
