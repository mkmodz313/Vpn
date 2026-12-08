package com.mkmodz.vpn.vpn

import com.mkmodz.vpn.data.Server

/** Builds standard wg-quick style config text, parsed later by the WireGuard library. */
object ConfigBuilder {
    fun build(server: Server, privateKey: String, dnsOverride: String? = null): String {
        server.importedConfig?.let { return it }
        val host = server.host.trim()
        val endpoint =
            if (host.contains(':') && !host.startsWith("[")) "[$host]:${server.port}" else "$host:${server.port}"
        val dns = (dnsOverride?.takeIf { it.isNotBlank() } ?: server.dns).trim()
        return buildString {
            appendLine("[Interface]")
            appendLine("PrivateKey = $privateKey")
            appendLine("Address = ${server.clientAddress.trim()}")
            if (dns.isNotEmpty()) appendLine("DNS = $dns")
            appendLine()
            appendLine("[Peer]")
            appendLine("PublicKey = ${server.publicKey.trim()}")
            // Route all IPv4 and IPv6 through the tunnel so neither family can leak.
            appendLine("AllowedIPs = 0.0.0.0/0, ::/0")
            appendLine("Endpoint = $endpoint")
            appendLine("PersistentKeepalive = 25")
        }
    }
}
