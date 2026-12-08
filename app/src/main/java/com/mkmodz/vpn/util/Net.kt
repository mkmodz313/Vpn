package com.mkmodz.vpn.util

import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URL
import javax.net.ssl.HttpsURLConnection

object Net {
    /** Real public IP as seen by an external HTTPS echo service. Returns null on failure. */
    fun publicIp(): String? = runCatching {
        val c = URL("https://api.ipify.org").openConnection() as HttpsURLConnection
        c.connectTimeout = 6000; c.readTimeout = 6000
        c.inputStream.bufferedReader().use { it.readText().trim() }.takeIf { it.length in 3..45 }
    }.getOrNull()

    /** ICMP/echo reachability time in ms, or null when the host does not answer. */
    fun ping(host: String): Int? = runCatching {
        val addr = InetAddress.getByName(host)
        val t0 = System.nanoTime()
        if (addr.isReachable(2000)) ((System.nanoTime() - t0) / 1_000_000).toInt().coerceAtLeast(1) else null
    }.getOrNull()
}

fun formatBytes(b: Long): String {
    if (b < 1024) return "$b B"
    val units = arrayOf("KB", "MB", "GB", "TB")
    var v = b / 1024.0; var i = 0
    while (v >= 1024 && i < units.lastIndex) { v /= 1024; i++ }
    return "%.1f %s".format(v, units[i])
}

fun formatSpeed(bps: Long) = formatBytes(bps) + "/s"

fun formatDuration(ms: Long): String {
    val s = ms / 1000
    return "%02d:%02d:%02d".format(s / 3600, (s % 3600) / 60, s % 60)
}
