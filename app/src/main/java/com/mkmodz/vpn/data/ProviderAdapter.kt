package com.mkmodz.vpn.data

import com.wireguard.config.Config
import java.io.BufferedReader
import java.io.StringReader
import java.util.UUID

/**
 * Mode B contract. A provider module turns a provider's *documented / authorized* output
 * into [Server] entries. Add a new provider by implementing this interface only when that
 * provider publishes an API or WireGuard configs for third-party clients.
 */
interface ProviderAdapter {
    val id: String
    val displayName: String
    val description: String
    /** True if the adapter needs credentials before it can list servers. */
    val needsCredentials: Boolean
    suspend fun listServers(credentials: String?): List<Server>
}

/**
 * Built-in adapter: WireGuard .conf files that a provider lets you download for use in any
 * WireGuard client. No provider API is called, so nothing here can be wrong about an endpoint.
 */
object ImportedWireGuardAdapter : ProviderAdapter {
    override val id = "imported"
    override val displayName = "Imported WireGuard config"
    override val description = "Paste or open a .conf file from your provider or your own server."
    override val needsCredentials = false
    override suspend fun listServers(credentials: String?): List<Server> = emptyList()

    /** Validates with the real WireGuard parser; throws on invalid input. */
    fun parse(name: String, countryCode: String, city: String, confText: String): Server {
        Config.parse(BufferedReader(StringReader(confText)))
        var endpoint = ""; var dns = ""; var pub = ""; var addr = ""
        for (raw in confText.lines()) {
            val l = raw.trim()
            val v = l.substringAfter("=", "").trim()
            when {
                l.startsWith("Endpoint", true) -> endpoint = v
                l.startsWith("DNS", true) -> dns = v
                l.startsWith("PublicKey", true) -> pub = v
                l.startsWith("Address", true) -> addr = v
            }
        }
        val host = endpoint.substringBeforeLast(":").trim('[', ']')
        val port = endpoint.substringAfterLast(":", "51820").toIntOrNull() ?: 51820
        return Server(
            id = "imp-" + UUID.randomUUID().toString().take(8),
            name = name.ifBlank { host }, country = countryCode.uppercase(), countryCode = countryCode,
            city = city, host = host, port = port, publicKey = pub, dns = dns, clientAddress = addr,
            source = "provider", importedConfig = confText,
        )
    }
}

object Providers {
    val all: List<ProviderAdapter> = listOf(ImportedWireGuardAdapter)
}
