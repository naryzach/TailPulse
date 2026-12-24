package com.naryzach.tailpulse.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Socket

/** How many milliseconds it takes to open a connection. Throws if nobody answers on the port. */
suspend fun connect(host: String, port: Int, timeoutMs: Int = 3000): Long = withContext(Dispatchers.IO) {
    val start = System.nanoTime()
    Socket().use { it.connect(InetSocketAddress(host, port), timeoutMs) }
    millisSince(start)
}

/** How many milliseconds the computer takes to answer, or null if it does not. "Nobody listens here" is an answer too. */
suspend fun ping(host: String, ports: List<Int>): Long? = coroutineScope {
    ports.distinct().map { port ->
        async(Dispatchers.IO) {
            val start = System.nanoTime()
            try {
                Socket().use { it.connect(InetSocketAddress(host, port), 1500) }
                millisSince(start)
            } catch (e: Exception) {
                if (isRefused(e)) millisSince(start) else null
            }
        }
    }.awaitAll().filterNotNull().minOrNull()
}

private fun millisSince(start: Long): Long = ((System.nanoTime() - start) / 1_000_000).coerceAtLeast(1)
