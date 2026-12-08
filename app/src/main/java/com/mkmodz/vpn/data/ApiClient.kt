package com.mkmodz.vpn.data

import org.json.JSONObject
import java.net.URL
import javax.net.ssl.HttpsURLConnection

object ApiClient {
    /** Fetches the server list from the self-hosted MKMODZ backend over HTTPS. */
    fun fetchServers(baseUrl: String, accessCode: String): List<Server> {
        val base = baseUrl.trim().trimEnd('/')
        require(base.startsWith("https://")) { "Backend URL must start with https://" }
        require(accessCode.isNotBlank()) { "Enter the access code in Settings" }
        val c = URL("$base/api/v1/servers").openConnection() as HttpsURLConnection
        c.connectTimeout = 8000; c.readTimeout = 8000
        c.setRequestProperty("x-access-code", accessCode)
        c.setRequestProperty("Accept", "application/json")
        try {
            val code = c.responseCode
            if (code == 401) error("Access code rejected by backend")
            if (code != 200) error("Backend returned HTTP $code")
            val body = c.inputStream.bufferedReader().use { it.readText() }
            val arr = JSONObject(body).getJSONArray("servers")
            return (0 until arr.length()).map { Server.fromJson(arr.getJSONObject(it), "own") }
        } finally {
            c.disconnect()
        }
    }
}
