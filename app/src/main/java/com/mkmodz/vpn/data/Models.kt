package com.mkmodz.vpn.data

import org.json.JSONArray
import org.json.JSONObject

enum class ConnStatus { Disconnected, Connecting, Connected, Reconnecting, Failed }

data class Server(
    val id: String,
    val name: String,
    val country: String,
    val countryCode: String,
    val city: String,
    val host: String,
    val port: Int,
    val publicKey: String,
    val dns: String,
    val clientAddress: String,
    val enabled: Boolean = true,
    val status: String = "online",
    val source: String = "own",
    /** Full .conf text, only for provider-imported servers. Stored encrypted. */
    val importedConfig: String? = null,
) {
    val flag: String
        get() {
            val cc = countryCode.uppercase()
            if (cc.length != 2 || cc.any { it !in 'A'..'Z' }) return "\uD83C\uDF10"
            return cc.map { String(Character.toChars(0x1F1E6 + (it - 'A'))) }.joinToString("")
        }

    val available: Boolean get() = enabled && status == "online"

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id); put("name", name); put("country", country); put("countryCode", countryCode)
        put("city", city); put("host", host); put("port", port); put("publicKey", publicKey)
        put("dns", dns); put("clientAddress", clientAddress); put("enabled", enabled)
        put("status", status); put("source", source)
        importedConfig?.let { put("importedConfig", it) }
    }

    companion object {
        fun fromJson(o: JSONObject, source: String = o.optString("source", "own")) = Server(
            id = o.getString("id"),
            name = o.optString("name"),
            country = o.optString("country"),
            countryCode = o.optString("countryCode"),
            city = o.optString("city"),
            host = o.getString("host"),
            port = o.optInt("port", 51820),
            publicKey = o.optString("publicKey"),
            dns = o.optString("dns"),
            clientAddress = o.optString("clientAddress"),
            enabled = o.optBoolean("enabled", true),
            status = o.optString("status", "online"),
            source = source,
            importedConfig = if (o.has("importedConfig")) o.getString("importedConfig") else null,
        )

        fun listFromJson(text: String, source: String? = null): List<Server> {
            val arr = JSONArray(text)
            return (0 until arr.length()).map {
                val o = arr.getJSONObject(it)
                if (source != null) fromJson(o, source) else fromJson(o)
            }
        }

        fun listToJson(list: List<Server>): String =
            JSONArray().apply { list.forEach { put(it.toJson()) } }.toString()
    }
}
