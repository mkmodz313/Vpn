package com.mkmodz.vpn

import com.mkmodz.vpn.data.Server
import com.mkmodz.vpn.vpn.ConfigBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ConfigBuilderTest {
    private val s = Server(
        id = "1", name = "Test", country = "Germany", countryCode = "DE", city = "Frankfurt",
        host = "203.0.113.5", port = 51820, publicKey = "PUBKEY", dns = "1.1.1.1", clientAddress = "10.8.0.2/32",
    )

    @Test fun buildsFullTunnelConfig() {
        val c = ConfigBuilder.build(s, "PRIV")
        assertTrue(c.contains("PrivateKey = PRIV"))
        assertTrue(c.contains("Endpoint = 203.0.113.5:51820"))
        assertTrue(c.contains("AllowedIPs = 0.0.0.0/0, ::/0"))
    }

    @Test fun dnsOverrideWins() {
        assertTrue(ConfigBuilder.build(s, "PRIV", "9.9.9.9").contains("DNS = 9.9.9.9"))
    }

    @Test fun ipv6EndpointIsBracketed() {
        val c = ConfigBuilder.build(s.copy(host = "2001:db8::1"), "PRIV")
        assertTrue(c.contains("Endpoint = [2001:db8::1]:51820"))
    }

    @Test fun flagFromCountryCode() {
        assertEquals("\uD83C\uDDE9\uD83C\uDDEA", s.flag)
    }
}
